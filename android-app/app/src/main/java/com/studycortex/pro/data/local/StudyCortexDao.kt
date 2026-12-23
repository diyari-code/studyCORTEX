package com.studycortex.pro.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.studycortex.pro.data.local.entities.BacklogEntity
import com.studycortex.pro.data.local.entities.DoubtEntity
import com.studycortex.pro.data.local.entities.ExamEntity
import com.studycortex.pro.data.local.entities.GoalEntity
import com.studycortex.pro.data.local.entities.MistakeEntity
import com.studycortex.pro.data.local.entities.PlannedSessionEntity
import com.studycortex.pro.data.local.entities.ProblemEntity
import com.studycortex.pro.data.local.entities.RevisionEntity
import com.studycortex.pro.data.local.entities.SessionEntity
import com.studycortex.pro.data.local.entities.SyllabusTopicEntity
import com.studycortex.pro.data.local.entities.TestRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StudyCortexDao {
    // Reactive Flows
    @Query("SELECT * FROM sessions ORDER BY date DESC, id DESC")
    fun observeSessions(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM planned_sessions ORDER BY date ASC, id DESC")
    fun observePlannedSessions(): Flow<List<PlannedSessionEntity>>

    @Query("SELECT * FROM syllabus ORDER BY subject ASC, chapter ASC, topic ASC")
    fun observeSyllabus(): Flow<List<SyllabusTopicEntity>>

    @Query("SELECT * FROM problems ORDER BY date DESC, id DESC")
    fun observeProblems(): Flow<List<ProblemEntity>>

    @Query("SELECT * FROM revisions ORDER BY scheduledDate ASC, id DESC")
    fun observeRevisions(): Flow<List<RevisionEntity>>

    @Query("SELECT * FROM mistakes ORDER BY date DESC, id DESC")
    fun observeMistakes(): Flow<List<MistakeEntity>>

    @Query("SELECT * FROM doubts ORDER BY date DESC, id DESC")
    fun observeDoubts(): Flow<List<DoubtEntity>>

    @Query("SELECT * FROM backlog ORDER BY date DESC, id DESC")
    fun observeBacklog(): Flow<List<BacklogEntity>>

    @Query("SELECT * FROM tests ORDER BY date DESC, id DESC")
    fun observeTests(): Flow<List<TestRecordEntity>>

    @Query("SELECT * FROM exams ORDER BY date ASC, id ASC")
    fun observeExams(): Flow<List<ExamEntity>>

    @Query("SELECT * FROM goals ORDER BY deadline ASC, id DESC")
    fun observeGoals(): Flow<List<GoalEntity>>

    // Direct Snapshot Getters
    @Query("SELECT * FROM sessions ORDER BY date DESC, id DESC")
    suspend fun getAllSessions(): List<SessionEntity>

    @Query("SELECT * FROM planned_sessions ORDER BY date ASC, id DESC")
    suspend fun getAllPlannedSessions(): List<PlannedSessionEntity>

    @Query("SELECT * FROM syllabus")
    suspend fun getAllSyllabus(): List<SyllabusTopicEntity>

    @Query("SELECT * FROM problems ORDER BY date DESC, id DESC")
    suspend fun getAllProblems(): List<ProblemEntity>

    @Query("SELECT * FROM revisions ORDER BY scheduledDate ASC, id DESC")
    suspend fun getAllRevisions(): List<RevisionEntity>

    @Query("SELECT * FROM mistakes ORDER BY date DESC, id DESC")
    suspend fun getAllMistakes(): List<MistakeEntity>

    @Query("SELECT * FROM doubts ORDER BY date DESC, id DESC")
    suspend fun getAllDoubts(): List<DoubtEntity>

    @Query("SELECT * FROM backlog ORDER BY date DESC, id DESC")
    suspend fun getAllBacklog(): List<BacklogEntity>

    @Query("SELECT * FROM tests ORDER BY date DESC, id DESC")
    suspend fun getAllTests(): List<TestRecordEntity>

    @Query("SELECT * FROM exams ORDER BY date ASC, id ASC")
    suspend fun getAllExams(): List<ExamEntity>

    @Query("SELECT * FROM goals ORDER BY deadline ASC, id DESC")
    suspend fun getAllGoals(): List<GoalEntity>

    @Query("SELECT * FROM sessions WHERE id = :id LIMIT 1")
    suspend fun getSessionById(id: String): SessionEntity?

    @Query("SELECT * FROM tests WHERE id = :id LIMIT 1")
    suspend fun getTestById(id: String): TestRecordEntity?

    @Query("SELECT * FROM problems WHERE id = :id LIMIT 1")
    suspend fun getProblemById(id: String): ProblemEntity?

    @Query("SELECT * FROM revisions WHERE id = :id LIMIT 1")
    suspend fun getRevisionById(id: String): RevisionEntity?

    @Query("SELECT * FROM planned_sessions WHERE id = :id LIMIT 1")
    suspend fun getPlannedSessionById(id: String): PlannedSessionEntity?

    @Query("SELECT * FROM backlog WHERE id = :id LIMIT 1")
    suspend fun getBacklogById(id: String): BacklogEntity?

    @Query("SELECT * FROM syllabus WHERE id = :id LIMIT 1")
    suspend fun getSyllabusById(id: String): SyllabusTopicEntity?

    @Query("SELECT * FROM exams WHERE id = :id LIMIT 1")
    suspend fun getExamById(id: String): ExamEntity?

    // Upserts & Inserts
    @Upsert suspend fun upsertSession(item: SessionEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertSessions(items: List<SessionEntity>)

    @Upsert suspend fun upsertPlannedSession(item: PlannedSessionEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertPlannedSessions(items: List<PlannedSessionEntity>)

    @Upsert suspend fun upsertSyllabus(item: SyllabusTopicEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertSyllabusList(items: List<SyllabusTopicEntity>)

    @Upsert suspend fun upsertProblem(item: ProblemEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertProblems(items: List<ProblemEntity>)

    @Upsert suspend fun upsertRevision(item: RevisionEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertRevisions(items: List<RevisionEntity>)

    @Upsert suspend fun upsertMistake(item: MistakeEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertMistakes(items: List<MistakeEntity>)

    @Upsert suspend fun upsertDoubt(item: DoubtEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertDoubts(items: List<DoubtEntity>)

    @Upsert suspend fun upsertBacklog(item: BacklogEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertBacklogList(items: List<BacklogEntity>)

    @Upsert suspend fun upsertTest(item: TestRecordEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertTests(items: List<TestRecordEntity>)

    @Upsert suspend fun upsertExam(item: ExamEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertExams(items: List<ExamEntity>)

    @Upsert suspend fun upsertGoal(item: GoalEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertGoals(items: List<GoalEntity>)

    // Deletes
    @Query("DELETE FROM sessions WHERE id = :id") suspend fun deleteSessionById(id: String)
    @Query("DELETE FROM planned_sessions WHERE id = :id") suspend fun deletePlannedSessionById(id: String)
    @Query("DELETE FROM syllabus WHERE id = :id") suspend fun deleteSyllabusById(id: String)
    @Query("DELETE FROM problems WHERE id = :id") suspend fun deleteProblemById(id: String)
    @Query("DELETE FROM revisions WHERE id = :id") suspend fun deleteRevisionById(id: String)
    @Query("DELETE FROM mistakes WHERE id = :id") suspend fun deleteMistakeById(id: String)
    @Query("DELETE FROM doubts WHERE id = :id") suspend fun deleteDoubtById(id: String)
    @Query("DELETE FROM backlog WHERE id = :id") suspend fun deleteBacklogById(id: String)
    @Query("DELETE FROM tests WHERE id = :id") suspend fun deleteTestById(id: String)
    @Query("DELETE FROM exams WHERE id = :id") suspend fun deleteExamById(id: String)
    @Query("DELETE FROM goals WHERE id = :id") suspend fun deleteGoalById(id: String)

    // Clear Helpers (for atomic Replace / Reset / Rollover)
    @Query("DELETE FROM sessions") suspend fun clearSessions()
    @Query("DELETE FROM planned_sessions") suspend fun clearPlannedSessions()
    @Query("DELETE FROM syllabus") suspend fun clearSyllabus()
    @Query("DELETE FROM problems") suspend fun clearProblems()
    @Query("DELETE FROM revisions") suspend fun clearRevisions()
    @Query("DELETE FROM mistakes") suspend fun clearMistakes()
    @Query("DELETE FROM doubts") suspend fun clearDoubts()
    @Query("DELETE FROM backlog") suspend fun clearBacklog()
    @Query("DELETE FROM tests") suspend fun clearTests()
    @Query("DELETE FROM exams") suspend fun clearExams()
    @Query("DELETE FROM goals") suspend fun clearGoals()

    @Query(
        "SELECT (SELECT COUNT(*) FROM sessions) + " +
            "(SELECT COUNT(*) FROM planned_sessions) + " +
            "(SELECT COUNT(*) FROM syllabus) + " +
            "(SELECT COUNT(*) FROM exams) + " +
            "(SELECT COUNT(*) FROM tests) + " +
            "(SELECT COUNT(*) FROM revisions) + " +
            "(SELECT COUNT(*) FROM problems) + " +
            "(SELECT COUNT(*) FROM goals) + " +
            "(SELECT COUNT(*) FROM doubts) + " +
            "(SELECT COUNT(*) FROM mistakes) + " +
            "(SELECT COUNT(*) FROM backlog)"
    )
    suspend fun getTotalRecordCount(): Int
}
