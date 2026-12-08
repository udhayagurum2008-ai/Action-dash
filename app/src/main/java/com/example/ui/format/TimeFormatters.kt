package com.example.ui.format

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

object TimeFormatters {
    private val clockFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    private val shortDateFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    private val dayOfWeekFormatter = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())

    fun formatDuration(ms: Long): String {
        val safeMs = ms.coerceAtLeast(0L)
        val totalSeconds = safeMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }

    fun formatDurationCompact(ms: Long): String {
        val safeMs = ms.coerceAtLeast(0L)
        val totalMinutes = safeMs / 60_000L
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h"
            totalMinutes > 0 -> "${totalMinutes}m"
            safeMs >= 1000L -> "${safeMs / 1000L}s"
            else -> "0m"
        }
    }

    fun formatClock(epochMs: Long?, zoneId: ZoneId = ZoneId.systemDefault()): String {
        if (epochMs == null || epochMs <= 0L) return "--:--"
        return Instant.ofEpochMilli(epochMs).atZone(zoneId).format(clockFormatter)
    }

    fun formatHourLabel(hour: Int): String = String.format(Locale.getDefault(), "%02d:00", hour % 24)

    fun formatMinuteOfDay(minuteOfDay: Int): String {
        val h = (minuteOfDay / 60) % 24
        val m = minuteOfDay % 60
        return String.format(Locale.getDefault(), "%02d:%02d", h, m)
    }

    fun formatShortDate(dayKey: String): String =
        runCatching { LocalDate.parse(dayKey).format(shortDateFormatter) }.getOrDefault(dayKey)

    fun formatDayOfWeek(dayKey: String): String =
        runCatching { LocalDate.parse(dayKey).format(dayOfWeekFormatter) }.getOrDefault(dayKey)

    fun formatDeltaVsAverage(todayMs: Long, sevenDayAvgMs: Long): Pair<String, Boolean> {
        if (sevenDayAvgMs <= 0L) return "Baseline building" to true
        val diffMs = todayMs - sevenDayAvgMs
        val pct = ((diffMs.toDouble() / sevenDayAvgMs.toDouble()) * 100.0).toInt()
        val sign = if (pct > 0) "+" else ""
        val deltaText = "${sign}${pct}% (${if (diffMs >= 0) "+" else "-"}${formatDurationCompact(abs(diffMs))}) vs 7d avg"
        return deltaText to (diffMs <= 0L)
    }
}
