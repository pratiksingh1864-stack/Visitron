package com.example.model

import kotlin.math.abs
import kotlin.math.sin

enum class StudioSwipeAction {
    NEXT_AVATAR,
    PREVIOUS_AVATAR,
    NEXT_BACKDROP,
    PREVIOUS_BACKDROP
}

/**
 * Pure domain helper for Animation Studio gesture navigation & preview simulation curves,
 * keeping gesture decision math out of Jetpack Compose UI composables.
 */
object StudioNavigator {

    fun stepAvatarStyle(current: AvatarStyle, delta: Int): AvatarStyle {
        val entries = AvatarStyle.entries
        val currentIdx = entries.indexOf(current).coerceAtLeast(0)
        val nextIdx = Math.floorMod(currentIdx + delta, entries.size)
        return entries[nextIdx]
    }

    fun stepBackdropTheme(current: BackdropTheme, delta: Int): BackdropTheme {
        val entries = BackdropTheme.entries
        val currentIdx = entries.indexOf(current).coerceAtLeast(0)
        val nextIdx = Math.floorMod(currentIdx + delta, entries.size)
        return entries[nextIdx]
    }

    /**
     * Resolves an axis-locked swipe decision once cumulative drag exceeds [thresholdPx].
     * Horizontal drag switches persona (left = next, right = previous).
     * Vertical drag switches animated backdrop (up = next, down = previous).
     */
    fun resolveSwipeAction(
        totalDx: Float,
        totalDy: Float,
        thresholdPx: Float = 72f
    ): StudioSwipeAction? {
        val absX = abs(totalDx)
        val absY = abs(totalDy)
        if (absX < thresholdPx && absY < thresholdPx) return null

        return if (absX >= absY) {
            if (totalDx < 0f) StudioSwipeAction.NEXT_AVATAR else StudioSwipeAction.PREVIOUS_AVATAR
        } else {
            if (totalDy < 0f) StudioSwipeAction.NEXT_BACKDROP else StudioSwipeAction.PREVIOUS_BACKDROP
        }
    }

    fun previewAudioLevel(state: AssistantState, tick: Float): Float {
        return when (state) {
            AssistantState.SPEAKING -> 0.42f + 0.45f * ((sin(tick) + 1f) / 2f)
            AssistantState.LISTENING -> 0.25f + 0.55f * ((sin(tick * 1.4f) + 1f) / 2f)
            AssistantState.THINKING -> 0.22f
            else -> 0.08f
        }
    }
}
