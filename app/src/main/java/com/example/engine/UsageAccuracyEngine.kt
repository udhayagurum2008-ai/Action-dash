package com.example.engine

import java.time.ZoneId

/**
 * Normalized event mirroring android.app.usage.UsageEvents.Event so the state machine
 * remains 100% deterministic, fast, and unit-testable on the JVM without Android framework stubs.
 */
data class RawUsageEvent(
    val packageName: String,
    val className: String = "",
    val eventType: Int,
    val timestampMs: Long
) {
    companion object {
        const val ACTIVITY_RESUMED = 1
        const val ACTIVITY_PAUSED = 2
        const val SCREEN_INTERACTIVE = 15
        const val SCREEN_NON_INTERACTIVE = 16
        const val KEYGUARD_SHOWN = 17
        const val KEYGUARD_HIDDEN = 18
        const val ACTIVITY_STOPPED = 23
        const val DEVICE_SHUTDOWN = 26
        const val DEVICE_STARTUP = 27
    }
}

data class NotificationSignal(
    val id: Long = 0L,
    val packageName: String,
    val timestampMs: Long
)

data class ComputedSession(
    val packageName: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val durationMs: Long,
    val hourBucket: Int,
    val dayKey: String,
    val isLaunch: Boolean,
    val triggeredByNotification: Boolean
)

data class ScreenInterval(
    val startMs: Long,
    val endMs: Long
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

data class DailyComputationResult(
    val dayKey: String,
    val windowStartMs: Long,
    val windowEndMs: Long,
    val trueScreenOnMs: Long,
    val totalAppForegroundMs: Long,
    val totalAppOverlapMs: Long,
    val hourlyScreenOnMs: LongArray,
    val unlockCount: Int,
    val launchCount: Int,
    val zombieCheckCount: Int,
    val bingeSessionCount: Int,
    val longestPhoneFreeMs: Long,
    val firstPickupMs: Long?,
    val lastPutdownMs: Long?,
    val sessions: List<ComputedSession>,
    val screenIntervals: List<ScreenInterval>,
    val attributedNotificationIds: Set<Long>
)

/**
 * Deterministic event-stream state machine for PulseZero.
 *
 * Strictly replaces UsageStatsManager.queryUsageStats(INTERVAL_DAILY) by reconstructing exact
 * True Screen-On Time and Per-App Foreground sessions from raw UsageEvents:
 *  1. Supports a 2-hour pre-window lookback buffer to clip active pre-boundary sessions cleanly.
 *  2. Computes True Screen-On Time strictly from SCREEN_INTERACTIVE -> SCREEN_NON_INTERACTIVE,
 *     independently from per-app ACTIVITY_RESUMED -> PAUSED/STOPPED intervals (Split-Screen/PiP safe).
 *  3. Enforces Screen-Off, Shutdown, and Dead-Battery Startup guards to eliminate phantom counting.
 *  4. Counts unlocks via KEYGUARD_HIDDEN (falling back to SCREEN_INTERACTIVE only if no lockscreen).
 *  5. Debounces rapid intra-package activity switches under 1.5s to avoid launch inflation.
 *  6. Splits sessions cleanly across local hourly and custom day-start boundaries (DST-safe).
 */
class UsageAccuracyEngine {

    companion object {
        const val LAUNCH_DEBOUNCE_MS = 1_500L
        const val NOTIFICATION_ATTRIBUTION_WINDOW_MS = 30_000L
        const val ZOMBIE_CHECK_THRESHOLD_MS = 15_000L
        const val BINGE_SESSION_THRESHOLD_MS = 30L * 60L * 1000L
        const val ORPHAN_INACTIVITY_CAP_MS = 5L * 60L * 1000L
        const val MAX_ORPHAN_SESSION_SPAN_MS = 30L * 60L * 1000L
    }

    private enum class ScreenState {
        UNKNOWN,
        INTERACTIVE,
        NON_INTERACTIVE
    }

    private data class OpenAppSession(
        val packageName: String,
        val startMs: Long,
        val isLaunch: Boolean,
        val triggeredByNotification: Boolean,
        val activeClasses: MutableSet<String> = mutableSetOf()
    )

    private data class RawClosedSession(
        val packageName: String,
        val startMs: Long,
        val endMs: Long,
        val isLaunch: Boolean,
        val triggeredByNotification: Boolean
    )

    /**
     * Processes chronologically ordered events (including lookback events prior to [windowStartMs])
     * and returns exact clipped telemetry for the window [[windowStartMs], [windowEndMs]).
     */
    fun computeWindow(
        events: List<RawUsageEvent>,
        windowStartMs: Long,
        windowEndMs: Long,
        nowMs: Long = windowEndMs,
        dayStartHour: Int = 0,
        zoneId: ZoneId = ZoneId.systemDefault(),
        excludedPackages: Set<String> = emptySet(),
        notifications: List<NotificationSignal> = emptyList()
    ): DailyComputationResult {
        val effectiveEndMs = minOf(windowEndMs, nowMs).coerceAtLeast(windowStartMs)
        val dayKey = TimeWindowUtils.computeDayKey(windowStartMs, dayStartHour, zoneId)
        val sortedEvents = events
            .filter { it.timestampMs <= effectiveEndMs }
            .sortedBy { it.timestampMs }
        val sortedNotifications = notifications.sortedBy { it.timestampMs }

        val hasKeyguardEvents = sortedEvents.any {
            it.eventType == RawUsageEvent.KEYGUARD_HIDDEN ||
                it.eventType == RawUsageEvent.KEYGUARD_SHOWN
        }

        var screenState = ScreenState.UNKNOWN
        var screenOnStartMs: Long? = null
        var lastValidEventMs: Long = windowStartMs - TimeWindowUtils.LOOKBACK_BUFFER_MS

        val openSessions = LinkedHashMap<String, OpenAppSession>()
        val closedRawSessions = mutableListOf<RawClosedSession>()
        val rawScreenIntervals = mutableListOf<ScreenInterval>()

        val unlockTimestamps = mutableListOf<Long>()
        val attributedNotificationIds = mutableSetOf<Long>()

        var lastResumedPackage: String? = null
        val lastPausedAtByPackage = mutableMapOf<String, Long>()

        fun findTriggeringNotification(packageName: String, eventTs: Long): NotificationSignal? {
            // Find the latest notification for this package posted within 30s before the pickup/resume
            var matched: NotificationSignal? = null
            for (notif in sortedNotifications) {
                if (notif.timestampMs > eventTs) break
                val delta = eventTs - notif.timestampMs
                if (notif.packageName == packageName && delta in 0L..NOTIFICATION_ATTRIBUTION_WINDOW_MS) {
                    matched = notif
                }
            }
            return matched
        }

        fun markNotificationsLedToUnlock(unlockTs: Long) {
            for (notif in sortedNotifications) {
                if (notif.timestampMs > unlockTs) break
                val delta = unlockTs - notif.timestampMs
                if (delta in 0L..NOTIFICATION_ATTRIBUTION_WINDOW_MS) {
                    attributedNotificationIds.add(notif.id)
                }
            }
        }

        fun closeAllOpenSessions(closeTimestampMs: Long) {
            if (openSessions.isEmpty()) return
            for (session in openSessions.values) {
                val endTs = closeTimestampMs.coerceAtLeast(session.startMs)
                if (endTs > session.startMs) {
                    closedRawSessions.add(
                        RawClosedSession(
                            packageName = session.packageName,
                            startMs = session.startMs,
                            endMs = endTs,
                            isLaunch = session.isLaunch,
                            triggeredByNotification = session.triggeredByNotification
                        )
                    )
                }
                lastPausedAtByPackage[session.packageName] = endTs
            }
            openSessions.clear()
        }

        fun closeScreenInterval(closeTimestampMs: Long) {
            val start = screenOnStartMs ?: return
            val end = closeTimestampMs.coerceAtLeast(start)
            if (end > start) {
                rawScreenIntervals.add(ScreenInterval(start, end))
            }
            screenOnStartMs = null
        }

        for (event in sortedEvents) {
            val ts = event.timestampMs
            when (event.eventType) {
                RawUsageEvent.SCREEN_INTERACTIVE -> {
                    if (screenState != ScreenState.INTERACTIVE) {
                        screenState = ScreenState.INTERACTIVE
                        screenOnStartMs = ts
                        if (!hasKeyguardEvents && ts in windowStartMs until effectiveEndMs) {
                            unlockTimestamps.add(ts)
                            markNotificationsLedToUnlock(ts)
                        }
                    }
                    lastValidEventMs = maxOf(lastValidEventMs, ts)
                }

                RawUsageEvent.SCREEN_NON_INTERACTIVE,
                RawUsageEvent.DEVICE_SHUTDOWN -> {
                    closeAllOpenSessions(ts)
                    closeScreenInterval(ts)
                    screenState = ScreenState.NON_INTERACTIVE
                    lastResumedPackage = null
                    lastValidEventMs = maxOf(lastValidEventMs, ts)
                }

                RawUsageEvent.DEVICE_STARTUP -> {
                    // Dead-battery crash guard: if sessions or screen-on were orphaned without
                    // SCREEN_NON_INTERACTIVE / DEVICE_SHUTDOWN, close them near last valid activity
                    // rather than counting powered-off hours.
                    if (openSessions.isNotEmpty()) {
                        for (session in openSessions.values) {
                            val candidateClose = if (lastValidEventMs > session.startMs) {
                                minOf(lastValidEventMs, session.startMs + MAX_ORPHAN_SESSION_SPAN_MS)
                            } else {
                                session.startMs + ORPHAN_INACTIVITY_CAP_MS
                            }
                            val safeEnd = minOf(ts, candidateClose).coerceAtLeast(session.startMs)
                            if (safeEnd > session.startMs) {
                                closedRawSessions.add(
                                    RawClosedSession(
                                        packageName = session.packageName,
                                        startMs = session.startMs,
                                        endMs = safeEnd,
                                        isLaunch = session.isLaunch,
                                        triggeredByNotification = session.triggeredByNotification
                                    )
                                )
                            }
                        }
                        openSessions.clear()
                    }
                    val openScreenStart = screenOnStartMs
                    if (openScreenStart != null) {
                        val candidateScreenClose = if (lastValidEventMs > openScreenStart) {
                            minOf(lastValidEventMs, openScreenStart + MAX_ORPHAN_SESSION_SPAN_MS)
                        } else {
                            openScreenStart + ORPHAN_INACTIVITY_CAP_MS
                        }
                        val safeScreenEnd = minOf(ts, candidateScreenClose).coerceAtLeast(openScreenStart)
                        if (safeScreenEnd > openScreenStart) {
                            rawScreenIntervals.add(ScreenInterval(openScreenStart, safeScreenEnd))
                        }
                        screenOnStartMs = null
                    }
                    screenState = ScreenState.NON_INTERACTIVE
                    lastResumedPackage = null
                    lastValidEventMs = maxOf(lastValidEventMs, ts)
                }

                RawUsageEvent.KEYGUARD_HIDDEN -> {
                    if (ts in windowStartMs until effectiveEndMs) {
                        unlockTimestamps.add(ts)
                        markNotificationsLedToUnlock(ts)
                    }
                    if (screenState == ScreenState.UNKNOWN) {
                        screenState = ScreenState.INTERACTIVE
                        screenOnStartMs = ts
                    }
                    lastValidEventMs = maxOf(lastValidEventMs, ts)
                }

                RawUsageEvent.ACTIVITY_RESUMED -> {
                    val pkg = event.packageName
                    if (pkg.isBlank()) {
                        lastValidEventMs = maxOf(lastValidEventMs, ts)
                        continue
                    }

                    // Strict Screen-Off guard: ignore ACTIVITY_RESUMED when screen is non-interactive.
                    if (screenState == ScreenState.NON_INTERACTIVE) {
                        lastValidEventMs = maxOf(lastValidEventMs, ts)
                        continue
                    }

                    // Lookback reconstruction: if first event in lookback buffer is ACTIVITY_RESUMED
                    // before any SCREEN_* event, screen was already interactive prior to buffer start.
                    if (screenState == ScreenState.UNKNOWN) {
                        screenState = ScreenState.INTERACTIVE
                        screenOnStartMs = ts
                    }

                    val existing = openSessions[pkg]
                    if (existing != null) {
                        if (event.className.isNotBlank()) {
                            existing.activeClasses.add(event.className)
                        }
                        lastResumedPackage = pkg
                        lastValidEventMs = maxOf(lastValidEventMs, ts)
                        continue
                    }

                    // Determine if this counts as a genuine launch (debounce <1.5s intra-package switches)
                    val lastPausedTs = lastPausedAtByPackage[pkg]
                    val isRapidIntraPackageBounce =
                        lastResumedPackage == pkg &&
                            lastPausedTs != null &&
                            (ts - lastPausedTs) in 0L until LAUNCH_DEBOUNCE_MS

                    val isLaunch = !isRapidIntraPackageBounce
                    val notifMatch = findTriggeringNotification(pkg, ts)
                    if (notifMatch != null && ts in windowStartMs until effectiveEndMs) {
                        attributedNotificationIds.add(notifMatch.id)
                    }

                    val session = OpenAppSession(
                        packageName = pkg,
                        startMs = ts,
                        isLaunch = isLaunch,
                        triggeredByNotification = notifMatch != null
                    )
                    if (event.className.isNotBlank()) {
                        session.activeClasses.add(event.className)
                    }
                    openSessions[pkg] = session
                    lastResumedPackage = pkg
                    lastValidEventMs = maxOf(lastValidEventMs, ts)
                }

                RawUsageEvent.ACTIVITY_PAUSED,
                RawUsageEvent.ACTIVITY_STOPPED -> {
                    val pkg = event.packageName
                    val existing = openSessions[pkg]
                    if (existing != null) {
                        val shouldClose = if (event.className.isBlank() || existing.activeClasses.isEmpty()) {
                            true
                        } else {
                            existing.activeClasses.remove(event.className)
                            existing.activeClasses.isEmpty()
                        }
                        if (shouldClose) {
                            openSessions.remove(pkg)
                            val endTs = ts.coerceAtLeast(existing.startMs)
                            if (endTs > existing.startMs) {
                                closedRawSessions.add(
                                    RawClosedSession(
                                        packageName = existing.packageName,
                                        startMs = existing.startMs,
                                        endMs = endTs,
                                        isLaunch = existing.isLaunch,
                                        triggeredByNotification = existing.triggeredByNotification
                                    )
                                )
                            }
                            lastPausedAtByPackage[pkg] = endTs
                        }
                    }
                    lastValidEventMs = maxOf(lastValidEventMs, ts)
                }

                else -> {
                    lastValidEventMs = maxOf(lastValidEventMs, ts)
                }
            }
        }

        // Clip any still-active sessions and active screen-on interval at effectiveEndMs
        closeAllOpenSessions(effectiveEndMs)
        closeScreenInterval(effectiveEndMs)

        // 1. Clip and merge Screen-On intervals to [windowStartMs, effectiveEndMs)
        val clippedScreenIntervals = mergeIntervals(
            rawScreenIntervals.mapNotNull { interval ->
                val s = maxOf(interval.startMs, windowStartMs)
                val e = minOf(interval.endMs, effectiveEndMs)
                if (e > s) ScreenInterval(s, e) else null
            }
        )

        val hourlyScreenOnMs = LongArray(24)
        var trueScreenOnMs = 0L
        for (interval in clippedScreenIntervals) {
            trueScreenOnMs += interval.durationMs
            val segments = TimeWindowUtils.splitByHourBoundary(
                startMs = interval.startMs,
                endMs = interval.endMs,
                dayStartHour = dayStartHour,
                zoneId = zoneId
            )
            for (seg in segments) {
                hourlyScreenOnMs[seg.hourBucket] += seg.durationMs
            }
        }

        // 2. Clip raw app sessions to [windowStartMs, effectiveEndMs), detect binges, and split by hour
        val computedSessions = mutableListOf<ComputedSession>()
        val nonExcludedAppIntervals = mutableListOf<ScreenInterval>()
        var totalNonExcludedForegroundMs = 0L
        var totalNonExcludedLaunches = 0
        var bingeCount = 0

        for (raw in closedRawSessions) {
            val clippedStart = maxOf(raw.startMs, windowStartMs)
            val clippedEnd = minOf(raw.endMs, effectiveEndMs)
            if (clippedEnd <= clippedStart) continue

            val clippedDuration = clippedEnd - clippedStart
            val isExcluded = raw.packageName in excludedPackages
            val launchOccurredInWindow = raw.isLaunch && raw.startMs >= windowStartMs

            if (!isExcluded) {
                totalNonExcludedForegroundMs += clippedDuration
                nonExcludedAppIntervals.add(ScreenInterval(clippedStart, clippedEnd))
                if (launchOccurredInWindow) {
                    totalNonExcludedLaunches++
                }
                if (clippedDuration > BINGE_SESSION_THRESHOLD_MS) {
                    bingeCount++
                }
            }

            val segments = TimeWindowUtils.splitByHourBoundary(
                startMs = clippedStart,
                endMs = clippedEnd,
                dayStartHour = dayStartHour,
                zoneId = zoneId
            )
            segments.forEachIndexed { index, seg ->
                computedSessions.add(
                    ComputedSession(
                        packageName = raw.packageName,
                        startTimeMs = seg.startMs,
                        endTimeMs = seg.endMs,
                        durationMs = seg.durationMs,
                        hourBucket = seg.hourBucket,
                        dayKey = seg.dayKey,
                        isLaunch = launchOccurredInWindow && index == 0,
                        triggeredByNotification = raw.triggeredByNotification && index == 0
                    )
                )
            }
        }

        // 3. Compute exact Split-Screen / PiP overlap via interval union
        val unionNonExcludedMs = mergeIntervals(nonExcludedAppIntervals).sumOf { it.durationMs }
        val totalAppOverlapMs = (totalNonExcludedForegroundMs - unionNonExcludedMs).coerceAtLeast(0L)

        // 4. Zombie Checks: screen-on spans < 15s with no sustained app session >= 15s
        val zombieCheckCount = clippedScreenIntervals.count { interval ->
            interval.durationMs in 1L until ZOMBIE_CHECK_THRESHOLD_MS &&
                nonExcludedAppIntervals.none { app ->
                    val overlapStart = maxOf(app.startMs, interval.startMs)
                    val overlapEnd = minOf(app.endMs, interval.endMs)
                    (overlapEnd - overlapStart) >= ZOMBIE_CHECK_THRESHOLD_MS
                }
        }

        // 5. Longest Phone-Free Streak within [windowStartMs, effectiveEndMs)
        val longestPhoneFreeMs = computeLongestPhoneFree(
            screenIntervals = clippedScreenIntervals,
            windowStartMs = windowStartMs,
            effectiveEndMs = effectiveEndMs
        )

        val firstPickupMs = clippedScreenIntervals.firstOrNull()?.startMs
        val lastPutdownMs = clippedScreenIntervals.lastOrNull()?.endMs

        return DailyComputationResult(
            dayKey = dayKey,
            windowStartMs = windowStartMs,
            windowEndMs = effectiveEndMs,
            trueScreenOnMs = trueScreenOnMs,
            totalAppForegroundMs = totalNonExcludedForegroundMs,
            totalAppOverlapMs = totalAppOverlapMs,
            hourlyScreenOnMs = hourlyScreenOnMs,
            unlockCount = unlockTimestamps.size,
            launchCount = totalNonExcludedLaunches,
            zombieCheckCount = zombieCheckCount,
            bingeSessionCount = bingeCount,
            longestPhoneFreeMs = longestPhoneFreeMs,
            firstPickupMs = firstPickupMs,
            lastPutdownMs = lastPutdownMs,
            sessions = computedSessions.sortedBy { it.startTimeMs },
            screenIntervals = clippedScreenIntervals,
            attributedNotificationIds = attributedNotificationIds
        )
    }

    private fun mergeIntervals(intervals: List<ScreenInterval>): List<ScreenInterval> {
        if (intervals.isEmpty()) return emptyList()
        val sorted = intervals.sortedBy { it.startMs }
        val merged = mutableListOf<ScreenInterval>()
        var current = sorted[0]
        for (i in 1 until sorted.size) {
            val next = sorted[i]
            if (next.startMs <= current.endMs) {
                current = ScreenInterval(current.startMs, maxOf(current.endMs, next.endMs))
            } else {
                merged.add(current)
                current = next
            }
        }
        merged.add(current)
        return merged
    }

    private fun computeLongestPhoneFree(
        screenIntervals: List<ScreenInterval>,
        windowStartMs: Long,
        effectiveEndMs: Long
    ): Long {
        if (effectiveEndMs <= windowStartMs) return 0L
        if (screenIntervals.isEmpty()) return effectiveEndMs - windowStartMs

        var maxGap = (screenIntervals.first().startMs - windowStartMs).coerceAtLeast(0L)
        for (i in 0 until screenIntervals.size - 1) {
            val gap = (screenIntervals[i + 1].startMs - screenIntervals[i].endMs).coerceAtLeast(0L)
            if (gap > maxGap) maxGap = gap
        }
        val tailGap = (effectiveEndMs - screenIntervals.last().endMs).coerceAtLeast(0L)
        if (tailGap > maxGap) maxGap = tailGap
        return maxGap
    }
}
