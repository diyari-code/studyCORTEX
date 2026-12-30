package com.studycortex.pro.data.local.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.studycortex.pro.domain.model.MockQuestion
import com.studycortex.pro.domain.model.MockQuestionResponse
import com.studycortex.pro.domain.model.MockTest
import com.studycortex.pro.domain.model.MockTestAttempt
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val mockEntityJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

@Entity(
    tableName = "mock_tests",
    indices = [Index(value = ["createdDate"])]
)
data class MockTestEntity(
    @PrimaryKey val id: String,
    val title: String,
    val subject: String,
    val category: String,
    val createdDate: String,
    val durationMin: Int,
    val positiveMarks: Double,
    val negativeMarks: Double,
    val instructions: String,
    val questionsJson: String
)

@Entity(
    tableName = "mock_test_attempts",
    indices = [
        Index(value = ["mockTestId"]),
        Index(value = ["date", "timestampMs"])
    ]
)
data class MockTestAttemptEntity(
    @PrimaryKey val id: String,
    val mockTestId: String,
    val testTitle: String,
    val subject: String,
    val date: String,
    val timestampMs: Long,
    val mode: String,
    val defaultPositiveMarks: Double,
    val defaultNegativeMarks: Double,
    val totalQuestions: Int,
    val attemptedCount: Int,
    val correctCount: Int,
    val partialCount: Int,
    val wrongCount: Int,
    val skippedCount: Int,
    val maxMarks: Double,
    val marksObtained: Double,
    val durationTakenSec: Int,
    val weakTopicsJson: String,
    val questionsSnapshotJson: String,
    val responsesJson: String,
    val syncedToTests: Boolean,
    val syncedMistakeQIdsJson: String
)

fun MockTest.toEntity(): MockTestEntity = MockTestEntity(
    id = id,
    title = title,
    subject = subject,
    category = category,
    createdDate = createdDate,
    durationMin = durationMin,
    positiveMarks = positiveMarks,
    negativeMarks = negativeMarks,
    instructions = instructions,
    questionsJson = mockEntityJson.encodeToString(
        ListSerializer(MockQuestion.serializer()),
        questions
    )
)

fun MockTestEntity.toDomain(): MockTest {
    val parsedQuestions = try {
        mockEntityJson.decodeFromString(ListSerializer(MockQuestion.serializer()), questionsJson)
    } catch (_: Exception) {
        emptyList()
    }
    return MockTest(
        id = id,
        title = title,
        subject = subject,
        category = category,
        createdDate = createdDate,
        durationMin = durationMin,
        positiveMarks = positiveMarks,
        negativeMarks = negativeMarks,
        instructions = instructions,
        questions = parsedQuestions
    )
}

fun MockTestAttempt.toEntity(): MockTestAttemptEntity = MockTestAttemptEntity(
    id = id,
    mockTestId = mockTestId,
    testTitle = testTitle,
    subject = subject,
    date = date,
    timestampMs = timestampMs,
    mode = mode,
    defaultPositiveMarks = defaultPositiveMarks,
    defaultNegativeMarks = defaultNegativeMarks,
    totalQuestions = totalQuestions,
    attemptedCount = attemptedCount,
    correctCount = correctCount,
    partialCount = partialCount,
    wrongCount = wrongCount,
    skippedCount = skippedCount,
    maxMarks = maxMarks,
    marksObtained = marksObtained,
    durationTakenSec = durationTakenSec,
    weakTopicsJson = mockEntityJson.encodeToString(ListSerializer(String.serializer()), weakTopics),
    questionsSnapshotJson = mockEntityJson.encodeToString(ListSerializer(MockQuestion.serializer()), questionsSnapshot),
    responsesJson = mockEntityJson.encodeToString(
        MapSerializer(String.serializer(), MockQuestionResponse.serializer()),
        responses
    ),
    syncedToTests = syncedToTests,
    syncedMistakeQIdsJson = mockEntityJson.encodeToString(ListSerializer(String.serializer()), syncedMistakeQIds)
)

fun MockTestAttemptEntity.toDomain(): MockTestAttempt {
    val parsedWeak = try {
        mockEntityJson.decodeFromString(ListSerializer(String.serializer()), weakTopicsJson)
    } catch (_: Exception) {
        emptyList()
    }
    val parsedQs = try {
        mockEntityJson.decodeFromString(ListSerializer(MockQuestion.serializer()), questionsSnapshotJson)
    } catch (_: Exception) {
        emptyList()
    }
    val parsedResps = try {
        mockEntityJson.decodeFromString(
            MapSerializer(String.serializer(), MockQuestionResponse.serializer()),
            responsesJson
        )
    } catch (_: Exception) {
        emptyMap()
    }
    val parsedMistakeIds = try {
        mockEntityJson.decodeFromString(ListSerializer(String.serializer()), syncedMistakeQIdsJson)
    } catch (_: Exception) {
        emptyList()
    }
    return MockTestAttempt(
        id = id,
        mockTestId = mockTestId,
        testTitle = testTitle,
        subject = subject,
        date = date,
        timestampMs = timestampMs,
        mode = mode,
        defaultPositiveMarks = defaultPositiveMarks,
        defaultNegativeMarks = defaultNegativeMarks,
        totalQuestions = totalQuestions,
        attemptedCount = attemptedCount,
        correctCount = correctCount,
        partialCount = partialCount,
        wrongCount = wrongCount,
        skippedCount = skippedCount,
        maxMarks = maxMarks,
        marksObtained = marksObtained,
        durationTakenSec = durationTakenSec,
        weakTopics = parsedWeak,
        questionsSnapshot = parsedQs,
        responses = parsedResps,
        syncedToTests = syncedToTests,
        syncedMistakeQIds = parsedMistakeIds
    )
}
