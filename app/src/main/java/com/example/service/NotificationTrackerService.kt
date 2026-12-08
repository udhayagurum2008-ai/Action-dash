package com.example.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.PulseZeroApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Privacy-first local NotificationListenerService.
 * Records ONLY packageName and post timestamp into Room for 30-second notification-to-unlock
 * hijack attribution. Never reads or stores notification titles, messages, or sender content.
 */
class NotificationTrackerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn ?: return
        if (notification.isOngoing) return
        val pkg = notification.packageName ?: return
        if (pkg == applicationContext.packageName || pkg == "android" || pkg == "com.android.systemui") {
            return
        }

        val postTime = notification.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
        val app = applicationContext as? PulseZeroApplication ?: return
        serviceScope.launch {
            runCatching {
                app.container.repository.recordIncomingNotification(pkg, postTime)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
