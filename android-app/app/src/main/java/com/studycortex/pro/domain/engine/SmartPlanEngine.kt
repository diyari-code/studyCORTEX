package com.studycortex.pro.domain.engine

import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.BacklogItem
import com.studycortex.pro.domain.model.PlannedSession
import com.studycortex.pro.domain.model.SkippedTodayState
import java.time.LocalDate
import java.util.Locale

object SmartPlanEngine {

    data class DailyPlanItem(
        val subj: String,
        val topic: String,
        val chapter: String,
        val category: String,
        val dur: Int,
        val type: String,
        val planId: String? = null,
        val revId: String? = null,
        val backlogId: String? = null,
        val completed: Boolean = false
    )

    data class RolloverResult(
        val remainingPlans: List<PlannedSession>,
        val updatedBacklog: List<BacklogItem>,
        val changed: Boolean
    )

    data class ManualGenResult(
        val addedPlans: List<PlannedSession>,
        val clearedSkipped: Boolean,
        val updatedSkipped: SkippedTodayState
    )

    fun rolloverMissedPlans(
        state: AppStateSnapshot,
        realToday: String = NormalizationEngine.formatLocalDate()
    ): RolloverResult {
        val remaining = mutableListOf<PlannedSession>()
        val nextBacklog = state.backlog.toMutableList()
        var changed = false

        for (p in state.plannedSessions) {
            if (p.date.isBlank() || p.date >= realToday) {
                remaining.add(p)
                continue
            }
            val pKey = NormalizationEngine.makeTopicKey(p.subject, p.topic)
            val doneBySession = state.sessions.any {
                it.date == p.date && NormalizationEngine.makeTopicKey(it.subject, it.topic) == pKey
            }
            if (p.status == "COMPLETED" || doneBySession) {
                if (p.status != "COMPLETED") changed = true
                remaining.add(p.copy(status = "COMPLETED"))
            } else {
                changed = true
                val existsInBacklog = nextBacklog.any {
                    NormalizationEngine.makeTopicKey(it.subject, it.topic) == pKey
                }
                if (!existsInBacklog && NormalizationEngine.normalizeWhitespace(p.topic).isNotEmpty()) {
                    nextBacklog.add(
                        0,
                        BacklogItem(
                            id = NormalizationEngine.generateId("b"),
                            date = p.date,
                            subject = p.subject,
                            topic = p.topic,
                            category = p.category.ifBlank { NormalizationEngine.inferSubjectCategory(p.subject, state) },
                            chapter = p.chapter
                        )
                    )
                }
            }
        }

        return RolloverResult(remaining, nextBacklog, changed)
    }

    fun buildDailyPlan(
        state: AppStateSnapshot,
        selectedDate: String,
        realToday: String = NormalizationEngine.formatLocalDate()
    ): List<DailyPlanItem> {
        val isRealToday = selectedDate == realToday
        val todaySessions = state.sessions.filter { it.date == selectedDate }
        val skippedKeys = if (state.skippedToday.date == selectedDate) state.skippedToday.keys else emptyList()

        fun isStudiedToday(subj: String, topic: String): Boolean {
            if (subj.isBlank() || topic.isBlank()) return false
            val target = NormalizationEngine.makeTopicKey(subj, topic)
            return todaySessions.any { NormalizationEngine.makeTopicKey(it.subject, it.topic) == target }
        }

        fun isRevisedToday(subj: String, topic: String): Boolean {
            if (subj.isBlank() || topic.isBlank()) return false
            val target = NormalizationEngine.makeTopicKey(subj, topic)
            if (todaySessions.any { it.type == "Revision" && NormalizationEngine.makeTopicKey(it.subject, it.topic) == target }) {
                return true
            }
            return state.revisions.any {
                it.status == "COMPLETED" && it.completedDate == selectedDate &&
                    NormalizationEngine.makeTopicKey(it.subject, it.topic) == target
            }
        }

        fun isSkippedToday(subj: String, topic: String): Boolean {
            if (subj.isBlank() || topic.isBlank()) return false
            return NormalizationEngine.makeTopicKey(subj, topic) in skippedKeys
        }

        val plan = mutableListOf<DailyPlanItem>()

        // 1. Planned tasks for selected date
        state.plannedSessions
            .filter { it.date == selectedDate }
            .forEach { p ->
                if (!isSkippedToday(p.subject, p.topic)) {
                    val cat = p.category.ifBlank { NormalizationEngine.inferSubjectCategory(p.subject, state) }
                        .uppercase(Locale.ROOT)
                    plan.add(
                        DailyPlanItem(
                            subj = p.subject,
                            topic = p.topic,
                            chapter = p.chapter,
                            category = cat,
                            dur = if (p.dur > 0) p.dur else 45,
                            type = p.type.ifBlank { "PLANNED TASK" },
                            planId = p.id,
                            completed = p.status == "COMPLETED" || isStudiedToday(p.subject, p.topic)
                        )
                    )
                }
            }

        // 2. Due & overdue revisions
        state.revisions.filter { r ->
            (r.status == "DUE" && r.scheduledDate == selectedDate) ||
                (r.status == "DUE" && isRealToday && r.scheduledDate <= selectedDate)
        }.forEach { r ->
            if (!isRevisedToday(r.subject, r.topic) && !isSkippedToday(r.subject, r.topic)) {
                val revType = if (r.scheduledDate < selectedDate) "OVERDUE REVISION" else "REVISION DUE"
                plan.add(
                    DailyPlanItem(
                        subj = r.subject,
                        topic = r.topic,
                        chapter = "",
                        category = NormalizationEngine.inferSubjectCategory(r.subject, state),
                        dur = 30,
                        type = revType,
                        revId = r.id,
                        completed = false
                    )
                )
            }
        }

        // 3. Backlog items
        state.backlog.filter { b ->
            if (isRealToday) (b.date.isBlank() || b.date <= selectedDate) else (b.date == selectedDate)
        }.forEach { b ->
            if (!isStudiedToday(b.subject, b.topic) && !isSkippedToday(b.subject, b.topic)) {
                val cat = b.category.ifBlank { NormalizationEngine.inferSubjectCategory(b.subject, state) }
                    .uppercase(Locale.ROOT)
                plan.add(
                    DailyPlanItem(
                        subj = b.subject,
                        topic = b.topic,
                        chapter = b.chapter,
                        category = cat,
                        dur = 45,
                        type = "BACKLOG",
                        backlogId = b.id,
                        completed = false
                    )
                )
            }
        }

        val unique = mutableListOf<DailyPlanItem>()
        val seen = mutableSetOf<String>()
        for (item in plan) {
            val k = NormalizationEngine.makeTopicKey(item.subj, item.topic)
            if (seen.add(k)) {
                unique.add(item)
            }
        }
        return unique
    }

    fun generateManualFocusAdditions(
        state: AppStateSnapshot,
        selectedDate: String,
        today: LocalDate = LocalDate.now()
    ): ManualGenResult {
        val realToday = NormalizationEngine.formatLocalDate(today)
        val clearedSkipped = state.skippedToday.date == selectedDate && state.skippedToday.keys.isNotEmpty()
        val updatedSkipped = if (clearedSkipped) SkippedTodayState(selectedDate, emptyList()) else state.skippedToday
        val workingState = state.copy(skippedToday = updatedSkipped)
        val currentPlan = buildDailyPlan(workingState, selectedDate, realToday)

        if (currentPlan.any { !it.completed }) {
            return ManualGenResult(emptyList(), clearedSkipped, updatedSkipped)
        }

        val existingKeys = currentPlan.map { NormalizationEngine.makeTopicKey(it.subj, it.topic) }.toMutableSet()
        workingState.sessions.filter { it.date == selectedDate }.forEach {
            existingKeys.add(NormalizationEngine.makeTopicKey(it.subject, it.topic))
        }

        data class FocusCandidate(val subject: String, val topic: String, val chapter: String, val category: String)
        val candidates = mutableListOf<FocusCandidate>()

        ExamReadinessEngine.partitionExams(workingState.exams, today).upcoming
            .filter { !it.invalidDate }
            .forEach { ranked ->
                val exam = ranked.exam
                val subjList = exam.subjects.split(',')
                    .map { NormalizationEngine.normalizeSubjectName(it, workingState) }
                    .filter { it.isNotEmpty() && !it.equals("general", ignoreCase = true) }
                val examSubjLowerSet = subjList.map { it.lowercase(Locale.ROOT) }.toSet()
                val fallbackSubj = subjList.firstOrNull() ?: "General"
                val explicitTopics = exam.syllabus

                if (explicitTopics.isNotEmpty()) {
                    explicitTopics.forEach { tp ->
                        val cleanTp = NormalizationEngine.normalizeWhitespace(tp)
                        if (cleanTp.isEmpty()) return@forEach
                        val match = ExamReadinessEngine.findExamSyllabusTopicMatch(
                            cleanTp.lowercase(Locale.ROOT), examSubjLowerSet, workingState.syllabus
                        )
                        val subj = match?.subject ?: fallbackSubj
                        val k = NormalizationEngine.makeTopicKey(subj, cleanTp)
                        if (k !in existingKeys && (match == null || (match.status != "MASTERED" && match.status != "STRONG"))) {
                            existingKeys.add(k)
                            candidates.add(
                                FocusCandidate(
                                    subject = subj,
                                    topic = cleanTp,
                                    chapter = match?.chapter?.ifBlank { "General" } ?: "General",
                                    category = match?.category?.ifBlank { NormalizationEngine.inferSubjectCategory(subj, workingState) }
                                        ?: NormalizationEngine.inferSubjectCategory(subj, workingState)
                                )
                            )
                        }
                    }
                } else if (examSubjLowerSet.isNotEmpty()) {
                    workingState.syllabus
                        .filter {
                            it.subject.isNotBlank() &&
                                NormalizationEngine.normalizeWhitespace(it.subject).lowercase(Locale.ROOT) in examSubjLowerSet &&
                                it.status != "MASTERED" && it.status != "STRONG"
                        }
                        .sortedBy { it.problemLevel + it.conceptLevel * 20.0 }
                        .forEach { s ->
                            val k = NormalizationEngine.makeTopicKey(s.subject, s.topic)
                            if (existingKeys.add(k)) {
                                candidates.add(
                                    FocusCandidate(
                                        subject = s.subject,
                                        topic = s.topic,
                                        chapter = s.chapter.ifBlank { "General" },
                                        category = s.category.ifBlank { NormalizationEngine.inferSubjectCategory(s.subject, workingState) }
                                    )
                                )
                            }
                        }
                }
            }

        if (candidates.size < 2) {
            workingState.syllabus
                .filter { it.status != "MASTERED" && it.status != "STRONG" }
                .sortedBy { it.problemLevel + it.conceptLevel * 20.0 }
                .forEach { t ->
                    if (candidates.size >= 2) return@forEach
                    val k = NormalizationEngine.makeTopicKey(t.subject, t.topic)
                    if (existingKeys.add(k)) {
                        candidates.add(
                            FocusCandidate(
                                subject = t.subject,
                                topic = t.topic,
                                chapter = t.chapter.ifBlank { "General" },
                                category = t.category.ifBlank { NormalizationEngine.inferSubjectCategory(t.subject, workingState) }
                            )
                        )
                    }
                }
        }

        val added = candidates.take(2).map { c ->
            PlannedSession(
                id = NormalizationEngine.generateId("plan"),
                date = selectedDate,
                category = c.category,
                subject = c.subject,
                chapter = c.chapter,
                topic = c.topic,
                dur = 45,
                type = "New learning",
                status = "PLANNED"
            )
        }

        return ManualGenResult(added, clearedSkipped, updatedSkipped)
    }
}
