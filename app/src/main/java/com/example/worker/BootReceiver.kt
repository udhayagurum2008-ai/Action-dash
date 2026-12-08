package com.example.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Reschedules periodic archival sync immediately after device reboot so UsageEvents ingestion
 * survives restarts cleanly.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            UsageSyncWorker.schedulePeriodicSync(context)
            UsageSyncWorker.enqueueImmediateSync(context)
        }
    }
}
