package com.example.ui.viewmodel

import com.example.data.local.AppPreferenceEntity
import com.example.data.local.AppSessionEntity
import com.example.data.local.FocusRuleEntity
import com.example.data.local.IntentionPassEntity
import com.example.data.preferences.PulseZeroSettings
import com.example.system.PermissionHealthState

enum class AppSortOrder(val label: String) {
    DURATION("Duration"),
    LAUNCHES("Launches"),
    NOTIFICATIONS("Notifications"),
    AVG_SESSION("Avg Session")
}

data class AppUsageRow(
    val packageName: String,
    val displayName: String,
    val category: String,
    val durationMs: Long,
    val launchCount: Int,
    val notificationCount: Int,
    val avgSessionMs: Long,
    val shareOfForeground: Float,
    val isExcluded: Boolean
)

data class CategoryBreakdownRow(
    val category: String,
    val durationMs: Long,
    val share: Float,
    val appCount: Int
)

data class DistractingAppRow(
    val packageName: String,
    val displayName: String,
    val totalNotifications: Int,
    val immediatePickups: Int,
    val hijackRatePercent: Int
)

data class SleepWindowDay(
    val dayKey: String,
    val dayLabel: String,
    val firstPickupMs: Long?,
    val lastPutdownMs: Long?
)

data class TrendDayPoint(
    val dayKey: String,
    val label: String,
    val screenOnMs: Long,
    val unlockCount: Int
)

data class FocusRuleUiItem(
    val rule: FocusRuleEntity,
    val todayGroupUsageMs: Long,
    val targetAppNames: List<String>,
    val isCurrentlyActive: Boolean,
    val isStrictLocked: Boolean,
    val strictLockRemainingMinutes: Int
)

data class AppDetailUiState(
    val packageName: String,
    val displayName: String,
    val category: String,
    val isExcluded: Boolean,
    val todayDurationMs: Long,
    val todayLaunchCount: Int,
    val todayNotificationCount: Int,
    val notificationTriggeredSessions: Int,
    val avgSessionMs: Long,
    val hourlyDistributionMs: LongArray,
    val thirtyDayTrend: List<TrendDayPoint>,
    val chronologicalSessions: List<AppSessionEntity>
)

data class PulseZeroUiState(
    val isLoading: Boolean = true,
    val isSyncing: Boolean = false,
    val settings: PulseZeroSettings = PulseZeroSettings(),
    val permissionHealth: PermissionHealthState = PermissionHealthState(),
    val isShowingSampleData: Boolean = false,
    val todayDayKey: String = "",
    val earliestProvenanceDay: String? = null,

    // Tab 1: Today
    val trueScreenOnMs: Long = 0L,
    val totalAppForegroundMs: Long = 0L,
    val totalAppOverlapMs: Long = 0L,
    val sevenDayAvgScreenOnMs: Long = 0L,
    val yesterdayScreenOnMs: Long = 0L,
    val unlockCount: Int = 0,
    val notificationCount: Int = 0,
    val longestPhoneFreeMs: Long = 0L,
    val hourlyScreenOnMs: LongArray = LongArray(24),
    val selectedHourFilter: Int? = null,
    val appSortOrder: AppSortOrder = AppSortOrder.DURATION,
    val appUsageRows: List<AppUsageRow> = emptyList(),
    val excludedAppRows: List<AppPreferenceEntity> = emptyList(),
    val allAppPreferences: List<AppPreferenceEntity> = emptyList(),
    val categoryBreakdown: List<CategoryBreakdownRow> = emptyList(),

    // Tab 2: Insights
    val distractingApps: List<DistractingAppRow> = emptyList(),
    val zombieCheckCount: Int = 0,
    val bingeSessionCount: Int = 0,
    val sleepHygieneWeek: List<SleepWindowDay> = emptyList(),
    val thirtyDayTrend: List<TrendDayPoint> = emptyList(),
    val sevenDayTotalMs: Long = 0L,
    val thirtyDayTotalMs: Long = 0L,

    // Tab 3: Focus
    val focusRules: List<FocusRuleUiItem> = emptyList(),
    val recentIntentionPasses: List<IntentionPassEntity> = emptyList(),

    // Messages
    val snackbarMessage: String? = null
)
