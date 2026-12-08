package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.example.PulseZeroApplication
import com.example.ui.focus.MindfulFrictionActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Optional local AccessibilityService enforcing App Group Limits, Focus Schedules, Bedtime Mode,
 * and Mindful Friction Pause overlays on restricted app launches.
 */
class FocusBlockerService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastHandledPackage: String? = null
    private var lastHandledAtMs: Long = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == applicationContext.packageName || pkg == "com.android.systemui" || pkg == "android") {
            return
        }

        val now = System.currentTimeMillis()
        if (pkg == lastHandledPackage && (now - lastHandledAtMs) < 2_000L) {
            return
        }
        lastHandledPackage = pkg
        lastHandledAtMs = now

        val app = applicationContext as? PulseZeroApplication ?: return
        serviceScope.launch {
            val decision = runCatching {
                app.container.repository.evaluateIntervention(pkg)
            }.getOrNull() ?: return@launch

            val appName = app.container.appMetadataResolver.resolveSinglePackage(pkg).displayName
            val intent = MindfulFrictionActivity.createIntent(
                context = applicationContext,
                packageName = pkg,
                appName = appName,
                ruleName = decision.rule.name,
                reason = decision.reason,
                frictionSeconds = decision.frictionSeconds,
                isHardBlock = decision.isHardBlock
            )
            startActivity(intent)
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
