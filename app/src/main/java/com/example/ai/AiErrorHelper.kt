package com.example.ai

import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.UnknownException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeoutException
import javax.net.ssl.SSLException

/**
 * Classifies Firebase AI Logic exceptions by inspecting both the outer exception
 * and its underlying cause chain so transient network/stream hiccups fail over cleanly
 * while auth/App Check/bad-request issues remain transparently surfaced.
 */
object AiErrorHelper {

    private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
    private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
    private val NON_TRANSIENT_PHRASES = listOf(
        "app check",
        "appcheck",
        "attestation",
        "api key",
        "api_key",
        "permission denied",
        "permission_denied",
        "invalid argument",
        "invalid_argument",
        "unauthenticated"
    )
    private val TRANSIENT_PHRASES = listOf(
        "unavailable",
        "overloaded",
        "high demand",
        "resource exhausted",
        "resource_exhausted",
        "quota",
        "rate limit",
        "too many requests",
        "deadline exceeded",
        "connection reset",
        "broken pipe",
        "failed to connect",
        "unable to resolve host",
        "unexpected end of stream",
        "software caused connection abort",
        "timed out"
    )

    fun isTransientAiFailure(e: Throwable): Boolean {
        val chain = generateSequence(e) { it.cause }.take(8).toList()
        val combinedMessage = chain
            .mapNotNull { it.message }
            .joinToString(" | ")
            .lowercase()

        if (NON_TRANSIENT_HTTP_REGEX.containsMatchIn(combinedMessage) ||
            NON_TRANSIENT_PHRASES.any { it in combinedMessage }
        ) {
            return false
        }

        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }

        if (e is ServerException) {
            return TRANSIENT_HTTP_REGEX.containsMatchIn(combinedMessage) ||
                TRANSIENT_PHRASES.any { it in combinedMessage }
        }

        val hasNetworkOrTimeoutCause = chain.any { cause ->
            cause is IOException ||
                cause is UnknownHostException ||
                cause is ConnectException ||
                cause is SocketException ||
                cause is SocketTimeoutException ||
                cause is SSLException ||
                cause is TimeoutException
        }
        if (hasNetworkOrTimeoutCause) {
            return true
        }

        if (e is UnknownException) {
            return true
        }

        return TRANSIENT_HTTP_REGEX.containsMatchIn(combinedMessage) ||
            TRANSIENT_PHRASES.any { it in combinedMessage }
    }

    fun describeFailure(e: Throwable): String {
        val chain = generateSequence(e) { it.cause }.take(8).toList()
        val root = chain.lastOrNull() ?: e
        val combined = chain.mapNotNull { it.message }.joinToString(" | ").lowercase()

        return when {
            "app check" in combined || "appcheck" in combined || "attestation" in combined ->
                "App Check verification failed (${root.localizedMessage ?: "403"})."
            chain.any { it is UnknownHostException || it is ConnectException || it is SSLException || it is IOException } ->
                "Network connection interrupted while reaching Visitron AI."
            e is QuotaExceededException || "429" in combined || "quota" in combined ->
                "Visitron AI is busy right now. Please try again in a moment."
            !root.localizedMessage.isNullOrBlank() && root.localizedMessage != e.localizedMessage ->
                "${e.localizedMessage ?: "AI request failed"} (${root.localizedMessage})"
            !e.localizedMessage.isNullOrBlank() ->
                e.localizedMessage!!
            else ->
                "Connection error while reaching Visitron AI."
        }
    }
}
