package com.example.data.repository

import com.example.data.local.AppPreferenceEntity
import com.example.data.local.AppSessionEntity
import com.example.data.local.DailySummaryEntity
import com.example.data.local.FocusRuleEntity
import com.example.data.local.FocusRuleType
import com.example.data.local.NotificationLogEntity
import com.example.engine.TimeWindowUtils
import com.example.system.AppMetadataResolver
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

data class SampleDataset(
    val summaries: List<DailySummaryEntity>,
    val sessions: List<AppSessionEntity>,
    val notifications: List<NotificationLogEntity>,
    val preferences: List<AppPreferenceEntity>,
    val focusRules: List<FocusRuleEntity>
)

/**
 * Generates a realistic, deterministic 30-day offline sample dataset so PulseZero's full
 * telemetry UI, hourly filters, split-screen overlap banner, session timelines, and notification
 * hijack attribution can be inspected immediately before Usage Access is granted.
 */
object SampleDataGenerator {

    private data class SampleAppSpec(
        val pkg: String,
        val name: String,
        val category: String,
        val excluded: Boolean = false
    )

    private val sampleApps = listOf(
        SampleAppSpec("com.instagram.android", "Instagram", AppMetadataResolver.CATEGORY_SOCIAL),
        SampleAppSpec("com.google.android.youtube", "YouTube", AppMetadataResolver.CATEGORY_ENTERTAINMENT),
        SampleAppSpec("com.reddit.frontpage", "Reddit", AppMetadataResolver.CATEGORY_SOCIAL),
        SampleAppSpec("com.whatsapp", "WhatsApp", AppMetadataResolver.CATEGORY_COMMUNICATION),
        SampleAppSpec("com.Slack", "Slack", AppMetadataResolver.CATEGORY_COMMUNICATION),
        SampleAppSpec("md.obsidian", "Obsidian", AppMetadataResolver.CATEGORY_PRODUCTIVITY),
        SampleAppSpec("com.android.chrome", "Chrome", AppMetadataResolver.CATEGORY_PRODUCTIVITY),
        SampleAppSpec("com.twitter.android", "X", AppMetadataResolver.CATEGORY_SOCIAL),
        SampleAppSpec("com.spotify.music", "Spotify", AppMetadataResolver.CATEGORY_ENTERTAINMENT, excluded = true),
        SampleAppSpec("com.google.android.apps.maps", "Google Maps", AppMetadataResolver.CATEGORY_UTILITIES, excluded = true)
    )

    fun generate(
        dayStartHour: Int = 0,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowMs: Long = System.currentTimeMillis()
    ): SampleDataset {
        val todayKey = TimeWindowUtils.todayKey(nowMs, dayStartHour, zoneId)
        val todayDate = TimeWindowUtils.parseDayKey(todayKey)

        val summaries = mutableListOf<DailySummaryEntity>()
        val allSessions = mutableListOf<AppSessionEntity>()
        val allNotifications = mutableListOf<NotificationLogEntity>()
        var nextSessionId = 1L
        var nextNotifId = 1L

        val rng = Random(20261203L)

        for (daysAgo in 29 downTo 0) {
            val date = todayDate.minusDays(daysAgo.toLong())
            val dayKey = TimeWindowUtils.formatDayKey(date)
            val (dayStartMs, dayEndMs) = TimeWindowUtils.dayBounds(dayKey, dayStartHour, zoneId)
            val capEndMs = if (daysAgo == 0) minOf(nowMs, dayEndMs) else dayEndMs

            val hourly = LongArray(24)
            var totalAppFg = 0L
            var overlapMs = 0L
            var launches = 0
            var binges = 0
            var firstPickup: Long? = null
            var lastPutdown: Long? = null

            // Curated realistic session blocks across morning, midday, afternoon, evening
            val scheduleSlots = listOf(
                Triple(7, 14, "com.whatsapp"),
                Triple(8, 22, "com.instagram.android"),
                Triple(9, 18, "com.Slack"),
                Triple(10, 26, "md.obsidian"),
                Triple(11, 15, "com.android.chrome"),
                Triple(12, 34, "com.google.android.youtube"), // Binge (>30m) + PiP overlap
                Triple(13, 19, "com.reddit.frontpage"),
                Triple(15, 12, "com.Slack"),
                Triple(16, 17, "com.twitter.android"),
                Triple(18, 24, "com.instagram.android"),
                Triple(19, 28, "com.google.android.youtube"),
                Triple(20, 16, "com.whatsapp"),
                Triple(21, 21, "com.reddit.frontpage"),
                Triple(22, 14, "com.instagram.android")
            )

            val scale = if (daysAgo == 0) 1.0 else (0.72 + rng.nextDouble() * 0.52)

            for ((idx, slot) in scheduleSlots.withIndex()) {
                val (hour, baseMins, pkg) = slot
                val slotStart = date.atTime(hour, (idx * 7) % 35)
                    .atZone(zoneId).toInstant().toEpochMilli()
                if (slotStart < dayStartMs || slotStart >= capEndMs) continue

                val durMins = (baseMins * scale).toInt().coerceIn(4, 46)
                val durMs = durMins * 60_000L + (rng.nextInt(10, 55) * 1000L)
                val slotEnd = minOf(slotStart + durMs, capEndMs)
                if (slotEnd <= slotStart) continue

                val actualDur = slotEnd - slotStart
                val triggeredByNotif = pkg in setOf("com.instagram.android", "com.whatsapp", "com.Slack", "com.twitter.android") &&
                    (idx % 2 == 0 || rng.nextFloat() < 0.65f)

                if (firstPickup == null || slotStart < firstPickup) firstPickup = slotStart
                if (lastPutdown == null || slotEnd > lastPutdown) lastPutdown = slotEnd

                if (actualDur > 30L * 60_000L) binges++

                val segments = TimeWindowUtils.splitByHourBoundary(slotStart, slotEnd, dayStartHour, zoneId)
                segments.forEachIndexed { segIdx, seg ->
                    allSessions.add(
                        AppSessionEntity(
                            id = nextSessionId++,
                            packageName = pkg,
                            startTimeMs = seg.startMs,
                            endTimeMs = seg.endMs,
                            durationMs = seg.durationMs,
                            hourBucket = seg.hourBucket,
                            dayKey = dayKey,
                            isLaunch = segIdx == 0,
                            triggeredByNotification = triggeredByNotif && segIdx == 0
                        )
                    )
                    hourly[seg.hourBucket] = (hourly[seg.hourBucket] + seg.durationMs)
                        .coerceAtMost(60L * 60_000L)
                }
                totalAppFg += actualDur
                launches++

                // Simulate a realistic Split-Screen / PiP session during lunch YouTube + Obsidian
                if (hour == 12 && pkg == "com.google.android.youtube") {
                    val pipStart = slotStart + 5 * 60_000L
                    val pipEnd = minOf(pipStart + 11 * 60_000L, slotEnd)
                    if (pipEnd > pipStart) {
                        val pipDur = pipEnd - pipStart
                        overlapMs += pipDur
                        totalAppFg += pipDur
                        launches++
                        allSessions.add(
                            AppSessionEntity(
                                id = nextSessionId++,
                                packageName = "md.obsidian",
                                startTimeMs = pipStart,
                                endTimeMs = pipEnd,
                                durationMs = pipDur,
                                hourBucket = 12,
                                dayKey = dayKey,
                                isLaunch = true,
                                triggeredByNotification = false
                            )
                        )
                    }
                }
            }

            // Notification attribution logs (explicitly showcasing hijack rates)
            val notifCounts = listOf(
                Triple("com.instagram.android", 24, 16), // 67% hijack rate
                Triple("com.whatsapp", 31, 17),          // 55% hijack rate
                Triple("com.twitter.android", 15, 9),    // 60% hijack rate
                Triple("com.Slack", 19, 8),              // 42% hijack rate
                Triple("com.reddit.frontpage", 11, 5)    // 45% hijack rate
            )
            var dayNotifs = 0
            for ((pkg, count, hijacks) in notifCounts) {
                val adjCount = if (daysAgo == 0) count else (count * scale).toInt().coerceAtLeast(3)
                val adjHijacks = ((hijacks.toFloat() / count) * adjCount).toInt().coerceAtMost(adjCount)
                for (n in 0 until adjCount) {
                    val ts = dayStartMs + ((n + 1) * (capEndMs - dayStartMs) / (adjCount + 2))
                    allNotifications.add(
                        NotificationLogEntity(
                            id = nextNotifId++,
                            packageName = pkg,
                            timestampMs = ts,
                            dayKey = dayKey,
                            ledToUnlockWithin30s = n < adjHijacks
                        )
                    )
                    dayNotifs++
                }
            }

            val trueScreenOnMs = (totalAppFg - overlapMs).coerceAtLeast(0L)
            val unlocks = (36 * scale).toInt().coerceAtLeast(18)
            val zombieChecks = (9 * scale).toInt().coerceAtLeast(3)
            val longestPhoneFree = (142L * 60_000L + rng.nextLong(-25, 45) * 60_000L)
                .coerceAtLeast(45L * 60_000L)

            summaries.add(
                DailySummaryEntity(
                    dayKey = dayKey,
                    trueScreenOnMs = trueScreenOnMs,
                    totalAppForegroundMs = totalAppFg,
                    totalAppOverlapMs = overlapMs,
                    hourlyScreenOnCsv = DailySummaryEntity.encodeHourly(hourly),
                    unlockCount = unlocks,
                    launchCount = launches,
                    notificationCount = dayNotifs,
                    zombieCheckCount = zombieChecks,
                    bingeSessionCount = binges.coerceAtLeast(1),
                    longestPhoneFreeMs = longestPhoneFree,
                    firstPickupMs = firstPickup,
                    lastPutdownMs = lastPutdown,
                    isExact = true,
                    lastSyncedMs = nowMs
                )
            )
        }

        val prefs = sampleApps.map { spec ->
            AppPreferenceEntity(
                packageName = spec.pkg,
                displayName = spec.name,
                category = spec.category,
                isExcludedFromScreenTime = spec.excluded,
                isSystemAutoExcluded = false
            )
        }

        val rules = listOf(
            FocusRuleEntity(
                id = 1L,
                name = "Social Media Bundle",
                ruleType = FocusRuleType.APP_GROUP_LIMIT.name,
                packagesCsv = "com.instagram.android,com.twitter.android,com.reddit.frontpage",
                dailyLimitMinutes = 60,
                isEnabled = true,
                mindfulFrictionSeconds = 5
            ),
            FocusRuleEntity(
                id = 2L,
                name = "Deep Work Block",
                ruleType = FocusRuleType.FOCUS_SCHEDULE.name,
                packagesCsv = "com.instagram.android,com.google.android.youtube,com.reddit.frontpage,com.twitter.android",
                startMinuteOfDay = 9 * 60,
                endMinuteOfDay = 12 * 60,
                daysOfWeekCsv = "1,2,3,4,5",
                isEnabled = true,
                mindfulFrictionSeconds = 10
            ),
            FocusRuleEntity(
                id = 3L,
                name = "Bedtime Wind-Down",
                ruleType = FocusRuleType.BEDTIME_MODE.name,
                packagesCsv = "com.instagram.android,com.google.android.youtube,com.reddit.frontpage,com.twitter.android,com.Slack",
                startMinuteOfDay = 22 * 60 + 30,
                endMinuteOfDay = 7 * 60,
                daysOfWeekCsv = "1,2,3,4,5,6,7",
                isEnabled = true,
                mindfulFrictionSeconds = 5,
                windDownMinutesBefore = 30
            )
        )

        return SampleDataset(
            summaries = summaries,
            sessions = allSessions,
            notifications = allNotifications,
            preferences = prefs,
            focusRules = rules
        )
    }
}
