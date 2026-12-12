package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AvatarStyle
import com.example.model.BackdropTheme
import com.example.model.EmojiDensity
import com.example.model.LanguagePreference
import com.example.model.PersonalStyleProfile
import com.example.model.RomanticIntensity
import com.example.model.StylePreset
import com.example.model.VisitronSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray

private val Context.visitronDataStore: DataStore<Preferences> by preferencesDataStore(name = "visitron_prefs")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val AVATAR_STYLE = stringPreferencesKey("avatar_style")
        val BACKDROP_THEME = stringPreferencesKey("backdrop_theme")
        val SOUND_EFFECTS = booleanPreferencesKey("sound_effects")
        val CONTINUOUS_VOICE_LOOP = booleanPreferencesKey("continuous_voice_loop")
        val FLOATING_ORB_ENABLED = booleanPreferencesKey("floating_orb_enabled")
        val PREFERRED_NAME = stringPreferencesKey("preferred_name")
        val LANGUAGE_PREF = stringPreferencesKey("language_pref")
        val FAVORITE_GREETING_INDEX = intPreferencesKey("favorite_greeting_index")
        val VOICE_NAME = stringPreferencesKey("voice_name")
        val VOICE_SPEED = floatPreferencesKey("voice_speed")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val VOICE_BOOST_GAIN = floatPreferencesKey("voice_boost_gain")
        val ROMANTIC_INTENSITY = stringPreferencesKey("romantic_intensity")
        val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        val AUTO_SAVE_QUICK_CHATS = booleanPreferencesKey("auto_save_quick_chats")
        val DAILY_REFRESH_ENABLED = booleanPreferencesKey("daily_refresh_enabled")
        val LAST_DAILY_REFRESH_DATE = stringPreferencesKey("last_daily_refresh_date")
        val LAST_DAILY_REFRESH_SUMMARY = stringPreferencesKey("last_daily_refresh_summary")
        val SCREEN_OFF_LISTENING = booleanPreferencesKey("screen_off_listening")
        val PORCUPINE_ACCESS_KEY = stringPreferencesKey("porcupine_access_key")
        val LAST_GREETING_INDEX = intPreferencesKey("last_greeting_index")
        val ACTION_DEFAULTS_SEEDED = booleanPreferencesKey("action_defaults_seeded")
        val MESSAGING_DEFAULTS_SEEDED = booleanPreferencesKey("messaging_defaults_seeded")

        val STYLE_PRESET = stringPreferencesKey("personal_style_preset")
        val STYLE_EMOJI_DENSITY = stringPreferencesKey("personal_style_emoji_density")
        val STYLE_GREETING = stringPreferencesKey("personal_style_greeting")
        val STYLE_SIGNOFF = stringPreferencesKey("personal_style_signoff")
        val STYLE_CATCHPHRASES = stringPreferencesKey("personal_style_catchphrases")
        val STYLE_SAMPLES_JSON = stringPreferencesKey("personal_style_samples_json")
        val STYLE_CONFIRM_SEND = booleanPreferencesKey("personal_style_confirm_send")
        val AUTO_REPLY_ENABLED = booleanPreferencesKey("auto_reply_enabled")
        val AUTO_REPLY_ENABLED_AT = longPreferencesKey("auto_reply_enabled_at")
        val LINK_WHATSAPP = booleanPreferencesKey("link_whatsapp_enabled")
        val LINK_INSTAGRAM = booleanPreferencesKey("link_instagram_enabled")
        val LINK_SMS = booleanPreferencesKey("link_sms_enabled")
        val LINK_GMAIL = booleanPreferencesKey("link_gmail_enabled")
    }

    val settingsFlow: Flow<VisitronSettings> = context.visitronDataStore.data.map { prefs ->
        VisitronSettings(
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            selectedAvatarStyle = AvatarStyle.fromId(prefs[Keys.AVATAR_STYLE] ?: AvatarStyle.HOLOGRAM_GIRL.id),
            backdropTheme = BackdropTheme.fromId(prefs[Keys.BACKDROP_THEME] ?: BackdropTheme.GEMINI_AURORA.id),
            soundEffectsEnabled = prefs[Keys.SOUND_EFFECTS] ?: true,
            continuousVoiceLoop = prefs[Keys.CONTINUOUS_VOICE_LOOP] ?: true,
            floatingOrbEnabled = prefs[Keys.FLOATING_ORB_ENABLED] ?: true,
            preferredName = prefs[Keys.PREFERRED_NAME] ?: "Boss",
            languagePreference = LanguagePreference.fromId(prefs[Keys.LANGUAGE_PREF] ?: LanguagePreference.HINGLISH.id),
            favoriteGreetingIndex = prefs[Keys.FAVORITE_GREETING_INDEX] ?: -1,
            voiceName = prefs[Keys.VOICE_NAME] ?: "",
            voiceSpeed = prefs[Keys.VOICE_SPEED] ?: 0.96f,
            voicePitch = prefs[Keys.VOICE_PITCH] ?: 1.07f,
            voiceBoostGain = prefs[Keys.VOICE_BOOST_GAIN] ?: 4.5f,
            romanticIntensity = RomanticIntensity.fromId(prefs[Keys.ROMANTIC_INTENSITY] ?: RomanticIntensity.BALANCED.id),
            memoryEnabled = prefs[Keys.MEMORY_ENABLED] ?: true,
            autoSaveQuickChats = prefs[Keys.AUTO_SAVE_QUICK_CHATS] ?: true,
            dailyRefreshEnabled = prefs[Keys.DAILY_REFRESH_ENABLED] ?: true,
            screenOffListening = prefs[Keys.SCREEN_OFF_LISTENING] ?: true,
            porcupineAccessKey = prefs[Keys.PORCUPINE_ACCESS_KEY] ?: ""
        )
    }

    val personalStyleFlow: Flow<PersonalStyleProfile> = context.visitronDataStore.data.map { prefs ->
        val defaultProfile = PersonalStyleProfile()
        val decodedSamples = prefs[Keys.STYLE_SAMPLES_JSON]?.let { raw ->
            try {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { idx ->
                    arr.optString(idx).trim().takeIf { it.isNotBlank() }
                }
            } catch (_: Exception) {
                defaultProfile.sampleMessages
            }
        } ?: defaultProfile.sampleMessages

        PersonalStyleProfile(
            stylePreset = StylePreset.fromId(prefs[Keys.STYLE_PRESET] ?: defaultProfile.stylePreset.id),
            emojiDensity = EmojiDensity.fromId(prefs[Keys.STYLE_EMOJI_DENSITY] ?: defaultProfile.emojiDensity.id),
            greetingStyle = prefs[Keys.STYLE_GREETING] ?: defaultProfile.greetingStyle,
            signOffStyle = prefs[Keys.STYLE_SIGNOFF] ?: defaultProfile.signOffStyle,
            catchphrases = prefs[Keys.STYLE_CATCHPHRASES] ?: defaultProfile.catchphrases,
            sampleMessages = decodedSamples,
            confirmBeforeSending = prefs[Keys.STYLE_CONFIRM_SEND] ?: defaultProfile.confirmBeforeSending,
            autoReplyEnabled = prefs[Keys.AUTO_REPLY_ENABLED] ?: false,
            autoReplyEnabledAt = prefs[Keys.AUTO_REPLY_ENABLED_AT] ?: 0L,
            whatsappEnabled = prefs[Keys.LINK_WHATSAPP] ?: true,
            instagramEnabled = prefs[Keys.LINK_INSTAGRAM] ?: true,
            smsEnabled = prefs[Keys.LINK_SMS] ?: true,
            gmailEnabled = prefs[Keys.LINK_GMAIL] ?: true
        )
    }

    val lastGreetingIndexFlow: Flow<Int> = context.visitronDataStore.data.map { prefs ->
        prefs[Keys.LAST_GREETING_INDEX] ?: -1
    }

    val lastDailyRefreshDateFlow: Flow<String> = context.visitronDataStore.data.map { prefs ->
        prefs[Keys.LAST_DAILY_REFRESH_DATE] ?: ""
    }

    val lastDailyRefreshSummaryFlow: Flow<String> = context.visitronDataStore.data.map { prefs ->
        prefs[Keys.LAST_DAILY_REFRESH_SUMMARY] ?: ""
    }

    val isActionDefaultsSeededFlow: Flow<Boolean> = context.visitronDataStore.data.map { prefs ->
        prefs[Keys.ACTION_DEFAULTS_SEEDED] ?: false
    }

    val isMessagingDefaultsSeededFlow: Flow<Boolean> = context.visitronDataStore.data.map { prefs ->
        prefs[Keys.MESSAGING_DEFAULTS_SEEDED] ?: false
    }

    suspend fun markActionDefaultsSeeded() {
        context.visitronDataStore.edit { it[Keys.ACTION_DEFAULTS_SEEDED] = true }
    }

    suspend fun markMessagingDefaultsSeeded() {
        context.visitronDataStore.edit { it[Keys.MESSAGING_DEFAULTS_SEEDED] = true }
    }

    suspend fun updatePersonalStyleProfile(profile: PersonalStyleProfile) {
        val arr = JSONArray()
        profile.sampleMessages.take(8).forEach { sample ->
            if (sample.isNotBlank()) arr.put(sample.trim())
        }
        context.visitronDataStore.edit { prefs ->
            prefs[Keys.STYLE_PRESET] = profile.stylePreset.id
            prefs[Keys.STYLE_EMOJI_DENSITY] = profile.emojiDensity.id
            prefs[Keys.STYLE_GREETING] = profile.greetingStyle.trim()
            prefs[Keys.STYLE_SIGNOFF] = profile.signOffStyle.trim()
            prefs[Keys.STYLE_CATCHPHRASES] = profile.catchphrases.trim()
            prefs[Keys.STYLE_SAMPLES_JSON] = arr.toString()
            prefs[Keys.STYLE_CONFIRM_SEND] = profile.confirmBeforeSending
            prefs[Keys.AUTO_REPLY_ENABLED] = profile.autoReplyEnabled
            prefs[Keys.AUTO_REPLY_ENABLED_AT] = profile.autoReplyEnabledAt
            prefs[Keys.LINK_WHATSAPP] = profile.whatsappEnabled
            prefs[Keys.LINK_INSTAGRAM] = profile.instagramEnabled
            prefs[Keys.LINK_SMS] = profile.smsEnabled
            prefs[Keys.LINK_GMAIL] = profile.gmailEnabled
        }
    }

    suspend fun setAutoReplyEnabled(enabled: Boolean) {
        val now = System.currentTimeMillis()
        context.visitronDataStore.edit { prefs ->
            prefs[Keys.AUTO_REPLY_ENABLED] = enabled
            if (enabled) {
                prefs[Keys.AUTO_REPLY_ENABLED_AT] = now
            }
        }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.visitronDataStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun setAvatarStyle(style: AvatarStyle) {
        context.visitronDataStore.edit { it[Keys.AVATAR_STYLE] = style.id }
    }

    suspend fun setBackdropTheme(theme: BackdropTheme) {
        context.visitronDataStore.edit { it[Keys.BACKDROP_THEME] = theme.id }
    }

    suspend fun setSoundEffectsEnabled(enabled: Boolean) {
        context.visitronDataStore.edit { it[Keys.SOUND_EFFECTS] = enabled }
    }

    suspend fun setContinuousVoiceLoop(enabled: Boolean) {
        context.visitronDataStore.edit { it[Keys.CONTINUOUS_VOICE_LOOP] = enabled }
    }

    suspend fun setFloatingOrbEnabled(enabled: Boolean) {
        context.visitronDataStore.edit { it[Keys.FLOATING_ORB_ENABLED] = enabled }
    }

    suspend fun setPreferredName(name: String) {
        context.visitronDataStore.edit { it[Keys.PREFERRED_NAME] = name.ifBlank { "Boss" } }
    }

    suspend fun setLanguagePreference(lang: LanguagePreference) {
        context.visitronDataStore.edit { it[Keys.LANGUAGE_PREF] = lang.id }
    }

    suspend fun setFavoriteGreetingIndex(index: Int) {
        context.visitronDataStore.edit { it[Keys.FAVORITE_GREETING_INDEX] = index }
    }

    suspend fun setLastGreetingIndex(index: Int) {
        context.visitronDataStore.edit { it[Keys.LAST_GREETING_INDEX] = index }
    }

    suspend fun setVoiceName(name: String) {
        context.visitronDataStore.edit { it[Keys.VOICE_NAME] = name }
    }

    suspend fun setVoiceSpeed(speed: Float) {
        context.visitronDataStore.edit { it[Keys.VOICE_SPEED] = speed.coerceIn(0.6f, 1.5f) }
    }

    suspend fun setVoicePitch(pitch: Float) {
        context.visitronDataStore.edit { it[Keys.VOICE_PITCH] = pitch.coerceIn(0.85f, 1.45f) }
    }

    suspend fun setVoiceBoostGain(gain: Float) {
        context.visitronDataStore.edit { it[Keys.VOICE_BOOST_GAIN] = gain.coerceIn(1.0f, 5.0f) }
    }

    suspend fun setRomanticIntensity(intensity: RomanticIntensity) {
        context.visitronDataStore.edit { it[Keys.ROMANTIC_INTENSITY] = intensity.id }
    }

    suspend fun setMemoryEnabled(enabled: Boolean) {
        context.visitronDataStore.edit { it[Keys.MEMORY_ENABLED] = enabled }
    }

    suspend fun setAutoSaveQuickChats(enabled: Boolean) {
        context.visitronDataStore.edit { it[Keys.AUTO_SAVE_QUICK_CHATS] = enabled }
    }

    suspend fun setDailyRefreshEnabled(enabled: Boolean) {
        context.visitronDataStore.edit { it[Keys.DAILY_REFRESH_ENABLED] = enabled }
    }

    suspend fun setLastDailyRefreshInfo(dateKey: String, summary: String) {
        context.visitronDataStore.edit {
            it[Keys.LAST_DAILY_REFRESH_DATE] = dateKey
            it[Keys.LAST_DAILY_REFRESH_SUMMARY] = summary
        }
    }

    suspend fun setScreenOffListening(enabled: Boolean) {
        context.visitronDataStore.edit { it[Keys.SCREEN_OFF_LISTENING] = enabled }
    }

    suspend fun setPorcupineAccessKey(key: String) {
        context.visitronDataStore.edit { it[Keys.PORCUPINE_ACCESS_KEY] = key.trim() }
    }

    suspend fun resetPersonalization() {
        context.visitronDataStore.edit { prefs ->
            prefs[Keys.PREFERRED_NAME] = "Boss"
            prefs[Keys.FAVORITE_GREETING_INDEX] = -1
            prefs[Keys.ROMANTIC_INTENSITY] = RomanticIntensity.BALANCED.id
            prefs[Keys.LANGUAGE_PREF] = LanguagePreference.HINGLISH.id
        }
    }
}
