package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AppSessionDao {
    @Query("SELECT * FROM app_sessions WHERE dayKey = :dayKey ORDER BY startTimeMs ASC")
    fun observeSessionsForDay(dayKey: String): Flow<List<AppSessionEntity>>

    @Query("SELECT * FROM app_sessions WHERE dayKey = :dayKey ORDER BY startTimeMs ASC")
    suspend fun getSessionsForDay(dayKey: String): List<AppSessionEntity>

    @Query("SELECT * FROM app_sessions WHERE packageName = :packageName AND dayKey >= :fromDayKey ORDER BY startTimeMs DESC")
    fun observeSessionsForPackage(packageName: String, fromDayKey: String): Flow<List<AppSessionEntity>>

    @Query("SELECT * FROM app_sessions WHERE dayKey >= :fromDayKey ORDER BY startTimeMs DESC")
    fun observeSessionsSince(fromDayKey: String): Flow<List<AppSessionEntity>>

    @Query("SELECT * FROM app_sessions ORDER BY startTimeMs ASC")
    suspend fun getAllSessions(): List<AppSessionEntity>

    @Query("DELETE FROM app_sessions WHERE dayKey = :dayKey")
    suspend fun deleteSessionsForDay(dayKey: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessions(sessions: List<AppSessionEntity>)

    @Transaction
    suspend fun replaceSessionsForDay(dayKey: String, sessions: List<AppSessionEntity>) {
        deleteSessionsForDay(dayKey)
        if (sessions.isNotEmpty()) {
            insertSessions(sessions)
        }
    }

    @Query("SELECT MIN(dayKey) FROM app_sessions")
    fun observeEarliestDayKey(): Flow<String?>
}

@Dao
interface DailySummaryDao {
    @Query("SELECT * FROM daily_summaries WHERE dayKey = :dayKey LIMIT 1")
    fun observeSummary(dayKey: String): Flow<DailySummaryEntity?>

    @Query("SELECT * FROM daily_summaries WHERE dayKey = :dayKey LIMIT 1")
    suspend fun getSummary(dayKey: String): DailySummaryEntity?

    @Query("SELECT * FROM daily_summaries ORDER BY dayKey DESC LIMIT :limit")
    fun observeRecentSummaries(limit: Int = 35): Flow<List<DailySummaryEntity>>

    @Query("SELECT * FROM daily_summaries ORDER BY dayKey ASC")
    suspend fun getAllSummaries(): List<DailySummaryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSummary(summary: DailySummaryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSummaries(summaries: List<DailySummaryEntity>)

    @Query("SELECT MIN(dayKey) FROM daily_summaries WHERE isExact = 1")
    fun observeEarliestExactDay(): Flow<String?>
}

@Dao
interface NotificationLogDao {
    @Query("SELECT * FROM notification_logs WHERE dayKey = :dayKey ORDER BY timestampMs DESC")
    fun observeNotificationsForDay(dayKey: String): Flow<List<NotificationLogEntity>>

    @Query("SELECT * FROM notification_logs WHERE dayKey = :dayKey ORDER BY timestampMs ASC")
    suspend fun getNotificationsForDay(dayKey: String): List<NotificationLogEntity>

    @Query("SELECT * FROM notification_logs WHERE dayKey >= :fromDayKey ORDER BY timestampMs DESC")
    fun observeNotificationsSince(fromDayKey: String): Flow<List<NotificationLogEntity>>

    @Query("SELECT * FROM notification_logs ORDER BY timestampMs ASC")
    suspend fun getAllNotifications(): List<NotificationLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: NotificationLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(logs: List<NotificationLogEntity>)

    @Query("UPDATE notification_logs SET ledToUnlockWithin30s = 1 WHERE id IN (:ids)")
    suspend fun markAttributed(ids: List<Long>)
}

@Dao
interface FocusRuleDao {
    @Query("SELECT * FROM focus_rules ORDER BY id DESC")
    fun observeAllRules(): Flow<List<FocusRuleEntity>>

    @Query("SELECT * FROM focus_rules WHERE isEnabled = 1")
    suspend fun getEnabledRules(): List<FocusRuleEntity>

    @Query("SELECT * FROM focus_rules")
    suspend fun getAllRules(): List<FocusRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRule(rule: FocusRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRules(rules: List<FocusRuleEntity>)

    @Update
    suspend fun updateRule(rule: FocusRuleEntity)

    @Query("DELETE FROM focus_rules WHERE id = :ruleId")
    suspend fun deleteRule(ruleId: Long)
}

@Dao
interface AppPreferenceDao {
    @Query("SELECT * FROM app_preferences ORDER BY displayName ASC")
    fun observeAllPreferences(): Flow<List<AppPreferenceEntity>>

    @Query("SELECT * FROM app_preferences")
    suspend fun getAllPreferences(): List<AppPreferenceEntity>

    @Query("SELECT * FROM app_preferences WHERE packageName = :packageName LIMIT 1")
    suspend fun getPreference(packageName: String): AppPreferenceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreference(pref: AppPreferenceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreferences(prefs: List<AppPreferenceEntity>)
}

@Dao
interface IntentionPassDao {
    @Query("SELECT * FROM intention_passes WHERE packageName = :packageName AND expiresAtMs > :nowMs ORDER BY expiresAtMs DESC LIMIT 1")
    suspend fun getActivePass(packageName: String, nowMs: Long): IntentionPassEntity?

    @Query("SELECT * FROM intention_passes ORDER BY grantedAtMs DESC LIMIT 20")
    fun observeRecentPasses(): Flow<List<IntentionPassEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPass(pass: IntentionPassEntity): Long
}
