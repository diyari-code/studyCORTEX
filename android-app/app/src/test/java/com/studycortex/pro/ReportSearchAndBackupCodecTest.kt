package com.studycortex.pro

import com.studycortex.pro.data.backup.BackupJsonCodec
import com.studycortex.pro.domain.engine.ReportAnalyticsEngine
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.ExamItem
import com.studycortex.pro.domain.model.RevisionItem
import com.studycortex.pro.domain.model.StudySession
import com.studycortex.pro.domain.model.SyllabusTopic
import com.studycortex.pro.domain.model.TestRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReportSearchAndBackupCodecTest {

    @Test
    fun backupJsonCodec_roundtripsAndCoercesLegacyWebQuirks() {
        val messyWebJson = """
            {
              "settings": { "dailyGoalMinutes": "300" },
              "syllabus": [
                { "id": "s1", "subject": "Physics", "topic": "Optics", "conceptLevel": "5", "problemLevel": "100" }
              ],
              "sessions": [
                { "id": "ses1", "date": "2026-12-5", "subject": "Physics", "topic": "Optics", "actualMin": "45", "understanding": "5", "qAttempted": "5", "qCorrect": "5" }
              ],
              "revisions": [
                { "id": "r1", "subject": "Physics", "topic": "Optics", "stage": "R1", "scheduledDate": "2026-12-6", "status": "COMPLETED", "completedDate": "2026-12-6" }
              ],
              "backlog": [
                { "id": "b_dummy", "date": "2026-12-1", "subject": "Physics", "topic": "Current Chapter" },
                { "id": "b_real", "date": "2026-12-1", "subject": "Physics", "topic": "Refraction" }
              ],
              "exams": [
                { "id": "ex1", "name": "Unit 1", "date": "2026-12-30", "subjects": "Physics", "syllabus": "Optics, Lenses, optics" }
              ],
              "tests": [
                { "id": "t1", "name": "Quiz", "subject": "Physics", "date": "2026-12-10", "maxMarks": "40", "marksObtained": "37.5" }
              ]
            }
        """.trimIndent()

        val decoded = BackupJsonCodec.decodeLenient(messyWebJson)
        assertEquals(300, decoded.settings.dailyGoalMinutes)
        assertEquals("2026-12-05", decoded.sessions.first().date)
        assertEquals(listOf("b_real"), decoded.backlog.map { it.id })
        assertEquals(listOf("Optics", "Lenses"), decoded.exams.first().syllabus)
        assertEquals(37.5, decoded.tests.first().marksObtained, 0.001)
        assertEquals(0, decoded.revisions.first().understanding)

        val reencoded = BackupJsonCodec.encode(decoded)
        val roundtripped = BackupJsonCodec.decodeLenient(reencoded)
        assertEquals(decoded.sessions.size, roundtripped.sessions.size)
        assertEquals(decoded.exams.first().syllabus, roundtripped.exams.first().syllabus)
    }

    @Test
    fun backupJsonCodec_smartMergeDeduplicatesByIdAndTopicKey() {
        val current = AppStateSnapshot(
            sessions = listOf(StudySession("s1", "2026-12-20", "SCHOOL", "Physics", "Ch1", "Optics")),
            syllabus = listOf(SyllabusTopic("t1", "SCHOOL", "Physics", "Ch1", "Optics", "LEARNING", 4.0, 0, "2026-12-20"))
        )
        val incoming = AppStateSnapshot(
            sessions = listOf(
                StudySession("s1", "2026-12-20", "SCHOOL", "Physics", "Ch1", "Optics"),
                StudySession("s2", "2026-12-21", "SCHOOL", "Chemistry", "Ch2", "Bonding")
            ),
            syllabus = listOf(
                SyllabusTopic("t_dup", "SCHOOL", "physics", "Ch1", "optics", "LEARNING", 2.0, 0, "2026-12-20"),
                SyllabusTopic("t2", "SCHOOL", "Chemistry", "Ch2", "Bonding", "LEARNING", 3.0, 0, "2026-12-21")
            )
        )
        val merged = BackupJsonCodec.mergeSnapshots(current, incoming)
        assertEquals(2, merged.sessions.size)
        assertEquals(2, merged.syllabus.size)
    }

    @Test
    fun homeMetrics_includesTodayTestAccuracyAndDeduplicatedRevisionCount() {
        val state = AppStateSnapshot(
            tests = listOf(TestRecord("t1", "Diag", "Chemistry", "2026-12-21", 40.0, 12.0, 10, 4, "Thermo")),
            revisions = listOf(RevisionItem("r1", "Chemistry", "Mole", "R1", "2026-12-21", "COMPLETED", "2026-12-21", 4)),
            sessions = listOf(StudySession("s1", "2026-12-21", "SCHOOL", "Chemistry", "Ch1", "Mole", type = "Revision", actualMin = 30))
        )
        val m = ReportAnalyticsEngine.computeHomeMetrics(state, "2026-12-21")
        assertEquals(40, m.accuracyPercent)
        assertEquals(1, m.revisionsDoneToday)
        assertEquals(30, m.schoolMinutes)
    }

    @Test
    fun monthlyReportAndGlobalSearch_surfaceUrgentExamsAndTestWeakTopics() {
        val today = LocalDate.of(2026, 12, 21)
        val state = AppStateSnapshot(
            exams = listOf(ExamItem("ex1", "Unit Exam", "2026-12-25", "Physics", listOf("Optics"), "High")),
            tests = listOf(TestRecord("t1", "Chem Diag", "Chemistry", "2026-12-20", 40.0, 12.0, 10, 4, "Thermodynamics"))
        )
        val report = ReportAnalyticsEngine.computeMonthlyReport(state, today)
        assertTrue(report.attentionLines.any { it.contains("Unit Exam") })
        assertTrue(report.attentionLines.any { it.contains("30%") })
        assertEquals(4, report.monthBars.size)
        assertTrue(report.monthBars.all { it.heightFraction >= 0.02f })

        val opticsHits = ReportAnalyticsEngine.executeGlobalSearch(state, "optics")
        assertTrue(opticsHits.any { it.title.contains("Unit Exam") })

        val thermoHits = ReportAnalyticsEngine.executeGlobalSearch(state, "thermodynamics")
        assertTrue(thermoHits.any { it.title.contains("Chem Diag") })
    }

    @Test
    fun calendarMarkers_flagsExamRevAndEventOnTargetDates() {
        val state = AppStateSnapshot(
            exams = listOf(ExamItem("ex1", "Mock", "2026-12-25", "Physics")),
            revisions = listOf(RevisionItem("r1", "Physics", "Optics", "R2", "2026-12-22", "DUE")),
            sessions = listOf(StudySession("s1", "2026-12-21", "SCHOOL", "Physics", "Ch1", "Optics"))
        )
        val markers = ReportAnalyticsEngine.computeCalendarMonthMarkers(state, 2026, 12)
        assertTrue(markers["2026-12-25"]?.hasExam == true)
        assertTrue(markers["2026-12-22"]?.hasDueRevision == true)
        assertTrue(markers["2026-12-21"]?.hasEvent == true)

        val events = ReportAnalyticsEngine.getEventsForDate(state, "2026-12-25")
        assertTrue(events.any { it.contains("EXAM: Mock") })
    }
}
