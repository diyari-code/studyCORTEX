package com.studycortex.pro.domain.engine

import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.ProblemLog
import com.studycortex.pro.domain.model.RevisionItem
import com.studycortex.pro.domain.model.StudySession
import com.studycortex.pro.domain.model.SyllabusTopic
import com.studycortex.pro.domain.model.TestRecord
import java.time.LocalDate

object RevisionEngine {

    private val STAGE_MAP = mapOf(
        "R1" to "R2",
        "R2" to "R3",
        "R3" to "R4",
        "R4" to "R5"
    )

    private val DAY_INTERVALS = mapOf(
        "R1" to 1L,
        "R2" to 3L,
        "R3" to 7L,
        "R4" to 14L,
        "R5" to 30L
    )

    data class RevisionAdvanceResult(
        val updatedRevisions: List<RevisionItem>,
        val updatedSyllabus: List<SyllabusTopic>,
        val scheduledNext: RevisionItem?
    )

    fun completeAndAdvanceRevision(
        targetId: String,
        completedDateStr: String,
        understanding: Int,
        recall: String = "Yes",
        explain: String = "Yes",
        revisions: List<RevisionItem>,
        syllabus: List<SyllabusTopic>,
        sessions: List<StudySession>,
        problems: List<ProblemLog>,
        tests: List<TestRecord>,
        stateForInference: AppStateSnapshot? = null
    ): RevisionAdvanceResult {
        val revIdx = revisions.indexOfFirst { it.id == targetId }
        if (revIdx < 0) return RevisionAdvanceResult(revisions, syllabus, null)
        val rev = revisions[revIdx]
        if (rev.status == "COMPLETED") return RevisionAdvanceResult(revisions, syllabus, null)

        val clampedUnd = understanding.coerceIn(1, 5)
        val completedRev = rev.copy(
            status = "COMPLETED",
            completedDate = completedDateStr,
            understanding = clampedUnd
        )

        val nextRevs = revisions.toMutableList()
        nextRevs[revIdx] = completedRev

        val anchorDate = NormalizationEngine.parseLocalDate(completedDateStr) ?: LocalDate.now()
        val targetKey = NormalizationEngine.makeTopicKey(rev.subject, rev.topic)

        val alreadyHasDue = nextRevs.any {
            it.id != rev.id &&
                NormalizationEngine.makeTopicKey(it.subject, it.topic) == targetKey &&
                it.status == "DUE"
        }

        var newlyScheduled: RevisionItem? = null
        if (!alreadyHasDue) {
            when {
                clampedUnd < 3 || recall == "No" || explain == "No" -> {
                    newlyScheduled = RevisionItem(
                        id = NormalizationEngine.generateId("rev"),
                        subject = rev.subject,
                        topic = rev.topic,
                        stage = "R1",
                        scheduledDate = NormalizationEngine.formatLocalDate(anchorDate.plusDays(1L)),
                        status = "DUE",
                        completedDate = "",
                        understanding = 0
                    )
                }
                recall == "Partially" && explain == "Partially" && clampedUnd == 3 -> {
                    val repeatDays = DAY_INTERVALS[rev.stage] ?: 1L
                    newlyScheduled = RevisionItem(
                        id = NormalizationEngine.generateId("rev"),
                        subject = rev.subject,
                        topic = rev.topic,
                        stage = rev.stage,
                        scheduledDate = NormalizationEngine.formatLocalDate(anchorDate.plusDays(repeatDays)),
                        status = "DUE",
                        completedDate = "",
                        understanding = 0
                    )
                }
                else -> {
                    val nextStage = STAGE_MAP[rev.stage]
                    if (nextStage != null) {
                        val interval = DAY_INTERVALS[nextStage] ?: 3L
                        newlyScheduled = RevisionItem(
                            id = NormalizationEngine.generateId("rev"),
                            subject = rev.subject,
                            topic = rev.topic,
                            stage = nextStage,
                            scheduledDate = NormalizationEngine.formatLocalDate(anchorDate.plusDays(interval)),
                            status = "DUE",
                            completedDate = "",
                            understanding = 0
                        )
                    }
                }
            }
            if (newlyScheduled != null) {
                nextRevs.add(0, newlyScheduled)
            }
        }

        val nextSyllabus = syllabus.toMutableList()
        val existingIdx = nextSyllabus.indexOfFirst {
            NormalizationEngine.makeTopicKey(it.subject, it.topic) == targetKey
        }
        if (existingIdx < 0) {
            val cleanSubj = NormalizationEngine.normalizeSubjectName(rev.subject, stateForInference).ifEmpty { rev.subject }
            nextSyllabus.add(
                SyllabusTopic(
                    id = NormalizationEngine.generateId("s"),
                    category = NormalizationEngine.inferSubjectCategory(cleanSubj, stateForInference),
                    subject = cleanSubj,
                    chapter = "General",
                    topic = NormalizationEngine.normalizeWhitespace(rev.topic),
                    status = "LEARNING",
                    conceptLevel = clampedUnd.toDouble(),
                    problemLevel = 0,
                    lastStudied = completedDateStr
                )
            )
        } else {
            val current = nextSyllabus[existingIdx]
            if (current.lastStudied.isBlank() || completedDateStr >= current.lastStudied) {
                nextSyllabus[existingIdx] = current.copy(lastStudied = completedDateStr)
            }
        }

        val masteredSyllabus = MasteryEngine.updateTopicMastery(
            syllabus = nextSyllabus,
            sessions = sessions,
            problems = problems,
            revisions = nextRevs,
            tests = tests,
            subject = rev.subject,
            topic = rev.topic,
            revUnderstandingOverride = clampedUnd
        )

        return RevisionAdvanceResult(nextRevs, masteredSyllabus, newlyScheduled)
    }

    data class RevisionPartitions(
        val dueAndCompletedToday: List<RevisionItem>,
        val upcoming: List<RevisionItem>,
        val pendingCount: Int
    )

    fun partitionRevisionsForDate(
        revisions: List<RevisionItem>,
        selectedDate: String,
        realToday: String = NormalizationEngine.formatLocalDate()
    ): RevisionPartitions {
        val isRealToday = selectedDate == realToday
        val dueRevs = revisions.filter { r ->
            if (r.completedDate == selectedDate) return@filter true
            if (r.status == "DUE") {
                return@filter if (isRealToday) r.scheduledDate <= selectedDate else r.scheduledDate == selectedDate
            }
            false
        }.sortedWith { a, b ->
            val aDone = if (a.status == "COMPLETED") 1 else 0
            val bDone = if (b.status == "COMPLETED") 1 else 0
            if (aDone != bDone) return@sortedWith aDone - bDone
            if (aDone == 0) a.scheduledDate.compareTo(b.scheduledDate)
            else b.completedDate.compareTo(a.completedDate)
        }

        val upcoming = revisions
            .filter { it.status == "DUE" && it.scheduledDate > selectedDate }
            .sortedBy { it.scheduledDate }

        return RevisionPartitions(
            dueAndCompletedToday = dueRevs,
            upcoming = upcoming,
            pendingCount = dueRevs.count { it.status == "DUE" }
        )
    }

    fun countCompletedRevisionsForDate(
        revisions: List<RevisionItem>,
        sessions: List<StudySession>,
        dateStr: String
    ): Int {
        val completedToday = revisions.filter { it.status == "COMPLETED" && it.completedDate == dateStr }
        val completedKeys = completedToday.map { NormalizationEngine.makeTopicKey(it.subject, it.topic) }.toSet()
        val extraRevisionSessions = sessions.count { s ->
            s.date == dateStr &&
                s.type == "Revision" &&
                NormalizationEngine.makeTopicKey(s.subject, s.topic) !in completedKeys
        }
        return completedToday.size + extraRevisionSessions
    }
}
