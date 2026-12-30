package com.studycortex.pro.domain.model

import kotlinx.serialization.Serializable

object MockQuestionTypes {
    const val SCQ = "SCQ"
    const val MSQ = "MSQ"
    const val NUMERICAL = "NUMERICAL"

    fun labelOf(type: String): String = when (type.uppercase()) {
        MSQ -> "MULTIPLE CORRECT"
        NUMERICAL -> "NUMERICAL"
        else -> "SINGLE CORRECT"
    }

    fun shortBadgeOf(type: String): String = when (type.uppercase()) {
        MSQ -> "MSQ"
        NUMERICAL -> "NUM"
        else -> "SCQ"
    }
}

object MockRunModes {
    const val EXAM = "EXAM"
    const val PRACTICE = "PRACTICE"
}

@Serializable
data class MockQuestion(
    val id: String,
    val type: String = MockQuestionTypes.SCQ, // "SCQ", "MSQ", "NUMERICAL"
    val question: String,
    val options: List<String> = emptyList(),
    val correctOptions: List<Int> = emptyList(), // 0-based indices for SCQ & MSQ
    val numericalAnswer: Double? = null,
    val numericalAnswerText: String = "",
    val numericalMin: Double? = null,
    val numericalMax: Double? = null,
    val tolerance: Double = 0.01,
    val subject: String = "",
    val topic: String = "General",
    val difficulty: String = "Medium",
    val positiveMarks: Double? = null,
    val negativeMarks: Double? = null,
    val partialMarking: Boolean = false,
    val explanation: String = ""
) {
    fun effectivePositiveMarks(testDefault: Double): Double =
        (positiveMarks ?: testDefault).coerceAtLeast(0.0)

    fun effectiveNegativeMarks(testDefault: Double): Double =
        kotlin.math.abs(negativeMarks ?: testDefault)
}

@Serializable
data class MockTest(
    val id: String,
    val title: String,
    val subject: String = "General",
    val category: String = "FOUNDATION",
    val createdDate: String,
    val durationMin: Int = 30,
    val positiveMarks: Double = 4.0,
    val negativeMarks: Double = 1.0,
    val instructions: String = "",
    val questions: List<MockQuestion> = emptyList()
) {
    val totalMaxMarks: Double
        get() = questions.sumOf { it.effectivePositiveMarks(positiveMarks) }

    val scqCount: Int
        get() = questions.count { it.type.equals(MockQuestionTypes.SCQ, ignoreCase = true) }

    val msqCount: Int
        get() = questions.count { it.type.equals(MockQuestionTypes.MSQ, ignoreCase = true) }

    val numericalCount: Int
        get() = questions.count { it.type.equals(MockQuestionTypes.NUMERICAL, ignoreCase = true) }
}

@Serializable
data class MockQuestionResponse(
    val questionId: String,
    val selectedOptions: List<Int> = emptyList(),
    val numericalInput: String = "",
    val markedForReview: Boolean = false,
    val practiceChecked: Boolean = false,
    val timeSpentSec: Int = 0
) {
    fun hasAnswer(questionType: String): Boolean {
        return if (questionType.equals(MockQuestionTypes.NUMERICAL, ignoreCase = true)) {
            val trimmed = numericalInput.trim()
            trimmed.isNotEmpty() && trimmed != "-" && trimmed != "." && trimmed != "-."
        } else {
            selectedOptions.isNotEmpty()
        }
    }
}

@Serializable
data class ActiveMockSessionState(
    val sessionId: String,
    val mockTestId: String,
    val titleSnapshot: String,
    val subjectSnapshot: String,
    val categorySnapshot: String = "FOUNDATION",
    val mode: String = MockRunModes.EXAM, // "EXAM" or "PRACTICE"
    val durationSec: Long = 1800L,
    val defaultPositiveMarks: Double = 4.0,
    val defaultNegativeMarks: Double = 1.0,
    val isSubsetRetry: Boolean = false,
    val questionsSnapshot: List<MockQuestion> = emptyList(),
    val responses: Map<String, MockQuestionResponse> = emptyMap(),
    val currentIndex: Int = 0,
    val startWallMs: Long = 0L,
    val lastResumeWallMs: Long = 0L,
    val lastResumeElapsedRealtimeMs: Long = 0L,
    val bootId: Int = -1,
    val accumulatedSeconds: Long = 0L,
    val isPaused: Boolean = false
) {
    fun computeElapsedSeconds(
        nowWallMs: Long,
        nowElapsedRealtimeMs: Long,
        currentBootId: Int
    ): Long {
        if (isPaused) return accumulatedSeconds.coerceAtLeast(0L)
        val deltaSec = if (bootId >= 0 && bootId == currentBootId && lastResumeElapsedRealtimeMs > 0L) {
            ((nowElapsedRealtimeMs - lastResumeElapsedRealtimeMs) / 1000L).coerceAtLeast(0L)
        } else if (lastResumeWallMs > 0L) {
            ((nowWallMs - lastResumeWallMs) / 1000L).coerceAtLeast(0L)
        } else {
            0L
        }
        return (accumulatedSeconds + deltaSec).coerceIn(0L, MAX_ACTIVE_MOCK_SECONDS)
    }

    fun computeRemainingSeconds(
        nowWallMs: Long,
        nowElapsedRealtimeMs: Long,
        currentBootId: Int
    ): Long {
        val elapsed = computeElapsedSeconds(nowWallMs, nowElapsedRealtimeMs, currentBootId)
        return (durationSec.coerceAtLeast(60L) - elapsed).coerceAtLeast(0L)
    }

    val answeredCount: Int
        get() = questionsSnapshot.count { q -> responses[q.id]?.hasAnswer(q.type) == true }

    val markedCount: Int
        get() = questionsSnapshot.count { q -> responses[q.id]?.markedForReview == true }

    companion object {
        const val MAX_ACTIVE_MOCK_SECONDS = 24L * 3600L
    }
}

@Serializable
data class MockTestAttempt(
    val id: String,
    val mockTestId: String,
    val testTitle: String,
    val subject: String,
    val date: String,
    val timestampMs: Long = 0L,
    val mode: String = MockRunModes.EXAM,
    val defaultPositiveMarks: Double = 4.0,
    val defaultNegativeMarks: Double = 1.0,
    val totalQuestions: Int,
    val attemptedCount: Int,
    val correctCount: Int,
    val partialCount: Int = 0,
    val wrongCount: Int,
    val skippedCount: Int,
    val maxMarks: Double,
    val marksObtained: Double,
    val durationTakenSec: Int,
    val weakTopics: List<String> = emptyList(),
    val questionsSnapshot: List<MockQuestion> = emptyList(),
    val responses: Map<String, MockQuestionResponse> = emptyMap(),
    val syncedToTests: Boolean = false,
    val syncedMistakeQIds: List<String> = emptyList()
)
