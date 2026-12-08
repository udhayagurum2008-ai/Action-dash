package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        AppSessionEntity::class,
        DailySummaryEntity::class,
        NotificationLogEntity::class,
        FocusRuleEntity::class,
        AppPreferenceEntity::class,
        IntentionPassEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class PulseZeroDatabase : RoomDatabase() {
    abstract fun appSessionDao(): AppSessionDao
    abstract fun dailySummaryDao(): DailySummaryDao
    abstract fun notificationLogDao(): NotificationLogDao
    abstract fun focusRuleDao(): FocusRuleDao
    abstract fun appPreferenceDao(): AppPreferenceDao
    abstract fun intentionPassDao(): IntentionPassDao

    companion object {
        @Volatile
        private var INSTANCE: PulseZeroDatabase? = null

        fun getInstance(context: Context): PulseZeroDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PulseZeroDatabase::class.java,
                    "pulsezero_archive.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
