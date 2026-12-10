package com.example.service

import com.example.voice.HinglishTransliterator
import kotlin.math.min

data class WakeWordMatchResult(
    val matched: Boolean,
    val trailingCommand: String = ""
)

object WakeWordMatcher {

    private val exactOrPhoneticVariants = setOf(
        "visitron",
        "visit tron",
        "visi tron",
        "vizitron",
        "visitrone",
        "visitran",
        "besitron",
        "vijitron",
        "bizitron",
        "wijitron",
        "wizitron",
        "wisitron",
        "vigitron",
        "fizitron"
    )

    private val similarFalsePositives = setOf(
        "visitor",
        "visiting",
        "vision",
        "vitamin",
        "positron",
        "electron",
        "neutron",
        "megatron"
    )

    fun evaluate(transcript: String): WakeWordMatchResult {
        val transliterated = HinglishTransliterator.toHinglish(transcript)
        val normalized = transliterated.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (normalized.isBlank()) return WakeWordMatchResult(false)

        // Direct multi-word or exact variant match
        for (variant in exactOrPhoneticVariants) {
            val idx = normalized.indexOf(variant)
            if (idx >= 0) {
                val trailing = normalized.substring(idx + variant.length).trim()
                return WakeWordMatchResult(matched = true, trailingCommand = trailing)
            }
        }

        // Token-by-token fuzzy match with strict anti-false-positive guard
        val tokens = normalized.split(" ")
        tokens.forEachIndexed { index, token ->
            if (token in similarFalsePositives || token.length < 6) return@forEachIndexed
            val dist = levenshtein(token, "visitron")
            if ((dist <= 2 && (token.startsWith("v") || token.startsWith("w"))) ||
                (dist <= 1 && token.startsWith("b"))
            ) {
                val trailing = tokens.drop(index + 1).joinToString(" ")
                return WakeWordMatchResult(matched = true, trailingCommand = trailing)
            }
        }
        return WakeWordMatchResult(false)
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) dp[i][0] = i
        for (j in 0..b.length) dp[0][j] = j
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[i][j] = min(
                    min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost
                )
            }
        }
        return dp[a.length][b.length]
    }
}
