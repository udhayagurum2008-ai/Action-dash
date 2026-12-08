package com.example.engine

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Time-window and day-boundary utilities supporting customizable day start hours (00:00–05:00)
 * and DST-safe local hour splitting.
 */
object TimeWindowUtils {
    const val LOOKBACK_BUFFER_MS: Long = 2L * 60L * 60L * 1000L
    private val DAY_KEY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun formatDayKey(date: LocalDate): String = date.format(DAY_KEY_FORMATTER)

    fun parseDayKey(dayKey: String): LocalDate = LocalDate.parse(dayKey, DAY_KEY_FORMATTER)

    /**
     * Resolves the logical day key for an epoch timestamp given a custom day reset hour (0..5).
     * Example: with dayStartHour = 4, 02:30 AM on Dec 4 still belongs to "2026-12-03".
     */
    fun computeDayKey(
        epochMs: Long,
        dayStartHour: Int = 0,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val clampedStart = dayStartHour.coerceIn(0, 5)
        val zdt = Instant.ofEpochMilli(epochMs).atZone(zoneId)
        val logicalDate = if (zdt.hour < clampedStart) {
            zdt.toLocalDate().minusDays(1)
        } else {
            zdt.toLocalDate()
        }
        return formatDayKey(logicalDate)
    }

    /**
     * Returns the exact [dayStartMs, dayEndMs) epoch bounds for a logical day,
     * naturally handling 23h and 25h Daylight Saving Time transitions.
     */
    fun dayBounds(
        dayKey: String,
        dayStartHour: Int = 0,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<Long, Long> {
        val clampedStart = dayStartHour.coerceIn(0, 5)
        val date = parseDayKey(dayKey)
        val startMs = date.atTime(clampedStart, 0).atZone(zoneId).toInstant().toEpochMilli()
        val endMs = date.plusDays(1).atTime(clampedStart, 0).atZone(zoneId).toInstant().toEpochMilli()
        return startMs to endMs
    }

    fun todayKey(
        nowMs: Long = System.currentTimeMillis(),
        dayStartHour: Int = 0,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String = computeDayKey(nowMs, dayStartHour, zoneId)

    /**
     * Splits an interval [startMs, endMs) across every local HH:00 boundary (DST-safe).
     */
    fun splitByHourBoundary(
        startMs: Long,
        endMs: Long,
        dayStartHour: Int = 0,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<HourSegment> {
        if (endMs <= startMs) return emptyList()
        val result = mutableListOf<HourSegment>()
        var cursor = startMs
        while (cursor < endMs) {
            val zdt = Instant.ofEpochMilli(cursor).atZone(zoneId)
            val nextHourInstant = zdt.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant()
            val nextBoundaryMs = nextHourInstant.toEpochMilli()
            val segEnd = minOf(endMs, if (nextBoundaryMs > cursor) nextBoundaryMs else endMs)
            result.add(
                HourSegment(
                    startMs = cursor,
                    endMs = segEnd,
                    hourBucket = zdt.hour,
                    dayKey = computeDayKey(cursor, dayStartHour, zoneId)
                )
            )
            cursor = segEnd
        }
        return result
    }
}

data class HourSegment(
    val startMs: Long,
    val endMs: Long,
    val hourBucket: Int,
    val dayKey: String
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}
