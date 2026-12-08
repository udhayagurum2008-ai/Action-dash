package com.example.system

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import com.example.engine.RawUsageEvent
import com.example.engine.TimeWindowUtils

/**
 * Reads raw Android UsageEvents strictly via UsageStatsManager.queryEvents() with a 2-hour
 * pre-window lookback buffer. Never calls queryUsageStats(INTERVAL_DAILY).
 */
class AndroidUsageEventSource(private val context: Context) {

    fun fetchEventsForWindow(
        windowStartMs: Long,
        windowEndMs: Long
    ): List<RawUsageEvent> {
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyList()

        val queryStart = (windowStartMs - TimeWindowUtils.LOOKBACK_BUFFER_MS).coerceAtLeast(0L)
        if (windowEndMs <= queryStart) return emptyList()

        val usageEvents = runCatching {
            manager.queryEvents(queryStart, windowEndMs)
        }.getOrNull() ?: return emptyList()

        val list = mutableListOf<RawUsageEvent>()
        val event = UsageEvents.Event()
        while (usageEvents.hasNextEvent()) {
            usageEvents.getNextEvent(event)
            list.add(
                RawUsageEvent(
                    packageName = event.packageName ?: "",
                    className = event.className ?: "",
                    eventType = event.eventType,
                    timestampMs = event.timeStamp
                )
            )
        }
        return list
    }
}
