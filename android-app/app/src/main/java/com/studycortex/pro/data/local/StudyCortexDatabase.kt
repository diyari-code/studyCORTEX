package com.studycortex.pro.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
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

@Database(
    entities = [
        SessionEntity::class,
        PlannedSessionEntity::class,
        SyllabusTopicEntity::class,
        ProblemEntity::class,
        RevisionEntity::class,
        MistakeEntity::class,
        DoubtEntity::class,
        BacklogEntity::class,
        TestRecordEntity::class,
        ExamEntity::class,
        GoalEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class StudyCortexDatabase : RoomDatabase() {
    abstract fun dao(): StudyCortexDao

    companion object {
        const val DB_NAME = "study_cortex.db"

        @Volatile
        private var INSTANCE: StudyCortexDatabase? = null

        fun getInstance(context: Context): StudyCortexDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StudyCortexDatabase::class.java,
                    DB_NAME
                ).build().also { INSTANCE = it }
            }
        }
    }
}
