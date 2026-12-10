package com.example.ai

import com.example.model.IncomingNotificationPreview
import com.example.model.MessagingChannel
import com.example.model.PersonalStyleProfile
import java.util.concurrent.ConcurrentHashMap

/**
 * Pure Kotlin decision & anti-loop guard for background chat auto-replies.
 * Ensures Visitron only replies automatically to genuine fresh incoming messages
 * when Auto Reply is enabled, without spamming old notifications or own-reply echoes.
 */
class AutoReplyGuard(
    private val senderCooldownMs: Long = 10_000L,
    private val echoWindowMs: Long = 90_000L
) {

    private data class SentEntry(
        val replyLower: String,
        val timestampMs: Long
    )

    private val repliedFingerprints = ConcurrentHashMap.newKeySet<String>()
    private val recentRepliesByChat = ConcurrentHashMap<String, SentEntry>()

    fun isChannelEnabled(channel: MessagingChannel, profile: PersonalStyleProfile): Boolean {
        return when (channel) {
            MessagingChannel.WHATSAPP -> profile.whatsappEnabled
            MessagingChannel.INSTAGRAM -> profile.instagramEnabled
            MessagingChannel.SMS -> profile.smsEnabled
            MessagingChannel.GMAIL -> profile.gmailEnabled
        }
    }

    fun isNonReplyableSystemText(messageText: String): Boolean {
        val lower = messageText.trim().lowercase()
        if (lower.isBlank()) return true
        val blockedPrefixes = listOf(
            "you:",
            "aap:",
            "checking for",
            "syncing",
            "backup",
            "missed voice call",
            "missed video call",
            "missed call",
            "incoming voice call",
            "incoming video call",
            "ongoing call",
            "calling"
        )
        if (blockedPrefixes.any { lower.startsWith(it) }) return true
        if (Regex("^\\d+\\s+new\\s+messages?$").matches(lower)) return true
        return false
    }

    fun shouldAutoReply(
        preview: IncomingNotificationPreview,
        profile: PersonalStyleProfile,
        isInitialScan: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (isInitialScan) return false
        if (!profile.autoReplyEnabled) return false
        if (!preview.canDirectReply) return false
        if (!isChannelEnabled(preview.channel, profile)) return false
        if (profile.autoReplyEnabledAt > 0L && preview.timestamp + 1_000L < profile.autoReplyEnabledAt) {
            return false
        }
        if (isNonReplyableSystemText(preview.messageText)) return false

        val fp = fingerprint(preview)
        if (repliedFingerprints.contains(fp)) return false

        val chatId = chatKey(preview.channel, preview.senderName)
        val lastSent = recentRepliesByChat[chatId]
        if (lastSent != null) {
            val elapsed = nowMs - lastSent.timestampMs
            val incomingLower = preview.messageText.trim().lowercase()
            if (elapsed in 0..echoWindowMs &&
                (incomingLower == lastSent.replyLower || incomingLower.endsWith(lastSent.replyLower))
            ) {
                return false
            }
            if (elapsed in 0 until senderCooldownMs) {
                return false
            }
        }
        return true
    }

    fun recordAutoReplySent(
        preview: IncomingNotificationPreview,
        sentReply: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (repliedFingerprints.size > 250) {
            repliedFingerprints.clear()
        }
        repliedFingerprints.add(fingerprint(preview))
        recentRepliesByChat[chatKey(preview.channel, preview.senderName)] = SentEntry(
            replyLower = sentReply.trim().lowercase(),
            timestampMs = nowMs
        )
    }

    fun clear() {
        repliedFingerprints.clear()
        recentRepliesByChat.clear()
    }

    private fun fingerprint(preview: IncomingNotificationPreview): String {
        return "${preview.key}|${preview.senderName.trim().lowercase()}|${preview.messageText.trim().lowercase()}"
    }

    private fun chatKey(channel: MessagingChannel, senderName: String): String {
        return "${channel.id}:${senderName.trim().lowercase()}"
    }
}
