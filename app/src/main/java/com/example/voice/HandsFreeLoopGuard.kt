package com.example.voice

enum class LoopErrorAction {
    RETRY_SILENTLY,
    STOP_ON_SILENCE_LIMIT,
    STOP_AND_SHOW_ERROR
}

/**
 * Pure state machine governing continuous hands-free microphone loops so Visitron
 * automatically re-opens the mic after finishing a reply, tolerates one brief silence,
 * and exits cleanly on explicit Stop/Good Night or 2 consecutive silent timeouts.
 */
class HandsFreeLoopGuard(
    private val maxConsecutiveSilenceErrors: Int = 2
) {
    var isLoopActive: Boolean = false
        private set

    var consecutiveSilenceErrors: Int = 0
        private set

    fun onUserStartedVoice(continuousEnabled: Boolean) {
        isLoopActive = continuousEnabled
        consecutiveSilenceErrors = 0
    }

    fun onWakeWordActivated(continuousEnabled: Boolean) {
        isLoopActive = continuousEnabled
        consecutiveSilenceErrors = 0
    }

    fun onTranscriptReceived() {
        consecutiveSilenceErrors = 0
    }

    fun shouldAutoRelistenAfterReply(
        completedFully: Boolean,
        isSleeping: Boolean,
        hasActiveSurface: Boolean
    ): Boolean {
        return isLoopActive && completedFully && !isSleeping && hasActiveSurface
    }

    fun onRecognizerError(isSilenceOrNoMatch: Boolean): LoopErrorAction {
        if (!isLoopActive) {
            return LoopErrorAction.STOP_AND_SHOW_ERROR
        }
        if (isSilenceOrNoMatch) {
            consecutiveSilenceErrors++
            return if (consecutiveSilenceErrors < maxConsecutiveSilenceErrors) {
                LoopErrorAction.RETRY_SILENTLY
            } else {
                isLoopActive = false
                consecutiveSilenceErrors = 0
                LoopErrorAction.STOP_ON_SILENCE_LIMIT
            }
        }
        isLoopActive = false
        consecutiveSilenceErrors = 0
        return LoopErrorAction.STOP_AND_SHOW_ERROR
    }

    fun onExplicitStop() {
        isLoopActive = false
        consecutiveSilenceErrors = 0
    }
}
