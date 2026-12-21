package com.studycortex.pro

import com.studycortex.pro.domain.engine.ExamReadinessEngine
import com.studycortex.pro.domain.engine.SmartPlanEngine
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.ExamItem
import com.studycortex.pro.domain.model.PlannedSession
import com.studycortex.pro.domain.model.SkippedTodayState
import com.studycortex.pro.domain.model.SyllabusTopic
import com.studycortex.pro.domain.model.TestRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ExamAndSmartPlanEngineTest {

    @Test
    fun examReadiness_isolatesFoundationPhysicsFromSchoolPhysics() {
        val syllabus = listOf(
            SyllabusTopic("s1", "SCHOOL", "Physics", "Mech", "Kinematics", "MASTERED", 5.0, 100, "2026-12-20")
        )
        val fphExam = ExamItem("ex1", "Foundation Mech", "2026-12-26", "Foundation Physics", listOf("Kinematics"), "Low")
        val r = ExamReadinessEngine.computeExamReadiness(fphExam, syllabus)
        assertEquals(0, r.prepScore)
        assertEquals(listOf("Kinematics"), r.weakTopics)
    }

    @Test
    fun examReadiness_subjectFallbackAndUntrackedSafety() {
        val syllabus = listOf(
            SyllabusTopic("m1", "SCHOOL", "Mathematics", "Alg", "Quadratics", "STRONG", 4.0, 85, "2026-12-20"),
            SyllabusTopic("m2", "SCHOOL", "Mathematics", "Geom", "Triangles", "LEARNING", 2.0, 20, "2026-12-20")
        )
        val bioExam = ExamItem("ex_bio", "Bio Quiz", "2026-12-26", "Biology", emptyList(), "High")
        val bioR = ExamReadinessEngine.computeExamReadiness(bioExam, syllabus)
        assertEquals(0, bioR.trackedCount)
        assertNull(bioR.prepScore)

        val mathExam = ExamItem("ex_math", "Math Cum", "2026-12-26", "Mathematics", emptyList(), "Medium")
        val mathR = ExamReadinessEngine.computeExamReadiness(mathExam, syllabus)
        assertEquals("subject", mathR.source)
        assertEquals(2, mathR.trackedCount)
        assertEquals(1, mathR.readyCount)
        assertEquals(listOf("Triangles"), mathR.weakTopics)
    }

    @Test
    fun examPartition_sortsByDaysThenPriorityAndPreservesInvalidDate() {
        val today = LocalDate.of(2026, 12, 21)
        val part = ExamReadinessEngine.partitionExams(
            exams = listOf(
                ExamItem("e_med", "Chem Quiz", "2026-12-24", "Chemistry", emptyList(), "Medium"),
                ExamItem("e_high", "Physics Mid", "2026-12-24", "Physics", emptyList(), "High"),
                ExamItem("e_bad", "Broken Row", "bad-date", "Biology", emptyList(), "Low"),
                ExamItem("e_past", "Old Mock", "2026-12-19", "IOQM", emptyList(), "High")
            ),
            today = today
        )
        assertEquals(listOf("e_high", "e_med", "e_bad"), part.upcoming.map { it.exam.id })
        assertTrue(part.upcoming.last().invalidDate)
        assertEquals(listOf("e_past"), part.past.map { it.exam.id })
    }

    @Test
    fun isExamResultLogged_supportsGeneralSubjectExam() {
        val exam = ExamItem("ex1", "General Quiz", "2026-12-19", "General", emptyList(), "High")
        val tests = listOf(TestRecord("t1", "General Quiz", "Physics", "2026-12-20", 40.0, 32.0))
        assertTrue(ExamReadinessEngine.isExamResultLogged(exam, tests))
    }

    @Test
    fun validateTestPreview_rejectsFractionalQuestionsAndShowsScores() {
        val bad = ExamReadinessEngine.validateTestPreview("40", "12", "10.5", "4")
        assertTrue(bad.visible && bad.isError)
        assertTrue(bad.message.contains("whole non-negative"))

        val exceed = ExamReadinessEngine.validateTestPreview("40", "45", "10", "5")
        assertTrue(exceed.visible && exceed.isError)

        val good = ExamReadinessEngine.validateTestPreview("40", "37.5", "10", "8")
        assertTrue(good.visible && !good.isError)
        assertEquals(94, good.scorePercent)
        assertEquals(80, good.questionAccuracyPercent)
    }

    @Test
    fun rolloverMissedPlans_movesUnfinishedToBacklogPreservingCategoryAndChapter() {
        val state = AppStateSnapshot(
            plannedSessions = listOf(
                PlannedSession("pl1", "2026-12-20", "OLYMPIAD", "IOQM", "Combinatorics", "Pigeonhole", 45, "New learning", "PLANNED"),
                PlannedSession("pl2", "2026-12-21", "SCHOOL", "Physics", "Ch1", "Optics", 45, "New learning", "PLANNED")
            )
        )
        val res = SmartPlanEngine.rolloverMissedPlans(state, "2026-12-21")
        assertTrue(res.changed)
        assertEquals(listOf("pl2"), res.remainingPlans.map { it.id })
        assertEquals(1, res.updatedBacklog.size)
        assertEquals("OLYMPIAD", res.updatedBacklog[0].category)
        assertEquals("Combinatorics", res.updatedBacklog[0].chapter)
    }

    @Test
    fun generateManualFocusAdditions_restoresSkippedAndSchedulesExamTopics() {
        val today = LocalDate.of(2026, 12, 21)
        val state = AppStateSnapshot(
            exams = listOf(
                ExamItem("ex1", "IOQM Qual", "2026-12-25", "IOQM", listOf("Number Theory", "Geometry"), "High")
            ),
            skippedToday = SkippedTodayState("2026-12-21", listOf("ioqm|||geometry"))
        )
        val res = SmartPlanEngine.generateManualFocusAdditions(state, "2026-12-21", today)
        assertTrue(res.clearedSkipped)
        assertEquals(2, res.addedPlans.size)
        assertEquals(listOf("Number Theory", "Geometry"), res.addedPlans.map { it.topic })
        assertFalse(res.updatedSkipped.keys.isNotEmpty())
    }
}
