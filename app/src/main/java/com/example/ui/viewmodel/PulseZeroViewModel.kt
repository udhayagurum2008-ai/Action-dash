package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppPreferenceEntity
import com.example.data.local.AppSessionEntity
import com.example.data.local.DailySummaryEntity
import com.example.data.local.FocusRuleEntity
import com.example.data.local.FocusRuleType
import com.example.data.local.IntentionPassEntity
import com.example.data.local.NotificationLogEntity
import com.example.data.preferences.PulseZeroSettings
import com.example.data.repository.PulseZeroRepository
import com.example.data.repository.SampleDataGenerator
import com.example.data.repository.SampleDataset
import com.example.engine.TimeWindowUtils
import com.example.system.AppMetadataResolver
import com.example.system.PermissionHealthState
import com.example.ui.format.TimeFormatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class PulseZeroViewModel(
    private val repository: PulseZeroRepository
) : ViewModel() {

    private val selectedHourFilter = MutableStateFlow<Int?>(null)
    private val appSortOrder = MutableStateFlow(AppSortOrder.DURATION)
    private val permissionHealth = MutableStateFlow(repository.checkPermissionHealth())
    private val isSyncing = MutableStateFlow(false)
    private val snackbarMessage = MutableStateFlow<String?>(null)

    private var cachedSampleDataset: SampleDataset? = null
    private var cachedSampleDayStartHour: Int = -1
    private var previousUsagePermissionState: Boolean = permissionHealth.value.usageAccessGranted

    // Dynamic sample-mode overrides for interactive app exclusions/categories & rules during preview
    private val sampleExcludedOverrides = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val sampleCategoryOverrides = MutableStateFlow<Map<String, String>>(emptyMap())

    private fun getSampleDataset(dayStartHour: Int): SampleDataset {
        if (cachedSampleDataset == null || cachedSampleDayStartHour != dayStartHour) {
            cachedSampleDataset = SampleDataGenerator.generate(dayStartHour = dayStartHour)
            cachedSampleDayStartHour = dayStartHour
        }
        return cachedSampleDataset!!
    }

    private data class CoreArchiveSnapshot(
        val settings: PulseZeroSettings,
        val summaries: List<DailySummaryEntity>,
        val todaySessions: List<AppSessionEntity>,
        val recentSessions: List<AppSessionEntity>,
        val recentNotifications: List<NotificationLogEntity>,
        val appPrefs: List<AppPreferenceEntity>,
        val focusRules: List<FocusRuleEntity>,
        val intentionPasses: List<IntentionPassEntity>,
        val earliestExactDay: String?
    )

    private val thirtyDaysAgoKeyFlow = repository.settingsFlow.map { settings ->
        val todayKey = TimeWindowUtils.todayKey(dayStartHour = settings.dayStartHour)
        val todayDate = TimeWindowUtils.parseDayKey(todayKey)
        TimeWindowUtils.formatDayKey(todayDate.minusDays(29))
    }

    @Suppress("OPT_IN_USAGE")
    private val todaySessionsFlow = repository.settingsFlow.flatMapLatest { settings ->
        val todayKey = TimeWindowUtils.todayKey(dayStartHour = settings.dayStartHour)
        repository.observeSessionsForDay(todayKey)
    }

    @Suppress("OPT_IN_USAGE")
    private val recentSessionsFlow = thirtyDaysAgoKeyFlow.flatMapLatest { fromKey ->
        repository.observeSessionsSince(fromKey)
    }

    @Suppress("OPT_IN_USAGE")
    private val recentNotificationsFlow = thirtyDaysAgoKeyFlow.flatMapLatest { fromKey ->
        repository.observeNotificationsSince(fromKey)
    }

    private val archiveSnapshotFlow = combine(
        repository.settingsFlow,
        repository.recentSummariesFlow,
        todaySessionsFlow,
        recentSessionsFlow,
        recentNotificationsFlow
    ) { settings, summaries, todaySessions, recentSessions, recentNotifs ->
        Quint(settings, summaries, todaySessions, recentSessions, recentNotifs)
    }.combine(
        combine(
            repository.allAppPreferencesFlow,
            repository.allFocusRulesFlow,
            repository.recentIntentionPassesFlow,
            repository.earliestExactDayFlow
        ) { prefs, rules, passes, earliest ->
            Quad(prefs, rules, passes, earliest)
        }
    ) { a, b ->
        CoreArchiveSnapshot(
            settings = a.first,
            summaries = a.second,
            todaySessions = a.third,
            recentSessions = a.fourth,
            recentNotifications = a.fifth,
            appPrefs = b.first,
            focusRules = b.second,
            intentionPasses = b.third,
            earliestExactDay = b.fourth
        )
    }

    private val uiControlFlow = combine(
        selectedHourFilter,
        appSortOrder,
        permissionHealth,
        isSyncing,
        snackbarMessage
    ) { hour, sort, health, syncing, snack ->
        Quint(hour, sort, health, syncing, snack)
    }.combine(
        combine(sampleExcludedOverrides, sampleCategoryOverrides) { ex, cat -> ex to cat }
    ) { controls, overrides ->
        controls to overrides
    }

    val uiState: StateFlow<PulseZeroUiState> = combine(
        archiveSnapshotFlow,
        uiControlFlow
    ) { archive, (controls, sampleOverrides) ->
        buildUiState(
            archive = archive,
            selectedHour = controls.first,
            sortOrder = controls.second,
            health = controls.third,
            syncing = controls.fourth,
            snackbar = controls.fifth,
            sampleExcluded = sampleOverrides.first,
            sampleCategories = sampleOverrides.second
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = PulseZeroUiState(isLoading = true)
    )

    init {
        viewModelScope.launch {
            repository.ensureBootstrapData()
            refreshPermissionsAndSync()
        }
    }

    fun refreshPermissionsAndSync() {
        val currentHealth = repository.checkPermissionHealth()
        val justGrantedUsage = !previousUsagePermissionState && currentHealth.usageAccessGranted
        previousUsagePermissionState = currentHealth.usageAccessGranted
        permissionHealth.value = currentHealth

        viewModelScope.launch {
            if (justGrantedUsage) {
                // Switch instantaneously to live UsageEvents data once permission is granted
                repository.settingsRepository.setSampleDataMode(false)
            }
            if (currentHealth.usageAccessGranted) {
                syncLiveNow()
            }
        }
    }

    fun syncLiveNow() {
        viewModelScope.launch {
            if (!repository.permissionChecker.hasUsageStatsPermission()) {
                snackbarMessage.value = "Grant Usage Access first to sync live UsageEvents."
                return@launch
            }
            isSyncing.value = true
            val ok = runCatching { repository.syncLiveUsage(daysBack = 7) }.getOrDefault(false)
            isSyncing.value = false
            if (ok) {
                snackbarMessage.value = "Synced exact UsageEvents into local Room archive."
            }
        }
    }

    fun toggleSampleDataMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.settingsRepository.setSampleDataMode(enabled)
            selectedHourFilter.value = null
            snackbarMessage.value = if (enabled) {
                "Sample Data Preview enabled — explore all charts and timelines."
            } else {
                "Switched back to live on-device telemetry."
            }
        }
    }

    fun selectHourFilter(hour: Int?) {
        selectedHourFilter.value = if (selectedHourFilter.value == hour) null else hour
    }

    fun setSortOrder(order: AppSortOrder) {
        appSortOrder.value = order
    }

    fun setDayStartHour(hour: Int) {
        viewModelScope.launch {
            repository.settingsRepository.setDayStartHour(hour)
            if (permissionHealth.value.usageAccessGranted) {
                syncLiveNow()
            }
            snackbarMessage.value = "Day reset updated to ${TimeFormatters.formatHourLabel(hour)}."
        }
    }

    fun setAmoledBlack(enabled: Boolean) {
        viewModelScope.launch { repository.settingsRepository.setAmoledBlack(enabled) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { repository.settingsRepository.setDynamicColor(enabled) }
    }

    fun setDefaultFrictionSeconds(seconds: Int) {
        viewModelScope.launch { repository.settingsRepository.setDefaultFrictionSeconds(seconds) }
    }

    fun toggleAppExcluded(packageName: String, excluded: Boolean) {
        viewModelScope.launch {
            if (uiState.value.isShowingSampleData) {
                sampleExcludedOverrides.value = sampleExcludedOverrides.value + (packageName to excluded)
            }
            repository.toggleAppExcluded(packageName, excluded)
            if (permissionHealth.value.usageAccessGranted && !uiState.value.isShowingSampleData) {
                repository.syncLiveUsage(daysBack = 2)
            }
            snackbarMessage.value = if (excluded) {
                "Excluded from Screen Time totals (raw logs preserved)."
            } else {
                "Included in Screen Time totals."
            }
        }
    }

    fun updateAppCategory(packageName: String, category: String) {
        viewModelScope.launch {
            if (uiState.value.isShowingSampleData) {
                sampleCategoryOverrides.value = sampleCategoryOverrides.value + (packageName to category)
            }
            repository.updateAppCategory(packageName, category)
            snackbarMessage.value = "Category updated to $category."
        }
    }

    fun saveFocusRule(rule: FocusRuleEntity) {
        viewModelScope.launch {
            val saved = repository.saveFocusRule(rule)
            snackbarMessage.value = if (saved) {
                "Saved rule '${rule.name}'."
            } else {
                "Rule is Strict Locked and cannot be edited until expiry."
            }
        }
    }

    fun toggleFocusRule(rule: FocusRuleEntity, enabled: Boolean) {
        viewModelScope.launch {
            val ok = repository.toggleFocusRule(rule, enabled)
            if (!ok) {
                snackbarMessage.value = "Strict Lock active — cannot disable '${rule.name}' until timer expires."
            }
        }
    }

    fun activateStrictLock(rule: FocusRuleEntity, durationMinutes: Int) {
        viewModelScope.launch {
            repository.activateStrictLock(rule, durationMinutes)
            snackbarMessage.value = "Strict Lock active on '${rule.name}' for ${durationMinutes}m."
        }
    }

    fun deleteFocusRule(rule: FocusRuleEntity) {
        viewModelScope.launch {
            val ok = repository.deleteFocusRule(rule)
            snackbarMessage.value = if (ok) {
                "Deleted rule '${rule.name}'."
            } else {
                "Cannot delete '${rule.name}' while Strict Lock is active."
            }
        }
    }

    fun grantMindfulPass(packageName: String, intentionTag: String, passMinutes: Int) {
        viewModelScope.launch {
            repository.grantIntentionPass(packageName, intentionTag, passMinutes)
            snackbarMessage.value = "Granted ${passMinutes}m mindful pass ($intentionTag)."
        }
    }

    fun exportJsonBackup(uri: Uri) {
        viewModelScope.launch {
            val result = repository.backupManager.exportJson(uri)
            snackbarMessage.value = result.message
        }
    }

    fun exportCsvBackup(uri: Uri) {
        viewModelScope.launch {
            val result = repository.backupManager.exportCsv(uri)
            snackbarMessage.value = result.message
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            val result = repository.backupManager.importBackup(uri)
            snackbarMessage.value = result.message
        }
    }

    fun clearSnackbar() {
        snackbarMessage.value = null
    }

    fun buildAppDetail(packageName: String): AppDetailUiState {
        val state = uiState.value
        val dayStartHour = state.settings.dayStartHour
        val todayKey = TimeWindowUtils.todayKey(dayStartHour = dayStartHour)
        val todayDate = TimeWindowUtils.parseDayKey(todayKey)

        val (sessions, notifications, pref) = if (state.isShowingSampleData) {
            val sample = getSampleDataset(dayStartHour)
            val basePref = sample.preferences.find { it.packageName == packageName }
            val resolvedPref = basePref?.copy(
                isExcludedFromScreenTime = sampleExcludedOverrides.value[packageName] ?: basePref.isExcludedFromScreenTime,
                category = sampleCategoryOverrides.value[packageName] ?: basePref.category
            )
            Triple(
                sample.sessions.filter { it.packageName == packageName },
                sample.notifications.filter { it.packageName == packageName && it.dayKey == todayKey },
                resolvedPref
            )
        } else {
            // Pull live state from already observed snapshot via helper cache
            val liveSessions = lastLiveSessions.filter { it.packageName == packageName }
            val liveNotifs = lastLiveNotifications.filter { it.packageName == packageName && it.dayKey == todayKey }
            val livePref = state.allAppPreferences.find { it.packageName == packageName }
            Triple(liveSessions, liveNotifs, livePref)
        }

        val todaySessions = sessions.filter { it.dayKey == todayKey }.sortedByDescending { it.startTimeMs }
        val todayDuration = todaySessions.sumOf { it.durationMs }
        val todayLaunches = todaySessions.count { it.isLaunch }.coerceAtLeast(if (todaySessions.isNotEmpty()) 1 else 0)
        val triggeredCount = todaySessions.count { it.triggeredByNotification }
        val avgSession = if (todayLaunches > 0) todayDuration / todayLaunches else 0L

        val hourly = LongArray(24)
        for (sess in todaySessions) {
            if (sess.hourBucket in 0..23) {
                hourly[sess.hourBucket] += sess.durationMs
            }
        }

        val durationByDay = sessions.groupBy { it.dayKey }
            .mapValues { (_, list) -> list.sumOf { it.durationMs } }

        val trend = (29 downTo 0).map { offset ->
            val d = todayDate.minusDays(offset.toLong())
            val key = TimeWindowUtils.formatDayKey(d)
            TrendDayPoint(
                dayKey = key,
                label = TimeFormatters.formatShortDate(key),
                screenOnMs = durationByDay[key] ?: 0L,
                unlockCount = 0
            )
        }

        return AppDetailUiState(
            packageName = packageName,
            displayName = pref?.displayName ?: packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() },
            category = pref?.category ?: AppMetadataResolver.CATEGORY_OTHER,
            isExcluded = pref?.isExcludedFromScreenTime ?: false,
            todayDurationMs = todayDuration,
            todayLaunchCount = todayLaunches,
            todayNotificationCount = notifications.size,
            notificationTriggeredSessions = triggeredCount,
            avgSessionMs = avgSession,
            hourlyDistributionMs = hourly,
            thirtyDayTrend = trend,
            chronologicalSessions = todaySessions
        )
    }

    @Volatile
    private var lastLiveSessions: List<AppSessionEntity> = emptyList()

    @Volatile
    private var lastLiveNotifications: List<NotificationLogEntity> = emptyList()

    private fun buildUiState(
        archive: CoreArchiveSnapshot,
        selectedHour: Int?,
        sortOrder: AppSortOrder,
        health: PermissionHealthState,
        syncing: Boolean,
        snackbar: String?,
        sampleExcluded: Map<String, Boolean>,
        sampleCategories: Map<String, String>
    ): PulseZeroUiState {
        lastLiveSessions = archive.recentSessions
        lastLiveNotifications = archive.recentNotifications

        val settings = archive.settings
        val useSample = settings.sampleDataMode
        val todayKey = TimeWindowUtils.todayKey(dayStartHour = settings.dayStartHour)
        val todayDate = TimeWindowUtils.parseDayKey(todayKey)
        val yesterdayKey = TimeWindowUtils.formatDayKey(todayDate.minusDays(1))

        val summaries: List<DailySummaryEntity>
        val todaySessions: List<AppSessionEntity>
        val recentNotifications: List<NotificationLogEntity>
        val appPrefs: List<AppPreferenceEntity>
        val focusRules: List<FocusRuleEntity>

        if (useSample) {
            val sample = getSampleDataset(settings.dayStartHour)
            summaries = sample.summaries
            todaySessions = sample.sessions.filter { it.dayKey == todayKey }
            recentNotifications = sample.notifications
            appPrefs = sample.preferences.map { pref ->
                pref.copy(
                    isExcludedFromScreenTime = sampleExcluded[pref.packageName] ?: pref.isExcludedFromScreenTime,
                    category = sampleCategories[pref.packageName] ?: pref.category
                )
            }
            focusRules = if (archive.focusRules.isNotEmpty()) archive.focusRules else sample.focusRules
        } else {
            summaries = archive.summaries
            todaySessions = archive.todaySessions
            recentNotifications = archive.recentNotifications
            appPrefs = archive.appPrefs
            focusRules = archive.focusRules
        }

        val summaryByDay = summaries.associateBy { it.dayKey }
        val todaySummary = summaryByDay[todayKey]
        val yesterdaySummary = summaryByDay[yesterdayKey]
        val prefByPackage = appPrefs.associateBy { it.packageName }

        // 7-day average excluding today (or using available recent days)
        val prev7Days = (1..7).mapNotNull { offset ->
            summaryByDay[TimeWindowUtils.formatDayKey(todayDate.minusDays(offset.toLong()))]
        }
        val sevenDayAvgMs = if (prev7Days.isNotEmpty()) {
            prev7Days.sumOf { it.trueScreenOnMs } / prev7Days.size
        } else {
            0L
        }

        val sevenDayTotalMs = (0..6).sumOf { offset ->
            summaryByDay[TimeWindowUtils.formatDayKey(todayDate.minusDays(offset.toLong()))]?.trueScreenOnMs ?: 0L
        }
        val thirtyDayTotalMs = (0..29).sumOf { offset ->
            summaryByDay[TimeWindowUtils.formatDayKey(todayDate.minusDays(offset.toLong()))]?.trueScreenOnMs ?: 0L
        }

        // Filter today's sessions by selectedHour if user tapped a bar on the 24h chart
        val filteredSessions = if (selectedHour != null) {
            todaySessions.filter { it.hourBucket == selectedHour }
        } else {
            todaySessions
        }

        val todayNotifs = recentNotifications.filter { it.dayKey == todayKey }
        val filteredNotifs = if (selectedHour != null) {
            todayNotifs.filter { notif ->
                Instant.ofEpochMilli(notif.timestampMs).atZone(ZoneId.systemDefault()).hour == selectedHour
            }
        } else {
            todayNotifs
        }
        val notifCountByPkg = filteredNotifs.groupingBy { it.packageName }.eachCount()

        val sessionsByPkg = filteredSessions.groupBy { it.packageName }
        val totalNonExcludedFg = sessionsByPkg.entries
            .filter { (pkg, _) -> prefByPackage[pkg]?.isExcludedFromScreenTime != true }
            .sumOf { (_, list) -> list.sumOf { it.durationMs } }
            .coerceAtLeast(1L)

        val rawAppRows = sessionsByPkg.map { (pkg, list) ->
            val pref = prefByPackage[pkg]
            val isExcluded = pref?.isExcludedFromScreenTime == true
            val duration = list.sumOf { it.durationMs }
            val launches = list.count { it.isLaunch }.coerceAtLeast(if (list.isNotEmpty()) 1 else 0)
            val notifs = notifCountByPkg[pkg] ?: 0
            AppUsageRow(
                packageName = pkg,
                displayName = pref?.displayName ?: pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() },
                category = pref?.category ?: AppMetadataResolver.CATEGORY_OTHER,
                durationMs = duration,
                launchCount = launches,
                notificationCount = notifs,
                avgSessionMs = if (launches > 0) duration / launches else duration,
                shareOfForeground = if (isExcluded) 0f else (duration.toFloat() / totalNonExcludedFg.toFloat()).coerceIn(0f, 1f),
                isExcluded = isExcluded
            )
        }

        val activeAppRows = rawAppRows.filter { !it.isExcluded }
        val sortedActiveRows = when (sortOrder) {
            AppSortOrder.DURATION -> activeAppRows.sortedByDescending { it.durationMs }
            AppSortOrder.LAUNCHES -> activeAppRows.sortedByDescending { it.launchCount }
            AppSortOrder.NOTIFICATIONS -> activeAppRows.sortedByDescending { it.notificationCount }
            AppSortOrder.AVG_SESSION -> activeAppRows.sortedByDescending { it.avgSessionMs }
        }

        val categoryBreakdown = activeAppRows
            .groupBy { it.category }
            .map { (cat, rows) ->
                val catMs = rows.sumOf { it.durationMs }
                CategoryBreakdownRow(
                    category = cat,
                    durationMs = catMs,
                    share = (catMs.toFloat() / totalNonExcludedFg.toFloat()).coerceIn(0f, 1f),
                    appCount = rows.size
                )
            }
            .sortedByDescending { it.durationMs }

        // Insights: Notification-to-unlock attribution (last 7 days or today)
        val last7Keys = (0..6).map { TimeWindowUtils.formatDayKey(todayDate.minusDays(it.toLong())) }.toSet()
        val weekNotifs = recentNotifications.filter { it.dayKey in last7Keys }
        val distractingApps = weekNotifs
            .groupBy { it.packageName }
            .map { (pkg, list) ->
                val total = list.size
                val pickups = list.count { it.ledToUnlockWithin30s }
                val rate = if (total > 0) ((pickups * 100.0) / total).toInt() else 0
                val pref = prefByPackage[pkg]
                DistractingAppRow(
                    packageName = pkg,
                    displayName = pref?.displayName ?: pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() },
                    totalNotifications = total,
                    immediatePickups = pickups,
                    hijackRatePercent = rate
                )
            }
            .filter { it.totalNotifications > 0 }
            .sortedWith(compareByDescending<DistractingAppRow> { it.immediatePickups }.thenByDescending { it.hijackRatePercent })
            .take(8)

        // Insights: Sleep Hygiene 7-day window
        val sleepHygieneWeek = (6 downTo 0).map { offset ->
            val key = TimeWindowUtils.formatDayKey(todayDate.minusDays(offset.toLong()))
            val s = summaryByDay[key]
            SleepWindowDay(
                dayKey = key,
                dayLabel = TimeFormatters.formatDayOfWeek(key),
                firstPickupMs = s?.firstPickupMs,
                lastPutdownMs = s?.lastPutdownMs
            )
        }

        // Insights: 30-day trend points
        val thirtyDayTrend = (29 downTo 0).map { offset ->
            val key = TimeWindowUtils.formatDayKey(todayDate.minusDays(offset.toLong()))
            val s = summaryByDay[key]
            TrendDayPoint(
                dayKey = key,
                label = TimeFormatters.formatShortDate(key),
                screenOnMs = s?.trueScreenOnMs ?: 0L,
                unlockCount = s?.unlockCount ?: 0
            )
        }

        // Focus rules UI items with live today usage per group
        val nowMs = System.currentTimeMillis()
        val nowZdt = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault())
        val nowDow = nowZdt.dayOfWeek.value
        val nowMinute = nowZdt.hour * 60 + nowZdt.minute
        val todayUsageByPkg = todaySessions.groupBy { it.packageName }
            .mapValues { (_, list) -> list.sumOf { it.durationMs } }

        val focusRuleUiItems = focusRules.map { rule ->
            val pkgs = rule.packageSet()
            val groupUsageMs = pkgs.sumOf { todayUsageByPkg[it] ?: 0L }
            val names = pkgs.map { pkg ->
                prefByPackage[pkg]?.displayName ?: pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
            }
            val locked = rule.isStrictLocked(nowMs)
            val lockRemMins = if (locked) ((rule.strictLockUntilMs - nowMs) / 60_000L).toInt().coerceAtLeast(1) else 0
            val activeNow = rule.isEnabled && when (rule.parsedType()) {
                FocusRuleType.APP_GROUP_LIMIT -> rule.dailyLimitMinutes > 0 && groupUsageMs >= rule.dailyLimitMinutes * 60_000L
                FocusRuleType.FOCUS_SCHEDULE, FocusRuleType.BEDTIME_MODE -> {
                    nowDow in rule.activeDays() && isMinuteInRange(nowMinute, rule.startMinuteOfDay, rule.endMinuteOfDay)
                }
            }
            FocusRuleUiItem(
                rule = rule,
                todayGroupUsageMs = groupUsageMs,
                targetAppNames = names,
                isCurrentlyActive = activeNow,
                isStrictLocked = locked,
                strictLockRemainingMinutes = lockRemMins
            )
        }

        val earliestDate = if (useSample) {
            TimeFormatters.formatShortDate(TimeWindowUtils.formatDayKey(todayDate.minusDays(29)))
        } else {
            (archive.earliestExactDay ?: settings.earliestArchiveDate)?.let { TimeFormatters.formatShortDate(it) }
        }

        val displayedScreenOnMs = if (selectedHour != null) {
            todaySummary?.hourlyScreenOnArray()?.getOrElse(selectedHour) { 0L } ?: 0L
        } else {
            todaySummary?.trueScreenOnMs ?: 0L
        }

        return PulseZeroUiState(
            isLoading = false,
            isSyncing = syncing,
            settings = settings,
            permissionHealth = health,
            isShowingSampleData = useSample,
            todayDayKey = todayKey,
            earliestProvenanceDay = earliestDate,
            trueScreenOnMs = displayedScreenOnMs,
            totalAppForegroundMs = todaySummary?.totalAppForegroundMs ?: 0L,
            totalAppOverlapMs = todaySummary?.totalAppOverlapMs ?: 0L,
            sevenDayAvgScreenOnMs = sevenDayAvgMs,
            yesterdayScreenOnMs = yesterdaySummary?.trueScreenOnMs ?: 0L,
            unlockCount = todaySummary?.unlockCount ?: 0,
            notificationCount = todaySummary?.notificationCount ?: todayNotifs.size,
            longestPhoneFreeMs = todaySummary?.longestPhoneFreeMs ?: 0L,
            hourlyScreenOnMs = todaySummary?.hourlyScreenOnArray() ?: LongArray(24),
            selectedHourFilter = selectedHour,
            appSortOrder = sortOrder,
            appUsageRows = sortedActiveRows,
            excludedAppRows = appPrefs.filter { it.isExcludedFromScreenTime },
            allAppPreferences = appPrefs,
            categoryBreakdown = categoryBreakdown,
            distractingApps = distractingApps,
            zombieCheckCount = todaySummary?.zombieCheckCount ?: 0,
            bingeSessionCount = todaySummary?.bingeSessionCount ?: 0,
            sleepHygieneWeek = sleepHygieneWeek,
            thirtyDayTrend = thirtyDayTrend,
            sevenDayTotalMs = sevenDayTotalMs,
            thirtyDayTotalMs = thirtyDayTotalMs,
            focusRules = focusRuleUiItems,
            recentIntentionPasses = archive.intentionPasses,
            snackbarMessage = snackbar
        )
    }

    private fun isMinuteInRange(nowMin: Int, startMin: Int, endMin: Int): Boolean {
        return if (startMin <= endMin) nowMin in startMin until endMin
        else nowMin >= startMin || nowMin < endMin
    }

    private data class Quint<A, B, C, D, E>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
        val fifth: E
    )

    private data class Quad<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )

    class Factory(private val repository: PulseZeroRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PulseZeroViewModel(repository) as T
        }
    }
}
