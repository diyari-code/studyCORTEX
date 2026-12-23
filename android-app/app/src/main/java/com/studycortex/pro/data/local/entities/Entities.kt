package com.studycortex.pro.data.local.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.studycortex.pro.domain.model.BacklogItem
import com.studycortex.pro.domain.model.DoubtItem
import com.studycortex.pro.domain.model.ExamItem
import com.studycortex.pro.domain.model.GoalItem
import com.studycortex.pro.domain.model.MistakeEntry
import com.studycortex.pro.domain.model.PlannedSession
import com.studycortex.pro.domain.model.ProblemLog
import com.studycortex.pro.domain.model.RevisionItem
import com.studycortex.pro.domain.model.StudySession
import com.studycortex.pro.domain.model.SyllabusTopic
import com.studycortex.pro.domain.model.TestRecord
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val syllabusJsonCodec = Json { ignoreUnknownKeys = true }

@Entity(
    tableName = "sessions",
    indices = [
        Index(value = ["date"]),
        Index(value = ["subject", "topic"])
    ]
)
data class SessionEntity(
    @PrimaryKey val id: String,
    val date: String,
    val category: String,
    val subject: String,
    val chapter: String,
    val topic: String,
    val type: String,
    val plannedMin: Int,
    val actualMin: Int,
    val understanding: Int,
    val qAttempted: Int,
    val qCorrect: Int,
    val qHints: Int,
    val notes: String
)

@Entity(
    tableName = "planned_sessions",
    indices = [Index(value = ["date"])]
)
data class PlannedSessionEntity(
    @PrimaryKey val id: String,
    val date: String,
    val category: String,
    val subject: String,
    val chapter: String,
    val topic: String,
    val dur: Int,
    val type: String,
    val status: String
)

@Entity(
    tableName = "syllabus",
    indices = [Index(value = ["category", "subject", "topic"])]
)
data class SyllabusTopicEntity(
    @PrimaryKey val id: String,
    val category: String,
    val subject: String,
    val chapter: String,
    val topic: String,
    val status: String,
    val conceptLevel: Double,
    val problemLevel: Int,
    val lastStudied: String
)

@Entity(
    tableName = "problems",
    indices = [
        Index(value = ["date"]),
        Index(value = ["subject", "topic"])
    ]
)
data class ProblemEntity(
    @PrimaryKey val id: String,
    val date: String,
    val source: String,
    val subject: String,
    val topic: String,
    val difficulty: String,
    val result: String,
    val timeTaken: Int
)

@Entity(
    tableName = "revisions",
    indices = [
        Index(value = ["status", "scheduledDate"]),
        Index(value = ["subject", "topic"])
    ]
)
data class RevisionEntity(
    @PrimaryKey val id: String,
    val subject: String,
    val topic: String,
    val stage: String,
    val scheduledDate: String,
    val status: String,
    val completedDate: String,
    val understanding: Int
)

@Entity(
    tableName = "mistakes",
    indices = [Index(value = ["date"])]
)
data class MistakeEntity(
    @PrimaryKey val id: String,
    val date: String,
    val subject: String,
    val topic: String,
    val problem: String,
    val mistakeType: String,
    val wrong: String,
    val correct: String
)

@Entity(
    tableName = "doubts",
    indices = [Index(value = ["status", "priority"])]
)
data class DoubtEntity(
    @PrimaryKey val id: String,
    val date: String,
    val subject: String,
    val topic: String,
    val text: String,
    val priority: String,
    val status: String
)

@Entity(
    tableName = "backlog",
    indices = [Index(value = ["date"])]
)
data class BacklogEntity(
    @PrimaryKey val id: String,
    val date: String,
    val subject: String,
    val topic: String,
    val category: String,
    val chapter: String
)

@Entity(
    tableName = "tests",
    indices = [Index(value = ["date"])]
)
data class TestRecordEntity(
    @PrimaryKey val id: String,
    val name: String,
    val subject: String,
    val date: String,
    val maxMarks: Double,
    val marksObtained: Double,
    val qAttempted: Int,
    val qCorrect: Int,
    val weakTopics: String
)

@Entity(
    tableName = "exams",
    indices = [Index(value = ["date"])]
)
data class ExamEntity(
    @PrimaryKey val id: String,
    val name: String,
    val date: String,
    val subjects: String,
    val syllabusJson: String,
    val priority: String
)

@Entity(
    tableName = "goals",
    indices = [Index(value = ["status"])]
)
data class GoalEntity(
    @PrimaryKey val id: String,
    val target: String,
    val level: String,
    val current: Int,
    val deadline: String,
    val status: String
)

// Domain <-> Entity mappers
fun StudySession.toEntity() = SessionEntity(
    id, date, category, subject, chapter, topic, type,
    plannedMin, actualMin, understanding, qAttempted, qCorrect, qHints, notes
)
fun SessionEntity.toDomain() = StudySession(
    id, date, category, subject, chapter, topic, type,
    plannedMin, actualMin, understanding, qAttempted, qCorrect, qHints, notes
)

fun PlannedSession.toEntity() = PlannedSessionEntity(id, date, category, subject, chapter, topic, dur, type, status)
fun PlannedSessionEntity.toDomain() = PlannedSession(id, date, category, subject, chapter, topic, dur, type, status)

fun SyllabusTopic.toEntity() = SyllabusTopicEntity(id, category, subject, chapter, topic, status, conceptLevel, problemLevel, lastStudied)
fun SyllabusTopicEntity.toDomain() = SyllabusTopic(id, category, subject, chapter, topic, status, conceptLevel, problemLevel, lastStudied)

fun ProblemLog.toEntity() = ProblemEntity(id, date, source, subject, topic, difficulty, result, timeTaken)
fun ProblemEntity.toDomain() = ProblemLog(id, date, source, subject, topic, difficulty, result, timeTaken)

fun RevisionItem.toEntity() = RevisionEntity(id, subject, topic, stage, scheduledDate, status, completedDate, understanding)
fun RevisionEntity.toDomain() = RevisionItem(id, subject, topic, stage, scheduledDate, status, completedDate, understanding)

fun MistakeEntry.toEntity() = MistakeEntity(id, date, subject, topic, problem, mistakeType, wrong, correct)
fun MistakeEntity.toDomain() = MistakeEntry(id, date, subject, topic, problem, mistakeType, wrong, correct)

fun DoubtItem.toEntity() = DoubtEntity(id, date, subject, topic, text, priority, status)
fun DoubtEntity.toDomain() = DoubtItem(id, date, subject, topic, text, priority, status)

fun BacklogItem.toEntity() = BacklogEntity(id, date, subject, topic, category, chapter)
fun BacklogEntity.toDomain() = BacklogItem(id, date, subject, topic, category, chapter)

fun TestRecord.toEntity() = TestRecordEntity(id, name, subject, date, maxMarks, marksObtained, qAttempted, qCorrect, weakTopics)
fun TestRecordEntity.toDomain() = TestRecord(id, name, subject, date, maxMarks, marksObtained, qAttempted, qCorrect, weakTopics)

fun ExamItem.toEntity() = ExamEntity(
    id, name, date, subjects, syllabusJsonCodec.encodeToString(ListSerializer(String.serializer()), syllabus), priority
)
fun ExamEntity.toDomain(): ExamItem {
    val parsedSyllabus = try {
        syllabusJsonCodec.decodeFromString(ListSerializer(String.serializer()), syllabusJson)
    } catch (_: Exception) {
        syllabusJson.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    }
    return ExamItem(id, name, date, subjects, parsedSyllabus, priority)
}

fun GoalItem.toEntity() = GoalEntity(id, target, level, current, deadline, status)
fun GoalEntity.toDomain() = GoalItem(id, target, level, current, deadline, status)
