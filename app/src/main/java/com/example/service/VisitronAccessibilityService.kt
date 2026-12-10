package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.example.ai.AccessibilityNavTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Optional, privacy-first AccessibilityService enabling hands-free voice navigation
 * (Home, Back, Recents, Notifications, Quick Settings, Screenshot) only on explicit command.
 * Window content retrieval is disabled in XML config.
 */
class VisitronAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Deliberately no passive UI scraping or logging.
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var instance: VisitronAccessibilityService? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun performNavAction(target: AccessibilityNavTarget): Boolean {
            val svc = instance ?: return false
            return when (target) {
                AccessibilityNavTarget.HOME -> svc.performGlobalAction(GLOBAL_ACTION_HOME)
                AccessibilityNavTarget.BACK -> svc.performGlobalAction(GLOBAL_ACTION_BACK)
                AccessibilityNavTarget.RECENTS -> svc.performGlobalAction(GLOBAL_ACTION_RECENTS)
                AccessibilityNavTarget.NOTIFICATIONS -> svc.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
                AccessibilityNavTarget.QUICK_SETTINGS -> svc.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
                AccessibilityNavTarget.SCREENSHOT -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        svc.performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
                    } else {
                        false
                    }
                }
                AccessibilityNavTarget.OPEN_ACCESSIBILITY_SETTINGS -> false
            }
        }

        fun isAccessibilityEnabled(context: Context): Boolean {
            if (_isConnected.value) return true
            return try {
                val expected = ComponentName(context, VisitronAccessibilityService::class.java).flattenToString()
                val enabledServices = Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ).orEmpty()
                enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
            } catch (_: Exception) {
                false
            }
        }
    }
}
