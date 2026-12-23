package com.studycortex.pro.domain.engine

import com.studycortex.pro.domain.model.ProblemLog
import com.studycortex.pro.domain.model.ResetMode
import com.studycortex.pro.domain.model.RevisionItem
import com.studycortex.pro.domain.model.StudySession
import com.studycortex.pro.domain.model.SyllabusTopic
import com.studycortex.pro.domain.model.TestRecord
import java.util.Locale
import kotlin.math.min
import kotlin.math.round

object MasteryEngine {

    val REV_STAGE_RANK: Map<String, Int> = mapOf(
        "R1" to 1,
        "R2" to 2,
        "R3" to 3,
        "R4" to 4,
        "R5" to 5
    )

    private data class SessionAgg(
        var totalUnd: Double = 0.0,
        var count: Int = 0,
        var qAtt: Double = 0.0,
        var qCor: Double = 0.0
    )

    private data class ProblemAgg(
        var probTotal: Double = 0.0,
        var probCorrect: Double = 0.0
    )

    private data class RevAgg(
        var count: Int = 0,
        var latestScoreDate: String = "",
        var latestStageRank: Int = 0,
        var latestUnderstanding: Int = 0,
        var hasScored: Boolean = false
    )

    private fun problemCredit(result: String): Double = when (result) {
        "A", "R" -> 1.0
        "B" -> 0.5
        "C" -> 0.25
        else -> 0.0
    }

    private fun computeMetrics(
        topic: SyllabusTopic,
        sData: SessionAgg?,
        pData: ProblemAgg?,
        revInfo: RevAgg?,
        weakTestCount: Int,
        revUnderstandingOverride: Int? = null,
        resetMode: ResetMode = ResetMode.NONE
    ): SyllabusTopic {
        val sessionCount = sData?.count ?: 0
        val sessionAvg = if (sessionCount > 0) (sData!!.totalUnd / sessionCount) else 0.0
        val revCount = revInfo?.count ?: 0
        val latestRevUnd = if (revInfo != null && revInfo.hasScored) revInfo.latestUnderstanding else 0

        val revScore: Double? = when {
            revUnderstandingOverride != null -> revUnderstandingOverride.toDouble()
            latestRevUnd > 0 -> latestRevUnd.toDouble()
            else -> null
        }

        val probTotal = (sData?.qAtt ?: 0.0) + (pData?.probTotal ?: 0.0) + (weakTestCount * 3.0)
        val probCorrect = (sData?.qCor ?: 0.0) + (pData?.probCorrect ?: 0.0) + (weakTestCount * 1.0)
        val hasAnyActivity = sessionCount > 0 || probTotal > 0.0 || revCount > 0

        val avgUnd: Double = when {
            sessionCount > 0 && revScore != null -> (sessionAvg + revScore) / 2.0
            sessionCount > 0 -> sessionAvg
            revScore != null -> revScore
            !hasAnyActivity && resetMode != ResetMode.NONE -> 0.0
            resetMode == ResetMode.SESSION -> if (probTotal > 0.0) 3.0 else 0.0
            revCount > 0 && topic.conceptLevel > 0.0 -> topic.conceptLevel
            else -> topic.conceptLevel
        }

        val probAccuracy: Int = when {
            probTotal > 0.0 -> min(100, round((probCorrect / probTotal) * 100.0).toInt())
            resetMode == ResetMode.PROBLEM || resetMode == ResetMode.FULL -> 0
            resetMode != ResetMode.NONE && !hasAnyActivity -> 0
            else -> topic.problemLevel
        }

        var status = "NOT STARTED"
        if (hasAnyActivity || avgUnd > 0.0) status = "LEARNING"
        if (probTotal > 0.0 || probAccuracy > 0) {
            if (avgUnd >= 3.0 && probAccuracy >= 40) status = "DEVELOPING"
            if (avgUnd >= 3.5 && probAccuracy >= 60) status = "PRACTICING"
            if (avgUnd >= 4.0 && probAccuracy >= 80) status = "STRONG"
            if (avgUnd >= 4.5 && probAccuracy >= 90 && revCount >= 2) status = "MASTERED"
        } else {
            if (avgUnd >= 3.5 && revCount >= 1) status = "DEVELOPING"
            if (avgUnd >= 4.0 && revCount >= 2) status = "STRONG"
            if (avgUnd >= 4.5 && revCount >= 3) status = "MASTERED"
        }

        return topic.copy(
            conceptLevel = round(avgUnd * 10.0) / 10.0,
            problemLevel = probAccuracy,
            status = status
        )
    }

    fun updateTopicMastery(
        syllabus: List<SyllabusTopic>,
        sessions: List<StudySession>,
        problems: List<ProblemLog>,
        revisions: List<RevisionItem>,
        tests: List<TestRecord>,
        subject: String,
        topic: String,
        revUnderstandingOverride: Int? = null,
        resetMode: ResetMode = ResetMode.NONE
    ): List<SyllabusTopic> {
        if (subject.isBlank() || topic.isBlank()) return syllabus
        val key = NormalizationEngine.makeTopicKey(subject, topic)
        val idx = syllabus.indexOfFirst { NormalizationEngine.makeTopicKey(it.subject, it.topic) == key }
        if (idx < 0) return syllabus

        val sData = SessionAgg()
        for (s in sessions) {
            if (NormalizationEngine.makeTopicKey(s.subject, s.topic) == key) {
                sData.totalUnd += s.understanding
                sData.count += 1
                sData.qAtt += s.qAttempted
                sData.qCor += s.qCorrect
            }
        }

        val pData = ProblemAgg()
        for (p in problems) {
            if (NormalizationEngine.makeTopicKey(p.subject, p.topic) == key) {
                pData.probTotal += 1.0
                pData.probCorrect += problemCredit(p.result)
            }
        }

        val revInfo = RevAgg()
        for (r in revisions) {
            if (r.status == "COMPLETED" && NormalizationEngine.makeTopicKey(r.subject, r.topic) == key) {
                revInfo.count += 1
                val rUnd = r.understanding
                val rDate = r.completedDate.ifBlank { r.scheduledDate }
                val stageRank = REV_STAGE_RANK[r.stage] ?: 0
                if (rUnd > 0 && (!revInfo.hasScored || rDate > revInfo.latestScoreDate ||
                        (rDate == revInfo.latestScoreDate && stageRank > revInfo.latestStageRank))
                ) {
                    revInfo.hasScored = true
                    revInfo.latestScoreDate = rDate
                    revInfo.latestStageRank = stageRank
                    revInfo.latestUnderstanding = rUnd
                }
            }
        }

        val subjLower = NormalizationEngine.normalizeWhitespace(subject).lowercase(Locale.ROOT)
        val topicLower = NormalizationEngine.normalizeWhitespace(topic).lowercase(Locale.ROOT)
        var weakTestCount = 0
        for (tst in tests) {
            if (NormalizationEngine.normalizeWhitespace(tst.subject).lowercase(Locale.ROOT) == subjLower && tst.weakTopics.isNotBlank()) {
                val list = NormalizationEngine.normalizeTopicList(tst.weakTopics).map { it.lowercase(Locale.ROOT) }
                if (topicLower in list) weakTestCount += 1
            }
        }

        val updated = computeMetrics(
            syllabus[idx], sData, pData, revInfo, weakTestCount, revUnderstandingOverride, resetMode
        ).let { base ->
            if (resetMode != ResetMode.NONE) {
                base.copy(lastStudied = recomputeLastStudied(subject, topic, sessions, problems, revisions, tests))
            } else {
                base
            }
        }
        return syllabus.toMutableList().apply { this[idx] = updated }
    }

    fun updateAllTopicMastery(
        syllabus: List<SyllabusTopic>,
        sessions: List<StudySession>,
        problems: List<ProblemLog>,
        revisions: List<RevisionItem>,
        tests: List<TestRecord>
    ): List<SyllabusTopic> {
        val sessionMap = mutableMapOf<String, SessionAgg>()
        for (s in sessions) {
            val key = NormalizationEngine.makeTopicKey(s.subject, s.topic)
            val agg = sessionMap.getOrPut(key) { SessionAgg() }
            agg.totalUnd += s.understanding
            agg.count += 1
            agg.qAtt += s.qAttempted
            agg.qCor += s.qCorrect
        }

        val probMap = mutableMapOf<String, ProblemAgg>()
        for (p in problems) {
            val key = NormalizationEngine.makeTopicKey(p.subject, p.topic)
            val agg = probMap.getOrPut(key) { ProblemAgg() }
            agg.probTotal += 1.0
            agg.probCorrect += problemCredit(p.result)
        }

        val revMap = mutableMapOf<String, RevAgg>()
        for (r in revisions) {
            if (r.status == "COMPLETED") {
                val key = NormalizationEngine.makeTopicKey(r.subject, r.topic)
                val revInfo = revMap.getOrPut(key) { RevAgg() }
                revInfo.count += 1
                val rUnd = r.understanding
                val rDate = r.completedDate.ifBlank { r.scheduledDate }
                val stageRank = REV_STAGE_RANK[r.stage] ?: 0
                if (rUnd > 0 && (!revInfo.hasScored || rDate > revInfo.latestScoreDate ||
                        (rDate == revInfo.latestScoreDate && stageRank > revInfo.latestStageRank))
                ) {
                    revInfo.hasScored = true
                    revInfo.latestScoreDate = rDate
                    revInfo.latestStageRank = stageRank
                    revInfo.latestUnderstanding = rUnd
                }
            }
        }

        val weakTestMap = mutableMapOf<String, Int>()
        for (tst in tests) {
            if (tst.weakTopics.isBlank()) continue
            val seenInTest = mutableSetOf<String>()
            for (wTopic in NormalizationEngine.normalizeTopicList(tst.weakTopics)) {
                val k = NormalizationEngine.makeTopicKey(tst.subject, wTopic)
                if (seenInTest.add(k)) {
                    weakTestMap[k] = (weakTestMap[k] ?: 0) + 1
                }
            }
        }

        return syllabus.map { t ->
            val key = NormalizationEngine.makeTopicKey(t.subject, t.topic)
            computeMetrics(
                topic = t,
                sData = sessionMap[key],
                pData = probMap[key],
                revInfo = revMap[key],
                weakTestCount = weakTestMap[key] ?: 0,
                revUnderstandingOverride = null,
                resetMode = ResetMode.NONE
            )
        }
    }

    fun cleanupOrphanedR1Revisions(
        subject: String,
        topic: String,
        sessions: List<StudySession>,
        problems: List<ProblemLog>,
        revisions: List<RevisionItem>,
        tests: List<TestRecord>
    ): List<RevisionItem> {
        val tKey = NormalizationEngine.makeTopicKey(subject, topic)
        val hasAnySessions = sessions.any { NormalizationEngine.makeTopicKey(it.subject, it.topic) == tKey }
        val hasAnyProblems = problems.any { NormalizationEngine.makeTopicKey(it.subject, it.topic) == tKey }
        val hasCompletedRevs = revisions.any {
            it.status == "COMPLETED" && NormalizationEngine.makeTopicKey(it.subject, it.topic) == tKey
        }
        val subjLower = NormalizationEngine.normalizeWhitespace(subject).lowercase(Locale.ROOT)
        val topicLower = NormalizationEngine.normalizeWhitespace(topic).lowercase(Locale.ROOT)
        val hasWeakTests = tests.any { tst ->
            NormalizationEngine.normalizeWhitespace(tst.subject).lowercase(Locale.ROOT) == subjLower &&
                tst.weakTopics.isNotBlank() &&
                NormalizationEngine.normalizeTopicList(tst.weakTopics).any { it.lowercase(Locale.ROOT) == topicLower }
        }
        return if (!hasAnySessions && !hasAnyProblems && !hasCompletedRevs && !hasWeakTests) {
            revisions.filterNot {
                it.status == "DUE" && it.stage == "R1" && NormalizationEngine.makeTopicKey(it.subject, it.topic) == tKey
            }
        } else {
            revisions
        }
    }

    fun recomputeLastStudied(
        subject: String,
        topic: String,
        sessions: List<StudySession>,
        problems: List<ProblemLog>,
        revisions: List<RevisionItem>,
        tests: List<TestRecord>
    ): String {
        val tKey = NormalizationEngine.makeTopicKey(subject, topic)
        val subjLower = NormalizationEngine.normalizeWhitespace(subject).lowercase(Locale.ROOT)
        val topicLower = NormalizationEngine.normalizeWhitespace(topic).lowercase(Locale.ROOT)
        val dates = mutableListOf<String>()

        sessions.forEach { s ->
            if (NormalizationEngine.makeTopicKey(s.subject, s.topic) == tKey) {
                val d = NormalizationEngine.normalizeDateStr(s.date)
                if (d.isNotEmpty()) dates.add(d)
            }
        }
        problems.forEach { p ->
            if (NormalizationEngine.makeTopicKey(p.subject, p.topic) == tKey) {
                val d = NormalizationEngine.normalizeDateStr(p.date)
                if (d.isNotEmpty()) dates.add(d)
            }
        }
        revisions.forEach { r ->
            if (r.status == "COMPLETED" && NormalizationEngine.makeTopicKey(r.subject, r.topic) == tKey) {
                val d = NormalizationEngine.normalizeDateStr(r.completedDate.ifBlank { r.scheduledDate })
                if (d.isNotEmpty()) dates.add(d)
            }
        }
        tests.forEach { tst ->
            if (NormalizationEngine.normalizeWhitespace(tst.subject).lowercase(Locale.ROOT) == subjLower &&
                tst.weakTopics.isNotBlank() &&
                NormalizationEngine.normalizeTopicList(tst.weakTopics).any { it.lowercase(Locale.ROOT) == topicLower }
            ) {
                val d = NormalizationEngine.normalizeDateStr(tst.date)
                if (d.isNotEmpty()) dates.add(d)
            }
        }
        return dates.maxOrNull() ?: ""
    }
}
