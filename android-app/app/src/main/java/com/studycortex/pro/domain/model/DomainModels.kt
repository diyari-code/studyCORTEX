package com.studycortex.pro.domain.model

import com.studycortex.pro.domain.engine.NormalizationEngine
import kotlinx.serialization.Serializable

enum class ResetMode {
    NONE,
    SESSION,
    PROBLEM,
    REVISION,
    FULL
}

@Serializable
data class AppSettings(
    val dailyGoalMinutes: Int = 270
)

@Serializable
data class SkippedTodayState(
    val date: String = "",
    val keys: List<String> = emptyList()
)

@Serializable
data class StudySession(
    val id: String,
    val date: String,
    val category: String = "SCHOOL",
    val subject: String,
    val chapter: String = "General",
    val topic: String,
    val type: String = "New learning",
    val plannedMin: Int = 45,
    val actualMin: Int = 45,
    val understanding: Int = 3,
    val qAttempted: Int = 0,
    val qCorrect: Int = 0,
    val qHints: Int = 0,
    val notes: String = ""
)

@Serializable
data class PlannedSession(
    val id: String,
    val date: String,
    val category: String = "SCHOOL",
    val subject: String,
    val chapter: String = "General",
    val topic: String,
    val dur: Int = 45,
    val type: String = "New learning",
    val status: String = "PLANNED"
)

@Serializable
data class SyllabusTopic(
    val id: String,
    val category: String = "SCHOOL",
    val subject: String,
    val chapter: String = "General",
    val topic: String,
    val status: String = "NOT STARTED",
    val conceptLevel: Double = 0.0,
    val problemLevel: Int = 0,
    val lastStudied: String = ""
)

@Serializable
data class ProblemLog(
    val id: String,
    val date: String,
    val source: String,
    val subject: String,
    val topic: String,
    val difficulty: String = "Medium",
    val result: String = "A",
    val timeTaken: Int = 5
)

@Serializable
data class RevisionItem(
    val id: String,
    val subject: String,
    val topic: String,
    val stage: String = "R1",
    val scheduledDate: String,
    val status: String = "DUE",
    val completedDate: String = "",
    val understanding: Int = 0
)

@Serializable
data class MistakeEntry(
    val id: String,
    val date: String,
    val subject: String,
    val topic: String,
    val problem: String,
    val mistakeType: String = "Conceptual",
    val wrong: String = "",
    val correct: String = ""
)

@Serializable
data class DoubtItem(
    val id: String,
    val date: String,
    val subject: String,
    val topic: String,
    val text: String,
    val priority: String = "MEDIUM",
    val status: String = "OPEN"
)

@Serializable
data class BacklogItem(
    val id: String,
    val date: String,
    val subject: String,
    val topic: String,
    val category: String = "",
    val chapter: String = ""
)

@Serializable
data class TestRecord(
    val id: String,
    val name: String,
    val subject: String,
    val date: String,
    val maxMarks: Double = 40.0,
    val marksObtained: Double = 0.0,
    val qAttempted: Int = 0,
    val qCorrect: Int = 0,
    val weakTopics: String = ""
)

@Serializable
data class ExamItem(
    val id: String,
    val name: String,
    val date: String,
    val subjects: String = "General",
    val syllabus: List<String> = emptyList(),
    val priority: String = "High"
)

@Serializable
data class GoalItem(
    val id: String,
    val target: String,
    val level: String = "WEEKLY",
    val current: Int = 0,
    val deadline: String = "",
    val status: String = "Active"
)

@Serializable
data class ActiveStudySessionState(
    val subj: String,
    val topic: String,
    val chapter: String = "General",
    val category: String = "SCHOOL",
    val plannedMin: Int = 45,
    val type: String = "New learning",
    val planId: String? = null,
    val backlogId: String? = null,
    val startWallMs: Long = 0L,
    val lastResumeWallMs: Long = 0L,
    val lastResumeElapsedRealtimeMs: Long = 0L,
    val bootId: Int = -1,
    val accumulatedSeconds: Long = 0L,
    val isPaused: Boolean = false
) {
    /**
     * Computes live elapsed seconds using monotonic elapsedRealtime within the same boot,
     * falling back safely to wall-clock time across reboots. Auto-clamps runaway timers (>12h).
     */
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
        return (accumulatedSeconds + deltaSec).coerceIn(0L, MAX_ACTIVE_SECONDS)
    }

    fun matchesTask(
        taskSubj: String,
        taskTopic: String,
        taskPlanId: String? = null,
        taskBacklogId: String? = null
    ): Boolean {
        if (taskPlanId != null && planId != null) return planId == taskPlanId
        if (taskBacklogId != null && backlogId != null) return backlogId == taskBacklogId
        return NormalizationEngine.makeTopicKey(subj, topic) ==
            NormalizationEngine.makeTopicKey(taskSubj, taskTopic)
    }

    companion object {
        const val MAX_ACTIVE_SECONDS = 12L * 3600L
    }
}

@Serializable
data class AppStateSnapshot(
    val settings: AppSettings = AppSettings(),
    val syllabus: List<SyllabusTopic> = emptyList(),
    val sessions: List<StudySession> = emptyList(),
    val plannedSessions: List<PlannedSession> = emptyList(),
    val problems: List<ProblemLog> = emptyList(),
    val revisions: List<RevisionItem> = emptyList(),
    val mistakes: List<MistakeEntry> = emptyList(),
    val doubts: List<DoubtItem> = emptyList(),
    val backlog: List<BacklogItem> = emptyList(),
    val tests: List<TestRecord> = emptyList(),
    val exams: List<ExamItem> = emptyList(),
    val goals: List<GoalItem> = emptyList(),
    val mockTests: List<MockTest> = emptyList(),
    val mockAttempts: List<MockTestAttempt> = emptyList(),
    val skippedToday: SkippedTodayState = SkippedTodayState()
)
