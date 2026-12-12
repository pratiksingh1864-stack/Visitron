package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import com.example.ai.AccessibilityNavTarget
import com.example.ai.ScreenGestureAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Optional, privacy-first AccessibilityService enabling hands-free voice navigation
 * and touch gestures (Swipe Left/Right, Slide/Scroll, Recents App Close, Home, Back,
 * Notifications, Quick Settings, Screenshot) only on explicit command.
 * Window content retrieval stays disabled in XML config.
 */
class VisitronAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())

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
        mainHandler.removeCallbacksAndMessages(null)
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
        super.onDestroy()
    }

    private fun screenDimensions(): Pair<Float, Float> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width().toFloat().coerceAtLeast(320f) to bounds.height().toFloat().coerceAtLeast(480f)
        } else {
            @Suppress("DEPRECATION")
            val dm = DisplayMetrics().also { wm.defaultDisplay.getRealMetrics(it) }
            dm.widthPixels.toFloat().coerceAtLeast(320f) to dm.heightPixels.toFloat().coerceAtLeast(480f)
        }
    }

    private fun dispatchLinearSwipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long,
        onComplete: ((Boolean) -> Unit)? = null
    ): Boolean {
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(100L, 1200L))
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    onComplete?.invoke(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    onComplete?.invoke(false)
                }
            },
            null
        )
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

        fun performGestureAction(
            action: ScreenGestureAction,
            onResult: ((Boolean) -> Unit)? = null
        ): Boolean {
            val svc = instance ?: return false
            val (w, h) = svc.screenDimensions()

            if (action == ScreenGestureAction.CLOSE_CURRENT_APP) {
                val recentsOpened = svc.performGlobalAction(GLOBAL_ACTION_RECENTS)
                if (!recentsOpened) {
                    onResult?.invoke(false)
                    return false
                }
                svc.mainHandler.postDelayed({
                    svc.dispatchLinearSwipe(
                        startX = w * 0.50f,
                        startY = h * 0.56f,
                        endX = w * 0.50f,
                        endY = h * 0.14f,
                        durationMs = 240L,
                        onComplete = { swiped ->
                            svc.mainHandler.postDelayed({
                                onResult?.invoke(swiped)
                            }, 240L)
                        }
                    )
                }, 560L)
                return true
            }

            return when (action) {
                ScreenGestureAction.SWIPE_LEFT -> svc.dispatchLinearSwipe(
                    startX = w * 0.84f,
                    startY = h * 0.50f,
                    endX = w * 0.16f,
                    endY = h * 0.50f,
                    durationMs = 300L,
                    onComplete = onResult
                )
                ScreenGestureAction.SWIPE_RIGHT -> svc.dispatchLinearSwipe(
                    startX = w * 0.16f,
                    startY = h * 0.50f,
                    endX = w * 0.84f,
                    endY = h * 0.50f,
                    durationMs = 300L,
                    onComplete = onResult
                )
                ScreenGestureAction.SLIDE_DOWN -> svc.dispatchLinearSwipe(
                    startX = w * 0.50f,
                    startY = h * 0.24f,
                    endX = w * 0.50f,
                    endY = h * 0.78f,
                    durationMs = 320L,
                    onComplete = onResult
                )
                ScreenGestureAction.SLIDE_UP -> svc.dispatchLinearSwipe(
                    startX = w * 0.50f,
                    startY = h * 0.76f,
                    endX = w * 0.50f,
                    endY = h * 0.22f,
                    durationMs = 320L,
                    onComplete = onResult
                )
                ScreenGestureAction.SCROLL_DOWN -> svc.dispatchLinearSwipe(
                    startX = w * 0.50f,
                    startY = h * 0.72f,
                    endX = w * 0.50f,
                    endY = h * 0.26f,
                    durationMs = 340L,
                    onComplete = onResult
                )
                ScreenGestureAction.SCROLL_UP -> svc.dispatchLinearSwipe(
                    startX = w * 0.50f,
                    startY = h * 0.28f,
                    endX = w * 0.50f,
                    endY = h * 0.74f,
                    durationMs = 340L,
                    onComplete = onResult
                )
                ScreenGestureAction.CLOSE_CURRENT_APP -> false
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
