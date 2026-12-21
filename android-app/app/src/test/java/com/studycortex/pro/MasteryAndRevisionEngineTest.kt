package com.studycortex.pro

import com.studycortex.pro.domain.engine.MasteryEngine
import com.studycortex.pro.domain.engine.RevisionEngine
import com.studycortex.pro.domain.model.ActiveStudySessionState
import com.studycortex.pro.domain.model.ProblemLog
import com.studycortex.pro.domain.model.ResetMode
import com.studycortex.pro.domain.model.RevisionItem
import com.studycortex.pro.domain.model.StudySession
import com.studycortex.pro.domain.model.SyllabusTopic
import com.studycortex.pro.domain.model.TestRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MasteryAndRevisionEngineTest {

    @Test
    fun revisionProgression_promotesToMasteredAndRetainsAcrossProblemLog() {
        val date = "2026-12-21"
        val sessions = listOf(
            StudySession("ses1", date, "SCHOOL", "Physics", "Optics", "Wave Optics", understanding = 5, qAttempted = 5, qCorrect = 5)
        )
        var syllabus = listOf(
            SyllabusTopic("s1", "SCHOOL", "Physics", "Optics", "Wave Optics", "LEARNING", 5.0, 100, date)
        )
        var revisions = listOf(
            RevisionItem("rev1", "Physics", "Wave Optics", "R1", date, "DUE")
        )

        val r1Res = RevisionEngine.completeAndAdvanceRevision("rev1", date, 5, "Yes", "Yes", revisions, syllabus, sessions, emptyList(), emptyList())
        revisions = r1Res.updatedRevisions
        syllabus = r1Res.updatedSyllabus
        assertEquals("R2", r1Res.scheduledNext?.stage)
        assertEquals(5, revisions.first { it.id == "rev1" }.understanding)

        // Double submit ignored
        val dup = RevisionEngine.completeAndAdvanceRevision("rev1", date, 5, "Yes", "Yes", revisions, syllabus, sessions, emptyList(), emptyList())
        assertNull(dup.scheduledNext)
        assertEquals(revisions.size, dup.updatedRevisions.size)

        val r2Id = r1Res.scheduledNext!!.id
        val r2Res = RevisionEngine.completeAndAdvanceRevision(r2Id, date, 5, "Yes", "Yes", revisions, syllabus, sessions, emptyList(), emptyList())
        revisions = r2Res.updatedRevisions
        syllabus = r2Res.updatedSyllabus
        assertEquals("MASTERED", syllabus.first().status)
        assertEquals("R3", r2Res.scheduledNext?.stage)

        // Adding a solved problem retains MASTERED
        val problems = listOf(ProblemLog("p1", date, "HCV Q12", "Physics", "Wave Optics", "Medium", "A", 10))
        val afterProb = MasteryEngine.updateTopicMastery(syllabus, sessions, problems, revisions, emptyList(), "Physics", "Wave Optics")
        assertEquals("MASTERED", afterProb.first().status)

        // Partially + Partially + 3 repeats stage R3 and blends concept average to 4.0
        val r3Id = r2Res.scheduledNext!!.id
        val r3Res = RevisionEngine.completeAndAdvanceRevision(r3Id, date, 3, "Partially", "Partially", revisions, afterProb, sessions, problems, emptyList())
        assertEquals("R3", r3Res.scheduledNext?.stage)
        assertEquals(4.0, r3Res.updatedSyllabus.first().conceptLevel, 0.01)
    }

    @Test
    fun revisionFailure_resetsToR1OnLowScoreOrNo() {
        val date = "2026-12-21"
        val res = RevisionEngine.completeAndAdvanceRevision(
            targetId = "r2",
            completedDateStr = date,
            understanding = 4,
            recall = "Yes",
            explain = "No",
            revisions = listOf(RevisionItem("r2", "Chemistry", "Bonding", "R2", date, "DUE")),
            syllabus = emptyList(),
            sessions = emptyList(),
            problems = emptyList(),
            tests = emptyList()
        )
        assertEquals("R1", res.scheduledNext?.stage)
        assertEquals("2026-12-22", res.scheduledNext?.scheduledDate)
        assertEquals(1, res.updatedSyllabus.size) // auto-created syllabus topic
    }

    @Test
    fun revisionR5_completionSchedulesNoFurtherDueRevision() {
        val res = RevisionEngine.completeAndAdvanceRevision(
            targetId = "r5",
            completedDateStr = "2026-12-21",
            understanding = 5,
            recall = "Yes",
            explain = "Yes",
            revisions = listOf(RevisionItem("r5", "Mathematics", "Number Theory", "R5", "2026-12-21", "DUE")),
            syllabus = emptyList(),
            sessions = emptyList(),
            problems = emptyList(),
            tests = emptyList()
        )
        assertNull(res.scheduledNext)
        assertFalse(res.updatedRevisions.any { it.status == "DUE" })
    }

    @Test
    fun sameDayRevisionTieBreaking_picksHighestStageRegardlessOfOrder() {
        val date = "2026-12-21"
        val syllabus = listOf(SyllabusTopic("s1", "SCHOOL", "Physics", "Optics", "Wave Optics", "LEARNING", 0.0, 0, date))
        val revisions = listOf(
            RevisionItem("r1_c", "Physics", "Wave Optics", "R1", date, "COMPLETED", date, 3),
            RevisionItem("r2_c", "Physics", "Wave Optics", "R2", date, "COMPLETED", date, 5)
        )
        val out = MasteryEngine.updateAllTopicMastery(syllabus, emptyList(), emptyList(), revisions, emptyList())
        assertEquals(5.0, out.first().conceptLevel, 0.01)
    }

    @Test
    fun countCompletedRevisionsForDate_deduplicatesRevisionSessionForSameTopic() {
        val date = "2026-12-21"
        val revisions = listOf(
            RevisionItem("r1", "Chemistry", "Mole Concept", "R1", date, "COMPLETED", date, 4)
        )
        val sessions = listOf(
            StudySession("s1", date, "SCHOOL", "Chemistry", "Basics", "Mole Concept", type = "Revision", actualMin = 30),
            StudySession("s2", date, "SCHOOL", "Physics", "Ch1", "Kinematics", type = "Revision", actualMin = 20)
        )
        assertEquals(2, RevisionEngine.countCompletedRevisionsForDate(revisions, sessions, date))
    }

    @Test
    fun weakTestPenalty_persistsAcrossBulkRecalcAndResetsCleanlyOnDelete() {
        val date = "2026-12-21"
        val syllabus = listOf(
            SyllabusTopic("s1", "SCHOOL", "Physics", "Osc", "Waves", "STRONG", 5.0, 100, date),
            SyllabusTopic("s2", "SCHOOL", "Physics", "General", "Gravitation", "DEVELOPING", 2.5, 33, date)
        )
        val sessions = listOf(
            StudySession("ses1", date, "SCHOOL", "Physics", "Osc", "Waves", "Practice", 45, 45, 5, 4, 4)
        )
        val tests = listOf(
            TestRecord("t1", "Unit Quiz", "Physics", date, 40.0, 37.5, 10, 8, "Waves, Gravitation")
        )
        val revisions = listOf(
            RevisionItem("rev_g", "Physics", "Gravitation", "R1", "2026-12-22", "DUE")
        )
        val recalced = MasteryEngine.updateAllTopicMastery(syllabus, sessions, emptyList(), revisions, tests)
        // Waves: (4+1)/(4+3) = 5/7 -> 71%
        assertEquals(71, recalced.first { it.topic == "Waves" }.problemLevel)
        assertEquals(33, recalced.first { it.topic == "Gravitation" }.problemLevel)

        // Delete test: clean orphaned Gravitation R1 & reset Gravitation cleanly
        val afterRevs = MasteryEngine.cleanupOrphanedR1Revisions("Physics", "Gravitation", sessions, emptyList(), revisions, emptyList())
        assertTrue(afterRevs.isEmpty())
        val afterWaves = MasteryEngine.updateTopicMastery(recalced, sessions, emptyList(), afterRevs, emptyList(), "Physics", "Waves", resetMode = ResetMode.PROBLEM)
        val afterAll = MasteryEngine.updateTopicMastery(afterWaves, sessions, emptyList(), afterRevs, emptyList(), "Physics", "Gravitation", resetMode = ResetMode.PROBLEM)
        assertEquals(100, afterAll.first { it.topic == "Waves" }.problemLevel)
        assertEquals(0, afterAll.first { it.topic == "Gravitation" }.problemLevel)
        assertEquals(0.0, afterAll.first { it.topic == "Gravitation" }.conceptLevel, 0.01)
        assertEquals("NOT STARTED", afterAll.first { it.topic == "Gravitation" }.status)
    }

    @Test
    fun deleteProblem_recalculatesAccuracyWithoutWipingConceptLevel() {
        val date = "2026-12-21"
        val syllabus = listOf(SyllabusTopic("s1", "SCHOOL", "Physics", "Optics", "Lenses", "LEARNING", 4.0, 50, date))
        val probsAfterDeleteFail = listOf(ProblemLog("p1", date, "NCERT", "Physics", "Lenses", "Medium", "A", 10))
        val step1 = MasteryEngine.updateTopicMastery(syllabus, emptyList(), probsAfterDeleteFail, emptyList(), emptyList(), "Physics", "Lenses", resetMode = ResetMode.PROBLEM)
        assertEquals(100, step1.first().problemLevel)
        assertEquals(4.0, step1.first().conceptLevel, 0.01)

        val step2 = MasteryEngine.updateTopicMastery(step1, emptyList(), emptyList(), emptyList(), emptyList(), "Physics", "Lenses", resetMode = ResetMode.PROBLEM)
        assertEquals(0, step2.first().problemLevel)
        assertEquals(0.0, step2.first().conceptLevel, 0.01)
    }

    @Test
    fun theoryOnlyTopic_advancesThroughCompletedRevisions() {
        val date = "2026-12-21"
        val syllabus = listOf(SyllabusTopic("s1", "SCHOOL", "Biology", "Ch1", "Cell Theory", "NOT STARTED", 0.0, 0, date))
        val revisions = listOf(
            RevisionItem("r1", "Biology", "Cell Theory", "R1", date, "COMPLETED", date, 5),
            RevisionItem("r2", "Biology", "Cell Theory", "R2", date, "COMPLETED", date, 5),
            RevisionItem("r3", "Biology", "Cell Theory", "R3", date, "COMPLETED", date, 5)
        )
        val out = MasteryEngine.updateAllTopicMastery(syllabus, emptyList(), emptyList(), revisions, emptyList())
        assertEquals("MASTERED", out.first().status)
    }

    @Test
    fun activeTimer_usesMonotonicWithinBootAndWallClockAcrossRebootAndClampsRunaway() {
        val active = ActiveStudySessionState(
            subj = "Physics",
            topic = "Optics",
            startWallMs = 1_000_000L,
            lastResumeWallMs = 1_000_000L,
            lastResumeElapsedRealtimeMs = 50_000L,
            bootId = 3,
            accumulatedSeconds = 120L,
            isPaused = false
        )
        // Same boot: monotonic wins even if wall clock jumps
        assertEquals(180L, active.computeElapsedSeconds(nowWallMs = 9_999_999L, nowElapsedRealtimeMs = 110_000L, currentBootId = 3))
        // Different boot: wall clock fallback
        assertEquals(150L, active.computeElapsedSeconds(nowWallMs = 1_030_000L, nowElapsedRealtimeMs = 5_000L, currentBootId = 4))
        // Runaway clamp at 12h
        assertEquals(ActiveStudySessionState.MAX_ACTIVE_SECONDS, active.computeElapsedSeconds(nowWallMs = 100_000_000L, nowElapsedRealtimeMs = 90_000_000L, currentBootId = 3))
    }

    @Test
    fun partitionRevisions_sortsOverduePendingBeforeTodayAndCompleted() {
        val part = RevisionEngine.partitionRevisionsForDate(
            revisions = listOf(
                RevisionItem("done", "Physics", "A", "R1", "2026-12-21", "COMPLETED", "2026-12-21", 4),
                RevisionItem("today", "Physics", "B", "R1", "2026-12-21", "DUE"),
                RevisionItem("old", "Physics", "C", "R2", "2026-12-18", "DUE"),
                RevisionItem("fut", "Physics", "D", "R1", "2026-12-25", "DUE")
            ),
            selectedDate = "2026-12-21",
            realToday = "2026-12-21"
        )
        assertEquals(listOf("old", "today", "done"), part.dueAndCompletedToday.map { it.id })
        assertEquals(listOf("fut"), part.upcoming.map { it.id })
        assertEquals(2, part.pendingCount)
    }
}
