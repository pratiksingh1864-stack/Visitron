package com.example.ai

import android.util.Log
import com.example.model.ChatMessage
import com.example.model.MemoryFact
import com.example.model.MessagingChannel
import com.example.model.PersonalStyleProfile
import com.example.model.VisitronSettings
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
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
import org.json.JSONObject

private const val TAG = "VisitronAiEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

class VisitronAiEngine {

    private val styledDraftSchema = Schema.obj(
        properties = mapOf(
            "subject" to Schema.string(description = "Concise email subject for Gmail, or empty string for chat apps"),
            "body" to Schema.string(description = "Message reply written in the user's personal writing style")
        )
    )

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(systemPrompt) }
        )

    private fun createStyledDraftModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = styledDraftSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(systemPrompt) }
        )

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!AiErrorHelper.isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model failed (${AiErrorHelper.describeFailure(e)}); failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamReply(
        userMessage: String,
        history: List<ChatMessage>,
        settings: VisitronSettings,
        memoryFacts: List<MemoryFact>,
        onPartialText: (String) -> Unit
    ): String {
        val systemPrompt = VisitronPersonality.buildSystemInstruction(settings, memoryFacts)
        val primaryModel by lazy {
            createModel("gemini-4-hydrogen", ThinkingLevel.LOW, systemPrompt)
        }
        val fallbackModel by lazy {
            createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, systemPrompt)
        }

        val geminiHistory: List<Content> = history.takeLast(14).map { msg ->
            val role = if (msg.role == "user") "user" else "model"
            content(role) { text(msg.content) }
        }

        return runWithFallback(primaryModel, fallbackModel) { model ->
            val chat = model.startChat(history = geminiHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartialText(buffer.toString())
                }
            }
            val result = buffer.toString().trim()
            if (result.isEmpty()) {
                throw IllegalStateException("VISITRON received an empty response.")
            }
            result
        }
    }

    suspend fun generateStyledMessageDraft(
        profile: PersonalStyleProfile,
        ownerName: String,
        channel: MessagingChannel,
        recipientName: String,
        instructionOrTopic: String,
        incomingMessage: String = ""
    ): StyledMessageDraft {
        val systemPrompt = PersonalStyleEngine.buildSystemInstruction(profile, ownerName, channel)
        val userPrompt = PersonalStyleEngine.buildUserPrompt(recipientName, instructionOrTopic, incomingMessage)

        val primaryModel by lazy {
            createStyledDraftModel("gemini-4-hydrogen", ThinkingLevel.LOW, systemPrompt)
        }
        val fallbackModel by lazy {
            createStyledDraftModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, systemPrompt)
        }

        val jsonRaw = runWithFallback(primaryModel, fallbackModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString().trim()
        }

        val obj = JSONObject(jsonRaw)
        val subject = obj.optString("subject", "").trim()
        val body = obj.optString("body", "").trim()
        if (body.isBlank()) {
            throw IllegalStateException("Empty styled reply returned by Gemini.")
        }
        return StyledMessageDraft(subject = subject, body = body)
    }
}
