package com.example.ai

import com.example.model.MessagingChannel
import com.example.model.PersonalStyleProfile
import com.example.model.StylePreset
import com.example.model.EmojiDensity

data class StyledMessageDraft(
    val subject: String,
    val body: String
)

/**
 * Builds few-shot personal style instructions so Gemini drafts WhatsApp, Instagram DM,
 * SMS, and Gmail messages in the USER's own natural voice rather than Visitron's AI persona.
 */
object PersonalStyleEngine {

    fun buildSystemInstruction(
        profile: PersonalStyleProfile,
        ownerName: String,
        channel: MessagingChannel
    ): String {
        val channelRule = when (channel) {
            MessagingChannel.WHATSAPP -> "Platform: WhatsApp chat. Keep it conversational, natural, and direct (1-3 short lines)."
            MessagingChannel.INSTAGRAM -> "Platform: Instagram DM. Keep it casual, punchy, and natural (1-2 short lines)."
            MessagingChannel.SMS -> "Platform: SMS / Messages text. Keep it crisp and clear under 180 characters."
            MessagingChannel.GMAIL -> "Platform: Gmail email. Include a clean concise subject line and a well-formatted email body with greeting and sign-off."
        }

        val samplesBlock = if (profile.sampleMessages.isNotEmpty()) {
            profile.sampleMessages.joinToString("\n") { "- \"$it\"" }
        } else {
            "- \"Haan bhai, thodi der me reply karta hoon\""
        }

        val greetingRule = profile.greetingStyle.trim().takeIf { it.isNotBlank() }
            ?.let { "Preferred greeting vibe: $it" }.orEmpty()
        val signOffRule = profile.signOffStyle.trim().takeIf { it.isNotBlank() }
            ?.let { "Preferred sign-off: $it" }.orEmpty()
        val catchphraseRule = profile.catchphrases.trim().takeIf { it.isNotBlank() }
            ?.let { "Common phrases the user likes using naturally (only when appropriate): $it" }.orEmpty()

        return """
            You are ghostwriting a message ON BEHALF OF the user named "$ownerName" in THEIR personal writing style.
            CRITICAL: Write strictly in first person as "$ownerName" talking to the recipient. NEVER speak as "Visitron" and NEVER address the recipient as "Boss" unless the user's samples explicitly do.

            Style Profile:
            - Preset: ${profile.stylePreset.displayName} (${profile.stylePreset.hint})
            - Emoji Policy: ${profile.emojiDensity.guidance}
            ${if (greetingRule.isNotEmpty()) "- $greetingRule" else ""}
            ${if (signOffRule.isNotEmpty()) "- $signOffRule" else ""}
            ${if (catchphraseRule.isNotEmpty()) "- $catchphraseRule" else ""}

            Real Sample Messages Written By $ownerName (mirror this sentence rhythm, Hindi/English mix, and warmth):
            $samplesBlock

            $channelRule
            Return valid JSON with exact fields "subject" (short email subject for Gmail, empty string for chat apps) and "body" (ready-to-send message text only, no commentary).
        """.trimIndent()
    }

    fun buildUserPrompt(
        recipientName: String,
        instructionOrTopic: String,
        incomingMessage: String = ""
    ): String {
        return buildString {
            appendLine("Recipient: ${recipientName.ifBlank { "Friend" }}")
            if (incomingMessage.isNotBlank()) {
                appendLine("Incoming message to reply to: \"$incomingMessage\"")
            }
            if (instructionOrTopic.isNotBlank()) {
                appendLine("User instruction / points to convey: $instructionOrTopic")
            } else if (incomingMessage.isNotBlank()) {
                appendLine("Write a natural reply matching the user's personal style.")
            } else {
                appendLine("Write a friendly check-in message in the user's personal style.")
            }
        }.trim()
    }

    fun buildOfflineFallbackDraft(
        profile: PersonalStyleProfile,
        ownerName: String,
        channel: MessagingChannel,
        recipientName: String,
        instructionOrTopic: String,
        incomingMessage: String = ""
    ): StyledMessageDraft {
        val cleanRecipient = recipientName.trim().ifBlank { "Ji" }
        val topic = instructionOrTopic.trim()
        val emoji = when (profile.emojiDensity) {
            EmojiDensity.NONE -> ""
            EmojiDensity.LIGHT -> " 👍"
            EmojiDensity.EXPRESSIVE -> " ✨😊"
        }

        val greetingToken = profile.greetingStyle
            .split("/", ",")
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?: when (profile.stylePreset) {
                StylePreset.PROFESSIONAL -> "Hello"
                StylePreset.WARM_FRIENDLY -> "Hey"
                else -> "Haan"
            }

        val baseBody = when {
            channel == MessagingChannel.GMAIL -> {
                val content = when {
                    topic.isNotBlank() -> topic.replaceFirstChar { it.uppercase() }
                    incomingMessage.isNotBlank() -> "Thank you for your email regarding \"${incomingMessage.take(60)}\". I have noted this and will get back to you shortly."
                    else -> "Hope you are doing well. Wanted to connect regarding our upcoming discussion."
                }
                val signOff = profile.signOffStyle.ifBlank { "Regards,\n$ownerName" }
                "Hi $cleanRecipient,\n\n$content\n\n$signOff"
            }
            topic.isNotBlank() -> {
                when (profile.stylePreset) {
                    StylePreset.CASUAL_HINGLISH -> "$greetingToken $cleanRecipient, $topic$emoji"
                    StylePreset.SHORT_CRISP -> "${topic.replaceFirstChar { it.uppercase() }}$emoji"
                    StylePreset.WARM_FRIENDLY -> "Hey $cleanRecipient, $topic — apna dhyan rakhna$emoji"
                    StylePreset.PROFESSIONAL -> "Hi $cleanRecipient, ${topic.replaceFirstChar { it.uppercase() }}."
                    StylePreset.WITTY_PLAYFUL -> "Arey $cleanRecipient! $topic$emoji"
                }
            }
            incomingMessage.isNotBlank() -> {
                when (profile.stylePreset) {
                    StylePreset.CASUAL_HINGLISH -> "$greetingToken $cleanRecipient, message dekh liya — thodi der me free hoke aaram se baat karta hoon$emoji"
                    StylePreset.SHORT_CRISP -> "Got it, will reply shortly$emoji"
                    StylePreset.WARM_FRIENDLY -> "Hey $cleanRecipient, aapka message mila! Abhi bas kaam nipat ke call/text karta hoon$emoji"
                    StylePreset.PROFESSIONAL -> "Hi $cleanRecipient, thanks for your message. I will get back to you shortly."
                    StylePreset.WITTY_PLAYFUL -> "Seen! Thoda sa wait karo, abhi aata hoon$emoji"
                }
            }
            else -> "$greetingToken $cleanRecipient, sab badhiya?$emoji"
        }

        val subject = if (channel == MessagingChannel.GMAIL) {
            when {
                topic.isNotBlank() -> topic.split(" ").take(6).joinToString(" ").replaceFirstChar { it.uppercase() }
                incomingMessage.isNotBlank() -> "Re: ${incomingMessage.take(40)}"
                else -> "Quick Update from $ownerName"
            }
        } else ""

        return StyledMessageDraft(subject = subject, body = baseBody.trim())
    }
}
