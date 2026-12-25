package com.studycortex.pro.domain.engine

import com.studycortex.pro.domain.model.AppStateSnapshot
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

object NormalizationEngine {

    val SUBJECT_CATEGORIES: Map<String, List<String>> = linkedMapOf(
        "SCHOOL" to listOf(
            "Mathematics", "Physics", "Chemistry", "Biology",
            "Social Science", "English", "Malayalam", "Hindi"
        ),
        "OLYMPIAD" to listOf("IOQM", "NSEJS", "NSMC"),
        "FOUNDATION" to listOf(
            "Foundation Mathematics", "Foundation Physics", "Foundation Chemistry", "Foundation Biology"
        )
    )

    val DEFAULT_SUBJECTS_FLAT: List<String> = SUBJECT_CATEGORIES.values.flatten()

    val SESSION_TYPES: List<String> = listOf(
        "New learning", "Practice", "Revision", "Deep Work", "Test Analysis"
    )

    fun canonicalizeSessionType(rawType: String?): String {
        val clean = normalizeWhitespace(rawType)
        if (clean.isEmpty()) return "New learning"
        SESSION_TYPES.firstOrNull { it.equals(clean, ignoreCase = true) }?.let { return it }
        val lower = clean.lowercase(Locale.ROOT)
        return when {
            lower.contains("revision") || lower.contains("recall") -> "Revision"
            lower == "low accuracy" || lower.contains("practice") || lower.contains("problem") -> "Practice"
            lower.contains("test") -> "Test Analysis"
            lower.contains("deep") -> "Deep Work"
            else -> "New learning"
        }
    }

    private val WHITESPACE_REGEX = Regex("\\s+")
    private val TOPIC_SPLIT_REGEX = Regex("[,;\\n]+")
    private val DATE_REGEX = Regex("^(\\d{4})[-/](\\d{1,2})[-/](\\d{1,2})$")
    private val SPACED_DELIMS = listOf(" - ", " — ", " – ", ": ", " / ")
    private val ISO_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val WEEKDAYS_SHORT = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    private val MONTHS_SHORT = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )

    fun generateId(prefix: String = "id"): String {
        val rand = UUID.randomUUID().toString().replace("-", "").take(5)
        return "${prefix}_${System.currentTimeMillis()}_$rand"
    }

    fun normalizeWhitespace(str: String?): String {
        if (str == null) return ""
        return str.trim().replace(WHITESPACE_REGEX, " ")
    }

    fun makeTopicKey(subject: String?, topic: String?): String {
        return "${normalizeWhitespace(subject).lowercase(Locale.ROOT)}|||${normalizeWhitespace(topic).lowercase(Locale.ROOT)}"
    }

    fun normalizeTopicList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return normalizeTopicList(raw.split(TOPIC_SPLIT_REGEX))
    }

    fun normalizeTopicList(raw: List<String>?): List<String> {
        if (raw.isNullOrEmpty()) return emptyList()
        val out = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        for (item in raw) {
            val clean = normalizeWhitespace(item)
            if (clean.isEmpty()) continue
            val lower = clean.lowercase(Locale.ROOT)
            if (seen.add(lower)) {
                out.add(clean)
            }
        }
        return out
    }

    fun normalizeDateStr(raw: String?): String {
        val clean = normalizeWhitespace(raw)
        if (clean.isEmpty()) return ""
        val match = DATE_REGEX.matchEntire(clean) ?: return ""
        val y = match.groupValues[1].toIntOrNull() ?: return ""
        val mo = match.groupValues[2].toIntOrNull() ?: return ""
        val d = match.groupValues[3].toIntOrNull() ?: return ""
        if (mo !in 1..12 || d !in 1..31) return ""
        return try {
            LocalDate.of(y, mo, d).format(ISO_FORMATTER)
        } catch (_: Exception) {
            ""
        }
    }

    fun formatLocalDate(date: LocalDate = LocalDate.now()): String {
        return date.format(ISO_FORMATTER)
    }

    fun parseLocalDate(dateStr: String?): LocalDate? {
        val norm = normalizeDateStr(dateStr)
        if (norm.isEmpty()) return null
        return try {
            LocalDate.parse(norm, ISO_FORMATTER)
        } catch (_: Exception) {
            null
        }
    }

    fun getDaysDifference(targetDateStr: String?, today: LocalDate = LocalDate.now()): Int {
        val target = parseLocalDate(targetDateStr) ?: return 0
        return ChronoUnit.DAYS.between(today, target).toInt()
    }

    fun formatReadableDate(dateStr: String?): String {
        val clean = dateStr ?: return ""
        val date = parseLocalDate(clean) ?: return clean
        val weekdayIdx = date.dayOfWeek.value % 7 // Sun=0, Mon=1..Sat=6
        val monthIdx = date.monthValue - 1
        return "${WEEKDAYS_SHORT[weekdayIdx]}, ${MONTHS_SHORT[monthIdx]} ${date.dayOfMonth}"
    }

    fun formatTimerSeconds(sec: Long): String {
        val total = sec.coerceAtLeast(0L)
        val hrs = total / 3600L
        val m = (total % 3600L) / 60L
        val s = total % 60L
        return if (hrs > 0L) {
            String.format(Locale.ROOT, "%02d:%02d:%02d", hrs, m, s)
        } else {
            String.format(Locale.ROOT, "%02d:%02d", m, s)
        }
    }

    fun getKnownSubjects(state: AppStateSnapshot?): List<String> {
        val seen = LinkedHashMap<String, String>()
        fun add(raw: String?) {
            val clean = normalizeWhitespace(raw)
            if (clean.isEmpty()) return
            val lower = clean.lowercase(Locale.ROOT)
            if (!seen.containsKey(lower)) {
                seen[lower] = clean
            }
        }
        DEFAULT_SUBJECTS_FLAT.forEach(::add)
        if (state != null) {
            state.syllabus.forEach { add(it.subject) }
            state.sessions.forEach { add(it.subject) }
            state.tests.forEach { add(it.subject) }
            state.exams.forEach { exam ->
                exam.subjects.split(',').forEach { part ->
                    val clean = normalizeWhitespace(part)
                    if (clean.isNotEmpty() && !clean.equals("general", ignoreCase = true)) {
                        add(clean)
                    }
                }
            }
        }
        return seen.values.toList()
    }

    fun normalizeSubjectName(rawSubj: String?, state: AppStateSnapshot? = null): String {
        val clean = normalizeWhitespace(rawSubj)
        if (clean.isEmpty()) return ""
        if (clean.equals("general", ignoreCase = true)) return "General"
        val known = getKnownSubjects(state)
        return known.firstOrNull { it.equals(clean, ignoreCase = true) } ?: clean
    }

    fun inferSubjectCategory(subj: String?, state: AppStateSnapshot? = null): String {
        val cleanLower = normalizeWhitespace(subj).lowercase(Locale.ROOT)
        if (state != null) {
            val existing = state.syllabus.firstOrNull {
                normalizeWhitespace(it.subject).lowercase(Locale.ROOT) == cleanLower && it.category.isNotBlank()
            }
            if (existing != null) return existing.category.uppercase(Locale.ROOT)
        }
        if (SUBJECT_CATEGORIES["OLYMPIAD"].orEmpty().any { it.lowercase(Locale.ROOT) == cleanLower }) {
            return "OLYMPIAD"
        }
        if (SUBJECT_CATEGORIES["FOUNDATION"].orEmpty().any { it.lowercase(Locale.ROOT) == cleanLower } ||
            cleanLower.startsWith("foundation ")
        ) {
            return "FOUNDATION"
        }
        return "SCHOOL"
    }

    fun parseSubjectAndTopic(raw: String?, state: AppStateSnapshot? = null): Pair<String, String> {
        val cleaned = normalizeWhitespace(raw)
        if (cleaned.isEmpty()) return "General" to ""

        var bestIdx = -1
        var bestDelim = ""
        for (delim in SPACED_DELIMS) {
            val idx = cleaned.indexOf(delim)
            if (idx > 0 && (bestIdx == -1 || idx < bestIdx)) {
                bestIdx = idx
                bestDelim = delim
            }
        }
        if (bestIdx > 0) {
            val left = normalizeSubjectName(cleaned.substring(0, bestIdx), state).ifEmpty { "General" }
            val right = normalizeWhitespace(cleaned.substring(bestIdx + bestDelim.length)).ifEmpty { cleaned }
            return left to right
        }

        val dashIdx = cleaned.indexOf('-')
        if (dashIdx > 0) {
            val prefix = normalizeWhitespace(cleaned.substring(0, dashIdx))
            val rest = normalizeWhitespace(cleaned.substring(dashIdx + 1))
            val knownLower = getKnownSubjects(state).map { it.lowercase(Locale.ROOT) }.toMutableSet()
            knownLower.add("general")
            if (rest.isNotEmpty() && prefix.lowercase(Locale.ROOT) in knownLower) {
                return normalizeSubjectName(prefix, state).ifEmpty { "General" } to rest
            }
        }
        return "General" to cleaned
    }

    data class HeaderDateOption(val isoDate: String, val label: String)

    fun buildOrderedHeaderDates(
        state: AppStateSnapshot,
        selectedDate: String,
        today: LocalDate = LocalDate.now()
    ): List<HeaderDateOption> {
        val realToday = formatLocalDate(today)
        val yesterdayStr = formatLocalDate(today.minusDays(1))
        val currentSel = normalizeDateStr(selectedDate).ifEmpty { realToday }

        val dateSet = mutableSetOf(currentSel)
        for (i in 2L..7L) {
            dateSet.add(formatLocalDate(today.minusDays(i)))
        }
        state.sessions.forEach { if (it.date.isNotBlank()) dateSet.add(normalizeDateStr(it.date).ifEmpty { it.date }) }
        state.plannedSessions.forEach { if (it.date.isNotBlank()) dateSet.add(normalizeDateStr(it.date).ifEmpty { it.date }) }
        state.backlog.forEach { if (it.date.isNotBlank()) dateSet.add(normalizeDateStr(it.date).ifEmpty { it.date }) }
        state.revisions.forEach { if (it.scheduledDate.isNotBlank()) dateSet.add(normalizeDateStr(it.scheduledDate).ifEmpty { it.scheduledDate }) }
        state.problems.forEach { if (it.date.isNotBlank()) dateSet.add(normalizeDateStr(it.date).ifEmpty { it.date }) }
        state.tests.forEach { if (it.date.isNotBlank()) dateSet.add(normalizeDateStr(it.date).ifEmpty { it.date }) }
        state.exams.forEach { if (it.date.isNotBlank()) dateSet.add(normalizeDateStr(it.date).ifEmpty { it.date }) }

        dateSet.remove(realToday)
        dateSet.remove(yesterdayStr)

        val validOther = dateSet.filter { parseLocalDate(it) != null }
        val pastDates = validOther.filter { it < realToday }.sortedDescending()
        val futureDates = validOther.filter { it > realToday }.sorted().take(15).toMutableList()
        if (currentSel > realToday && currentSel !in futureDates && parseLocalDate(currentSel) != null) {
            futureDates.add(currentSel)
            futureDates.sort()
        }

        val ordered = listOf(realToday, yesterdayStr) + pastDates + futureDates
        return ordered.map { dStr ->
            val readable = formatReadableDate(dStr)
            val label = when {
                dStr == realToday -> "Today ($readable)"
                dStr == yesterdayStr -> "Yesterday ($readable)"
                dStr > realToday -> "Upcoming: $dStr ($readable)"
                else -> "$dStr ($readable)"
            }
            HeaderDateOption(isoDate = dStr, label = label)
        }
    }

    fun sanitizeBacklogAndLegacyState(state: AppStateSnapshot): AppStateSnapshot {
        val cleanedBacklog = state.backlog.filter { b ->
            val t = b.topic.trim().lowercase(Locale.ROOT)
            t != "current chapter" && t != "concepts & problems" && t != "problem solving"
        }
        val cleanedRevisions = state.revisions.map { r ->
            r.copy(
                scheduledDate = normalizeDateStr(r.scheduledDate).ifEmpty { r.scheduledDate.trim() },
                completedDate = normalizeDateStr(r.completedDate).ifEmpty { r.completedDate.trim() },
                understanding = r.understanding.coerceIn(0, 5)
            )
        }
        val cleanedExams = state.exams.map { e ->
            val normDate = normalizeDateStr(e.date).ifEmpty { normalizeWhitespace(e.date) }
            val subjParts = normalizeTopicList(e.subjects)
                .map { normalizeSubjectName(it, state) }
                .filter { it.isNotEmpty() }
            val priority = if (e.priority in ExamReadinessEngine.EXAM_PRIORITY_RANK) e.priority else "High"
            e.copy(
                id = e.id.ifBlank { generateId("ex") },
                name = normalizeWhitespace(e.name),
                date = normDate,
                subjects = if (subjParts.isNotEmpty()) subjParts.distinctBy { it.lowercase(Locale.ROOT) }.joinToString(", ") else "General",
                syllabus = normalizeTopicList(e.syllabus),
                priority = priority
            )
        }
        val cleanedTests = state.tests.map { t ->
            val normDate = normalizeDateStr(t.date).ifEmpty { normalizeWhitespace(t.date) }
            val maxM = if (t.maxMarks.isFinite() && t.maxMarks > 0.0) kotlin.math.round(t.maxMarks * 100.0) / 100.0 else 0.0
            val obtM = if (t.marksObtained.isFinite() && t.marksObtained >= 0.0) kotlin.math.round(t.marksObtained * 100.0) / 100.0 else 0.0
            t.copy(
                id = t.id.ifBlank { generateId("t") },
                name = normalizeWhitespace(t.name),
                subject = normalizeSubjectName(t.subject, state).ifEmpty { "General" },
                date = normDate,
                maxMarks = maxM,
                marksObtained = obtM,
                qAttempted = t.qAttempted.coerceAtLeast(0),
                qCorrect = t.qCorrect.coerceAtLeast(0),
                weakTopics = normalizeTopicList(t.weakTopics).joinToString(", ")
            )
        }
        val cleanedSessions = state.sessions.map { s ->
            val normDate = normalizeDateStr(s.date).ifEmpty { normalizeWhitespace(s.date) }
            s.copy(
                date = normDate,
                type = canonicalizeSessionType(s.type)
            )
        }
        val clampedGoal = if (state.settings.dailyGoalMinutes < 15 || state.settings.dailyGoalMinutes > 1440) {
            270
        } else {
            state.settings.dailyGoalMinutes
        }
        return state.copy(
            settings = state.settings.copy(dailyGoalMinutes = clampedGoal),
            sessions = cleanedSessions,
            backlog = cleanedBacklog,
            revisions = cleanedRevisions,
            exams = cleanedExams,
            tests = cleanedTests
        )
    }
}
