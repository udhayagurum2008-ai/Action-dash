package com.example

import com.example.engine.NotificationSignal
import com.example.engine.RawUsageEvent
import com.example.engine.TimeWindowUtils
import com.example.engine.UsageAccuracyEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * Deterministic JVM verification suite for PulseZero's UsageAccuracyEngine.
 * Covers all 6 mandatory accuracy invariants plus custom day-start hour and notification attribution.
 */
class UsageAccuracyEngineTest {

    private lateinit var engine: UsageAccuracyEngine
    private val utcZone: ZoneId = ZoneId.of("UTC")

    private fun epochUtc(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0, second: Int = 0): Long {
        return LocalDate.of(year, month, day)
            .atTime(hour, minute, second)
            .atZone(utcZone)
            .toInstant()
            .toEpochMilli()
    }

    @Before
    fun setUp() {
        engine = UsageAccuracyEngine()
    }

    /**
     * Invariant 1: SCREEN_NON_INTERACTIVE immediately closes active foreground sessions at the
     * screen-off timestamp, preventing overnight phantom counting when OEMs skip ACTIVITY_PAUSED.
     * Also verifies ACTIVITY_RESUMED emitted while screen is non-interactive is strictly ignored.
     */
    @Test
    fun screenOffClosesActiveForegroundSessionsImmediatelyAndIgnoresBackgroundResumes() {
        val (dayStart, dayEnd) = TimeWindowUtils.dayBounds("2026-12-03", 0, utcZone)
        val t10_00 = epochUtc(2026, 12, 3, 10, 0)
        val t10_10 = epochUtc(2026, 12, 3, 10, 10)
        val t10_15 = epochUtc(2026, 12, 3, 10, 15) // Phantom resume while screen is OFF
        val t11_00 = epochUtc(2026, 12, 3, 11, 0)

        val events = listOf(
            RawUsageEvent("android", "", RawUsageEvent.SCREEN_INTERACTIVE, t10_00),
            RawUsageEvent("android", "", RawUsageEvent.KEYGUARD_HIDDEN, t10_00),
            RawUsageEvent("com.social.app", "MainActivity", RawUsageEvent.ACTIVITY_RESUMED, t10_00),
            // OEM fails to emit ACTIVITY_PAUSED before screen turns off at 10:10
            RawUsageEvent("android", "", RawUsageEvent.SCREEN_NON_INTERACTIVE, t10_10),
            // Spurious ACTIVITY_RESUMED while screen is still non-interactive
            RawUsageEvent("com.phantom.app", "BgActivity", RawUsageEvent.ACTIVITY_RESUMED, t10_15),
            RawUsageEvent("com.phantom.app", "BgActivity", RawUsageEvent.ACTIVITY_PAUSED, t11_00)
        )

        val result = engine.computeWindow(
            events = events,
            windowStartMs = dayStart,
            windowEndMs = dayEnd,
            nowMs = dayEnd,
            dayStartHour = 0,
            zoneId = utcZone
        )

        val expected10Min = 10L * 60L * 1000L
        assertEquals(expected10Min, result.trueScreenOnMs)
        assertEquals(expected10Min, result.totalAppForegroundMs)
        assertEquals(1, result.unlockCount)
        assertEquals(1, result.sessions.size)
        assertEquals("com.social.app", result.sessions.first().packageName)
        assertEquals(t10_10, result.sessions.first().endTimeMs)
        assertTrue(result.sessions.none { it.packageName == "com.phantom.app" })
    }

    /**
     * Invariant 2: Split-screen / PiP overlap does not inflate True Screen-On Time.
     * Two apps resumed concurrently for 10 minutes yield 10m True Screen-On Time, 20m sum of app times,
     * and 10m explicitly tracked overlap.
     */
    @Test
    fun splitScreenOverlapDoesNotInflateTrueScreenOnTime() {
        val (dayStart, dayEnd) = TimeWindowUtils.dayBounds("2026-12-03", 0, utcZone)
        val t14_00 = epochUtc(2026, 12, 3, 14, 0)
        val t14_05 = epochUtc(2026, 12, 3, 14, 5)
        val t14_15 = epochUtc(2026, 12, 3, 14, 15)
        val t14_20 = epochUtc(2026, 12, 3, 14, 20)

        val events = listOf(
            RawUsageEvent("android", "", RawUsageEvent.SCREEN_INTERACTIVE, t14_00),
            RawUsageEvent("com.video.player", "PlayerActivity", RawUsageEvent.ACTIVITY_RESUMED, t14_00),
            // User enters Split-Screen / PiP with Notes at 14:05; Video remains resumed!
            RawUsageEvent("com.notes.app", "EditorActivity", RawUsageEvent.ACTIVITY_RESUMED, t14_05),
            RawUsageEvent("com.notes.app", "EditorActivity", RawUsageEvent.ACTIVITY_PAUSED, t14_15),
            RawUsageEvent("com.video.player", "PlayerActivity", RawUsageEvent.ACTIVITY_PAUSED, t14_20),
            RawUsageEvent("android", "", RawUsageEvent.SCREEN_NON_INTERACTIVE, t14_20)
        )

        val result = engine.computeWindow(
            events = events,
            windowStartMs = dayStart,
            windowEndMs = dayEnd,
            nowMs = dayEnd,
            dayStartHour = 0,
            zoneId = utcZone
        )

        val twentyMin = 20L * 60L * 1000L
        val tenMin = 10L * 60L * 1000L
        val thirtyMin = 30L * 60L * 1000L

        assertEquals(twentyMin, result.trueScreenOnMs)
        assertEquals(thirtyMin, result.totalAppForegroundMs)
        assertEquals(tenMin, result.totalAppOverlapMs)

        val videoMs = result.sessions.filter { it.packageName == "com.video.player" }.sumOf { it.durationMs }
        val notesMs = result.sessions.filter { it.packageName == "com.notes.app" }.sumOf { it.durationMs }
        assertEquals(twentyMin, videoMs)
        assertEquals(tenMin, notesMs)
    }

    /**
     * Invariant 3: Sessions spanning midnight split accurately across day boundaries and hourly buckets.
     */
    @Test
    fun sessionsSpanningMidnightSplitAccuratelyAcrossDayBoundaries() {
        val (day1Start, day1End) = TimeWindowUtils.dayBounds("2026-12-03", 0, utcZone)
        val (day2Start, day2End) = TimeWindowUtils.dayBounds("2026-12-04", 0, utcZone)

        val t23_45 = epochUtc(2026, 12, 3, 23, 45)
        val t00_25 = epochUtc(2026, 12, 4, 0, 25)

        val events = listOf(
            RawUsageEvent("android", "", RawUsageEvent.SCREEN_INTERACTIVE, t23_45),
            RawUsageEvent("com.reader.app", "BookActivity", RawUsageEvent.ACTIVITY_RESUMED, t23_45),
            RawUsageEvent("com.reader.app", "BookActivity", RawUsageEvent.ACTIVITY_PAUSED, t00_25),
            RawUsageEvent("android", "", RawUsageEvent.SCREEN_NON_INTERACTIVE, t00_25)
        )

        val day1Result = engine.computeWindow(
            events = events,
            windowStartMs = day1Start,
            windowEndMs = day1End,
            nowMs = day2End,
            dayStartHour = 0,
            zoneId = utcZone
        )
        val day2Result = engine.computeWindow(
            events = events,
            windowStartMs = day2Start,
            windowEndMs = day2End,
            nowMs = day2End,
            dayStartHour = 0,
            zoneId = utcZone
        )

        val fifteenMin = 15L * 60L * 1000L
        val twentyFiveMin = 25L * 60L * 1000L

        assertEquals("2026-12-03", day1Result.dayKey)
        assertEquals(fifteenMin, day1Result.trueScreenOnMs)
        assertEquals(fifteenMin, day1Result.hourlyScreenOnMs[23])
        assertEquals(1, day1Result.sessions.size)
        assertEquals(23, day1Result.sessions.first().hourBucket)
        assertEquals(true, day1Result.sessions.first().isLaunch)

        assertEquals("2026-12-04", day2Result.dayKey)
        assertEquals(twentyFiveMin, day2Result.trueScreenOnMs)
        assertEquals(twentyFiveMin, day2Result.hourlyScreenOnMs[0])
        assertEquals(1, day2Result.sessions.size)
        assertEquals(0, day2Result.sessions.first().hourBucket)
        // Session started on Day 1, so it must NOT inflate launch count on Day 2
        assertEquals(false, day2Result.sessions.first().isLaunch)
    }

    /**
     * Invariant 4: Pre-midnight active apps are reconstructed via the 2-hour lookback buffer
     * and clipped cleanly to dayStart.
     */
    @Test
    fun preMidnightActiveAppsAreClippedToDayStartViaLookbackBuffer() {
        val (dayStart, dayEnd) = TimeWindowUtils.dayBounds("2026-12-04", 0, utcZone)
        val t22_30 = epochUtc(2026, 12, 3, 22, 30) // 1.5 hours before midnight (within 2h buffer)
        val t00_18 = epochUtc(2026, 12, 4, 0, 18)

        val events = listOf(
            RawUsageEvent("android", "", RawUsageEvent.SCREEN_INTERACTIVE, t22_30),
            RawUsageEvent("com.chat.app", "ChatActivity", RawUsageEvent.ACTIVITY_RESUMED, t22_30),
            RawUsageEvent("com.chat.app", "ChatActivity", RawUsageEvent.ACTIVITY_PAUSED, t00_18),
            RawUsageEvent("android", "", RawUsageEvent.SCREEN_NON_INTERACTIVE, t00_18)
        )

        val result = engine.computeWindow(
            events = events,
            windowStartMs = dayStart,
            windowEndMs = dayEnd,
            nowMs = dayEnd,
            dayStartHour = 0,
            zoneId = utcZone
        )

        val eighteenMin = 18L * 60L * 1000L
        assertEquals(eighteenMin, result.trueScreenOnMs)
        assertEquals(eighteenMin, result.totalAppForegroundMs)
        assertEquals(1, result.sessions.size)
        assertEquals(dayStart, result.sessions.first().startTimeMs)
        assertEquals(t00_18, result.sessions.first().endTimeMs)
    }

    /**
     * Invariant 5: Rapid intra-app activity switches (< 1.5s) are debounced to 1 launch.
     */
    @Test
    fun rapidIntraAppActivitySwitchesAreDebouncedToOneLaunch() {
        val (dayStart, dayEnd) = TimeWindowUtils.dayBounds("2026-12-03", 0, utcZone)
        val t09_00_00 = epochUtc(2026, 12, 3, 9, 0, 0)
        val t09_00_05 = epochUtc(2026, 12, 3, 9, 0, 5)
        val t09_00_06 = t09_00_05 + 400L // 400ms later: internal screen navigation inside same package
        val t09_00_15 = epochUtc(2026, 12, 3, 9, 0, 15)
        val t09_00_16 = t09_00_15 + 800L // 800ms later: another rapid activity switch
        val t09_01_00 = epochUtc(2026, 12, 3, 9, 1, 0)

        val events = listOf(
            RawUsageEvent("android", "", RawUsageEvent.SCREEN_INTERACTIVE, t09_00_00),
            RawUsageEvent("com.shop.app", "HomeActivity", RawUsageEvent.ACTIVITY_RESUMED, t09_00_00),
            RawUsageEvent("com.shop.app", "HomeActivity", RawUsageEvent.ACTIVITY_PAUSED, t09_00_05),
            RawUsageEvent("com.shop.app", "DetailActivity", RawUsageEvent.ACTIVITY_RESUMED, t09_00_06),
            RawUsageEvent("com.shop.app", "DetailActivity", RawUsageEvent.ACTIVITY_PAUSED, t09_00_15),
            RawUsageEvent("com.shop.app", "CheckoutActivity", RawUsageEvent.ACTIVITY_RESUMED, t09_00_16),
            RawUsageEvent("com.shop.app", "CheckoutActivity", RawUsageEvent.ACTIVITY_PAUSED, t09_01_00),
            RawUsageEvent("android", "", RawUsageEvent.SCREEN_NON_INTERACTIVE, t09_01_00)
        )

        val result = engine.computeWindow(
            events = events,
            windowStartMs = dayStart,
            windowEndMs = dayEnd,
            nowMs = dayEnd,
            dayStartHour = 0,
            zoneId = utcZone
        )

        assertEquals(1, result.launchCount)
        assertEquals(1, result.sessions.count { it.isLaunch })
    }

    /**
     * Invariant 6: Dead-battery crash / DEVICE_STARTUP closes orphaned sessions safely
     * without counting powered-off hours.
     */
    @Test
    fun deadBatteryDeviceStartupClosesOrphanedSessionsSafely() {
        val (dayStart, dayEnd) = TimeWindowUtils.dayBounds("2026-12-03", 0, utcZone)
        val t01_00 = epochUtc(2026, 12, 3, 1, 0)
        val t08_00 = epochUtc(2026, 12, 3, 8, 0) // Phone died shortly after 01:00 and booted at 08:00

        val events = listOf(
            RawUsageEvent("android", "", RawUsageEvent.SCREEN_INTERACTIVE, t01_00),
            RawUsageEvent("com.game.app", "GameActivity", RawUsageEvent.ACTIVITY_RESUMED, t01_00),
            // No ACTIVITY_PAUSED, no SCREEN_NON_INTERACTIVE, no DEVICE_SHUTDOWN (battery died)
            RawUsageEvent("android", "", RawUsageEvent.DEVICE_STARTUP, t08_00)
        )

        val result = engine.computeWindow(
            events = events,
            windowStartMs = dayStart,
            windowEndMs = dayEnd,
            nowMs = dayEnd,
            dayStartHour = 0,
            zoneId = utcZone
        )

        // Orphaned session must be capped at ORPHAN_INACTIVITY_CAP_MS (5 minutes), NOT 7 hours!
        assertEquals(UsageAccuracyEngine.ORPHAN_INACTIVITY_CAP_MS, result.trueScreenOnMs)
        assertEquals(UsageAccuracyEngine.ORPHAN_INACTIVITY_CAP_MS, result.totalAppForegroundMs)
        assertTrue(result.trueScreenOnMs < 10L * 60L * 1000L)
    }

    /**
     * Bonus verification: Notification-to-unlock 30s attribution + Zombie Check + Binge detection.
     */
    @Test
    fun notificationAttributionAndMicroHabitDiagnosticsWorkAccurately() {
        val (dayStart, dayEnd) = TimeWindowUtils.dayBounds("2026-12-03", 0, utcZone)
        val t12_00_00 = epochUtc(2026, 12, 3, 12, 0, 0)
        val t12_00_10 = epochUtc(2026, 12, 3, 12, 0, 10)
        val t12_35_10 = epochUtc(2026, 12, 3, 12, 35, 10) // 35-min binge session
        val t15_00_00 = epochUtc(2026, 12, 3, 15, 0, 0)
        val t15_00_08 = epochUtc(2026, 12, 3, 15, 0, 8) // 8-sec zombie check

        val notifications = listOf(
            NotificationSignal(id = 42L, packageName = "com.instagram.android", timestampMs = t12_00_00)
        )

        val events = listOf(
            RawUsageEvent("android", "", RawUsageEvent.SCREEN_INTERACTIVE, t12_00_10),
            RawUsageEvent("android", "", RawUsageEvent.KEYGUARD_HIDDEN, t12_00_10),
            RawUsageEvent("com.instagram.android", "FeedActivity", RawUsageEvent.ACTIVITY_RESUMED, t12_00_10),
            RawUsageEvent("com.instagram.android", "FeedActivity", RawUsageEvent.ACTIVITY_PAUSED, t12_35_10),
            RawUsageEvent("android", "", RawUsageEvent.SCREEN_NON_INTERACTIVE, t12_35_10),
            // Zombie check: 8s screen-on with no sustained session
            RawUsageEvent("android", "", RawUsageEvent.SCREEN_INTERACTIVE, t15_00_00),
            RawUsageEvent("android", "", RawUsageEvent.KEYGUARD_HIDDEN, t15_00_00),
            RawUsageEvent("android", "", RawUsageEvent.SCREEN_NON_INTERACTIVE, t15_00_08)
        )

        val result = engine.computeWindow(
            events = events,
            windowStartMs = dayStart,
            windowEndMs = dayEnd,
            nowMs = dayEnd,
            dayStartHour = 0,
            zoneId = utcZone,
            notifications = notifications
        )

        assertTrue(42L in result.attributedNotificationIds)
        assertTrue(result.sessions.any { it.packageName == "com.instagram.android" && it.triggeredByNotification })
        assertEquals(1, result.bingeSessionCount)
        assertEquals(1, result.zombieCheckCount)
        assertEquals(2, result.unlockCount)
    }
}
