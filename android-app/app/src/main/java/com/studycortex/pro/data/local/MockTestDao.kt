package com.studycortex.pro.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.studycortex.pro.data.local.entities.MockTestAttemptEntity
import com.studycortex.pro.data.local.entities.MockTestEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MockTestDao {
    @Query("SELECT * FROM mock_tests ORDER BY createdDate DESC, id DESC")
    fun observeMockTests(): Flow<List<MockTestEntity>>

    @Query("SELECT * FROM mock_test_attempts ORDER BY timestampMs DESC, date DESC, id DESC")
    fun observeMockAttempts(): Flow<List<MockTestAttemptEntity>>

    @Query("SELECT * FROM mock_tests ORDER BY createdDate DESC, id DESC")
    suspend fun getAllMockTests(): List<MockTestEntity>

    @Query("SELECT * FROM mock_test_attempts ORDER BY timestampMs DESC, date DESC, id DESC")
    suspend fun getAllMockAttempts(): List<MockTestAttemptEntity>

    @Query("SELECT * FROM mock_tests WHERE id = :id LIMIT 1")
    suspend fun getMockTestById(id: String): MockTestEntity?

    @Query("SELECT * FROM mock_test_attempts WHERE id = :id LIMIT 1")
    suspend fun getMockAttemptById(id: String): MockTestAttemptEntity?

    @Upsert
    suspend fun upsertMockTest(item: MockTestEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMockTests(items: List<MockTestEntity>)

    @Upsert
    suspend fun upsertMockAttempt(item: MockTestAttemptEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMockAttempts(items: List<MockTestAttemptEntity>)

    @Query("DELETE FROM mock_tests WHERE id = :id")
    suspend fun deleteMockTestById(id: String)

    @Query("DELETE FROM mock_test_attempts WHERE id = :id")
    suspend fun deleteMockAttemptById(id: String)

    @Query("DELETE FROM mock_tests")
    suspend fun clearMockTests()

    @Query("DELETE FROM mock_test_attempts")
    suspend fun clearMockAttempts()

    @Query("SELECT (SELECT COUNT(*) FROM mock_tests) + (SELECT COUNT(*) FROM mock_test_attempts)")
    suspend fun getTotalMockRecordCount(): Int
}
