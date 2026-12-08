package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "app_sessions",
    indices = [
        Index(value = ["dayKey", "packageName"]),
        Index(value = ["dayKey", "hourBucket"]),
        Index(value = ["startTimeMs"])
    ]
)
data class AppSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val packageName: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val durationMs: Long,
    val hourBucket: Int,
    val dayKey: String,
    val isLaunch: Boolean = false,
    val triggeredByNotification: Boolean = false
)

@Serializable
@Entity(tableName = "daily_summaries")
data class DailySummaryEntity(
    @PrimaryKey val dayKey: String,
    val trueScreenOnMs: Long,
    val totalAppForegroundMs: Long,
    val totalAppOverlapMs: Long,
    val hourlyScreenOnCsv: String,
    val unlockCount: Int,
    val launchCount: Int,
    val notificationCount: Int,
    val zombieCheckCount: Int,
    val bingeSessionCount: Int,
    val longestPhoneFreeMs: Long,
    val firstPickupMs: Long?,
    val lastPutdownMs: Long?,
    val isExact: Boolean = true,
    val lastSyncedMs: Long = System.currentTimeMillis()
) {
    fun hourlyScreenOnArray(): LongArray {
        val parts = hourlyScreenOnCsv.split(",")
        return LongArray(24) { idx -> parts.getOrNull(idx)?.toLongOrNull() ?: 0L }
    }

    companion object {
        fun encodeHourly(values: LongArray): String =
            (0 until 24).joinToString(",") { idx -> values.getOrElse(idx) { 0L }.toString() }
    }
}

@Serializable
@Entity(
    tableName = "notification_logs",
    indices = [
        Index(value = ["dayKey", "packageName"]),
        Index(value = ["timestampMs"])
    ]
)
data class NotificationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val packageName: String,
    val timestampMs: Long,
    val dayKey: String,
    val ledToUnlockWithin30s: Boolean = false
)

@Serializable
enum class FocusRuleType {
    APP_GROUP_LIMIT,
    FOCUS_SCHEDULE,
    BEDTIME_MODE
}

@Serializable
@Entity(tableName = "focus_rules")
data class FocusRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val ruleType: String, // FocusRuleType.name
    val packagesCsv: String,
    val dailyLimitMinutes: Int = 0,
    val startMinuteOfDay: Int = 0, // 0..1439
    val endMinuteOfDay: Int = 0,   // 0..1439
    val daysOfWeekCsv: String = "1,2,3,4,5,6,7", // ISO 1=Mon..7=Sun
    val isEnabled: Boolean = true,
    val mindfulFrictionSeconds: Int = 5, // 0 = Hard block, 5 or 10 = Breathing pause
    val strictLockUntilMs: Long = 0L,
    val windDownMinutesBefore: Int = 30
) {
    fun packageSet(): Set<String> =
        packagesCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    fun activeDays(): Set<Int> =
        daysOfWeekCsv.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()

    fun parsedType(): FocusRuleType =
        runCatching { FocusRuleType.valueOf(ruleType) }.getOrDefault(FocusRuleType.APP_GROUP_LIMIT)

    fun isStrictLocked(nowMs: Long = System.currentTimeMillis()): Boolean =
        strictLockUntilMs > nowMs
}

@Serializable
@Entity(tableName = "app_preferences")
data class AppPreferenceEntity(
    @PrimaryKey val packageName: String,
    val displayName: String,
    val category: String,
    val isExcludedFromScreenTime: Boolean = false,
    val isSystemAutoExcluded: Boolean = false
)

@Serializable
@Entity(
    tableName = "intention_passes",
    indices = [Index(value = ["packageName", "expiresAtMs"])]
)
data class IntentionPassEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val packageName: String,
    val intentionTag: String,
    val passMinutes: Int,
    val grantedAtMs: Long,
    val expiresAtMs: Long
)
