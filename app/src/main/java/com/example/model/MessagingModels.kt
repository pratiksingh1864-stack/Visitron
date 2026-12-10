package com.example.model

enum class MessagingChannel(
    val id: String,
    val displayName: String,
    val shortLabel: String
) {
    WHATSAPP("whatsapp", "WhatsApp", "WA"),
    INSTAGRAM("instagram", "Instagram DM", "IG"),
    SMS("sms", "Messages (SMS)", "SMS"),
    GMAIL("gmail", "Gmail", "Gmail");

    companion object {
        fun fromId(id: String): MessagingChannel = entries.find { it.id == id } ?: WHATSAPP
    }
}

enum class StylePreset(
    val id: String,
    val displayName: String,
    val hint: String
) {
    CASUAL_HINGLISH(
        id = "casual_hinglish",
        displayName = "Casual Hinglish",
        hint = "Relaxed Indian Hinglish mix like texting close friends or family (e.g., 'Haan bhai', 'kar raha hoon', 'milte hain')."
    ),
    SHORT_CRISP(
        id = "short_crisp",
        displayName = "Short & Crisp",
        hint = "Ultra-short, clear 1-sentence replies with zero fluff."
    ),
    WARM_FRIENDLY(
        id = "warm_friendly",
        displayName = "Warm & Caring",
        hint = "Polite, affectionate, encouraging tone that feels personal and thoughtful."
    ),
    PROFESSIONAL(
        id = "professional",
        displayName = "Formal & Clear",
        hint = "Respectful, well-structured, polite language ideal for work, clients, or Gmail."
    ),
    WITTY_PLAYFUL(
        id = "witty_playful",
        displayName = "Witty & Playful",
        hint = "Fun, energetic banter with light humor while still answering the point."
    );

    companion object {
        fun fromId(id: String): StylePreset = entries.find { it.id == id } ?: CASUAL_HINGLISH
    }
}

enum class EmojiDensity(val id: String, val displayName: String, val guidance: String) {
    NONE("none", "No Emojis", "Use zero emojis."),
    LIGHT("light", "Light (1-2)", "Use at most 1-2 natural emojis when fitting."),
    EXPRESSIVE("expressive", "Expressive", "Use warm expressive emojis matching the mood.");

    companion object {
        fun fromId(id: String): EmojiDensity = entries.find { it.id == id } ?: LIGHT
    }
}

data class PersonalStyleProfile(
    val stylePreset: StylePreset = StylePreset.CASUAL_HINGLISH,
    val emojiDensity: EmojiDensity = EmojiDensity.LIGHT,
    val greetingStyle: String = "Haan / Hey",
    val signOffStyle: String = "",
    val catchphrases: String = "done hai, theek hai, milte hain",
    val sampleMessages: List<String> = listOf(
        "Haan bhai 10 min me pahunch raha hoon 👍",
        "Abhi thoda busy hoon, free hoke call karta hoon!",
        "Done hai, shaam ko baat karte hain."
    ),
    val confirmBeforeSending: Boolean = true,
    val autoReplyEnabled: Boolean = false,
    val autoReplyEnabledAt: Long = 0L,
    val whatsappEnabled: Boolean = true,
    val instagramEnabled: Boolean = true,
    val smsEnabled: Boolean = true,
    val gmailEnabled: Boolean = true
)

data class AutoReplyRecord(
    val channel: MessagingChannel,
    val senderName: String,
    val incomingPreview: String,
    val sentReply: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class ResolvedContact(
    val displayName: String,
    val phoneNumber: String? = null,
    val email: String? = null
)

data class IncomingNotificationPreview(
    val key: String,
    val channel: MessagingChannel,
    val senderName: String,
    val messageText: String,
    val timestamp: Long,
    val canDirectReply: Boolean,
    val suggestedSubject: String = ""
)

data class PendingOutboundDraft(
    val draftId: Long = System.nanoTime(),
    val channel: MessagingChannel,
    val recipientName: String,
    val recipientHandle: String = "",
    val subject: String = "",
    val draftedBody: String = "",
    val originalIncomingText: String = "",
    val sourceNotificationKey: String? = null,
    val canDirectReply: Boolean = false,
    val candidateContacts: List<ResolvedContact> = emptyList(),
    val isGenerating: Boolean = false
)
