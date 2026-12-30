package com.studycortex.pro.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.studycortex.pro.data.local.entities.MockTestAttemptEntity
import com.studycortex.pro.data.local.entities.MockTestEntity

/**
 * Isolated Room database (version = 1) for Mock Tests & Attempts so the core
 * study_cortex.db (version = 1) never undergoes schema changes across updates.
 */
@Database(
    entities = [
        MockTestEntity::class,
        MockTestAttemptEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MockTestDatabase : RoomDatabase() {
    abstract fun mockDao(): MockTestDao

    companion object {
        const val DB_NAME = "study_cortex_mocks.db"

        @Volatile
        private var INSTANCE: MockTestDatabase? = null

        fun getInstance(context: Context): MockTestDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MockTestDatabase::class.java,
                    DB_NAME
                ).build().also { INSTANCE = it }
            }
        }
    }
}
