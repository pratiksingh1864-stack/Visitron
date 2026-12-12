package com.example.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.RomanticRose
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.StarlightWhite

enum class AvatarStyle(
    val id: String,
    val displayName: String,
    val badge: String,
    val description: String,
    val primaryGlow: Color,
    val secondaryGlow: Color
) {
    FLYING_ANGEL(
        id = "flying_angel",
        displayName = "Flying Angel",
        badge = "ANGEL AI",
        description = "Petite golden-haired anime angel companion that flies freely with synced lips & live emotions.",
        primaryGlow = StarlightGold,
        secondaryGlow = RomanticRose
    ),
    HOLOGRAM_GIRL(
        id = "hologram_girl",
        displayName = "Hologram Girl",
        badge = "3D HOLO",
        description = "Futuristic 3D holographic companion with blue-purple light filaments & lip-sync aura.",
        primaryGlow = HoloCyan,
        secondaryGlow = ElectricViolet
    ),
    ANIME_GIRL(
        id = "anime_girl",
        displayName = "Anime Girl",
        badge = "ANIME",
        description = "Expressive anime female avatar with shimmering eyes and romantic reactions.",
        primaryGlow = RomanticRose,
        secondaryGlow = HoloCyan
    ),
    REALISTIC_GIRL(
        id = "realistic_girl",
        displayName = "Realistic AI Girl",
        badge = "LIFELIKE",
        description = "Warm virtual human avatar with natural studio rim lighting and voice pulse.",
        primaryGlow = StarlightGold,
        secondaryGlow = RomanticRose
    ),
    NEON_ORB(
        id = "neon_orb",
        displayName = "Neon Orb",
        badge = "PLASMA",
        description = "Glowing energy sphere with harmonic voice ripples and orbiting particles.",
        primaryGlow = HoloCyan,
        secondaryGlow = RomanticRose
    ),
    GALAXY_MODE(
        id = "galaxy_mode",
        displayName = "Galaxy Mode",
        badge = "COSMOS",
        description = "Cosmic starfield with sweeping light trails and a luminous core avatar.",
        primaryGlow = ElectricViolet,
        secondaryGlow = StarlightGold
    ),
    MINIMAL_MODE(
        id = "minimal_mode",
        displayName = "Minimal Mode",
        badge = "ZEN",
        description = "Serene, razor-clean breathing halo with subtle voice-reactive geometry.",
        primaryGlow = StarlightWhite,
        secondaryGlow = AuroraEmerald
    ),
    CYBER_QUEEN(
        id = "cyber_queen",
        displayName = "Cyber Queen",
        badge = "ROYAL AI",
        description = "Holographic royal AI companion with glowing crown arc and cyber visor sweep.",
        primaryGlow = HoloCyan,
        secondaryGlow = RomanticRose
    ),
    HEARTBEAT_PULSE(
        id = "heartbeat_pulse",
        displayName = "Heartbeat Pulse",
        badge = "ROMANTIC",
        description = "Luminous beating heart core with live ECG love-wave harmonics.",
        primaryGlow = RomanticRose,
        secondaryGlow = StarlightGold
    ),
    AURORA_BUTTERFLY(
        id = "aurora_butterfly",
        displayName = "Aurora Wings",
        badge = "ETHEREAL",
        description = "Iridescent holographic butterfly wings fluttering smoothly with your voice.",
        primaryGlow = ElectricViolet,
        secondaryGlow = HoloCyan
    ),
    QUANTUM_MATRIX(
        id = "quantum_matrix",
        displayName = "Quantum Matrix",
        badge = "3D GYRO",
        description = "Tilting 3D-perspective gyroscope rings with golden-cyan cosmic dust.",
        primaryGlow = StarlightGold,
        secondaryGlow = HoloCyan
    );

    companion object {
        fun fromId(id: String): AvatarStyle = entries.find { it.id == id } ?: HOLOGRAM_GIRL
    }
}

enum class BackdropTheme(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val topColor: Color,
    val midColor: Color,
    val bottomColor: Color
) {
    COSMIC_OBSIDIAN(
        id = "cosmic_obsidian",
        displayName = "Cosmic Obsidian",
        subtitle = "Deep midnight bokeh & optical glass",
        topColor = Color(0xFF060A18),
        midColor = Color(0xFF0E1736),
        bottomColor = Color(0xFF060914)
    ),
    GEMINI_AURORA(
        id = "gemini_aurora",
        displayName = "Gemini Aurora",
        subtitle = "Blue, cyan & violet aurora curtains",
        topColor = Color(0xFF060E24),
        midColor = Color(0xFF132252),
        bottomColor = Color(0xFF090C20)
    ),
    PRISM_WAVE(
        id = "prism_wave",
        displayName = "Prism Wave",
        subtitle = "Iridescent Gemini light ribbons",
        topColor = Color(0xFF0A1028),
        midColor = Color(0xFF1B194B),
        bottomColor = Color(0xFF0B0A1D)
    ),
    NEURAL_STARFIELD(
        id = "neural_starfield",
        displayName = "Neural Starfield",
        subtitle = "Connected constellation light nodes",
        topColor = Color(0xFF050D1E),
        midColor = Color(0xFF0D1D3E),
        bottomColor = Color(0xFF060A16)
    ),
    NEBULA_DRIFT(
        id = "nebula_drift",
        displayName = "Nebula Drift",
        subtitle = "Swirling violet-indigo cosmic clouds",
        topColor = Color(0xFF0E0922),
        midColor = Color(0xFF22144A),
        bottomColor = Color(0xFF09091A)
    ),
    AURORA_NEBULA(
        id = "aurora_nebula",
        displayName = "Aurora Nebula",
        subtitle = "Soft cobalt & emerald stardust",
        topColor = Color(0xFF071324),
        midColor = Color(0xFF13223F),
        bottomColor = Color(0xFF090B1A)
    ),
    ROSE_TWILIGHT(
        id = "rose_twilight",
        displayName = "Rose Twilight",
        subtitle = "Warm romantic dusk & rose halos",
        topColor = Color(0xFF170B1E),
        midColor = Color(0xFF2B1234),
        bottomColor = Color(0xFF0A0814)
    ),
    CYBER_VOID(
        id = "cyber_void",
        displayName = "Cyber Matrix",
        subtitle = "Holographic horizon & grid scan",
        topColor = Color(0xFF040D14),
        midColor = Color(0xFF09222C),
        bottomColor = Color(0xFF05080F)
    );

    companion object {
        fun fromId(id: String): BackdropTheme = entries.find { it.id == id } ?: GEMINI_AURORA
    }
}

enum class AssistantState(val label: String) {
    IDLE("Ready for Boss"),
    LISTENING("Listening..."),
    THINKING("Thinking..."),
    SPEAKING("Speaking..."),
    SLEEPING("Resting — Say \"Visitron\"")
}

enum class LanguagePreference(val id: String, val displayName: String, val speechLocale: String) {
    HINGLISH("hinglish", "Hinglish (Natural Mix)", "en-IN"),
    HINDI("hindi", "Hindi (हिंदी)", "hi-IN"),
    ENGLISH("english", "English (Indian)", "en-IN");

    companion object {
        fun fromId(id: String): LanguagePreference = entries.find { it.id == id } ?: HINGLISH
    }
}

enum class RomanticIntensity(val id: String, val displayName: String, val promptHint: String) {
    SUBTLE("subtle", "Gentle & Warm", "Keep warmth subtle, polite, caring, and softly affectionate."),
    BALANCED("balanced", "Sweet Companion", "Be naturally romantic, playful, attentive, and loving while staying intelligent and helpful."),
    WARM_ROMANTIC("warm_romantic", "Deeply Romantic", "Be extra affectionate, playful, expressive, and endearing with warm Hindi/Hinglish terms of endearment for Boss, while still clear on serious topics.");

    companion object {
        fun fromId(id: String): RomanticIntensity = entries.find { it.id == id } ?: BALANCED
    }
}

data class VisitronSettings(
    val wakeWordEnabled: Boolean = false,
    val selectedAvatarStyle: AvatarStyle = AvatarStyle.HOLOGRAM_GIRL,
    val backdropTheme: BackdropTheme = BackdropTheme.GEMINI_AURORA,
    val soundEffectsEnabled: Boolean = true,
    val continuousVoiceLoop: Boolean = true,
    val floatingOrbEnabled: Boolean = true,
    val preferredName: String = "Boss",
    val languagePreference: LanguagePreference = LanguagePreference.HINGLISH,
    val favoriteGreetingIndex: Int = -1, // -1 means randomized non-repeating
    val voiceName: String = "",
    val voiceSpeed: Float = 0.96f,
    val voicePitch: Float = 1.07f,
    val voiceBoostGain: Float = 4.5f,
    val romanticIntensity: RomanticIntensity = RomanticIntensity.BALANCED,
    val memoryEnabled: Boolean = true,
    val autoSaveQuickChats: Boolean = true,
    val dailyRefreshEnabled: Boolean = true,
    val screenOffListening: Boolean = true,
    val porcupineAccessKey: String = ""
)

enum class UiSfxType {
    TAP,
    TAB_SWITCH,
    TOGGLE_ON,
    TOGGLE_OFF,
    WAKE_CHIME,
    LISTEN_START,
    LISTEN_STOP,
    ACTION_SUCCESS
}

data class ChatMessage(
    val id: Long = 0,
    val role: String, // "user" or "visitron"
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val emotionTag: String = "warm"
)

data class MemoryFact(
    val id: Long = 0,
    val key: String,
    val value: String,
    val updatedAt: Long = System.currentTimeMillis()
)

data class CustomDefaultChat(
    val id: Long = 0,
    val triggerPhrase: String,
    val variations: String = "",
    val replyText: String,
    val replyPool: List<String> = emptyList(),
    val lastRefreshedDate: String = "",
    val isPinned: Boolean = false,
    val usageCount: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

data class BuiltInCommandRefresh(
    val intentKey: String,
    val primaryReply: String,
    val replyPool: List<String> = emptyList(),
    val lastRefreshedDate: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)
