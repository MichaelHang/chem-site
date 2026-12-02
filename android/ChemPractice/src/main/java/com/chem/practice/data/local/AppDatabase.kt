package com.chem.practice.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        AnswerRecordEntity::class,
        PointEntryEntity::class,
        LevelStateEntity::class,
        TimedResultEntity::class,
        DeletedQuestionEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun answerRecordDao(): AnswerRecordDao
    abstract fun pointEntryDao(): PointEntryDao
    abstract fun levelStateDao(): LevelStateDao
    abstract fun timedResultDao(): TimedResultDao
    abstract fun deletedQuestionDao(): DeletedQuestionDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "chem-practice.db",
            ).build().also { INSTANCE = it }
        }
    }
}
