package com.example.data.repository

import android.content.Context
import com.example.data.backup.BackupManager
import com.example.data.local.AppPreferenceEntity
import com.example.data.local.AppSessionEntity
import com.example.data.local.DailySummaryEntity
import com.example.data.local.FocusRuleEntity
import com.example.data.local.FocusRuleType
import com.example.data.local.IntentionPassEntity
import com.example.data.local.NotificationLogEntity
import com.example.data.local.PulseZeroDatabase
import com.example.data.preferences.PulseZeroSettings
import com.example.data.preferences.SettingsRepository
import com.example.engine.NotificationSignal
import com.example.engine.TimeWindowUtils
import com.example.engine.UsageAccuracyEngine
import com.example.system.AndroidUsageEventSource
import com.example.system.AppMetadataResolver
import com.example.system.PermissionHealthChecker
import com.example.system.PermissionHealthState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class ActiveInterventionDecision(
    val rule: FocusRuleEntity,
    val reason: String,
    val frictionSeconds: Int,
    val isHardBlock: Boolean
)

class PulseZeroRepository(
    private val context: Context,
    val database: PulseZeroDatabase,
    val settingsRepository: SettingsRepository,
    val permissionChecker: PermissionHealthChecker,
    val appMetadataResolver: AppMetadataResolver,
    private val eventSource: AndroidUsageEventSource,
    private val engine: UsageAccuracyEngine,
    val backupManager: BackupManager
) {
    val settingsFlow: Flow<PulseZeroSettings> = settingsRepository.settingsFlow
    val allFocusRulesFlow: Flow<List<FocusRuleEntity>> = database.focusRuleDao().observeAllRules()
    val allAppPreferencesFlow: Flow<List<AppPreferenceEntity>> = database.appPreferenceDao().observeAllPreferences()
    val recentSummariesFlow: Flow<List<DailySummaryEntity>> = database.dailySummaryDao().observeRecentSummaries(35)
    val earliestExactDayFlow: Flow<String?> = database.dailySummaryDao().observeEarliestExactDay()
    val recentIntentionPassesFlow: Flow<List<IntentionPassEntity>> = database.intentionPassDao().observeRecentPasses()

    fun observeSessionsForDay(dayKey: String): Flow<List<AppSessionEntity>> =
        database.appSessionDao().observeSessionsForDay(dayKey)

    fun observeSessionsSince(fromDayKey: String): Flow<List<AppSessionEntity>> =
        database.appSessionDao().observeSessionsSince(fromDayKey)

    fun observeSessionsForPackage(packageName: String, fromDayKey: String): Flow<List<AppSessionEntity>> =
        database.appSessionDao().observeSessionsForPackage(packageName, fromDayKey)

    fun observeNotificationsForDay(dayKey: String): Flow<List<NotificationLogEntity>> =
        database.notificationLogDao().observeNotificationsForDay(dayKey)

    fun observeNotificationsSince(fromDayKey: String): Flow<List<NotificationLogEntity>> =
        database.notificationLogDao().observeNotificationsSince(fromDayKey)

    fun checkPermissionHealth(): PermissionHealthState = permissionChecker.checkHealth()

    /**
     * Ensures default app preferences (including auto-excluded Home Launcher & System UI)
     * and starter Focus rules exist locally on first launch.
     */
    suspend fun ensureBootstrapData() = withContext(Dispatchers.IO) {
        val existingPrefs = database.appPreferenceDao().getAllPreferences()
        if (existingPrefs.isEmpty()) {
            val installed = appMetadataResolver.getInstalledLauncherApps()
            val prefEntities = installed.map {
                AppPreferenceEntity(
                    packageName = it.packageName,
                    displayName = it.displayName,
                    category = it.category,
                    isExcludedFromScreenTime = it.isDefaultExcluded,
                    isSystemAutoExcluded = it.isDefaultExcluded
                )
            }
            if (prefEntities.isNotEmpty()) {
                database.appPreferenceDao().upsertPreferences(prefEntities)
            }
        }
        val existingRules = database.focusRuleDao().getAllRules()
        if (existingRules.isEmpty()) {
            val starterRules = listOf(
                FocusRuleEntity(
                    name = "Social Media Daily Cap",
                    ruleType = FocusRuleType.APP_GROUP_LIMIT.name,
                    packagesCsv = "com.instagram.android,com.twitter.android,com.reddit.frontpage,com.zhiliaoapp.musically",
                    dailyLimitMinutes = 60,
                    isEnabled = false,
                    mindfulFrictionSeconds = 5
                ),
                FocusRuleEntity(
                    name = "Deep Focus Session",
                    ruleType = FocusRuleType.FOCUS_SCHEDULE.name,
                    packagesCsv = "com.instagram.android,com.google.android.youtube,com.reddit.frontpage,com.twitter.android",
                    startMinuteOfDay = 9 * 60,
                    endMinuteOfDay = 12 * 60,
                    daysOfWeekCsv = "1,2,3,4,5",
                    isEnabled = false,
                    mindfulFrictionSeconds = 5
                ),
                FocusRuleEntity(
                    name = "Sleep & Bedtime Wind-Down",
                    ruleType = FocusRuleType.BEDTIME_MODE.name,
                    packagesCsv = "com.instagram.android,com.google.android.youtube,com.reddit.frontpage,com.twitter.android",
                    startMinuteOfDay = 22 * 60 + 30,
                    endMinuteOfDay = 7 * 60,
                    daysOfWeekCsv = "1,2,3,4,5,6,7",
                    isEnabled = false,
                    mindfulFrictionSeconds = 5,
                    windDownMinutesBefore = 30
                )
            )
            database.focusRuleDao().insertRules(starterRules)
        }
    }

    /**
     * Incrementally ingests raw Android UsageEvents for the past [daysBack] days into Room
     * via the deterministic UsageAccuracyEngine. Safely preserves older archived days beyond
     * Android's ~10-day purge horizon.
     */
    suspend fun syncLiveUsage(daysBack: Int = 7): Boolean = withContext(Dispatchers.IO) {
        if (!permissionChecker.hasUsageStatsPermission()) return@withContext false

        val settings = settingsRepository.settingsFlow.first()
        val dayStartHour = settings.dayStartHour
        val zoneId = ZoneId.systemDefault()
        val nowMs = System.currentTimeMillis()
        val todayKey = TimeWindowUtils.todayKey(nowMs, dayStartHour, zoneId)
        val todayDate = TimeWindowUtils.parseDayKey(todayKey)

        val systemExcluded = appMetadataResolver.detectDefaultSystemExcludedPackages()
        val storedPrefs = database.appPreferenceDao().getAllPreferences().associateBy { it.packageName }
        val userExcluded = storedPrefs.values
            .filter { it.isExcludedFromScreenTime }
            .map { it.packageName }
            .toSet()
        val effectiveExcluded = systemExcluded + userExcluded

        val newlyDiscoveredPackages = mutableSetOf<String>()

        for (offset in (daysBack - 1) downTo 0) {
            val date: LocalDate = todayDate.minusDays(offset.toLong())
            val dayKey = TimeWindowUtils.formatDayKey(date)
            val (dayStartMs, dayEndMs) = TimeWindowUtils.dayBounds(dayKey, dayStartHour, zoneId)
            val effectiveEnd = minOf(dayEndMs, nowMs)
            if (effectiveEnd <= dayStartMs) continue

            val rawEvents = eventSource.fetchEventsForWindow(dayStartMs, effectiveEnd)
            val existingSummary = database.dailySummaryDao().getSummary(dayKey)
            // Do not overwrite an older exact archived day if Android already purged its raw events
            if (rawEvents.isEmpty() && offset > 0 && existingSummary != null) {
                continue
            }

            val dayNotifications = database.notificationLogDao().getNotificationsForDay(dayKey)
            val signals = dayNotifications.map {
                NotificationSignal(id = it.id, packageName = it.packageName, timestampMs = it.timestampMs)
            }

            val computed = engine.computeWindow(
                events = rawEvents,
                windowStartMs = dayStartMs,
                windowEndMs = dayEndMs,
                nowMs = effectiveEnd,
                dayStartHour = dayStartHour,
                zoneId = zoneId,
                excludedPackages = effectiveExcluded,
                notifications = signals
            )

            val sessionEntities = computed.sessions.map { sess ->
                if (!storedPrefs.containsKey(sess.packageName)) {
                    newlyDiscoveredPackages.add(sess.packageName)
                }
                AppSessionEntity(
                    packageName = sess.packageName,
                    startTimeMs = sess.startTimeMs,
                    endTimeMs = sess.endTimeMs,
                    durationMs = sess.durationMs,
                    hourBucket = sess.hourBucket,
                    dayKey = dayKey,
                    isLaunch = sess.isLaunch,
                    triggeredByNotification = sess.triggeredByNotification
                )
            }

            database.appSessionDao().replaceSessionsForDay(dayKey, sessionEntities)
            if (computed.attributedNotificationIds.isNotEmpty()) {
                database.notificationLogDao().markAttributed(computed.attributedNotificationIds.toList())
            }

            val summaryEntity = DailySummaryEntity(
                dayKey = dayKey,
                trueScreenOnMs = computed.trueScreenOnMs,
                totalAppForegroundMs = computed.totalAppForegroundMs,
                totalAppOverlapMs = computed.totalAppOverlapMs,
                hourlyScreenOnCsv = DailySummaryEntity.encodeHourly(computed.hourlyScreenOnMs),
                unlockCount = computed.unlockCount,
                launchCount = computed.launchCount,
                notificationCount = dayNotifications.size,
                zombieCheckCount = computed.zombieCheckCount,
                bingeSessionCount = computed.bingeSessionCount,
                longestPhoneFreeMs = computed.longestPhoneFreeMs,
                firstPickupMs = computed.firstPickupMs,
                lastPutdownMs = computed.lastPutdownMs,
                isExact = true,
                lastSyncedMs = nowMs
            )
            database.dailySummaryDao().upsertSummary(summaryEntity)

            if (computed.trueScreenOnMs > 0L || sessionEntities.isNotEmpty()) {
                settingsRepository.recordEarliestArchiveDate(dayKey)
            }
        }

        if (newlyDiscoveredPackages.isNotEmpty()) {
            val resolved = newlyDiscoveredPackages.map { appMetadataResolver.resolveSinglePackage(it) }
            database.appPreferenceDao().upsertPreferences(resolved)
        }
        true
    }

    suspend fun recordIncomingNotification(packageName: String, timestampMs: Long) = withContext(Dispatchers.IO) {
        val settings = settingsRepository.settingsFlow.first()
        val dayKey = TimeWindowUtils.computeDayKey(timestampMs, settings.dayStartHour)
        database.notificationLogDao().insert(
            NotificationLogEntity(
                packageName = packageName,
                timestampMs = timestampMs,
                dayKey = dayKey,
                ledToUnlockWithin30s = false
            )
        )
    }

    suspend fun toggleAppExcluded(packageName: String, excluded: Boolean) = withContext(Dispatchers.IO) {
        val existing = database.appPreferenceDao().getPreference(packageName)
            ?: appMetadataResolver.resolveSinglePackage(packageName)
        database.appPreferenceDao().upsertPreference(
            existing.copy(isExcludedFromScreenTime = excluded)
        )
    }

    suspend fun updateAppCategory(packageName: String, category: String) = withContext(Dispatchers.IO) {
        val existing = database.appPreferenceDao().getPreference(packageName)
            ?: appMetadataResolver.resolveSinglePackage(packageName)
        database.appPreferenceDao().upsertPreference(existing.copy(category = category))
    }

    suspend fun saveFocusRule(rule: FocusRuleEntity): Boolean = withContext(Dispatchers.IO) {
        if (rule.id != 0L) {
            val current = database.focusRuleDao().getAllRules().find { it.id == rule.id }
            if (current != null && current.isStrictLocked()) {
                return@withContext false
            }
        }
        database.focusRuleDao().insertRule(rule)
        true
    }

    suspend fun toggleFocusRule(rule: FocusRuleEntity, enabled: Boolean): Boolean = withContext(Dispatchers.IO) {
        if (!enabled && rule.isStrictLocked()) {
            return@withContext false
        }
        database.focusRuleDao().updateRule(rule.copy(isEnabled = enabled))
        true
    }

    suspend fun activateStrictLock(rule: FocusRuleEntity, durationMinutes: Int): Boolean = withContext(Dispatchers.IO) {
        val untilMs = System.currentTimeMillis() + durationMinutes * 60_000L
        database.focusRuleDao().updateRule(
            rule.copy(isEnabled = true, strictLockUntilMs = untilMs)
        )
        true
    }

    suspend fun deleteFocusRule(rule: FocusRuleEntity): Boolean = withContext(Dispatchers.IO) {
        if (rule.isStrictLocked()) return@withContext false
        database.focusRuleDao().deleteRule(rule.id)
        true
    }

    suspend fun grantIntentionPass(
        packageName: String,
        intentionTag: String,
        passMinutes: Int
    ) = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        database.intentionPassDao().insertPass(
            IntentionPassEntity(
                packageName = packageName,
                intentionTag = intentionTag,
                passMinutes = passMinutes,
                grantedAtMs = nowMs,
                expiresAtMs = nowMs + passMinutes * 60_000L
            )
        )
    }

    /**
     * Evaluates whether launching [packageName] right now violates any enabled Focus Schedule,
     * Bedtime Mode, or App Group Daily Limit (unless an active Mindful Friction pass exists).
     */
    suspend fun evaluateIntervention(packageName: String): ActiveInterventionDecision? = withContext(Dispatchers.IO) {
        if (packageName == context.packageName) return@withContext null
        val nowMs = System.currentTimeMillis()
        val activePass = database.intentionPassDao().getActivePass(packageName, nowMs)
        if (activePass != null) return@withContext null

        val enabledRules = database.focusRuleDao().getEnabledRules()
        if (enabledRules.isEmpty()) return@withContext null

        val zdt = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault())
        val currentDayOfWeek = zdt.dayOfWeek.value // 1=Mon..7=Sun
        val currentMinuteOfDay = zdt.hour * 60 + zdt.minute

        val settings = settingsRepository.settingsFlow.first()
        val todayKey = TimeWindowUtils.todayKey(nowMs, settings.dayStartHour)
        val todaySessions = database.appSessionDao().getSessionsForDay(todayKey)

        for (rule in enabledRules) {
            val targetPackages = rule.packageSet()
            if (packageName !in targetPackages) continue

            when (rule.parsedType()) {
                FocusRuleType.BEDTIME_MODE,
                FocusRuleType.FOCUS_SCHEDULE -> {
                    val activeDays = rule.activeDays()
                    if (currentDayOfWeek !in activeDays) continue
                    if (isMinuteInsideWindow(currentMinuteOfDay, rule.startMinuteOfDay, rule.endMinuteOfDay)) {
                        val label = if (rule.parsedType() == FocusRuleType.BEDTIME_MODE) {
                            "Bedtime Mode active (${formatMinute(rule.startMinuteOfDay)}–${formatMinute(rule.endMinuteOfDay)})"
                        } else {
                            "Focus Schedule '${rule.name}' is active"
                        }
                        return@withContext ActiveInterventionDecision(
                            rule = rule,
                            reason = label,
                            frictionSeconds = rule.mindfulFrictionSeconds,
                            isHardBlock = rule.mindfulFrictionSeconds <= 0 || rule.isStrictLocked(nowMs)
                        )
                    }
                }

                FocusRuleType.APP_GROUP_LIMIT -> {
                    if (rule.dailyLimitMinutes <= 0) continue
                    val groupUsageMs = todaySessions
                        .filter { it.packageName in targetPackages }
                        .sumOf { it.durationMs }
                    val limitMs = rule.dailyLimitMinutes * 60_000L
                    if (groupUsageMs >= limitMs) {
                        val usedMins = (groupUsageMs / 60_000L).toInt()
                        return@withContext ActiveInterventionDecision(
                            rule = rule,
                            reason = "${rule.name} limit reached (${usedMins}m / ${rule.dailyLimitMinutes}m)",
                            frictionSeconds = rule.mindfulFrictionSeconds,
                            isHardBlock = rule.mindfulFrictionSeconds <= 0 || rule.isStrictLocked(nowMs)
                        )
                    }
                }
            }
        }
        null
    }

    private fun isMinuteInsideWindow(nowMinute: Int, startMinute: Int, endMinute: Int): Boolean {
        return if (startMinute <= endMinute) {
            nowMinute in startMinute until endMinute
        } else {
            // Overnight window (e.g. 22:30 -> 07:00)
            nowMinute >= startMinute || nowMinute < endMinute
        }
    }

    private fun formatMinute(minuteOfDay: Int): String {
        val h = (minuteOfDay / 60) % 24
        val m = minuteOfDay % 60
        return String.format("%02d:%02d", h, m)
    }
}
