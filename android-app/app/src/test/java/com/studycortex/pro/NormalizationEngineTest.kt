package com.studycortex.pro

import com.studycortex.pro.domain.engine.NormalizationEngine
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.ExamItem
import com.studycortex.pro.domain.model.RevisionItem
import com.studycortex.pro.domain.model.StudySession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class NormalizationEngineTest {

    @Test
    fun parseSubjectAndTopic_preservesHyphenatedTopic() {
        val parsed = NormalizationEngine.parseSubjectAndTopic("Work-Energy Theorem")
        assertEquals("General", parsed.first)
        assertEquals("Work-Energy Theorem", parsed.second)
    }

    @Test
    fun parseSubjectAndTopic_splitsKnownSubjectWithDash() {
        val parsed1 = NormalizationEngine.parseSubjectAndTopic("Physics - Work-Energy Theorem")
        assertEquals("Physics", parsed1.first)
        assertEquals("Work-Energy Theorem", parsed1.second)

        val parsed2 = NormalizationEngine.parseSubjectAndTopic("Physics-Kinematics")
        assertEquals("Physics", parsed2.first)
        assertEquals("Kinematics", parsed2.second)
    }

    @Test
    fun normalizeDateStr_validatesLeapYearsAndPadding() {
        assertEquals("2026-12-05", NormalizationEngine.normalizeDateStr("2026-12-5"))
        assertEquals("2024-02-29", NormalizationEngine.normalizeDateStr("2024/2/29"))
        assertEquals("", NormalizationEngine.normalizeDateStr("2026-02-29"))
        assertEquals("", NormalizationEngine.normalizeDateStr("bad-sheet-date"))
    }

    @Test
    fun normalizeTopicList_deduplicatesCaseInsensitively() {
        val res = NormalizationEngine.normalizeTopicList("Optics, Waves, optics;  CIRCLES\nWaves ")
        assertEquals(listOf("Optics", "Waves", "CIRCLES"), res)
    }

    @Test
    fun headerDates_pinTodayAndYesterdayFirstEvenWithFutureExam() {
        val today = LocalDate.of(2026, 12, 21)
        val state = AppStateSnapshot(
            revisions = listOf(
                RevisionItem("r1", "Physics", "Optics", "R2", "2026-12-30", "DUE")
            ),
            exams = listOf(
                ExamItem("ex1", "Final", "2027-01-10", "Physics", listOf("Optics"), "High")
            ),
            sessions = listOf(
                StudySession("s1", "2026-12-10", "SCHOOL", "Physics", "Ch1", "Waves")
            )
        )
        val options = NormalizationEngine.buildOrderedHeaderDates(state, "2026-12-21", today)
        assertTrue(options[0].label.startsWith("Today"))
        assertEquals("2026-12-21", options[0].isoDate)
        assertTrue(options[1].label.startsWith("Yesterday"))
        assertEquals("2026-12-20", options[1].isoDate)
        assertTrue(options.any { it.isoDate == "2027-01-10" })
        assertTrue(options.any { it.isoDate == "2026-12-10" })
    }

    @Test
    fun formatTimerSeconds_handlesMinutesAndHours() {
        assertEquals("00:00", NormalizationEngine.formatTimerSeconds(0))
        assertEquals("01:05", NormalizationEngine.formatTimerSeconds(65))
        assertEquals("01:01:05", NormalizationEngine.formatTimerSeconds(3665))
    }

    @Test
    fun getDaysDifference_handlesPastTodayFuture() {
        val today = LocalDate.of(2026, 12, 21)
        assertEquals(0, NormalizationEngine.getDaysDifference("2026-12-21", today))
        assertEquals(5, NormalizationEngine.getDaysDifference("2026-12-26", today))
        assertEquals(-3, NormalizationEngine.getDaysDifference("2026-12-18", today))
        assertEquals(0, NormalizationEngine.getDaysDifference("invalid", today))
    }

    @Test
    fun inferSubjectCategory_respectsExistingSyllabusAndDefaults() {
        assertEquals("OLYMPIAD", NormalizationEngine.inferSubjectCategory("IOQM"))
        assertEquals("FOUNDATION", NormalizationEngine.inferSubjectCategory("Foundation Physics"))
        assertEquals("FOUNDATION", NormalizationEngine.inferSubjectCategory("Foundation Mathematics"))
        assertEquals("FOUNDATION", NormalizationEngine.inferSubjectCategory("Foundation Math"))
        assertEquals("SCHOOL", NormalizationEngine.inferSubjectCategory("Computer Science"))
    }

    @Test
    fun foundationMathematics_isIncludedAndNormalizedCanonically() {
        val foundation = NormalizationEngine.SUBJECT_CATEGORIES["FOUNDATION"].orEmpty()
        assertEquals(
            listOf("Foundation Mathematics", "Foundation Physics", "Foundation Chemistry", "Foundation Biology"),
            foundation
        )
        assertTrue("Foundation Mathematics" in NormalizationEngine.DEFAULT_SUBJECTS_FLAT)
        assertTrue("Foundation Mathematics" in NormalizationEngine.getKnownSubjects(null))
        assertEquals("Foundation Mathematics", NormalizationEngine.normalizeSubjectName("foundation mathematics"))
    }

    @Test
    fun foundationMathematics_examReadinessDoesNotMatchSchoolMath() {
        val schoolMathTopic = com.studycortex.pro.domain.model.SyllabusTopic(
            id = "s1",
            category = "SCHOOL",
            subject = "Mathematics",
            chapter = "Algebra",
            topic = "Quadratics",
            status = "STRONG",
            conceptLevel = 4.0,
            problemLevel = 80,
            lastStudied = "2026-12-20"
        )
        val match = com.studycortex.pro.domain.engine.ExamReadinessEngine.findExamSyllabusTopicMatch(
            topicLower = "quadratics",
            examSubjLowerSet = setOf("foundation mathematics"),
            syllabus = listOf(schoolMathTopic)
        )
        assertEquals(null, match)
    }

    @Test
    fun appUpdateManager_detectsV120AsNewerThanV110() {
        assertTrue(com.studycortex.pro.data.update.AppUpdateManager.isNewerVersion("1.1.0", "v1.2.0"))
    }
}
