package com.studycortex.pro.data.backup

import com.studycortex.pro.domain.engine.MasteryEngine
import com.studycortex.pro.domain.engine.NormalizationEngine
import com.studycortex.pro.domain.model.AppSettings
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.BacklogItem
import com.studycortex.pro.domain.model.DoubtItem
import com.studycortex.pro.domain.model.ExamItem
import com.studycortex.pro.domain.model.GoalItem
import com.studycortex.pro.domain.model.MistakeEntry
import com.studycortex.pro.domain.model.MockTest
import com.studycortex.pro.domain.model.MockTestAttempt
import com.studycortex.pro.domain.model.PlannedSession
import com.studycortex.pro.domain.model.ProblemLog
import com.studycortex.pro.domain.model.RevisionItem
import com.studycortex.pro.domain.model.SkippedTodayState
import com.studycortex.pro.domain.model.StudySession
import com.studycortex.pro.domain.model.SyllabusTopic
import com.studycortex.pro.domain.model.TestRecord
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.roundToInt

/**
 * Web v27 compatible JSON encoder & lenient defensive decoder.
 * Handles legacy quirks (numbers serialized as strings, exam.syllabus as string or array,
 * missing optional properties, unpadded dates, duplicate topics).
 */
object BackupJsonCodec {

    private val prettyJson = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(snapshot: AppStateSnapshot): String {
        return prettyJson.encodeToString(AppStateSnapshot.serializer(), snapshot)
    }

    fun decodeLenient(rawJson: String): AppStateSnapshot {
        val root = prettyJson.parseToJsonElement(rawJson)
        require(root is JsonObject) { "Invalid backup file: root JSON must be an object." }

        val hasRecognizedKey = listOf(
            "syllabus", "sessions", "plannedSessions", "exams", "tests",
            "revisions", "problems", "goals", "mistakes", "doubts",
            "backlog", "mockTests", "mockAttempts"
        ).any { root[it] is JsonArray }
        require(hasRecognizedKey) { "Invalid StudyCORTEX backup file: missing data arrays." }

        val settingsObj = root["settings"] as? JsonObject
        val goalMin = settingsObj?.get("dailyGoalMinutes").asInt(270)
        val settings = AppSettings(dailyGoalMinutes = if (goalMin in 15..1440) goalMin else 270)

        val syllabus = root.arrayOf("syllabus").mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            SyllabusTopic(
                id = o["id"].asString().ifBlank { NormalizationEngine.generateId("s") },
                category = o["category"].asString("SCHOOL").ifBlank { "SCHOOL" },
                subject = o["subject"].asString(),
                chapter = o["chapter"].asString("General").ifBlank { "General" },
                topic = o["topic"].asString(),
                status = o["status"].asString("NOT STARTED").ifBlank { "NOT STARTED" },
                conceptLevel = o["conceptLevel"].asDouble(0.0),
                problemLevel = o["problemLevel"].asInt(0),
                lastStudied = NormalizationEngine.normalizeDateStr(o["lastStudied"].asString()).ifEmpty { o["lastStudied"].asString() }
            )
        }

        val sessions = root.arrayOf("sessions").mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            StudySession(
                id = o["id"].asString().ifBlank { NormalizationEngine.generateId("ses") },
                date = NormalizationEngine.normalizeDateStr(o["date"].asString()).ifEmpty { o["date"].asString() },
                category = o["category"].asString("SCHOOL").ifBlank { "SCHOOL" },
                subject = o["subject"].asString(),
                chapter = o["chapter"].asString("General").ifBlank { "General" },
                topic = o["topic"].asString(),
                type = o["type"].asString("New learning").ifBlank { "New learning" },
                plannedMin = o["plannedMin"].asInt(45),
                actualMin = o["actualMin"].asInt(45),
                understanding = o["understanding"].asInt(3).coerceIn(0, 5),
                qAttempted = o["qAttempted"].asInt(0),
                qCorrect = o["qCorrect"].asInt(0),
                qHints = o["qHints"].asInt(0),
                notes = o["notes"].asString()
            )
        }

        val plannedSessions = root.arrayOf("plannedSessions").mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            PlannedSession(
                id = o["id"].asString().ifBlank { NormalizationEngine.generateId("plan") },
                date = NormalizationEngine.normalizeDateStr(o["date"].asString()).ifEmpty { o["date"].asString() },
                category = o["category"].asString("SCHOOL").ifBlank { "SCHOOL" },
                subject = o["subject"].asString(),
                chapter = o["chapter"].asString("General"),
                topic = o["topic"].asString(),
                dur = o["dur"].asInt(45),
                type = o["type"].asString("New learning").ifBlank { "New learning" },
                status = o["status"].asString("PLANNED").ifBlank { "PLANNED" }
            )
        }

        val problems = root.arrayOf("problems").mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            ProblemLog(
                id = o["id"].asString().ifBlank { NormalizationEngine.generateId("p") },
                date = NormalizationEngine.normalizeDateStr(o["date"].asString()).ifEmpty { o["date"].asString() },
                source = o["source"].asString(),
                subject = o["subject"].asString(),
                topic = o["topic"].asString(),
                difficulty = o["difficulty"].asString("Medium").ifBlank { "Medium" },
                result = o["result"].asString("A").ifBlank { "A" },
                timeTaken = o["timeTaken"].asInt(0)
            )
        }

        val revisions = root.arrayOf("revisions").mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            RevisionItem(
                id = o["id"].asString().ifBlank { NormalizationEngine.generateId("rev") },
                subject = o["subject"].asString(),
                topic = o["topic"].asString(),
                stage = o["stage"].asString("R1").ifBlank { "R1" },
                scheduledDate = NormalizationEngine.normalizeDateStr(o["scheduledDate"].asString()).ifEmpty { o["scheduledDate"].asString() },
                status = o["status"].asString("DUE").ifBlank { "DUE" },
                completedDate = NormalizationEngine.normalizeDateStr(o["completedDate"].asString()).ifEmpty { o["completedDate"].asString() },
                understanding = o["understanding"].asInt(0).coerceIn(0, 5)
            )
        }

        val mistakes = root.arrayOf("mistakes").mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            MistakeEntry(
                id = o["id"].asString().ifBlank { NormalizationEngine.generateId("m") },
                date = NormalizationEngine.normalizeDateStr(o["date"].asString()).ifEmpty { o["date"].asString() },
                subject = o["subject"].asString(),
                topic = o["topic"].asString(),
                problem = o["problem"].asString(),
                mistakeType = o["mistakeType"].asString("Conceptual").ifBlank { "Conceptual" },
                wrong = o["wrong"].asString(),
                correct = o["correct"].asString()
            )
        }

        val doubts = root.arrayOf("doubts").mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            DoubtItem(
                id = o["id"].asString().ifBlank { NormalizationEngine.generateId("d") },
                date = NormalizationEngine.normalizeDateStr(o["date"].asString()).ifEmpty { o["date"].asString() },
                subject = o["subject"].asString(),
                topic = o["topic"].asString(),
                text = o["text"].asString(),
                priority = o["priority"].asString("MEDIUM").ifBlank { "MEDIUM" },
                status = o["status"].asString("OPEN").ifBlank { "OPEN" }
            )
        }

        val backlog = root.arrayOf("backlog").mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            BacklogItem(
                id = o["id"].asString().ifBlank { NormalizationEngine.generateId("b") },
                date = NormalizationEngine.normalizeDateStr(o["date"].asString()).ifEmpty { o["date"].asString() },
                subject = o["subject"].asString(),
                topic = o["topic"].asString(),
                category = o["category"].asString(),
                chapter = o["chapter"].asString()
            )
        }

        val tests = root.arrayOf("tests").mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            TestRecord(
                id = o["id"].asString().ifBlank { NormalizationEngine.generateId("t") },
                name = o["name"].asString(),
                subject = o["subject"].asString(),
                date = NormalizationEngine.normalizeDateStr(o["date"].asString()).ifEmpty { o["date"].asString() },
                maxMarks = o["maxMarks"].asDouble(0.0),
                marksObtained = o["marksObtained"].asDouble(0.0),
                qAttempted = o["qAttempted"].asInt(0),
                qCorrect = o["qCorrect"].asInt(0),
                weakTopics = o["weakTopics"].asString()
            )
        }

        val exams = root.arrayOf("exams").mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val sylRaw = o["syllabus"]
            val sylList = when (sylRaw) {
                is JsonArray -> NormalizationEngine.normalizeTopicList(sylRaw.mapNotNull { it.asString().takeIf { s -> s.isNotBlank() } })
                is JsonPrimitive -> NormalizationEngine.normalizeTopicList(sylRaw.contentOrNull)
                else -> emptyList()
            }
            ExamItem(
                id = o["id"].asString().ifBlank { NormalizationEngine.generateId("ex") },
                name = o["name"].asString(),
                date = NormalizationEngine.normalizeDateStr(o["date"].asString()).ifEmpty { o["date"].asString() },
                subjects = o["subjects"].asString("General").ifBlank { "General" },
                syllabus = sylList,
                priority = o["priority"].asString("High").ifBlank { "High" }
            )
        }

        val goals = root.arrayOf("goals").mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            GoalItem(
                id = o["id"].asString().ifBlank { NormalizationEngine.generateId("g") },
                target = o["target"].asString(),
                level = o["level"].asString("WEEKLY").ifBlank { "WEEKLY" },
                current = o["current"].asInt(0).coerceIn(0, 100),
                deadline = NormalizationEngine.normalizeDateStr(o["deadline"].asString()).ifEmpty { o["deadline"].asString() },
                status = o["status"].asString("Active").ifBlank { "Active" }
            )
        }

        val mockTests = root.arrayOf("mockTests").mapNotNull { el ->
            runCatching { prettyJson.decodeFromJsonElement<MockTest>(el) }.getOrNull()
        }

        val mockAttempts = root.arrayOf("mockAttempts").mapNotNull { el ->
            runCatching { prettyJson.decodeFromJsonElement<MockTestAttempt>(el) }.getOrNull()
        }

        val skippedObj = root["skippedToday"] as? JsonObject
        val skippedKeys = (skippedObj?.get("keys") as? JsonArray)?.mapNotNull { it.asString().takeIf { s -> s.isNotBlank() } } ?: emptyList()
        val skipped = SkippedTodayState(
            date = skippedObj?.get("date").asString(),
            keys = skippedKeys
        )

        val sanitized = NormalizationEngine.sanitizeBacklogAndLegacyState(
            AppStateSnapshot(
                settings = settings,
                syllabus = syllabus,
                sessions = sessions,
                plannedSessions = plannedSessions,
                problems = problems,
                revisions = revisions,
                mistakes = mistakes,
                doubts = doubts,
                backlog = backlog,
                tests = tests,
                exams = exams,
                goals = goals,
                mockTests = mockTests,
                mockAttempts = mockAttempts,
                skippedToday = skipped
            )
        )

        val remastered = MasteryEngine.updateAllTopicMastery(
            sanitized.syllabus, sanitized.sessions, sanitized.problems, sanitized.revisions, sanitized.tests
        )
        return sanitized.copy(syllabus = remastered)
    }

    fun mergeSnapshots(current: AppStateSnapshot, imported: AppStateSnapshot): AppStateSnapshot {
        fun <T> mergeById(a: List<T>, b: List<T>, idOf: (T) -> String): List<T> {
            val map = LinkedHashMap<String, T>()
            a.forEach { map[idOf(it)] = it }
            b.forEach { if (!map.containsKey(idOf(it))) map[idOf(it)] = it }
            return map.values.toList()
        }

        val mergedSyllabusMap = LinkedHashMap<String, SyllabusTopic>()
        current.syllabus.forEach { mergedSyllabusMap[NormalizationEngine.makeTopicKey(it.subject, it.topic)] = it }
        imported.syllabus.forEach {
            val key = NormalizationEngine.makeTopicKey(it.subject, it.topic)
            if (!mergedSyllabusMap.containsKey(key)) mergedSyllabusMap[key] = it
        }

        val mergedSessions = mergeById(current.sessions, imported.sessions) { it.id }
        val mergedProblems = mergeById(current.problems, imported.problems) { it.id }
        val mergedRevisions = mergeById(current.revisions, imported.revisions) { it.id }
        val mergedTests = mergeById(current.tests, imported.tests) { it.id }
        val remastered = MasteryEngine.updateAllTopicMastery(
            mergedSyllabusMap.values.toList(), mergedSessions, mergedProblems, mergedRevisions, mergedTests
        )

        return AppStateSnapshot(
            settings = current.settings,
            syllabus = remastered,
            sessions = mergedSessions,
            plannedSessions = mergeById(current.plannedSessions, imported.plannedSessions) { it.id },
            problems = mergedProblems,
            revisions = mergedRevisions,
            mistakes = mergeById(current.mistakes, imported.mistakes) { it.id },
            doubts = mergeById(current.doubts, imported.doubts) { it.id },
            backlog = mergeById(current.backlog, imported.backlog) { it.id },
            tests = mergedTests,
            exams = mergeById(current.exams, imported.exams) { it.id },
            goals = mergeById(current.goals, imported.goals) { it.id },
            mockTests = mergeById(current.mockTests, imported.mockTests) { it.id },
            mockAttempts = mergeById(current.mockAttempts, imported.mockAttempts) { it.id },
            skippedToday = current.skippedToday
        )
    }

    private fun JsonObject.arrayOf(key: String): List<JsonElement> {
        return (this[key] as? JsonArray)?.toList() ?: emptyList()
    }

    private fun JsonElement?.asString(default: String = ""): String {
        val prim = this as? JsonPrimitive ?: return default
        return prim.contentOrNull?.trim() ?: default
    }

    private fun JsonElement?.asDouble(default: Double = 0.0): Double {
        val prim = this as? JsonPrimitive ?: return default
        prim.doubleOrNull?.let { if (it.isFinite()) return it }
        val cleaned = prim.contentOrNull?.replace("%", "")?.trim() ?: return default
        val parsed = cleaned.toDoubleOrNull() ?: return default
        return if (parsed.isFinite()) parsed else default
    }

    private fun JsonElement?.asInt(default: Int = 0): Int {
        val prim = this as? JsonPrimitive ?: return default
        prim.intOrNull?.let { return it }
        prim.doubleOrNull?.let { if (it.isFinite()) return it.roundToInt() }
        val cleaned = prim.contentOrNull?.replace("%", "")?.trim() ?: return default
        return cleaned.toIntOrNull() ?: cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }?.roundToInt() ?: default
    }
}
