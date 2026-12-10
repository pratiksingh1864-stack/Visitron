package com.example.ai

import android.util.Log
import com.example.data.local.VisitronLocalRepository
import com.example.model.BuiltInCommandRefresh
import com.example.model.CustomDefaultChat
import com.example.model.VisitronSettings
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "DailyRefreshEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

data class DailyRefreshOutcome(
    val builtInUpdatedCount: Int,
    val customUpdatedCount: Int,
    val dateKey: String,
    val summary: String
)

private data class BatchCommandInput(
    val key: String,
    val trigger: String,
    val contextHint: String,
    val existingSamples: List<String>
)

/**
 * Generates fresh daily Hinglish/Hindi/English reply variations for both built-in
 * and user-saved default commands using Firebase AI Logic structured JSON output.
 */
class DailyCommandRefreshEngine {

    private val batchResponseSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "items" to Schema.array(
                    description = "Updated reply entries for each requested command key",
                    items = Schema.obj(
                        properties = mapOf(
                            "key" to Schema.string(description = "Exact command key provided in the prompt"),
                            "replies" to Schema.array(
                                items = Schema.string(description = "Fresh natural spoken reply (1-2 sentences)"),
                                description = "2 distinct fresh conversational replies"
                            )
                        )
                    )
                )
            )
        )
    }

    private fun refreshConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = batchResponseSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        settings: VisitronSettings
    ): GenerativeModel {
        val instruction = VisitronPersonality.buildSystemInstruction(settings, emptyList()) +
            "\nTask mode: Generate fresh, creative, non-repetitive daily spoken variations for default commands. Avoid repeating the existing examples."
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = refreshConfig(level),
            systemInstruction = content { text(instruction) }
        )
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary refresh model timed out; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!AiErrorHelper.isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary refresh model failed (${AiErrorHelper.describeFailure(e)}); failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun refreshAllDueCommands(
        repository: VisitronLocalRepository,
        settings: VisitronSettings,
        todayKey: String = todayDateKey(),
        force: Boolean = false
    ): DailyRefreshOutcome {
        val existingBuiltIns = repository.getBuiltInRefreshes().associateBy { it.intentKey }
        val customChats = repository.getCustomDefaultChats()

        val dueBuiltIns = DefaultChatMatcher.refreshableIntents().filter { spec ->
            force || existingBuiltIns[spec.intentKey]?.lastRefreshedDate != todayKey
        }

        val dueCustomChats = customChats.filter { item ->
            force || item.lastRefreshedDate != todayKey
        }.take(12)

        if (dueBuiltIns.isEmpty() && dueCustomChats.isEmpty()) {
            return DailyRefreshOutcome(
                builtInUpdatedCount = 0,
                customUpdatedCount = 0,
                dateKey = todayKey,
                summary = "All default & saved commands are already fresh for $todayKey."
            )
        }

        val primary by lazy { buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, settings) }
        val fallback by lazy { buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, settings) }

        var builtInUpdated = 0
        var customUpdated = 0
        var lastChunkError: Exception? = null

        // Refresh due built-in intents in compact batches of 6 for reliable SSE streaming
        dueBuiltIns.chunked(6).forEach { chunk ->
            val batchInputs = chunk.map { spec ->
                val existing: BuiltInCommandRefresh? = existingBuiltIns[spec.intentKey]
                BatchCommandInput(
                    key = spec.intentKey,
                    trigger = spec.sampleTrigger,
                    contextHint = spec.themeHint,
                    existingSamples = listOfNotNull(existing?.primaryReply).plus(existing?.replyPool.orEmpty()).take(3)
                )
            }
            try {
                val parsed = generateBatch(primary, fallback, batchInputs, settings, todayKey)
                if (parsed.isNotEmpty()) {
                    builtInUpdated += repository.applyDailyRefreshesToBuiltIn(parsed, todayKey)
                }
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) {
                    currentCoroutineContext().ensureActive()
                    lastChunkError = e
                    Log.w(TAG, "Built-in refresh chunk timed out; continuing remaining batches", e)
                } else {
                    throw e
                }
            } catch (e: Exception) {
                lastChunkError = e
                Log.w(TAG, "Built-in refresh chunk failed: ${AiErrorHelper.describeFailure(e)}", e)
                if (!AiErrorHelper.isTransientAiFailure(e)) {
                    throw e
                }
            }
        }

        // Refresh due custom user-saved default commands
        if (dueCustomChats.isNotEmpty()) {
            val customByKey = dueCustomChats.associateBy { "CUSTOM_${it.id}" }
            dueCustomChats.chunked(6).forEach { chunk ->
                val batchInputs = chunk.map { item: CustomDefaultChat ->
                    BatchCommandInput(
                        key = "CUSTOM_${item.id}",
                        trigger = item.triggerPhrase,
                        contextHint = "User custom fast command (${item.variations.ifBlank { "everyday chat" }})",
                        existingSamples = (listOf(item.replyText) + item.replyPool).take(3)
                    )
                }
                try {
                    val parsed = generateBatch(primary, fallback, batchInputs, settings, todayKey)
                    parsed.forEach { (key, replies) ->
                        val target = customByKey[key] ?: return@forEach
                        if (repository.applyDailyRefreshToCustomChat(target.id, replies, todayKey)) {
                            customUpdated++
                        }
                    }
                } catch (e: CancellationException) {
                    if (e is TimeoutCancellationException) {
                        currentCoroutineContext().ensureActive()
                        lastChunkError = e
                        Log.w(TAG, "Custom refresh chunk timed out; continuing remaining batches", e)
                    } else {
                        throw e
                    }
                } catch (e: Exception) {
                    lastChunkError = e
                    Log.w(TAG, "Custom refresh chunk failed: ${AiErrorHelper.describeFailure(e)}", e)
                    if (!AiErrorHelper.isTransientAiFailure(e)) {
                        throw e
                    }
                }
            }
        }

        if (builtInUpdated == 0 && customUpdated == 0 && lastChunkError != null) {
            throw lastChunkError
        }

        val summary = buildString {
            append("Updated ")
            append(builtInUpdated)
            append(" built-in & ")
            append(customUpdated)
            append(" saved commands")
        }
        return DailyRefreshOutcome(
            builtInUpdatedCount = builtInUpdated,
            customUpdatedCount = customUpdated,
            dateKey = todayKey,
            summary = summary
        )
    }

    private suspend fun generateBatch(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        batch: List<BatchCommandInput>,
        settings: VisitronSettings,
        todayKey: String
    ): Map<String, List<String>> {
        if (batch.isEmpty()) return emptyMap()
        val prompt = buildBatchPrompt(batch, settings, todayKey)
        val rawJson = runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString().trim()
        }
        if (rawJson.isBlank()) return emptyMap()
        return parseBatchJson(rawJson)
    }

    companion object {

        fun todayDateKey(nowMillis: Long = System.currentTimeMillis()): String {
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))
        }

        fun shouldAutoRefresh(
            isOnline: Boolean,
            autoRefreshEnabled: Boolean,
            lastRefreshDate: String,
            todayKey: String = todayDateKey()
        ): Boolean {
            return isOnline && autoRefreshEnabled && lastRefreshDate != todayKey
        }

        fun parseBatchJson(rawJson: String): Map<String, List<String>> {
            val trimmed = rawJson.trim()
            if (trimmed.isBlank() || !trimmed.startsWith("{")) return emptyMap()
            return try {
                val parser = BatchJsonParser(trimmed)
                parser.parseBatchItems()
            } catch (e: Exception) {
                try {
                    Log.e(TAG, "Failed to parse structured daily refresh JSON", e)
                } catch (_: Throwable) {
                }
                emptyMap()
            }
        }

        private class BatchJsonParser(private val src: String) {
            private var pos = 0

            fun parseBatchItems(): Map<String, List<String>> {
                val out = linkedMapOf<String, List<String>>()
                skipWs()
                if (!consume('{')) return emptyMap()
                while (pos < src.length) {
                    skipWs()
                    if (peek() == '}') {
                        pos++
                        break
                    }
                    val field = readString() ?: return emptyMap()
                    skipWs()
                    if (!consume(':')) return emptyMap()
                    skipWs()
                    if (field == "items" && peek() == '[') {
                        pos++
                        while (pos < src.length) {
                            skipWs()
                            if (peek() == ']') {
                                pos++
                                break
                            }
                            if (peek() == '{') {
                                val (key, replies) = parseItemObject()
                                if (key.isNotBlank() && replies.isNotEmpty()) {
                                    out[key] = replies.distinctBy { it.lowercase() }
                                }
                            } else {
                                skipValue()
                            }
                            skipWs()
                            if (peek() == ',') pos++
                        }
                    } else {
                        skipValue()
                    }
                    skipWs()
                    if (peek() == ',') pos++
                }
                return out
            }

            private fun parseItemObject(): Pair<String, List<String>> {
                consume('{')
                var key = ""
                val replies = mutableListOf<String>()
                while (pos < src.length) {
                    skipWs()
                    if (peek() == '}') {
                        pos++
                        break
                    }
                    val field = readString() ?: break
                    skipWs()
                    if (!consume(':')) break
                    skipWs()
                    when {
                        field == "key" && peek() == '"' -> key = (readString() ?: "").trim()
                        field == "replies" && peek() == '[' -> {
                            pos++
                            while (pos < src.length) {
                                skipWs()
                                if (peek() == ']') {
                                    pos++
                                    break
                                }
                                if (peek() == '"') {
                                    val r = (readString() ?: "").trim()
                                    if (r.isNotBlank()) replies.add(r)
                                } else {
                                    skipValue()
                                }
                                skipWs()
                                if (peek() == ',') pos++
                            }
                        }
                        else -> skipValue()
                    }
                    skipWs()
                    if (peek() == ',') pos++
                }
                return key to replies
            }

            private fun skipValue() {
                skipWs()
                when (peek()) {
                    '"' -> readString()
                    '{' -> {
                        pos++
                        while (pos < src.length) {
                            skipWs()
                            if (peek() == '}') { pos++; break }
                            readString()
                            skipWs()
                            consume(':')
                            skipValue()
                            skipWs()
                            if (peek() == ',') pos++
                        }
                    }
                    '[' -> {
                        pos++
                        while (pos < src.length) {
                            skipWs()
                            if (peek() == ']') { pos++; break }
                            skipValue()
                            skipWs()
                            if (peek() == ',') pos++
                        }
                    }
                    else -> {
                        while (pos < src.length && src[pos] !in charArrayOf(',', '}', ']')) {
                            pos++
                        }
                    }
                }
            }

            private fun readString(): String? {
                if (!consume('"')) return null
                val sb = StringBuilder()
                while (pos < src.length) {
                    val ch = src[pos]
                    if (ch == '\\' && pos + 1 < src.length) {
                        when (val esc = src[pos + 1]) {
                            '"' -> { sb.append('"'); pos += 2 }
                            '\\' -> { sb.append('\\'); pos += 2 }
                            '/' -> { sb.append('/'); pos += 2 }
                            'n' -> { sb.append('\n'); pos += 2 }
                            'r' -> { sb.append('\r'); pos += 2 }
                            't' -> { sb.append('\t'); pos += 2 }
                            'u' -> {
                                val code = if (pos + 5 < src.length) src.substring(pos + 2, pos + 6).toIntOrNull(16) else null
                                if (code != null) {
                                    sb.append(code.toChar())
                                    pos += 6
                                } else {
                                    sb.append(esc)
                                    pos += 2
                                }
                            }
                            else -> { sb.append(esc); pos += 2 }
                        }
                    } else if (ch == '"') {
                        pos++
                        return sb.toString()
                    } else {
                        sb.append(ch)
                        pos++
                    }
                }
                return sb.toString()
            }

            private fun skipWs() {
                while (pos < src.length && src[pos].isWhitespace()) pos++
            }

            private fun peek(): Char? = if (pos < src.length) src[pos] else null

            private fun consume(expected: Char): Boolean {
                if (peek() == expected) {
                    pos++
                    return true
                }
                return false
            }
        }

        private fun buildBatchPrompt(
            batch: List<BatchCommandInput>,
            settings: VisitronSettings,
            todayKey: String
        ): String {
            val owner = settings.preferredName.ifBlank { "Boss" }
            val lines = batch.joinToString("\n") { item ->
                val avoid = if (item.existingSamples.isNotEmpty()) {
                    " | Avoid repeating: ${item.existingSamples.joinToString(" / ")}"
                } else ""
                "- key=${item.key} | trigger=\"${item.trigger}\" | mood=${item.contextHint}$avoid"
            }
            return """
                Date: $todayKey
                Owner name: $owner
                Language mode: ${settings.languagePreference.displayName}
                Romantic style: ${settings.romanticIntensity.displayName}
                Generate 2 fresh, engaging, voice-friendly spoken replies (no markdown, 1-2 short sentences each, natural Hinglish/Hindi/English matching the mode) for each command key below:
                $lines
            """.trimIndent()
        }
    }
}
