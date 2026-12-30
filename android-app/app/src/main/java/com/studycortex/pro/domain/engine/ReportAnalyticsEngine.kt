package com.studycortex.pro.domain.engine

import com.studycortex.pro.domain.model.AppStateSnapshot
import java.time.LocalDate
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

object ReportAnalyticsEngine {

    data class HomeMetrics(
        val actualMinutes: Int,
        val dailyGoalMinutes: Int,
        val goalPercent: Int,
        val accuracyPercent: Int?,
        val avgUnderstanding: Double,
        val revisionsDoneToday: Int,
        val schoolMinutes: Int,
        val olympiadMinutes: Int,
        val foundationMinutes: Int
    )

    data class StudyAllocation(
        val plannedMinutes: Int,
        val actualMinutes: Int,
        val gapMinutes: Int,
        val plannedPercent: Int,
        val actualPercent: Int
    )

    data class CalendarDayMarker(
        val dateStr: String,
        val hasExam: Boolean,
        val hasDueRevision: Boolean,
        val hasEvent: Boolean
    )

    data class MonthVolumeBar(
        val monthLabel: String,
        val valueLabel: String,
        val totalMinutes: Int,
        val heightFraction: Float,
        val isCurrent: Boolean
    )

    data class MonthlyReportData(
        val improvingLines: List<String>,
        val attentionLines: List<String>,
        val monthBars: List<MonthVolumeBar>,
        val overallProblemMasteryPercent: Int
    )

    enum class SearchCategory {
        TOPIC, SESSION, REVISION, PROBLEM, TEST, MOCK_TEST, EXAM, MISTAKE, DOUBT, GOAL
    }

    data class SearchResultItem(
        val id: String,
        val category: SearchCategory,
        val title: String,
        val subtitle: String,
        val targetDate: String? = null,
        val syllabusCategory: String? = null
    )

    private val MONTHS_SHORT = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )

    private fun normDate(raw: String): String = NormalizationEngine.normalizeDateStr(raw).ifEmpty { raw.trim() }

    fun computeHomeMetrics(state: AppStateSnapshot, dateStr: String): HomeMetrics {
        val normTarget = normDate(dateStr)
        val daySessions = state.sessions.filter { normDate(it.date) == normTarget }
        var actual = 0
        var qTot = 0.0
        var qCor = 0.0
        var schoolMin = 0
        var olympiadMin = 0
        var foundationMin = 0
        var undTot = 0.0

        daySessions.forEach { s ->
            actual += s.actualMin
            qTot += s.qAttempted
            qCor += s.qCorrect
            undTot += s.understanding
            when (s.category.uppercase(Locale.ROOT)) {
                "OLYMPIAD" -> olympiadMin += s.actualMin
                "FOUNDATION" -> foundationMin += s.actualMin
                else -> schoolMin += s.actualMin
            }
        }

        state.problems.filter { normDate(it.date) == normTarget }.forEach { p ->
            qTot += 1.0
            qCor += when (p.result) {
                "A", "R" -> 1.0
                "B" -> 0.5
                "C" -> 0.25
                else -> 0.0
            }
        }

        state.tests.filter { normDate(it.date) == normTarget }.forEach { t ->
            if (t.qAttempted > 0) {
                qTot += t.qAttempted
                qCor += t.qCorrect.coerceIn(0, t.qAttempted)
            }
        }

        val goalMin = state.settings.dailyGoalMinutes.coerceAtLeast(15)
        val goalPct = min(100, round((actual.toDouble() / goalMin) * 100.0).toInt())
        val accuracyPct = if (qTot > 0.0) min(100, round((qCor / qTot) * 100.0).toInt()) else null
        val avgUnd = if (daySessions.isNotEmpty()) undTot / daySessions.size else 0.0
        val revDone = RevisionEngine.countCompletedRevisionsForDate(state.revisions, state.sessions, normTarget)

        return HomeMetrics(
            actualMinutes = actual,
            dailyGoalMinutes = goalMin,
            goalPercent = goalPct,
            accuracyPercent = accuracyPct,
            avgUnderstanding = avgUnd,
            revisionsDoneToday = revDone,
            schoolMinutes = schoolMin,
            olympiadMinutes = olympiadMin,
            foundationMinutes = foundationMin
        )
    }

    fun computeStudyAllocation(state: AppStateSnapshot, dateStr: String): StudyAllocation {
        val normTarget = normDate(dateStr)
        var planned = 0
        var actual = 0
        state.sessions.filter { normDate(it.date) == normTarget }.forEach { s ->
            planned += s.plannedMin
            actual += s.actualMin
        }
        state.plannedSessions.filter { normDate(it.date) == normTarget && it.status != "COMPLETED" }.forEach { p ->
            planned += p.dur
        }
        val maxVal = max(max(planned, actual), 1)
        val pPct = if (planned > 0) min(100, round((planned.toDouble() / maxVal) * 100.0).toInt()) else 0
        val aPct = if (actual > 0) min(100, round((actual.toDouble() / maxVal) * 100.0).toInt()) else 0
        return StudyAllocation(
            plannedMinutes = planned,
            actualMinutes = actual,
            gapMinutes = actual - planned,
            plannedPercent = pPct,
            actualPercent = aPct
        )
    }

    fun computeCalendarMonthMarkers(state: AppStateSnapshot, year: Int, month1to12: Int): Map<String, CalendarDayMarker> {
        val prefix = String.format(Locale.ROOT, "%04d-%02d-", year, month1to12)
        val examDates = state.exams.map { it.date }.filter { it.startsWith(prefix) }.toSet()
        val revDates = state.revisions.filter { it.status == "DUE" && it.scheduledDate.startsWith(prefix) }.map { it.scheduledDate }.toSet()
        val otherDates = buildSet {
            state.sessions.forEach { if (it.date.startsWith(prefix)) add(it.date) }
            state.problems.forEach { if (it.date.startsWith(prefix)) add(it.date) }
            state.plannedSessions.forEach { if (it.status != "COMPLETED" && it.date.startsWith(prefix)) add(it.date) }
            state.goals.forEach { if (it.status == "Active" && it.deadline.startsWith(prefix)) add(it.deadline) }
            state.tests.forEach { if (it.date.startsWith(prefix)) add(it.date) }
        }
        val allDates = examDates + revDates + otherDates
        return allDates.associateWith { d ->
            CalendarDayMarker(
                dateStr = d,
                hasExam = d in examDates,
                hasDueRevision = d in revDates,
                hasEvent = d in otherDates
            )
        }
    }

    fun getEventsForDate(state: AppStateSnapshot, dateStr: String): List<String> {
        val events = mutableListOf<String>()
        state.sessions.filter { it.date == dateStr }.forEach {
            events.add("• Session: ${it.subject} - ${it.topic} (${it.actualMin}m)")
        }
        state.plannedSessions.filter { it.date == dateStr && it.status != "COMPLETED" }.forEach {
            events.add("• Planned: ${it.subject} - ${it.topic} (${it.dur}m)")
        }
        state.problems.filter { it.date == dateStr }.forEach {
            events.add("• Problem: ${it.source} (${it.subject} - ${it.topic}) [${it.result}]")
        }
        state.exams.filter { it.date == dateStr }.forEach {
            events.add("🚨 EXAM: ${it.name} (${it.subjects.ifBlank { "General" }})")
        }
        state.tests.filter { it.date == dateStr }.forEach {
            events.add("• Test: ${it.name} (${ExamReadinessEngine.formatScoreNum(it.marksObtained)}/${ExamReadinessEngine.formatScoreNum(it.maxMarks)})")
        }
        state.revisions.filter { it.scheduledDate == dateStr || it.completedDate == dateStr }.forEach {
            events.add("• Revision (${it.stage}): ${it.subject} - ${it.topic} [${it.status}]")
        }
        state.goals.filter { it.status == "Active" && it.deadline == dateStr }.forEach {
            events.add("🎯 Goal Due: ${it.target} (${it.current}%)")
        }
        return events
    }

    fun computeMonthlyReport(state: AppStateSnapshot, today: LocalDate = LocalDate.now()): MonthlyReportData {
        val sortedTests = state.tests.sortedByDescending { it.date }
        val improving = mutableListOf<String>()
        val weekAgoStr = NormalizationEngine.formatLocalDate(today.minusDays(6))
        val weekSessions = state.sessions.filter { it.date.isNotBlank() && it.date >= weekAgoStr }
        if (weekSessions.isNotEmpty()) {
            val weekMin = weekSessions.sumOf { it.actualMin }
            val weekLabel = if (weekMin >= 60) "${round((weekMin / 60.0) * 10.0) / 10.0}h" else "${weekMin}m"
            improving.add("• ${weekSessions.size} session(s) ($weekLabel) logged over the last 7 days.")
        }
        val masteredCount = state.syllabus.count { it.status == "MASTERED" || it.status == "STRONG" }
        if (masteredCount > 0) {
            improving.add("• $masteredCount topic(s) at Strong/Mastered proficiency.")
        }
        if (sortedTests.isNotEmpty() && sortedTests[0].maxMarks > 0.0 && (sortedTests[0].marksObtained / sortedTests[0].maxMarks) >= 0.6) {
            val pct = round((sortedTests[0].marksObtained / sortedTests[0].maxMarks) * 100.0).toInt()
            improving.add("• Solid $pct% score in recent ${sortedTests[0].subject} test (${sortedTests[0].name}).")
        }
        if (improving.isEmpty()) {
            improving.add("• Start logging study sessions or tests to track trends.")
        }

        val attemptedKeys = mutableSetOf<String>()
        val monthMinutesMap = mutableMapOf<String, Int>()
        state.sessions.forEach { ses ->
            if (ses.qAttempted > 0) attemptedKeys.add(NormalizationEngine.makeTopicKey(ses.subject, ses.topic))
            if (ses.date.length >= 7) {
                val ym = ses.date.substring(0, 7)
                monthMinutesMap[ym] = (monthMinutesMap[ym] ?: 0) + ses.actualMin
            }
        }
        state.problems.forEach { attemptedKeys.add(NormalizationEngine.makeTopicKey(it.subject, it.topic)) }
        state.tests.forEach { tst ->
            if (tst.subject.isNotBlank() && tst.weakTopics.isNotBlank()) {
                NormalizationEngine.normalizeTopicList(tst.weakTopics).forEach { w ->
                    attemptedKeys.add(NormalizationEngine.makeTopicKey(tst.subject, w))
                }
            }
        }

        val needsAttention = mutableListOf<String>()
        val started = state.syllabus.filter { it.status != "NOT STARTED" }
        val firstWeak = started.firstOrNull { NormalizationEngine.makeTopicKey(it.subject, it.topic) in attemptedKeys && it.problemLevel < 50 }
        val firstUnpracticed = started.firstOrNull { NormalizationEngine.makeTopicKey(it.subject, it.topic) !in attemptedKeys }
        if (firstWeak != null) {
            needsAttention.add("• ${firstWeak.subject}: ${firstWeak.topic} has low problem accuracy (${firstWeak.problemLevel}%).")
        } else if (firstUnpracticed != null) {
            needsAttention.add("• ${firstUnpracticed.subject}: ${firstUnpracticed.topic} needs problem practice.")
        }

        val urgentWeakExam = ExamReadinessEngine.partitionExams(state.exams, today).upcoming.firstOrNull { item ->
            if (item.invalidDate || item.days > 7) return@firstOrNull false
            val r = ExamReadinessEngine.computeExamReadiness(item.exam, state.syllabus, state)
            r.trackedCount == 0 || (r.prepScore ?: 0) < 70
        }
        if (urgentWeakExam != null) {
            val ur = ExamReadinessEngine.computeExamReadiness(urgentWeakExam.exam, state.syllabus, state)
            val urDay = if (urgentWeakExam.days == 0) "today" else "in ${urgentWeakExam.days}d"
            val statusTxt = if (ur.trackedCount > 0) "${ur.prepScore}% ready" else "syllabus untracked"
            needsAttention.add("• Upcoming exam \"${urgentWeakExam.exam.name}\" ($urDay) needs focus ($statusTxt).")
        }

        if (sortedTests.isNotEmpty() && sortedTests[0].maxMarks > 0.0 && (sortedTests[0].marksObtained / sortedTests[0].maxMarks) < 0.5) {
            val lowPct = round((sortedTests[0].marksObtained / sortedTests[0].maxMarks) * 100.0).toInt()
            needsAttention.add("• Low recent test score ($lowPct%) in ${sortedTests[0].subject} (${sortedTests[0].name}).")
        }

        val realTodayStr = NormalizationEngine.formatLocalDate(today)
        val overdueCount = state.revisions.count { it.status == "DUE" && it.scheduledDate <= realTodayStr }
        if (overdueCount > 0) needsAttention.add("• $overdueCount overdue active recall revision(s).")

        val highDoubts = state.doubts.count { it.priority == "HIGH" && it.status == "OPEN" }
        if (highDoubts > 0) needsAttention.add("• $highDoubts unresolved high-priority doubt(s).")

        if (needsAttention.isEmpty()) needsAttention.add("• No critical warnings. Keep up the good work!")

        val offsets = listOf(3L, 2L, 1L, 0L)
        val monthEntries = offsets.map { off ->
            val d = today.withDayOfMonth(1).minusMonths(off)
            val ym = String.format(Locale.ROOT, "%04d-%02d", d.year, d.monthValue)
            val minTotal = monthMinutesMap[ym] ?: 0
            Triple(MONTHS_SHORT[d.monthValue - 1], minTotal, off == 0L)
        }
        val maxMin = max(monthEntries.maxOf { it.second }, 60)
        val bars = monthEntries.map { (mLabel, minTotal, isCurrent) ->
            val valLabel = if (minTotal >= 60) "${round((minTotal / 60.0) * 10.0) / 10.0}h" else "${minTotal}m"
            val frac = if (minTotal > 0) max(0.08f, minTotal.toFloat() / maxMin.toFloat()) else 0.02f
            MonthVolumeBar(mLabel, valLabel, minTotal, frac, isCurrent)
        }

        val overallMastery = if (state.syllabus.isNotEmpty()) {
            round(state.syllabus.map { it.problemLevel }.average()).toInt()
        } else 0

        return MonthlyReportData(improving, needsAttention, bars, overallMastery)
    }

    fun executeGlobalSearch(state: AppStateSnapshot, query: String): List<SearchResultItem> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return emptyList()
        val out = mutableListOf<SearchResultItem>()

        state.syllabus.filter {
            it.topic.lowercase(Locale.ROOT).contains(q) ||
                it.subject.lowercase(Locale.ROOT).contains(q) ||
                it.chapter.lowercase(Locale.ROOT).contains(q)
        }.forEach {
            out.add(SearchResultItem(it.id, SearchCategory.TOPIC, "Topic: ${it.topic}", "${it.subject} • ${it.status} • Concept: ${it.conceptLevel}/5", syllabusCategory = it.category.uppercase(Locale.ROOT)))
        }
        state.sessions.filter {
            it.topic.lowercase(Locale.ROOT).contains(q) ||
                it.subject.lowercase(Locale.ROOT).contains(q) ||
                it.chapter.lowercase(Locale.ROOT).contains(q) ||
                it.notes.lowercase(Locale.ROOT).contains(q)
        }.forEach {
            out.add(SearchResultItem(it.id, SearchCategory.SESSION, "Session: ${it.topic}", "${it.subject} • ${it.date} (${it.actualMin}m)", targetDate = it.date))
        }
        state.revisions.filter {
            it.topic.lowercase(Locale.ROOT).contains(q) ||
                it.subject.lowercase(Locale.ROOT).contains(q) ||
                it.stage.lowercase(Locale.ROOT).contains(q)
        }.forEach {
            out.add(SearchResultItem(it.id, SearchCategory.REVISION, "Revision (${it.stage}): ${it.topic}", "${it.subject} • ${it.status} (${it.scheduledDate})"))
        }
        state.problems.filter {
            it.source.lowercase(Locale.ROOT).contains(q) ||
                it.topic.lowercase(Locale.ROOT).contains(q) ||
                it.subject.lowercase(Locale.ROOT).contains(q)
        }.forEach {
            out.add(SearchResultItem(it.id, SearchCategory.PROBLEM, "Problem: ${it.source}", "${it.subject} - ${it.topic}"))
        }
        state.tests.filter {
            it.name.lowercase(Locale.ROOT).contains(q) ||
                it.subject.lowercase(Locale.ROOT).contains(q) ||
                it.weakTopics.lowercase(Locale.ROOT).contains(q)
        }.forEach {
            val weakPart = if (it.weakTopics.isNotBlank()) " • Weak: ${it.weakTopics}" else ""
            out.add(SearchResultItem(it.id, SearchCategory.TEST, "Test: ${it.name}", "${it.subject} (${ExamReadinessEngine.formatScoreNum(it.marksObtained)}/${ExamReadinessEngine.formatScoreNum(it.maxMarks)})$weakPart"))
        }
        state.exams.filter {
            it.name.lowercase(Locale.ROOT).contains(q) ||
                it.subjects.lowercase(Locale.ROOT).contains(q) ||
                it.syllabus.any { s -> s.lowercase(Locale.ROOT).contains(q) }
        }.forEach {
            out.add(SearchResultItem(it.id, SearchCategory.EXAM, "Exam: ${it.name}", "${it.subjects} • Date: ${it.date}"))
        }
        state.mistakes.filter {
            it.problem.lowercase(Locale.ROOT).contains(q) ||
                it.topic.lowercase(Locale.ROOT).contains(q) ||
                it.wrong.lowercase(Locale.ROOT).contains(q) ||
                it.correct.lowercase(Locale.ROOT).contains(q)
        }.forEach {
            out.add(SearchResultItem(it.id, SearchCategory.MISTAKE, "Mistake: ${it.problem}", "${it.subject} - ${it.topic}"))
        }
        state.doubts.filter {
            it.text.lowercase(Locale.ROOT).contains(q) ||
                it.topic.lowercase(Locale.ROOT).contains(q) ||
                it.subject.lowercase(Locale.ROOT).contains(q)
        }.forEach {
            out.add(SearchResultItem(it.id, SearchCategory.DOUBT, "Doubt: ${it.topic}", it.text.take(60)))
        }
        state.goals.filter {
            it.target.lowercase(Locale.ROOT).contains(q) ||
                it.level.lowercase(Locale.ROOT).contains(q)
        }.forEach {
            out.add(SearchResultItem(it.id, SearchCategory.GOAL, "Goal: ${it.target}", "${it.level} • ${it.current}% (${it.status})"))
        }
        state.mockTests.filter { mt ->
            mt.title.lowercase(Locale.ROOT).contains(q) ||
                mt.subject.lowercase(Locale.ROOT).contains(q) ||
                mt.questions.any { mq ->
                    mq.topic.lowercase(Locale.ROOT).contains(q) ||
                        mq.question.lowercase(Locale.ROOT).contains(q)
                }
        }.forEach { mt ->
            out.add(
                SearchResultItem(
                    id = mt.id,
                    category = SearchCategory.MOCK_TEST,
                    title = "Mock Test: ${mt.title}",
                    subtitle = "${mt.subject} • ${mt.questions.size} Qs • ${mt.durationMin}m"
                )
            )
        }
        return out
    }
}
