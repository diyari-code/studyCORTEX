package com.studycortex.pro.data.repository

import androidx.room.withTransaction
import com.studycortex.pro.data.backup.BackupJsonCodec
import com.studycortex.pro.data.local.MockTestDatabase
import com.studycortex.pro.data.local.StudyCortexDatabase
import com.studycortex.pro.data.local.entities.MockTestAttemptEntity
import com.studycortex.pro.data.local.entities.MockTestEntity
import com.studycortex.pro.data.local.entities.toDomain
import com.studycortex.pro.data.local.entities.toEntity
import com.studycortex.pro.data.preferences.AppPreferencesDataStore
import com.studycortex.pro.domain.engine.ExamReadinessEngine
import com.studycortex.pro.domain.engine.MasteryEngine
import com.studycortex.pro.domain.engine.MockTestEngine
import com.studycortex.pro.domain.engine.NormalizationEngine
import com.studycortex.pro.domain.engine.RevisionEngine
import com.studycortex.pro.domain.engine.SmartPlanEngine
import com.studycortex.pro.domain.model.ActiveStudySessionState
import com.studycortex.pro.domain.model.AppSettings
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.BacklogItem
import com.studycortex.pro.domain.model.DoubtItem
import com.studycortex.pro.domain.model.ExamItem
import com.studycortex.pro.domain.model.GoalItem
import com.studycortex.pro.domain.model.MistakeEntry
import com.studycortex.pro.domain.model.MockQuestion
import com.studycortex.pro.domain.model.MockTest
import com.studycortex.pro.domain.model.MockTestAttempt
import com.studycortex.pro.domain.model.PlannedSession
import com.studycortex.pro.domain.model.ProblemLog
import com.studycortex.pro.domain.model.ResetMode
import com.studycortex.pro.domain.model.RevisionItem
import com.studycortex.pro.domain.model.SkippedTodayState
import com.studycortex.pro.domain.model.StudySession
import com.studycortex.pro.domain.model.SyllabusTopic
import com.studycortex.pro.domain.model.TestRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import kotlin.math.round

class StudyCortexRepository(
    private val database: StudyCortexDatabase,
    private val mockDatabase: MockTestDatabase,
    private val prefs: AppPreferencesDataStore,
    private val onDataMutated: () -> Unit = {}
) {
    private val dao = database.dao()
    private val mockDao = mockDatabase.mockDao()

    private val partA = combine(
        dao.observeSessions(),
        dao.observePlannedSessions(),
        dao.observeSyllabus(),
        dao.observeProblems(),
        dao.observeRevisions()
    ) { sessions, plans, syllabus, problems, revisions ->
        PartA(sessions, plans, syllabus, problems, revisions)
    }

    private val partB = combine(
        dao.observeMistakes(),
        dao.observeDoubts(),
        dao.observeBacklog(),
        dao.observeTests(),
        dao.observeExams()
    ) { mistakes, doubts, backlog, tests, exams ->
        PartB(mistakes, doubts, backlog, tests, exams)
    }

    private val partC = combine(
        dao.observeGoals(),
        mockDao.observeMockTests(),
        mockDao.observeMockAttempts(),
        prefs.dailyGoalMinutesFlow,
        prefs.skippedTodayFlow
    ) { goals, mockTests, mockAttempts, goalMin, skipped ->
        PartC(goals, mockTests, mockAttempts, goalMin, skipped)
    }

    val stateFlow: Flow<AppStateSnapshot> = combine(partA, partB, partC) { a, b, c ->
        AppStateSnapshot(
            settings = AppSettings(dailyGoalMinutes = c.dailyGoalMinutes),
            syllabus = a.syllabus.map { it.toDomain() },
            sessions = a.sessions.map { it.toDomain() },
            plannedSessions = a.plans.map { it.toDomain() },
            problems = a.problems.map { it.toDomain() },
            revisions = a.revisions.map { it.toDomain() },
            mistakes = b.mistakes.map { it.toDomain() },
            doubts = b.doubts.map { it.toDomain() },
            backlog = b.backlog.map { it.toDomain() },
            tests = b.tests.map { it.toDomain() },
            exams = b.exams.map { it.toDomain() },
            goals = c.goals.map { it.toDomain() },
            mockTests = c.mockTests.map { it.toDomain() },
            mockAttempts = c.mockAttempts.map { it.toDomain() },
            skippedToday = c.skippedToday
        )
    }

    suspend fun getSnapshot(): AppStateSnapshot = AppStateSnapshot(
        settings = AppSettings(dailyGoalMinutes = prefs.getDailyGoalMinutes()),
        syllabus = dao.getAllSyllabus().map { it.toDomain() },
        sessions = dao.getAllSessions().map { it.toDomain() },
        plannedSessions = dao.getAllPlannedSessions().map { it.toDomain() },
        problems = dao.getAllProblems().map { it.toDomain() },
        revisions = dao.getAllRevisions().map { it.toDomain() },
        mistakes = dao.getAllMistakes().map { it.toDomain() },
        doubts = dao.getAllDoubts().map { it.toDomain() },
        backlog = dao.getAllBacklog().map { it.toDomain() },
        tests = dao.getAllTests().map { it.toDomain() },
        exams = dao.getAllExams().map { it.toDomain() },
        goals = dao.getAllGoals().map { it.toDomain() },
        mockTests = mockDao.getAllMockTests().map { it.toDomain() },
        mockAttempts = mockDao.getAllMockAttempts().map { it.toDomain() },
        skippedToday = prefs.getSkippedToday()
    )

    suspend fun isDatabaseEmpty(): Boolean =
        dao.getTotalRecordCount() == 0 && mockDao.getTotalMockRecordCount() == 0

    suspend fun runMidnightRolloverAndSanitize(realToday: LocalDate = LocalDate.now()): Boolean {
        val realTodayStr = NormalizationEngine.formatLocalDate(realToday)
        var changed = false
        database.withTransaction {
            val snap = getSnapshot()
            val sanitized = NormalizationEngine.sanitizeBacklogAndLegacyState(snap)
            sanitized.sessions.forEachIndexed { idx, cleanSes ->
                if (cleanSes != snap.sessions.getOrNull(idx)) {
                    dao.upsertSession(cleanSes.toEntity())
                    changed = true
                }
            }
            val rollover = SmartPlanEngine.rolloverMissedPlans(sanitized, realTodayStr)
            if (rollover.changed || sanitized.backlog.size != snap.backlog.size) {
                dao.clearPlannedSessions()
                dao.insertPlannedSessions(rollover.remainingPlans.map { it.toEntity() })
                dao.clearBacklog()
                dao.insertBacklogList(rollover.updatedBacklog.map { it.toEntity() })
                changed = true
            }
            if (changed) {
                val mastered = MasteryEngine.updateAllTopicMastery(
                    sanitized.syllabus, sanitized.sessions, sanitized.problems, sanitized.revisions, sanitized.tests
                )
                dao.clearSyllabus()
                dao.insertSyllabusList(mastered.map { it.toEntity() })
            }
        }
        prefs.setLastOpenDate(realTodayStr)
        if (changed) onDataMutated()
        return changed
    }

    suspend fun saveOrUpdateSession(
        session: StudySession,
        autoScheduleR1: Boolean,
        matchesActiveSession: Boolean,
        activeSession: ActiveStudySessionState?
    ) {
        val studiedKey = NormalizationEngine.makeTopicKey(session.subject, session.topic)
        database.withTransaction {
            val snap = getSnapshot()
            val prevSession = dao.getSessionById(session.id)?.toDomain()
            val cleanSubj = NormalizationEngine.normalizeSubjectName(session.subject, snap).ifEmpty { session.subject }
            val cleanSessionDate = cleanDate(session.date).ifEmpty { NormalizationEngine.normalizeWhitespace(session.date) }
            val cleanSession = session.copy(
                date = cleanSessionDate,
                subject = cleanSubj,
                chapter = NormalizationEngine.normalizeWhitespace(session.chapter).ifEmpty { "General" },
                topic = NormalizationEngine.normalizeWhitespace(session.topic),
                type = NormalizationEngine.canonicalizeSessionType(session.type)
            )
            dao.upsertSession(cleanSession.toEntity())

            val sessionsNow = dao.getAllSessions().map { it.toDomain() }
            var syllabusNow = dao.getAllSyllabus().map { it.toDomain() }.toMutableList()
            val existingSylIdx = syllabusNow.indexOfFirst { NormalizationEngine.makeTopicKey(it.subject, it.topic) == studiedKey }
            if (existingSylIdx < 0) {
                syllabusNow.add(
                    SyllabusTopic(
                        id = NormalizationEngine.generateId("s"),
                        category = cleanSession.category,
                        subject = cleanSession.subject,
                        chapter = cleanSession.chapter,
                        topic = cleanSession.topic,
                        status = "LEARNING",
                        conceptLevel = cleanSession.understanding.toDouble(),
                        problemLevel = if (cleanSession.qAttempted > 0) {
                            minOf(100, round((cleanSession.qCorrect.toDouble() / cleanSession.qAttempted) * 100.0).toInt())
                        } else 0,
                        lastStudied = cleanSession.date
                    )
                )
            } else {
                val cur = syllabusNow[existingSylIdx]
                val nextChap = if (cleanSession.chapter.isNotBlank() && cleanSession.chapter != "General") cleanSession.chapter else cur.chapter
                val nextDate = if (cur.lastStudied.isBlank() || cleanSession.date >= cur.lastStudied) cleanSession.date else cur.lastStudied
                syllabusNow[existingSylIdx] = cur.copy(chapter = nextChap, lastStudied = nextDate)
            }

            var revisionsNow = dao.getAllRevisions().map { it.toDomain() }
            val problemsNow = dao.getAllProblems().map { it.toDomain() }
            val testsNow = dao.getAllTests().map { it.toDomain() }

            var advancedRev = false
            if (prevSession == null && cleanSession.type == "Revision") {
                val dueRev = revisionsNow.firstOrNull {
                    it.status == "DUE" &&
                        it.scheduledDate <= cleanSession.date &&
                        NormalizationEngine.makeTopicKey(it.subject, it.topic) == studiedKey
                }
                if (dueRev != null) {
                    val passed = if (cleanSession.understanding >= 3) "Yes" else "No"
                    val res = RevisionEngine.completeAndAdvanceRevision(
                        targetId = dueRev.id,
                        completedDateStr = cleanSession.date,
                        understanding = cleanSession.understanding,
                        recall = passed,
                        explain = passed,
                        revisions = revisionsNow,
                        syllabus = syllabusNow,
                        sessions = sessionsNow,
                        problems = problemsNow,
                        tests = testsNow,
                        stateForInference = snap
                    )
                    revisionsNow = res.updatedRevisions
                    syllabusNow = res.updatedSyllabus.toMutableList()
                    advancedRev = true
                }
            }

            if (prevSession == null && !advancedRev && autoScheduleR1) {
                val hasDue = revisionsNow.any {
                    NormalizationEngine.makeTopicKey(it.subject, it.topic) == studiedKey && it.status == "DUE"
                }
                if (!hasDue) {
                    val base = NormalizationEngine.parseLocalDate(cleanSession.date) ?: LocalDate.now()
                    revisionsNow = listOf(
                        RevisionItem(
                            id = NormalizationEngine.generateId("rev"),
                            subject = cleanSession.subject,
                            topic = cleanSession.topic,
                            stage = "R1",
                            scheduledDate = NormalizationEngine.formatLocalDate(base.plusDays(1L)),
                            status = "DUE",
                            completedDate = "",
                            understanding = 0
                        )
                    ) + revisionsNow
                }
            }

            // Reconcile previous topic if edited
            if (prevSession != null && NormalizationEngine.makeTopicKey(prevSession.subject, prevSession.topic) != studiedKey) {
                revisionsNow = MasteryEngine.cleanupOrphanedR1Revisions(
                    prevSession.subject, prevSession.topic, sessionsNow, problemsNow, revisionsNow, testsNow
                )
                syllabusNow = MasteryEngine.updateTopicMastery(
                    syllabusNow, sessionsNow, problemsNow, revisionsNow, testsNow,
                    prevSession.subject, prevSession.topic, resetMode = ResetMode.SESSION
                ).toMutableList()
            }

            val finalSyllabus = MasteryEngine.updateTopicMastery(
                syllabusNow, sessionsNow, problemsNow, revisionsNow, testsNow,
                cleanSession.subject, cleanSession.topic
            )

            dao.clearSyllabus()
            dao.insertSyllabusList(finalSyllabus.map { it.toEntity() })
            dao.clearRevisions()
            dao.insertRevisions(revisionsNow.map { it.toEntity() })

            // Update matching planned sessions & backlog
            if (prevSession != null) {
                val prevKey = NormalizationEngine.makeTopicKey(prevSession.subject, prevSession.topic)
                val prevDate = cleanDate(prevSession.date).ifEmpty { prevSession.date }
                if (prevKey != studiedKey || prevDate != cleanSession.date) {
                    val stillStudiedPrev = sessionsNow.any {
                        cleanDate(it.date) == prevDate &&
                            NormalizationEngine.makeTopicKey(it.subject, it.topic) == prevKey
                    }
                    if (!stillStudiedPrev) {
                        dao.getAllPlannedSessions().map { it.toDomain() }.forEach { p ->
                            val pDate = cleanDate(p.date).ifEmpty { p.date }
                            if (pDate == prevDate &&
                                NormalizationEngine.makeTopicKey(p.subject, p.topic) == prevKey &&
                                p.status == "COMPLETED"
                            ) {
                                dao.upsertPlannedSession(p.copy(status = "PLANNED").toEntity())
                            }
                        }
                    }
                }
            }
            val activePlanId = if (matchesActiveSession) activeSession?.planId else null
            val activeBacklogId = if (matchesActiveSession) activeSession?.backlogId else null
            dao.getAllPlannedSessions().map { it.toDomain() }.forEach { p ->
                val pDate = cleanDate(p.date).ifEmpty { p.date }
                if ((activePlanId != null && p.id == activePlanId) ||
                    (pDate == cleanSession.date && NormalizationEngine.makeTopicKey(p.subject, p.topic) == studiedKey)
                ) {
                    dao.upsertPlannedSession(p.copy(status = "COMPLETED").toEntity())
                }
            }
            dao.getAllBacklog().map { it.toDomain() }.forEach { b ->
                if ((activeBacklogId != null && b.id == activeBacklogId) ||
                    NormalizationEngine.makeTopicKey(b.subject, b.topic) == studiedKey
                ) {
                    dao.deleteBacklogById(b.id)
                }
            }
        }

        val skipped = prefs.getSkippedToday()
        if (skipped.date == cleanDate(session.date) && studiedKey in skipped.keys) {
            prefs.setSkippedToday(skipped.copy(keys = skipped.keys.filterNot { it == studiedKey }))
        }
        if (matchesActiveSession) {
            prefs.setActiveSession(null)
        }
        onDataMutated()
    }

    suspend fun deleteSession(sessionId: String) {
        database.withTransaction {
            val session = dao.getSessionById(sessionId)?.toDomain() ?: return@withTransaction
            dao.deleteSessionById(sessionId)

            val sKey = NormalizationEngine.makeTopicKey(session.subject, session.topic)
            val sDate = cleanDate(session.date).ifEmpty { session.date }
            val sessionsNow = dao.getAllSessions().map { it.toDomain() }
            val stillStudiedOnDate = sessionsNow.any {
                cleanDate(it.date) == sDate && NormalizationEngine.makeTopicKey(it.subject, it.topic) == sKey
            }
            if (!stillStudiedOnDate) {
                dao.getAllPlannedSessions().map { it.toDomain() }.forEach { p ->
                    val pDate = cleanDate(p.date).ifEmpty { p.date }
                    if (pDate == sDate &&
                        NormalizationEngine.makeTopicKey(p.subject, p.topic) == sKey &&
                        p.status == "COMPLETED"
                    ) {
                        dao.upsertPlannedSession(p.copy(status = "PLANNED").toEntity())
                    }
                }
            }

            val problemsNow = dao.getAllProblems().map { it.toDomain() }
            val testsNow = dao.getAllTests().map { it.toDomain() }
            val cleanedRevs = MasteryEngine.cleanupOrphanedR1Revisions(
                session.subject, session.topic,
                sessionsNow, problemsNow,
                dao.getAllRevisions().map { it.toDomain() },
                testsNow
            )
            dao.clearRevisions()
            dao.insertRevisions(cleanedRevs.map { it.toEntity() })

            val updatedSyl = MasteryEngine.updateTopicMastery(
                dao.getAllSyllabus().map { it.toDomain() },
                sessionsNow, problemsNow, cleanedRevs, testsNow,
                session.subject, session.topic, resetMode = ResetMode.SESSION
            )
            dao.clearSyllabus()
            dao.insertSyllabusList(updatedSyl.map { it.toEntity() })
        }
        onDataMutated()
    }

    suspend fun savePlannedSession(plan: PlannedSession): Boolean {
        val normDate = NormalizationEngine.normalizeDateStr(plan.date).ifEmpty { NormalizationEngine.formatLocalDate() }
        val todayStr = NormalizationEngine.formatLocalDate()
        var topicKey = ""
        var cleanSubj = plan.subject
        var cleanChap = plan.chapter
        var cleanTopic = plan.topic
        var cleanCat = plan.category
        val cleanType = NormalizationEngine.canonicalizeSessionType(plan.type)
        val cleanDur = plan.dur.coerceAtLeast(1)
        database.withTransaction {
            val snap = getSnapshot()
            cleanSubj = NormalizationEngine.normalizeSubjectName(plan.subject, snap).ifEmpty { plan.subject }
            cleanChap = NormalizationEngine.normalizeWhitespace(plan.chapter).ifEmpty { "General" }
            cleanTopic = NormalizationEngine.normalizeWhitespace(plan.topic)
            cleanCat = plan.category.ifBlank { NormalizationEngine.inferSubjectCategory(cleanSubj, snap) }
                .uppercase(java.util.Locale.ROOT)
            topicKey = NormalizationEngine.makeTopicKey(cleanSubj, cleanTopic)

            // Replace any other uncompleted duplicate plan for the same topic & date
            if (plan.status != "COMPLETED") {
                dao.getAllPlannedSessions().map { it.toDomain() }.forEach { existing ->
                    val exDate = NormalizationEngine.normalizeDateStr(existing.date).ifEmpty { existing.date }
                    if (existing.id != plan.id &&
                        existing.status != "COMPLETED" &&
                        exDate == normDate &&
                        NormalizationEngine.makeTopicKey(existing.subject, existing.topic) == topicKey
                    ) {
                        dao.deletePlannedSessionById(existing.id)
                    }
                }
            }

            // Re-planning a backlog topic moves it back into active daily plan
            if (normDate >= todayStr && plan.status != "COMPLETED") {
                dao.getAllBacklog().map { it.toDomain() }.forEach { b ->
                    if (NormalizationEngine.makeTopicKey(b.subject, b.topic) == topicKey) {
                        dao.deleteBacklogById(b.id)
                    }
                }
            }

            dao.upsertPlannedSession(
                plan.copy(
                    date = normDate,
                    category = cleanCat,
                    subject = cleanSubj,
                    chapter = cleanChap,
                    topic = cleanTopic,
                    type = cleanType,
                    dur = cleanDur
                ).toEntity()
            )
        }
        // CRITICAL FIX: clear skippedToday key if user explicitly re-plans a previously skipped topic!
        if (topicKey.isNotEmpty()) {
            val skipped = prefs.getSkippedToday()
            val skippedDate = NormalizationEngine.normalizeDateStr(skipped.date).ifEmpty { skipped.date }
            if (skippedDate == normDate && topicKey in skipped.keys) {
                prefs.setSkippedToday(skipped.copy(keys = skipped.keys.filterNot { it == topicKey }))
            }
        }
        // Sync running active timer metadata if user edited the active planned task
        val active = prefs.getActiveSession()
        val updatedActiveTimer = if (active != null && active.planId == plan.id) {
            prefs.setActiveSession(
                active.copy(
                    subj = cleanSubj,
                    topic = cleanTopic,
                    chapter = cleanChap,
                    category = cleanCat,
                    plannedMin = cleanDur,
                    type = cleanType
                )
            )
            true
        } else {
            false
        }
        onDataMutated()
        return updatedActiveTimer
    }

    suspend fun deletePlannedSession(planId: String): Boolean {
        var deletedPlan: PlannedSession? = null
        var stoppedActive = false
        database.withTransaction {
            deletedPlan = dao.getPlannedSessionById(planId)?.toDomain()
            if (deletedPlan != null) {
                dao.deletePlannedSessionById(planId)
            }
        }
        deletedPlan?.let { p ->
            removeTopicFromSkipped(p.subject, p.topic)
            if (prefs.getActiveSession()?.planId == planId) {
                prefs.setActiveSession(null)
                stoppedActive = true
            }
            onDataMutated()
        }
        return stoppedActive
    }

    suspend fun generateManualPlanAdditions(selectedDate: String, today: LocalDate = LocalDate.now()): Int {
        var addedCount = 0
        database.withTransaction {
            val snap = getSnapshot()
            val res = SmartPlanEngine.generateManualFocusAdditions(snap, selectedDate, today)
            if (res.clearedSkipped) {
                prefs.setSkippedToday(res.updatedSkipped)
            }
            if (res.addedPlans.isNotEmpty()) {
                dao.insertPlannedSessions(res.addedPlans.map { it.toEntity() })
                addedCount = res.addedPlans.size
            }
        }
        if (addedCount > 0) onDataMutated()
        return addedCount
    }

    suspend fun skipPlanItem(item: SmartPlanEngine.DailyPlanItem, selectedDate: String) {
        val normSelected = NormalizationEngine.normalizeDateStr(selectedDate).ifEmpty { selectedDate }
        val key = NormalizationEngine.makeTopicKey(item.subj, item.topic)
        val curSkipped = prefs.getSkippedToday()
        val curDate = NormalizationEngine.normalizeDateStr(curSkipped.date).ifEmpty { curSkipped.date }
        val nextKeys = if (curDate == normSelected) {
            (curSkipped.keys + key).distinct()
        } else {
            listOf(key)
        }
        prefs.setSkippedToday(SkippedTodayState(normSelected, nextKeys))

        database.withTransaction {
            if (item.planId != null) {
                dao.deletePlannedSessionById(item.planId)
            }
            val active = prefs.getActiveSession()
            if (active != null && NormalizationEngine.makeTopicKey(active.subj, active.topic) == key) {
                prefs.setActiveSession(null)
            }
            if (item.revId == null && item.type != "OVERDUE REVISION" && item.type != "REVISION DUE" && item.type != "BACKLOG") {
                val exists = dao.getAllBacklog().any {
                    NormalizationEngine.makeTopicKey(it.subject, it.topic) == key
                }
                if (!exists) {
                    dao.upsertBacklog(
                        BacklogItem(
                            id = NormalizationEngine.generateId("b"),
                            date = normSelected,
                            subject = item.subj,
                            topic = item.topic,
                            category = item.category,
                            chapter = item.chapter
                        ).toEntity()
                    )
                }
            }
        }
        onDataMutated()
    }

    suspend fun dismissBacklogItem(id: String): Boolean {
        val existing = dao.getBacklogById(id)?.toDomain()
        dao.deleteBacklogById(id)
        var stoppedActive = false
        if (existing != null) {
            removeTopicFromSkipped(existing.subject, existing.topic)
        }
        if (prefs.getActiveSession()?.backlogId == id) {
            prefs.setActiveSession(null)
            stoppedActive = true
        }
        onDataMutated()
        return stoppedActive
    }

    suspend fun completeRevisionEvaluation(
        revId: String,
        completedDate: String,
        understanding: Int,
        recall: String,
        explain: String
    ): RevisionItem? {
        var scheduled: RevisionItem? = null
        database.withTransaction {
            val snap = getSnapshot()
            val res = RevisionEngine.completeAndAdvanceRevision(
                targetId = revId,
                completedDateStr = completedDate,
                understanding = understanding,
                recall = recall,
                explain = explain,
                revisions = snap.revisions,
                syllabus = snap.syllabus,
                sessions = snap.sessions,
                problems = snap.problems,
                tests = snap.tests,
                stateForInference = snap
            )
            scheduled = res.scheduledNext
            dao.clearRevisions()
            dao.insertRevisions(res.updatedRevisions.map { it.toEntity() })
            dao.clearSyllabus()
            dao.insertSyllabusList(res.updatedSyllabus.map { it.toEntity() })
        }
        onDataMutated()
        return scheduled
    }

    suspend fun deleteRevision(id: String) {
        var deletedRev: RevisionItem? = null
        database.withTransaction {
            val rev = dao.getRevisionById(id)?.toDomain() ?: return@withTransaction
            deletedRev = rev
            dao.deleteRevisionById(id)
            val updatedSyl = MasteryEngine.updateTopicMastery(
                dao.getAllSyllabus().map { it.toDomain() },
                dao.getAllSessions().map { it.toDomain() },
                dao.getAllProblems().map { it.toDomain() },
                dao.getAllRevisions().map { it.toDomain() },
                dao.getAllTests().map { it.toDomain() },
                rev.subject, rev.topic, resetMode = ResetMode.REVISION
            )
            dao.clearSyllabus()
            dao.insertSyllabusList(updatedSyl.map { it.toEntity() })
        }
        deletedRev?.let {
            removeTopicFromSkipped(it.subject, it.topic)
            onDataMutated()
        }
    }

    suspend fun saveOrUpdateProblem(problem: ProblemLog) {
        database.withTransaction {
            val snap = getSnapshot()
            val prev = dao.getProblemById(problem.id)?.toDomain()
            val cleanSubj = NormalizationEngine.normalizeSubjectName(problem.subject, snap).ifEmpty { problem.subject }
            val cleanProb = problem.copy(
                subject = cleanSubj,
                topic = NormalizationEngine.normalizeWhitespace(problem.topic),
                source = NormalizationEngine.normalizeWhitespace(problem.source)
            )
            dao.upsertProblem(cleanProb.toEntity())

            val problemsNow = dao.getAllProblems().map { it.toDomain() }
            val sessionsNow = dao.getAllSessions().map { it.toDomain() }
            val revisionsNow = dao.getAllRevisions().map { it.toDomain() }
            val testsNow = dao.getAllTests().map { it.toDomain() }
            var syllabusNow = dao.getAllSyllabus().map { it.toDomain() }.toMutableList()

            val key = NormalizationEngine.makeTopicKey(cleanProb.subject, cleanProb.topic)
            val idx = syllabusNow.indexOfFirst { NormalizationEngine.makeTopicKey(it.subject, it.topic) == key }
            if (idx < 0) {
                syllabusNow.add(
                    SyllabusTopic(
                        id = NormalizationEngine.generateId("s"),
                        category = NormalizationEngine.inferSubjectCategory(cleanProb.subject, snap),
                        subject = cleanProb.subject,
                        chapter = "General",
                        topic = cleanProb.topic,
                        status = "LEARNING",
                        conceptLevel = 3.0,
                        problemLevel = 0,
                        lastStudied = cleanProb.date
                    )
                )
            } else if (syllabusNow[idx].lastStudied.isBlank() || cleanProb.date >= syllabusNow[idx].lastStudied) {
                syllabusNow[idx] = syllabusNow[idx].copy(lastStudied = cleanProb.date)
            }

            if (prev != null && NormalizationEngine.makeTopicKey(prev.subject, prev.topic) != key) {
                syllabusNow = MasteryEngine.updateTopicMastery(
                    syllabusNow, sessionsNow, problemsNow, revisionsNow, testsNow,
                    prev.subject, prev.topic, resetMode = ResetMode.PROBLEM
                ).toMutableList()
            }
            val finalSyl = MasteryEngine.updateTopicMastery(
                syllabusNow, sessionsNow, problemsNow, revisionsNow, testsNow,
                cleanProb.subject, cleanProb.topic
            )
            dao.clearSyllabus()
            dao.insertSyllabusList(finalSyl.map { it.toEntity() })
        }
        onDataMutated()
    }

    suspend fun deleteProblem(id: String) {
        database.withTransaction {
            val prob = dao.getProblemById(id)?.toDomain() ?: return@withTransaction
            dao.deleteProblemById(id)
            val sessionsNow = dao.getAllSessions().map { it.toDomain() }
            val problemsNow = dao.getAllProblems().map { it.toDomain() }
            val testsNow = dao.getAllTests().map { it.toDomain() }
            val cleanedRevs = MasteryEngine.cleanupOrphanedR1Revisions(
                prob.subject, prob.topic,
                sessionsNow, problemsNow,
                dao.getAllRevisions().map { it.toDomain() },
                testsNow
            )
            dao.clearRevisions()
            dao.insertRevisions(cleanedRevs.map { it.toEntity() })

            val updatedSyl = MasteryEngine.updateTopicMastery(
                dao.getAllSyllabus().map { it.toDomain() },
                sessionsNow, problemsNow, cleanedRevs, testsNow,
                prob.subject, prob.topic, resetMode = ResetMode.PROBLEM
            )
            dao.clearSyllabus()
            dao.insertSyllabusList(updatedSyl.map { it.toEntity() })
        }
        onDataMutated()
    }

    suspend fun saveOrUpdateTest(
        record: TestRecord,
        convertFromExamId: String? = null,
        removeConvertedExam: Boolean = true,
        today: LocalDate = LocalDate.now()
    ) {
        val realTodayStr = NormalizationEngine.formatLocalDate(today)
        database.withTransaction {
            val snap = getSnapshot()
            val existing = dao.getTestById(record.id)?.toDomain()
            val cleanSubj = NormalizationEngine.normalizeSubjectName(record.subject, snap).ifEmpty { record.subject }
            val weakList = NormalizationEngine.normalizeTopicList(record.weakTopics)
            val cleanTest = record.copy(
                name = NormalizationEngine.normalizeWhitespace(record.name),
                subject = cleanSubj,
                date = NormalizationEngine.normalizeDateStr(record.date).ifEmpty { record.date },
                weakTopics = weakList.joinToString(", ")
            )
            dao.upsertTest(cleanTest.toEntity())

            val sessionsNow = dao.getAllSessions().map { it.toDomain() }
            val problemsNow = dao.getAllProblems().map { it.toDomain() }
            val testsNow = dao.getAllTests().map { it.toDomain() }
            var revisionsNow = dao.getAllRevisions().map { it.toDomain() }
            var syllabusNow = MasteryEngine.updateAllTopicMastery(
                dao.getAllSyllabus().map { it.toDomain() },
                sessionsNow, problemsNow, revisionsNow, testsNow
            )

            if (existing != null) {
                val oldWeak = NormalizationEngine.normalizeTopicList(existing.weakTopics)
                val newWeakLower = weakList.map { it.lowercase() }.toSet()
                oldWeak.forEach { oldTp ->
                    if (!existing.subject.equals(cleanTest.subject, ignoreCase = true) || oldTp.lowercase() !in newWeakLower) {
                        revisionsNow = MasteryEngine.cleanupOrphanedR1Revisions(
                            existing.subject, oldTp, sessionsNow, problemsNow, revisionsNow, testsNow
                        )
                        syllabusNow = MasteryEngine.updateTopicMastery(
                            syllabusNow, sessionsNow, problemsNow, revisionsNow, testsNow,
                            existing.subject, oldTp, resetMode = ResetMode.PROBLEM
                        )
                    }
                }
            }

            if (weakList.isNotEmpty()) {
                val anchor = if (cleanTest.date > realTodayStr) cleanTest.date else realTodayStr
                val baseDate = NormalizationEngine.parseLocalDate(anchor) ?: today
                val tomorrowStr = NormalizationEngine.formatLocalDate(baseDate.plusDays(1L))
                val mutSyl = syllabusNow.toMutableList()
                val mutRevs = revisionsNow.toMutableList()

                weakList.forEach { cleanTopic ->
                    val tKey = NormalizationEngine.makeTopicKey(cleanTest.subject, cleanTopic)
                    val sIdx = mutSyl.indexOfFirst { NormalizationEngine.makeTopicKey(it.subject, it.topic) == tKey }
                    if (sIdx < 0) {
                        mutSyl.add(
                            SyllabusTopic(
                                id = NormalizationEngine.generateId("s"),
                                category = NormalizationEngine.inferSubjectCategory(cleanTest.subject, snap),
                                subject = cleanTest.subject,
                                chapter = "General",
                                topic = cleanTopic,
                                status = "DEVELOPING",
                                conceptLevel = 2.5,
                                problemLevel = 33,
                                lastStudied = cleanTest.date
                            )
                        )
                    } else if (mutSyl[sIdx].lastStudied.isBlank() || cleanTest.date > mutSyl[sIdx].lastStudied) {
                        mutSyl[sIdx] = mutSyl[sIdx].copy(lastStudied = cleanTest.date)
                    }
                    val updatedList = MasteryEngine.updateTopicMastery(
                        mutSyl, sessionsNow, problemsNow, mutRevs, testsNow, cleanTest.subject, cleanTopic
                    )
                    mutSyl.clear()
                    mutSyl.addAll(updatedList)

                    val hasDue = mutRevs.any {
                        NormalizationEngine.makeTopicKey(it.subject, it.topic) == tKey && it.status == "DUE"
                    }
                    if (!hasDue) {
                        mutRevs.add(
                            0,
                            RevisionItem(
                                id = NormalizationEngine.generateId("rev"),
                                subject = cleanTest.subject,
                                topic = cleanTopic,
                                stage = "R1",
                                scheduledDate = tomorrowStr,
                                status = "DUE",
                                completedDate = "",
                                understanding = 0
                            )
                        )
                    }
                }
                syllabusNow = mutSyl
                revisionsNow = mutRevs
            }

            dao.clearSyllabus()
            dao.insertSyllabusList(syllabusNow.map { it.toEntity() })
            dao.clearRevisions()
            dao.insertRevisions(revisionsNow.map { it.toEntity() })

            if (convertFromExamId != null && removeConvertedExam) {
                dao.deleteExamById(convertFromExamId)
            }
        }
        if (convertFromExamId != null && removeConvertedExam) {
            prefs.setSelectedHomeExamId("")
        }
        onDataMutated()
    }

    suspend fun deleteTest(id: String) {
        database.withTransaction {
            val target = dao.getTestById(id)?.toDomain() ?: return@withTransaction
            dao.deleteTestById(id)

            val sessionsNow = dao.getAllSessions().map { it.toDomain() }
            val problemsNow = dao.getAllProblems().map { it.toDomain() }
            val testsNow = dao.getAllTests().map { it.toDomain() }
            var revisionsNow = dao.getAllRevisions().map { it.toDomain() }
            var syllabusNow = MasteryEngine.updateAllTopicMastery(
                dao.getAllSyllabus().map { it.toDomain() },
                sessionsNow, problemsNow, revisionsNow, testsNow
            )

            NormalizationEngine.normalizeTopicList(target.weakTopics).forEach { cleanTopic ->
                revisionsNow = MasteryEngine.cleanupOrphanedR1Revisions(
                    target.subject, cleanTopic, sessionsNow, problemsNow, revisionsNow, testsNow
                )
                syllabusNow = MasteryEngine.updateTopicMastery(
                    syllabusNow, sessionsNow, problemsNow, revisionsNow, testsNow,
                    target.subject, cleanTopic, resetMode = ResetMode.PROBLEM
                )
            }
            dao.clearRevisions()
            dao.insertRevisions(revisionsNow.map { it.toEntity() })
            dao.clearSyllabus()
            dao.insertSyllabusList(syllabusNow.map { it.toEntity() })
        }
        onDataMutated()
    }

    suspend fun saveOrUpdateExam(exam: ExamItem) {
        val snap = getSnapshot()
        val subjParts = NormalizationEngine.normalizeTopicList(exam.subjects)
            .map { NormalizationEngine.normalizeSubjectName(it, snap) }
            .filter { it.isNotEmpty() }
        val cleanExam = exam.copy(
            name = NormalizationEngine.normalizeWhitespace(exam.name),
            date = NormalizationEngine.normalizeDateStr(exam.date).ifEmpty { exam.date },
            subjects = if (subjParts.isNotEmpty()) subjParts.distinctBy { it.lowercase() }.joinToString(", ") else "General",
            syllabus = NormalizationEngine.normalizeTopicList(exam.syllabus),
            priority = if (exam.priority in ExamReadinessEngine.EXAM_PRIORITY_RANK) exam.priority else "High"
        )
        dao.upsertExam(cleanExam.toEntity())
        prefs.setSelectedHomeExamId(cleanExam.id)
        onDataMutated()
    }

    suspend fun deleteExam(id: String) {
        dao.deleteExamById(id)
        if (prefs.getSelectedHomeExamId() == id) {
            prefs.setSelectedHomeExamId("")
        }
        onDataMutated()
    }

    suspend fun saveOrUpdateMistake(entry: MistakeEntry) {
        dao.upsertMistake(entry.toEntity())
        onDataMutated()
    }

    suspend fun deleteMistake(id: String) {
        dao.deleteMistakeById(id)
        onDataMutated()
    }

    suspend fun saveOrUpdateDoubt(item: DoubtItem) {
        dao.upsertDoubt(item.toEntity())
        onDataMutated()
    }

    suspend fun deleteDoubt(id: String) {
        dao.deleteDoubtById(id)
        onDataMutated()
    }

    suspend fun saveOrUpdateGoal(goal: GoalItem) {
        val clamped = goal.current.coerceIn(0, 100)
        val status = if (clamped >= 100) "Completed" else goal.status
        dao.upsertGoal(goal.copy(current = clamped, status = status).toEntity())
        onDataMutated()
    }

    suspend fun reopenGoal(goal: GoalItem) {
        val next = minOf(goal.current.takeIf { it > 0 } ?: 75, 75)
        dao.upsertGoal(goal.copy(status = "Active", current = next).toEntity())
        onDataMutated()
    }

    suspend fun deleteGoal(id: String) {
        dao.deleteGoalById(id)
        onDataMutated()
    }

    suspend fun deleteSyllabusTopic(id: String): Boolean {
        var deletedTopic: SyllabusTopic? = null
        database.withTransaction {
            val tp = dao.getSyllabusById(id)?.toDomain() ?: return@withTransaction
            deletedTopic = tp
            dao.deleteSyllabusById(id)

            val tKey = NormalizationEngine.makeTopicKey(tp.subject, tp.topic)
            val sessionsNow = dao.getAllSessions().map { it.toDomain() }
            val problemsNow = dao.getAllProblems().map { it.toDomain() }
            val testsNow = dao.getAllTests().map { it.toDomain() }
            val currentRevs = dao.getAllRevisions().map { it.toDomain() }

            val hasActivity = sessionsNow.any { NormalizationEngine.makeTopicKey(it.subject, it.topic) == tKey } ||
                problemsNow.any { NormalizationEngine.makeTopicKey(it.subject, it.topic) == tKey } ||
                testsNow.any { tst ->
                    tst.subject.equals(tp.subject, ignoreCase = true) &&
                        NormalizationEngine.normalizeTopicList(tst.weakTopics).any { it.equals(tp.topic, ignoreCase = true) }
                }

            val cleanedRevs = if (!hasActivity) {
                currentRevs.filterNot {
                    it.status == "DUE" && NormalizationEngine.makeTopicKey(it.subject, it.topic) == tKey
                }
            } else {
                MasteryEngine.cleanupOrphanedR1Revisions(
                    tp.subject, tp.topic, sessionsNow, problemsNow, currentRevs, testsNow
                )
            }
            if (cleanedRevs.size != currentRevs.size) {
                dao.clearRevisions()
                dao.insertRevisions(cleanedRevs.map { it.toEntity() })
            }
        }
        val didDelete = deletedTopic != null
        deletedTopic?.let {
            removeTopicFromSkipped(it.subject, it.topic)
            onDataMutated()
        }
        return didDelete
    }

    private suspend fun removeTopicFromSkipped(subject: String, topic: String) {
        val key = NormalizationEngine.makeTopicKey(subject, topic)
        val skipped = prefs.getSkippedToday()
        if (key in skipped.keys) {
            prefs.setSkippedToday(skipped.copy(keys = skipped.keys.filterNot { it == key }))
        }
    }

    suspend fun saveOrUpdateMockTest(mockTest: MockTest) {
        val snap = getSnapshot()
        val cleanSubj = NormalizationEngine.normalizeSubjectName(mockTest.subject, snap).ifEmpty { mockTest.subject }
        val cleanCat = mockTest.category.ifBlank {
            NormalizationEngine.inferSubjectCategory(cleanSubj, snap)
        }.uppercase()
        val cleanDate = cleanDate(mockTest.createdDate).ifEmpty { NormalizationEngine.formatLocalDate() }
        val cleanTest = mockTest.copy(
            title = NormalizationEngine.normalizeWhitespace(mockTest.title).ifEmpty { "Mock Test" },
            subject = cleanSubj,
            category = cleanCat,
            createdDate = cleanDate,
            durationMin = mockTest.durationMin.coerceIn(1, 360),
            positiveMarks = mockTest.positiveMarks.coerceAtLeast(0.0),
            negativeMarks = kotlin.math.abs(mockTest.negativeMarks)
        )
        mockDao.upsertMockTest(cleanTest.toEntity())
        onDataMutated()
    }

    suspend fun deleteMockTest(mockTestId: String) {
        mockDao.deleteMockTestById(mockTestId)
        val activeMock = prefs.getActiveMockSession()
        if (activeMock != null && activeMock.mockTestId == mockTestId) {
            prefs.setActiveMockSession(null)
        }
        onDataMutated()
    }

    suspend fun saveOrUpdateMockAttempt(attempt: MockTestAttempt) {
        mockDao.upsertMockAttempt(attempt.toEntity())
        onDataMutated()
    }

    suspend fun deleteMockAttempt(attemptId: String) {
        mockDao.deleteMockAttemptById(attemptId)
        onDataMutated()
    }

    suspend fun syncMockAttemptToTestRecord(attemptId: String, today: LocalDate = LocalDate.now()): MockTestAttempt? {
        val existing = mockDao.getMockAttemptById(attemptId)?.toDomain() ?: return null
        if (existing.syncedToTests) return existing

        val record = TestRecord(
            id = NormalizationEngine.generateId("t"),
            name = existing.testTitle,
            subject = existing.subject,
            date = cleanDate(existing.date).ifEmpty { NormalizationEngine.formatLocalDate(today) },
            maxMarks = existing.maxMarks.coerceAtLeast(1.0),
            marksObtained = existing.marksObtained,
            qAttempted = existing.attemptedCount,
            qCorrect = existing.correctCount,
            weakTopics = existing.weakTopics.joinToString(", ")
        )
        saveOrUpdateTest(record = record, today = today)
        val updatedAttempt = existing.copy(syncedToTests = true)
        mockDao.upsertMockAttempt(updatedAttempt.toEntity())
        onDataMutated()
        return updatedAttempt
    }

    suspend fun syncMockQuestionToMistake(
        attemptId: String?,
        testTitle: String,
        fallbackSubject: String,
        dateStr: String,
        questionIndex1Based: Int,
        question: MockQuestion,
        evaluation: MockTestEngine.QuestionEvaluation
    ): MockTestAttempt? {
        val existingAttempt = attemptId?.let { mockDao.getMockAttemptById(it)?.toDomain() }
        if (existingAttempt != null && question.id in existingAttempt.syncedMistakeQIds) {
            return existingAttempt
        }
        val entry = MockTestEngine.buildMistakeEntryFromQuestion(
            testTitle = testTitle,
            fallbackSubject = fallbackSubject,
            dateStr = dateStr,
            questionIndex1Based = questionIndex1Based,
            question = question,
            evaluation = evaluation
        )
        dao.upsertMistake(entry.toEntity())
        val updatedAttempt = existingAttempt?.let {
            val next = it.copy(syncedMistakeQIds = (it.syncedMistakeQIds + question.id).distinct())
            mockDao.upsertMockAttempt(next.toEntity())
            next
        }
        onDataMutated()
        return updatedAttempt
    }

    suspend fun replaceAllData(snapshot: AppStateSnapshot) {
        database.withTransaction {
            dao.clearSessions()
            dao.clearPlannedSessions()
            dao.clearSyllabus()
            dao.clearProblems()
            dao.clearRevisions()
            dao.clearMistakes()
            dao.clearDoubts()
            dao.clearBacklog()
            dao.clearTests()
            dao.clearExams()
            dao.clearGoals()

            dao.insertSessions(snapshot.sessions.map { it.toEntity() })
            dao.insertPlannedSessions(snapshot.plannedSessions.map { it.toEntity() })
            dao.insertSyllabusList(snapshot.syllabus.map { it.toEntity() })
            dao.insertProblems(snapshot.problems.map { it.toEntity() })
            dao.insertRevisions(snapshot.revisions.map { it.toEntity() })
            dao.insertMistakes(snapshot.mistakes.map { it.toEntity() })
            dao.insertDoubts(snapshot.doubts.map { it.toEntity() })
            dao.insertBacklogList(snapshot.backlog.map { it.toEntity() })
            dao.insertTests(snapshot.tests.map { it.toEntity() })
            dao.insertExams(snapshot.exams.map { it.toEntity() })
            dao.insertGoals(snapshot.goals.map { it.toEntity() })
        }
        mockDatabase.withTransaction {
            mockDao.clearMockTests()
            mockDao.clearMockAttempts()
            mockDao.insertMockTests(snapshot.mockTests.map { it.toEntity() })
            mockDao.insertMockAttempts(snapshot.mockAttempts.map { it.toEntity() })
        }
        prefs.setDailyGoalMinutes(snapshot.settings.dailyGoalMinutes)
        prefs.setSkippedToday(snapshot.skippedToday)
        onDataMutated()
    }

    suspend fun importBackupJson(rawJson: String, mergeWithExisting: Boolean): AppStateSnapshot {
        val parsed = BackupJsonCodec.decodeLenient(rawJson)
        val target = if (mergeWithExisting) {
            BackupJsonCodec.mergeSnapshots(getSnapshot(), parsed)
        } else {
            parsed
        }
        replaceAllData(target)
        return target
    }

    suspend fun resetAllData() {
        prefs.setActiveSession(null)
        prefs.setActiveMockSession(null)
        prefs.setSelectedHomeExamId("")
        replaceAllData(AppStateSnapshot())
    }

    private fun cleanDate(raw: String): String = NormalizationEngine.normalizeDateStr(raw).ifEmpty { raw }

    private data class PartA(
        val sessions: List<com.studycortex.pro.data.local.entities.SessionEntity>,
        val plans: List<com.studycortex.pro.data.local.entities.PlannedSessionEntity>,
        val syllabus: List<com.studycortex.pro.data.local.entities.SyllabusTopicEntity>,
        val problems: List<com.studycortex.pro.data.local.entities.ProblemEntity>,
        val revisions: List<com.studycortex.pro.data.local.entities.RevisionEntity>
    )

    private data class PartB(
        val mistakes: List<com.studycortex.pro.data.local.entities.MistakeEntity>,
        val doubts: List<com.studycortex.pro.data.local.entities.DoubtEntity>,
        val backlog: List<com.studycortex.pro.data.local.entities.BacklogEntity>,
        val tests: List<com.studycortex.pro.data.local.entities.TestRecordEntity>,
        val exams: List<com.studycortex.pro.data.local.entities.ExamEntity>
    )

    private data class PartC(
        val goals: List<com.studycortex.pro.data.local.entities.GoalEntity>,
        val mockTests: List<MockTestEntity>,
        val mockAttempts: List<MockTestAttemptEntity>,
        val dailyGoalMinutes: Int,
        val skippedToday: SkippedTodayState
    )
}
