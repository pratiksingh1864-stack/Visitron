package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.example.R
import com.example.ai.EmotionClassifier
import com.example.ai.EmotionTone
import com.example.model.AssistantState
import com.example.ui.theme.AmberThinking
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.MistSilver
import com.example.ui.theme.RomanticRose
import com.example.ui.theme.StarlightGold
import kotlin.math.sin

enum class AngelEmotion(
    val tone: EmotionTone,
    val label: String,
    @DrawableRes val drawableRes: Int,
    val auraColor: Color,
    val isFullBody: Boolean = false
) {
    FLYING(EmotionTone.FLYING, "Flying", R.drawable.angel_flying_full, StarlightGold, isFullBody = true),
    HAPPY(EmotionTone.HAPPY, "Happy", R.drawable.angel_emo_happy, StarlightGold),
    EXCITED(EmotionTone.EXCITED, "Excited", R.drawable.angel_emo_excited, AmberThinking),
    LOVING(EmotionTone.LOVING, "Loving", R.drawable.angel_emo_loving, RomanticRose),
    LOVE_HEART(EmotionTone.LOVE_HEART, "Love", R.drawable.angel_emo_love_heart, RomanticRose),
    SHY(EmotionTone.SHY, "Shy", R.drawable.angel_emo_shy, RomanticRose),
    GRATEFUL(EmotionTone.GRATEFUL, "Grateful", R.drawable.angel_emo_grateful, AuroraEmerald),
    HOPEFUL(EmotionTone.HOPEFUL, "Hopeful", R.drawable.angel_emo_hopeful, HoloCyan),
    PROUD(EmotionTone.PROUD, "Proud", R.drawable.angel_emo_proud, StarlightGold),
    TEASING(EmotionTone.TEASING, "Teasing", R.drawable.angel_emo_teasing, ElectricViolet),
    CURIOUS(EmotionTone.CURIOUS, "Curious", R.drawable.angel_emo_curious, HoloCyan),
    CONFUSED(EmotionTone.CONFUSED, "Confused", R.drawable.angel_emo_confused, AmberThinking),
    SURPRISED(EmotionTone.SURPRISED, "Surprised", R.drawable.angel_emo_surprised, HoloCyan),
    POUTY(EmotionTone.POUTY, "Pouty", R.drawable.angel_emo_pouty, RomanticRose),
    ANGRY(EmotionTone.ANGRY, "Angry", R.drawable.angel_emo_angry, CoralAlert),
    JEALOUS(EmotionTone.JEALOUS, "Jealous", R.drawable.angel_emo_jealous, ElectricViolet),
    SAD(EmotionTone.SAD, "Sad", R.drawable.angel_emo_sad, MistSilver),
    WORRIED(EmotionTone.WORRIED, "Worried", R.drawable.angel_emo_worried, AmberThinking),
    SCARED(EmotionTone.SCARED, "Scared", R.drawable.angel_emo_scared, CoralAlert),
    GUILTY(EmotionTone.GUILTY, "Guilty", R.drawable.angel_emo_guilty, MistSilver),
    PLEADING(EmotionTone.PLEADING, "Pleading", R.drawable.angel_emo_pleading, RomanticRose),
    SLEEPY(EmotionTone.SLEEPY, "Sleepy", R.drawable.angel_emo_sleepy, ElectricViolet);

    companion object {
        fun fromTone(tone: EmotionTone): AngelEmotion = entries.find { it.tone == tone } ?: HAPPY
    }
}

data class LipSyncFrame(
    val openness: Float,
    val widthFactor: Float,
    val isRounded: Boolean
)

/**
 * Pure UI presentation mapper for Flying Angel sprites, aura colors, and Canvas lip-sync geometry.
 */
object AngelEmotionEngine {

    fun resolveEmotion(
        assistantState: AssistantState,
        spokenText: String,
        liveTranscript: String,
        idleCycleIndex: Int = 0
    ): AngelEmotion {
        val tone = EmotionClassifier.classify(
            assistantState = assistantState,
            spokenText = spokenText,
            liveTranscript = liveTranscript,
            idleCycleIndex = idleCycleIndex
        )
        return AngelEmotion.fromTone(tone)
    }

    fun computeLipSync(
        isSpeaking: Boolean,
        activeWord: String,
        audioLevel: Float,
        syllablePhase: Float
    ): LipSyncFrame {
        if (!isSpeaking) {
            return LipSyncFrame(openness = 0f, widthFactor = 0.7f, isRounded = false)
        }
        val clean = activeWord.lowercase().filter { it in 'a'..'z' }
        val pulse = (sin(syllablePhase) + 1f) * 0.5f
        val energy = (0.35f + audioLevel.coerceIn(0f, 1f) * 0.65f)

        val lastChar = clean.lastOrNull()
        val hasOpenVowel = clean.any { it == 'a' }
        val hasRoundVowel = clean.any { it == 'o' || it == 'u' }
        val hasSmileVowel = clean.any { it == 'e' || it == 'i' }
        val isBilabialPause = lastChar == 'm' || lastChar == 'p' || lastChar == 'b'

        val baseOpen = when {
            clean.isEmpty() -> 0.45f * pulse
            isBilabialPause && pulse < 0.42f -> 0.10f
            hasOpenVowel -> 0.55f + 0.45f * pulse
            hasRoundVowel -> 0.48f + 0.40f * pulse
            hasSmileVowel -> 0.30f + 0.35f * pulse
            else -> 0.35f + 0.40f * pulse
        }

        val width = when {
            hasRoundVowel && !hasOpenVowel -> 0.56f
            hasSmileVowel -> 0.94f
            else -> 0.78f
        }

        return LipSyncFrame(
            openness = (baseOpen * energy).coerceIn(0.08f, 1f),
            widthFactor = width,
            isRounded = hasRoundVowel && !hasOpenVowel
        )
    }
}
