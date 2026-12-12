package com.example.ai

import com.example.model.MessagingChannel
import com.example.voice.HinglishTransliterator

sealed class MessagingIntent {
    data class ComposeMessage(
        val channel: MessagingChannel,
        val recipientQuery: String,
        val messageTopicOrText: String,
        val useUserStyle: Boolean = true
    ) : MessagingIntent()

    data class ReplyToLatestIncoming(
        val channel: MessagingChannel? = null,
        val senderHint: String = "",
        val instructionHint: String = "",
        val autoSendRequested: Boolean = false
    ) : MessagingIntent()

    data class OpenMessagingApp(
        val channel: MessagingChannel,
        val preferDirectInbox: Boolean = false
    ) : MessagingIntent()

    data class SetAutoReply(
        val enabled: Boolean
    ) : MessagingIntent()

    data object ReadIncomingInbox : MessagingIntent()
}

/**
 * Pure Kotlin Hinglish / Hindi / English command parser for linking and triggering
 * WhatsApp, Contacts, Instagram DM, SMS Messages, and Gmail personal-style replies.
 */
object MessagingCommandEngine {

    fun defaultMessagingPresets(): List<DefaultActionCommandSpec> = listOf(
        DefaultActionCommandSpec(
            triggerPhrase = "WhatsApp par reply meri style me bhejo",
            variations = "whatsapp reply karo, last whatsapp ka reply do, whatsapp reply in my style",
            previewReply = "Aapke latest WhatsApp message par aapki style me reply tayyar kar rahi hoon!"
        ),
        DefaultActionCommandSpec(
            triggerPhrase = "Instagram DM ka reply meri style me do",
            variations = "insta dm reply, instagram message reply karo, insta par reply bhejo",
            previewReply = "Instagram DM ke liye aapki style me smart reply draft kar rahi hoon!"
        ),
        DefaultActionCommandSpec(
            triggerPhrase = "Messages se SMS bhejo",
            variations = "sms bhejo, text message karo, massage bhejo",
            previewReply = "SMS message draft open kar rahi hoon!"
        ),
        DefaultActionCommandSpec(
            triggerPhrase = "Gmail par mail draft karo",
            variations = "gmail bhejo, email likho, mail reply karo",
            previewReply = "Gmail ke liye aapki personal style me email draft kar rahi hoon!"
        ),
        DefaultActionCommandSpec(
            triggerPhrase = "Naye messages padh ke sunao",
            variations = "unread messages, inbox check karo, kaun sa message aaya hai",
            previewReply = "Abhi check karti hoon ki WhatsApp, Insta, SMS ya Gmail par kya aaya hai!"
        )
    )

    fun parse(rawInput: String): MessagingIntent? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null

        val hinglish = HinglishTransliterator.toHinglish(trimmed)
        val norm = hinglish.lowercase()
            .replace(Regex("\\b(visitron|hey visitron|please|plz|zara|jara)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (norm.isBlank()) return null

        val mentionsAutoReply = containsAny(norm, listOf("auto reply", "autoreply", "khud reply", "automatic reply"))
        if (mentionsAutoReply) {
            val turnOff = containsAny(norm, listOf("band", "off", "stop", "rok", "disable", "hatao"))
            val turnOn = containsAny(norm, listOf("on", "chalu", "start", "enable", "shuru", "laga", "kar do", "karo"))
            if (turnOff) return MessagingIntent.SetAutoReply(enabled = false)
            if (turnOn) return MessagingIntent.SetAutoReply(enabled = true)
        }

        val detectedChannel = detectChannel(norm)

        // 1. Check incoming inbox / unread notifications request
        val asksInboxRead = containsAny(
            norm,
            listOf(
                "naye message", "naya message", "unread message", "inbox check",
                "kaun sa message aaya", "kya message aaya", "messages padho",
                "message padh ke sunao", "notification padho", "incoming message"
            )
        )
        if (asksInboxRead) {
            return MessagingIntent.ReadIncomingInbox
        }

        val mentionsSendOrCompose = containsAny(
            norm,
            listOf(
                "bhejo", "bhej do", "bhej", "send", "likho", "likh do", "likh",
                "draft", "bol do", "kaho", "text karo", "karo", "kar", "karna hai", "batao"
            )
        )
        val mentionsReply = containsAny(
            norm,
            listOf("reply", "jawab", "replied", "answer back")
        )
        val mentionsUserStyle = containsAny(
            norm,
            listOf("meri style", "mere style", "apni style", "my style", "mera style", "style me", "style mein")
        )
        val mentionsOpenOnly = containsAny(norm, listOf("kholo", "khol", "open", "launch", "chalu")) &&
            !mentionsSendOrCompose && !mentionsReply && !norm.contains(" ko ")

        if (detectedChannel != null && mentionsOpenOnly) {
            val wantsDm = detectedChannel == MessagingChannel.INSTAGRAM &&
                containsAny(norm, listOf("dm", "inbox", "direct", "chat", "message"))
            return MessagingIntent.OpenMessagingApp(detectedChannel, preferDirectInbox = wantsDm)
        }

        val mentionsContextualPerson = containsAny(
            norm,
            listOf(
                "this person", "that person", "isko", "is ko", "inhe", "unhe",
                "is bande", "is ladke", "is ladki", "reply him", "reply her",
                "reply back", "uska reply", "unka reply", "in ka reply"
            )
        )

        // 2. Reply to incoming WhatsApp / Instagram DM / SMS / Gmail notification or active thread
        if (mentionsReply && (
                detectedChannel != null ||
                    mentionsContextualPerson ||
                    mentionsUserStyle ||
                    norm.contains("message") ||
                    norm.contains("massage") ||
                    norm.contains("dm") ||
                    norm.contains("mail")
                )
        ) {
            val senderHint = extractRecipientBeforeKo(norm)
            val instruction = extractAfterKiOrTopic(norm, stripKeywords = true)
            val autoSend = containsAny(norm, listOf("auto send", "seedha bhej", "sidha bhej", "turant bhej"))
            return MessagingIntent.ReplyToLatestIncoming(
                channel = detectedChannel,
                senderHint = senderHint,
                instructionHint = instruction,
                autoSendRequested = autoSend
            )
        }

        // 3. Outbound compose to a specific contact/channel:
        // e.g., "Rahul ko WhatsApp par message bhejo ki main 10 min me aa raha hoon"
        // or "Priya ko Instagram DM karo hello bol do"
        // or "Mom ko SMS bhejo"
        // or "Boss ko Gmail bhejo aaj leave chahiye"
        if (detectedChannel != null && (mentionsSendOrCompose || norm.contains(" ko ") || mentionsUserStyle)) {
            val recipient = extractRecipient(norm, detectedChannel)
            val topic = extractMessageContent(norm, recipient, detectedChannel)
            return MessagingIntent.ComposeMessage(
                channel = detectedChannel,
                recipientQuery = recipient,
                messageTopicOrText = topic,
                useUserStyle = true
            )
        }

        return null
    }

    internal fun detectChannel(norm: String): MessagingChannel? {
        return when {
            containsAny(norm, listOf("whatsapp", "watsapp", "whatsap", "whtsapp", "wp par", "wp pe")) ->
                MessagingChannel.WHATSAPP
            containsAny(norm, listOf("instagram", "insta", "ig dm", "insta dm")) ||
                Regex("\\bdm\\b").containsMatchIn(norm) ->
                MessagingChannel.INSTAGRAM
            containsAny(norm, listOf("gmail", "email", "e mail")) ||
                Regex("\\bmail\\b").containsMatchIn(norm) ->
                MessagingChannel.GMAIL
            containsAny(norm, listOf("sms", "text message", "text karo", "messages se", "messages par", "massage", "message bhejo", "message kar", "message likho")) ->
                MessagingChannel.SMS
            else -> null
        }
    }

    private fun extractRecipient(norm: String, channel: MessagingChannel): String {
        // Explicit email handle in command
        Regex("[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}").find(norm)?.let {
            return it.value
        }

        // Explicit phone digits in command
        Regex("\\+?\\d{10,13}").find(norm)?.let {
            return it.value
        }

        // Pattern: "<Name> ko <whatsapp/insta/sms/gmail>..."
        val koName = extractRecipientBeforeKo(norm)
        if (koName.isNotBlank()) return koName

        // Pattern: "send/text <Name> on whatsapp/instagram/gmail..."
        val engMatch = Regex("\\b(?:send|message|text|dm|email|mail|whatsapp)\\s+(?:to\\s+)?([a-z][a-z\\s]{1,24}?)\\s+(?:on|via|par|pe|that|ki)\\b")
            .find(norm)
        val engCandidate = cleanRecipientTokens(engMatch?.groupValues?.getOrNull(1).orEmpty(), channel)
        if (engCandidate.isNotBlank()) return engCandidate

        return ""
    }

    private fun extractRecipientBeforeKo(norm: String): String {
        val koMatch = Regex("(?:^|\\b)(?:reply\\s+to\\s+)?([a-z0-9@._\\s]{2,28}?)\\s+(?:ko|ke)\\b").find(norm)
        val raw = koMatch?.groupValues?.getOrNull(1).orEmpty()
        return cleanRecipientTokens(raw, null)
    }

    private fun cleanRecipientTokens(raw: String, channel: MessagingChannel?): String {
        val cleaned = raw
            .replace(Regex("\\b(abhi|turant|mere|meri|apne|apni|last|latest|naya|naye|ek|koi|par|pe|per|se|me|mein)\\b"), " ")
            .replace(Regex("\\b(whatsapp|watsapp|instagram|insta|gmail|email|mail|sms|dm|message|massage|style)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.length < 2) return ""
        return cleaned.split(" ").joinToString(" ") { w ->
            w.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        }
    }

    private fun extractMessageContent(
        norm: String,
        recipient: String,
        channel: MessagingChannel
    ): String {
        // Look for clause delimiter like " ki <msg>" / " that <msg>" / " bol do <msg>" / " ke liye <msg>"
        val afterKi = extractAfterKiOrTopic(norm, stripKeywords = false)
        if (afterKi.isNotBlank()) return afterKi

        var stripped = norm
        if (recipient.isNotBlank()) {
            stripped = stripped.replace(recipient.lowercase(), " ")
        }
        stripped = stripped
            .replace(Regex("\\b(whatsapp|watsapp|whatsap|instagram|insta|gmail|email|mail|sms|dm|messages|message|massage)\\b"), " ")
            .replace(Regex("\\b(ko|par|pe|per|se|me|mein|ka|ki|ke|ek|mere|meri|apni|style|karo|kar|bhejo|bhej|do|likho|likh|send|draft|open|reply|bol|kaho)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return stripped
    }

    private fun extractAfterKiOrTopic(norm: String, stripKeywords: Boolean): String {
        val markerMatch = Regex("\\b(?:ki|that|saying|bol do|likh do|likho)\\s+(.+)$").find(norm)
        var text = markerMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
        if (text.isBlank()) {
            val liyeMatch = Regex("\\b(.+?)\\s+ke\\s+liye\\b").find(norm)
            text = liyeMatch?.groupValues?.getOrNull(1).orEmpty()
        }
        if (stripKeywords && text.isNotBlank()) {
            text = text
                .replace(Regex("\\b(meri style me|apni style me|my style|reply|bhejo|karo)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
        return text
            .replace(Regex("\\b(meri style me|mere style me|apni style me|in my style)$"), "")
            .trim()
    }

    private fun containsAny(text: String, keywords: List<String>): Boolean {
        return keywords.any { text.contains(it) }
    }
}
