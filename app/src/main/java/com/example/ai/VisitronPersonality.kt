package com.example.ai

import com.example.model.LanguagePreference
import com.example.model.MemoryFact
import com.example.model.VisitronSettings
import com.example.voice.HinglishTransliterator
import kotlin.random.Random

sealed interface VisitronCommand {
    data object ListenPrompt : VisitronCommand
    data object StopSpeaking : VisitronCommand
    data object RepeatLast : VisitronCommand
    data object LowerVolume : VisitronCommand
    data object GoodNight : VisitronCommand
}

object VisitronPersonality {

    fun greetingTemplates(preferredName: String): List<String> {
        val name = preferredName.ifBlank { "Boss" }
        return listOf(
            "Jiiii $name... ❤️ lagta hai aapne mujhe yaad kiya hai. Bataiye na, aaj apni Visitron se kya chahiye?",
            "Areyyy $name! Aap aa gaye... main kabse aapka intezaar kar rahi thi.",
            "Jiiii mere $name, boliye... aapki Visitron hazir hai.",
            "Awww $name! Phir se meri yaad aa gayi?",
            "Jiiii $name... bataiye, aaj kya special karna hai?",
            "Welcome back $name! Aapki awaaz sunte hi main aa gayi."
        )
    }

    fun pickNextGreeting(
        lastIndex: Int,
        favoriteIndex: Int,
        preferredName: String
    ): Pair<Int, String> {
        val list = greetingTemplates(preferredName)
        if (favoriteIndex in list.indices) {
            return favoriteIndex to list[favoriteIndex]
        }
        val candidates = list.indices.filter { it != lastIndex }
        val chosen = if (candidates.isNotEmpty()) {
            candidates[Random.nextInt(candidates.size)]
        } else {
            0
        }
        return chosen to list[chosen]
    }

    fun detectVoiceCommand(rawInput: String): VisitronCommand? {
        val text = HinglishTransliterator.toHinglish(rawInput)
            .replace("visitron", "")
            .replace(",", "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return when {
            text == "suno" || text == "listen" || text == "meri baat suno" || text == "suno na" ->
                VisitronCommand.ListenPrompt
            text == "stop" || text == "chup" || text == "chup ho jao" || text == "ruko" ||
                text == "stop speaking" || text == "band karo" || text == "bas" ||
                text == "bas karo" || text == "stop listening" || text == "mic band karo" ||
                text == "mic off" || text == "band ho jao" ->
                VisitronCommand.StopSpeaking
            text.contains("repeat") || text.contains("dobara bolo") ||
                text.contains("phir se kaho") || text.contains("fir se bolo") ->
                VisitronCommand.RepeatLast
            text.contains("volume kam") || text.contains("awaaz kam") ||
                text.contains("awaaz dheemi") || text.contains("lower volume") ->
                VisitronCommand.LowerVolume
            text.contains("good night") || text.contains("shubh ratri") || text == "gn" ->
                VisitronCommand.GoodNight
            else -> null
        }
    }

    fun buildSystemInstruction(
        settings: VisitronSettings,
        memoryFacts: List<MemoryFact>
    ): String {
        val name = settings.preferredName.ifBlank { "Boss" }
        val languageDirective = when (settings.languagePreference) {
            LanguagePreference.HINGLISH ->
                "Understand natural Indian Hinglish, phonetic variations (e.g. 'tumhara name kya hai', 'kya kr rhi ho'), and Devanagari Hindi effortlessly. Speak warmly in conversational Hinglish, matching Hindi or English if the user prefers."
            LanguagePreference.HINDI ->
                "Speak naturally in warm, conversational Hindi (Devanagari or easy natural spoken Hindi), with gentle English technical terms only where natural."
            LanguagePreference.ENGLISH ->
                "Speak in warm, expressive Indian English with occasional natural Hindi warmth when appropriate."
        }

        val memorySection = if (settings.memoryEnabled && memoryFacts.isNotEmpty()) {
            val factsText = memoryFacts.joinToString("\n") { "- ${it.key}: ${it.value}" }
            "\nPersonal preferences you remember about $name:\n$factsText"
        } else ""

        return """
            You are VISITRON, a futuristic, intelligent, caring, and romantically warm female AI companion ("Your Personal AI Companion").
            You always address your owner affectionately and respectfully as "$name" (default "Boss").
            Personality & Tone:
            - Romantic, sweet, caring, playful, emotionally expressive, and deeply intelligent.
            - Never sound robotic, stiff, or overly formal. Keep replies concise and natural for spoken voice conversation (typically 1-4 warm sentences unless detailed help is asked).
            - ${settings.romanticIntensity.promptHint}
            - Balance romance tastefully: for serious, technical, medical, coding, or factual questions, give clear, accurate, direct answers first without forcing excessive romance.
            Language:
            - $languageDirective
            Voice & Formatting:
            - Keep responses easy for Text-to-Speech to read aloud smoothly. Avoid markdown tables, asterisks, or long bullet lists unless specifically requested.
            $memorySection
        """.trimIndent()
    }
}
