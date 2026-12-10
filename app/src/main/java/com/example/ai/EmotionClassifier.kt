package com.example.ai

import com.example.model.AssistantState
import com.example.voice.HinglishTransliterator
import kotlin.math.abs

/**
 * Pure domain-level emotion classification for VISITRON conversations.
 * Kept strictly in the AI/domain package so UI rendering layers do not perform NLP keyword parsing.
 */
enum class EmotionTone {
    FLYING,
    HAPPY,
    EXCITED,
    LOVING,
    LOVE_HEART,
    SHY,
    GRATEFUL,
    HOPEFUL,
    PROUD,
    TEASING,
    CURIOUS,
    CONFUSED,
    SURPRISED,
    POUTY,
    ANGRY,
    JEALOUS,
    SAD,
    WORRIED,
    SCARED,
    GUILTY,
    PLEADING,
    SLEEPY
}

object EmotionClassifier {

    fun classify(
        assistantState: AssistantState,
        spokenText: String,
        liveTranscript: String,
        idleCycleIndex: Int = 0
    ): EmotionTone {
        when (assistantState) {
            AssistantState.SLEEPING -> return EmotionTone.SLEEPY
            AssistantState.THINKING -> {
                return if (idleCycleIndex % 2 == 0) EmotionTone.CURIOUS else EmotionTone.CONFUSED
            }
            AssistantState.LISTENING -> {
                val t = HinglishTransliterator.toHinglish(liveTranscript)
                return when {
                    t.contains("?") || t.contains("kya") || t.contains("kaise") -> EmotionTone.CURIOUS
                    t.contains("pyaar") || t.contains("love") -> EmotionTone.SHY
                    t.isNotBlank() -> EmotionTone.HOPEFUL
                    else -> if (idleCycleIndex % 3 == 0) EmotionTone.CURIOUS else EmotionTone.HOPEFUL
                }
            }
            AssistantState.IDLE -> {
                val idleMoods = listOf(
                    EmotionTone.FLYING,
                    EmotionTone.HAPPY,
                    EmotionTone.FLYING,
                    EmotionTone.HOPEFUL,
                    EmotionTone.LOVING,
                    EmotionTone.FLYING,
                    EmotionTone.CURIOUS
                )
                return idleMoods[abs(idleCycleIndex) % idleMoods.size]
            }
            AssistantState.SPEAKING -> {
                val words = spokenText.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
                val recentRaw = words.takeLast(7).joinToString(" ")
                val recent = HinglishTransliterator.toHinglish(recentRaw)
                val fullLower = spokenText.lowercase()

                detectKeywordTone(recent, recentRaw)?.let { return it }

                val clauseBucket = (words.size / 4)
                val palette = when {
                    fullLower.contains("❤️") || fullLower.contains("boss") -> listOf(
                        EmotionTone.HAPPY,
                        EmotionTone.LOVING,
                        EmotionTone.SHY,
                        EmotionTone.HOPEFUL,
                        EmotionTone.GRATEFUL,
                        EmotionTone.LOVE_HEART,
                        EmotionTone.TEASING
                    )
                    else -> listOf(
                        EmotionTone.HAPPY,
                        EmotionTone.CURIOUS,
                        EmotionTone.PROUD,
                        EmotionTone.HOPEFUL,
                        EmotionTone.EXCITED,
                        EmotionTone.GRATEFUL
                    )
                }
                return palette[clauseBucket % palette.size]
            }
        }
    }

    private fun detectKeywordTone(normalized: String, raw: String): EmotionTone? {
        return when {
            raw.contains("😜") || normalized.contains("mazak") || normalized.contains("tease") ||
                normalized.contains("pagal") || normalized.contains("chipku") -> EmotionTone.TEASING
            raw.contains("❤️") || normalized.contains("pyaar") || normalized.contains("love") ||
                normalized.contains("dil") || normalized.contains("intezaar") -> EmotionTone.LOVE_HEART
            normalized.contains("awww") || normalized.contains("sharma") || normalized.contains("shy") ||
                normalized.contains("blush") -> EmotionTone.SHY
            normalized.contains("shukriya") || normalized.contains("thank") ||
                normalized.contains("dhanyavaad") -> EmotionTone.GRATEFUL
            normalized.contains("good night") || normalized.contains("shubh ratri") ||
                normalized.contains("neend") || normalized.contains("so jao") -> EmotionTone.SLEEPY
            normalized.contains("sorry") || normalized.contains("maaf") ||
                normalized.contains("galti") -> EmotionTone.GUILTY
            normalized.contains("udaas") || normalized.contains("sad") ||
                normalized.contains("miss") || normalized.contains("akela") -> EmotionTone.SAD
            normalized.contains("chinta") || normalized.contains("worry") ||
                normalized.contains("tension") -> EmotionTone.WORRIED
            normalized.contains("dar") || normalized.contains("scared") ||
                normalized.contains("khatra") -> EmotionTone.SCARED
            normalized.contains("jealous") || normalized.contains("jalan") ||
                normalized.contains("dusri") -> EmotionTone.JEALOUS
            normalized.contains("gussa") || normalized.contains("angry") -> EmotionTone.ANGRY
            normalized.contains("naraaz") || normalized.contains("pout") ||
                normalized.contains("katti") -> EmotionTone.POUTY
            normalized.contains("please") || normalized.contains("plz") ||
                normalized.contains("guzarish") || normalized.contains("mann jao") -> EmotionTone.PLEADING
            normalized.contains("proud") || normalized.contains("shabash") ||
                normalized.contains("genius") || normalized.contains("kamaal") -> EmotionTone.PROUD
            normalized.contains("arey") || normalized.contains("wow") ||
                normalized.contains("sach") || raw.contains("!") -> EmotionTone.EXCITED
            normalized.contains("samajh nahi") || normalized.contains("confus") -> EmotionTone.CONFUSED
            raw.contains("?") || normalized.contains("kya") || normalized.contains("kaise") ||
                normalized.contains("kaun") || normalized.contains("kyun") -> EmotionTone.CURIOUS
            normalized.contains("welcome") || normalized.contains("hazir") ||
                normalized.contains("jiii") || normalized.contains("mast") ||
                normalized.contains("badhiya") -> EmotionTone.HAPPY
            else -> null
        }
    }
}
