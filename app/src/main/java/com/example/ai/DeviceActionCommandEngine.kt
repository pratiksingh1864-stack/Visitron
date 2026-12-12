package com.example.ai

import com.example.voice.HinglishTransliterator

enum class SpotifyAction {
    OPEN_APP,
    PLAY_QUERY,
    PAUSE,
    RESUME,
    NEXT,
    PREVIOUS
}

enum class AccessibilityNavTarget {
    HOME,
    BACK,
    RECENTS,
    NOTIFICATIONS,
    QUICK_SETTINGS,
    SCREENSHOT,
    OPEN_ACCESSIBILITY_SETTINGS
}

enum class QuickDeviceTool {
    TORCH_ON,
    TORCH_OFF,
    WIFI_PANEL,
    BLUETOOTH_PANEL,
    CAMERA,
    CALCULATOR,
    CALENDAR
}

enum class ScreenGestureAction {
    SWIPE_LEFT,
    SWIPE_RIGHT,
    SLIDE_DOWN,
    SLIDE_UP,
    SCROLL_DOWN,
    SCROLL_UP,
    CLOSE_CURRENT_APP
}

enum class SearchAppTarget(val displayName: String, val packageName: String) {
    YOUTUBE("YouTube", "com.google.android.youtube"),
    GOOGLE("Google", "com.google.android.googlequicksearchbox"),
    CHROME("Chrome", "com.android.chrome"),
    PLAY_STORE("Play Store", "com.android.vending")
}

sealed class DeviceActionIntent {
    data class SetAlarm(
        val hour24: Int,
        val minute: Int,
        val label: String,
        val showAlarmsOnly: Boolean = false
    ) : DeviceActionIntent()

    data class SetTimer(
        val durationSeconds: Int,
        val label: String
    ) : DeviceActionIntent()

    data object OpenStopwatch : DeviceActionIntent()

    data class SetReminder(
        val title: String,
        val delaySeconds: Int? = null,
        val scheduledHour24: Int? = null,
        val scheduledMinute: Int? = null
    ) : DeviceActionIntent()

    data class SpotifyCommand(
        val action: SpotifyAction,
        val query: String = ""
    ) : DeviceActionIntent()

    data class AccessibilityNav(
        val target: AccessibilityNavTarget
    ) : DeviceActionIntent()

    data class ScreenGesture(
        val gesture: ScreenGestureAction
    ) : DeviceActionIntent()

    data class SearchInApp(
        val appTarget: SearchAppTarget,
        val query: String
    ) : DeviceActionIntent()

    data class OpenInstalledApp(
        val appName: String,
        val packageHint: String
    ) : DeviceActionIntent()

    data class ShortcutTool(
        val tool: QuickDeviceTool
    ) : DeviceActionIntent()

    data class TypeOnKeyboard(
        val textToType: String,
        val useLastReplyIfBlank: Boolean = true
    ) : DeviceActionIntent()
}

data class DefaultActionCommandSpec(
    val triggerPhrase: String,
    val variations: String,
    val previewReply: String
)

/**
 * Pure Kotlin NLP parser recognizing Hinglish, Hindi (Devanagari), and English
 * device-control, alarm, timer, stopwatch, reminder, Spotify, and accessibility commands
 * across casual, imperative, and polite phrasing variations.
 */
object DeviceActionCommandEngine {

    fun defaultQuickActionPresets(): List<DefaultActionCommandSpec> = listOf(
        DefaultActionCommandSpec(
            triggerPhrase = "Subah 6:30 ka alarm set karo",
            variations = "alarm set kar, alarm laga do, wake me up at 6:30, 6:30 alarm",
            previewReply = "Subah 6:30 AM ka alarm set kar rahi hoon, Boss!"
        ),
        DefaultActionCommandSpec(
            triggerPhrase = "5 minute ka timer lagao",
            variations = "timer set kar, timer set karo, 5 min countdown, timer chalao",
            previewReply = "5 minute ka timer set kar rahi hoon, Boss!"
        ),
        DefaultActionCommandSpec(
            triggerPhrase = "Stopwatch chalu karo",
            variations = "stopwatch start karo, stopwatch kholo, open stopwatch",
            previewReply = "Stopwatch open kar rahi hoon, Boss!"
        ),
        DefaultActionCommandSpec(
            triggerPhrase = "10 minute baad paani peene yaad dila dena",
            variations = "reminder set karo, mujhe yaad dila dena, mujhe bata dena, remind me",
            previewReply = "Zaroor Boss! 10 minute baad aapko yaad dila dungi."
        ),
        DefaultActionCommandSpec(
            triggerPhrase = "Spotify par Hindi romantic gana bajao",
            variations = "spotify se gana bajao, spotify par song chalao, play music on spotify",
            previewReply = "Spotify par romantic gaane chala rahi hoon, Boss!"
        ),
        DefaultActionCommandSpec(
            triggerPhrase = "Spotify next song",
            variations = "agla gana bajao, next song, spotify aage badhao",
            previewReply = "Spotify par agla gaana laga rahi hoon, Boss!"
        ),
        DefaultActionCommandSpec(
            triggerPhrase = "Torch on karo",
            variations = "flashlight jalao, flash on kar, light chalu karo",
            previewReply = "Flashlight on kar rahi hoon, Boss!"
        ),
        DefaultActionCommandSpec(
            triggerPhrase = "Screenshot lo",
            variations = "screen capture karo, screenshot le lo, screenshot khicho",
            previewReply = "Abhi screenshot capture kar rahi hoon, Boss!"
        )
    )

    fun parse(rawInput: String): DeviceActionIntent? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null

        val hinglish = HinglishTransliterator.toHinglish(trimmed)
        val normalized = hinglish.lowercase()
            .replace(Regex("\\b(visitron|hey visitron|please|plz|zara|jara)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (normalized.isBlank()) return null

        // 1. Spotify & Media Commands
        parseSpotify(normalized)?.let { return it }

        // 2. Alarm Commands ("alarm set kar", "alarm set karo", "subah 7 baje ka alarm", etc.)
        parseAlarm(normalized)?.let { return it }

        // 3. Stopwatch Commands
        if (containsAny(normalized, listOf("stopwatch", "stop watch"))) {
            return DeviceActionIntent.OpenStopwatch
        }

        // 4. Timer Commands ("timer set kar", "5 minute ka timer", "countdown")
        parseTimer(normalized)?.let { return it }

        // 5. Reminder / "Mujhe yaad dila dena" / "Mujhe bata dena" Commands
        parseReminder(normalized)?.let { return it }

        // 5.5 Screen Gestures & Close Current App
        parseScreenGesture(normalized)?.let { return it }

        // 5.7 Compound App Launch & Search ("open YouTube and search AI")
        parseSearchAndOpenApp(normalized)?.let { return it }

        // 6. Accessibility System Navigation Commands
        parseAccessibilityNav(normalized)?.let { return it }

        // 7. Cross-app Keyboard Typing Commands ("type karo ...", "ye likh do")
        parseKeyboardType(trimmed, normalized)?.let { return it }

        // 8. Quick Hardware / App Shortcuts
        parseShortcutTool(normalized)?.let { return it }

        return null
    }

    private fun parseSpotify(norm: String): DeviceActionIntent.SpotifyCommand? {
        val mentionsSpotify = norm.contains("spotify") || norm.contains("spotifi")
        val mentionsMusicWord = containsAny(
            norm,
            listOf("gana", "gaana", "song", "music", "track", "playlist", "geet")
        )

        if (mentionsSpotify) {
            if (containsAny(norm, listOf("next", "agla", "aage", "skip", "change song"))) {
                return DeviceActionIntent.SpotifyCommand(SpotifyAction.NEXT)
            }
            if (containsAny(norm, listOf("previous", "pichla", "piche", "back song"))) {
                return DeviceActionIntent.SpotifyCommand(SpotifyAction.PREVIOUS)
            }
            if (containsAny(norm, listOf("pause", "band", "stop", "roko", "ruk"))) {
                return DeviceActionIntent.SpotifyCommand(SpotifyAction.PAUSE)
            }
            if (containsAny(norm, listOf("resume", "continue")) ||
                norm == "spotify play" || norm == "spotify chalu karo"
            ) {
                return DeviceActionIntent.SpotifyCommand(SpotifyAction.RESUME)
            }

            val query = extractSpotifyQuery(norm)
            return if (query.isNotBlank()) {
                DeviceActionIntent.SpotifyCommand(SpotifyAction.PLAY_QUERY, query)
            } else if (containsAny(norm, listOf("kholo", "khol", "open", "launch", "chalu"))) {
                DeviceActionIntent.SpotifyCommand(SpotifyAction.OPEN_APP)
            } else {
                DeviceActionIntent.SpotifyCommand(SpotifyAction.OPEN_APP)
            }
        }

        if (mentionsMusicWord) {
            if (containsAny(norm, listOf("agla gana", "agla gaana", "next song", "next track"))) {
                return DeviceActionIntent.SpotifyCommand(SpotifyAction.NEXT)
            }
            if (containsAny(norm, listOf("pichla gana", "pichla gaana", "previous song"))) {
                return DeviceActionIntent.SpotifyCommand(SpotifyAction.PREVIOUS)
            }
            if (containsAny(norm, listOf("gana band", "gaana band", "gana roko", "gaana roko", "music pause", "song pause", "music band"))) {
                return DeviceActionIntent.SpotifyCommand(SpotifyAction.PAUSE)
            }
            if (containsAny(norm, listOf("bajao", "baja", "chalao", "chala", "play ", "sunao", "lagao"))) {
                val query = extractSpotifyQuery(norm).ifBlank { "Hindi hits" }
                return DeviceActionIntent.SpotifyCommand(SpotifyAction.PLAY_QUERY, query)
            }
        }

        return null
    }

    private fun extractSpotifyQuery(norm: String): String {
        val stripped = norm
            .replace(Regex("\\b(spotify|spotifi)\\b"), " ")
            .replace(
                Regex("\\b(par|pe|per|mein|me|se|on|from|in|ka|ki|ke|ek|koi|kholo|khol|open|launch|bajao|baja|bajaao|chalao|chala|lagao|laga|sunao|suna|play|karo|kar|do|de)\\b"),
                " "
            )
            .replace(Regex("\\b(gana|gaana|song|songs|music|track)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return stripped
    }

    private fun parseAlarm(norm: String): DeviceActionIntent.SetAlarm? {
        val isAlarmCommand = norm.contains("alarm") ||
            (norm.contains("utha dena") || norm.contains("jaga dena") || norm.contains("wake me up"))

        if (!isAlarmCommand) return null

        if (containsAny(norm, listOf("dikhao", "show alarm", "list alarm", "all alarm", "alarm check"))) {
            return DeviceActionIntent.SetAlarm(hour24 = -1, minute = -1, label = "", showAlarmsOnly = true)
        }

        val parsedTime = extractTimeOfDay(norm)
        val label = extractAlarmLabel(norm)
        return DeviceActionIntent.SetAlarm(
            hour24 = parsedTime?.first ?: -1,
            minute = parsedTime?.second ?: -1,
            label = label.ifBlank { "Visitron Alarm" },
            showAlarmsOnly = false
        )
    }

    private fun extractAlarmLabel(norm: String): String {
        val match = Regex("(?:for|ka|ke liye)\\s+([a-z0-9\\s]{3,32})$").find(norm)
        val candidate = match?.groupValues?.getOrNull(1).orEmpty()
            .replace(Regex("\\b(alarm|set|karo|kar|laga|lagao|do|subah|shaam|raat|am|pm|baje)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (candidate.length >= 3) candidate.replaceFirstChar { it.uppercase() } else ""
    }

    private fun parseTimer(norm: String): DeviceActionIntent.SetTimer? {
        val hasTimerKeyword = containsAny(norm, listOf("timer", "countdown", "count down"))
        if (!hasTimerKeyword) return null

        val seconds = extractDurationSeconds(norm) ?: 0
        return DeviceActionIntent.SetTimer(
            durationSeconds = seconds,
            label = "Visitron Timer"
        )
    }

    private fun parseReminder(norm: String): DeviceActionIntent.SetReminder? {
        // Avoid colliding with factual "time batao" / "date batao" / "kya haal batao"
        val triggers = listOf(
            "reminder", "remind me", "remind ", "yaad dila dena", "yaad dilana",
            "yaad dila do", "yaad dila", "mujhe bata dena", "bata dena", "yaad rakhna"
        )
        if (!containsAny(norm, triggers)) return null
        if (norm.startsWith("remember ") || norm.contains("yaad rakhna ")) {
            // Check if it's purely a note vs. timed reminder; if it has time/delay/bata dena/reminder, handle here
            val hasScheduleHint = extractDurationSeconds(norm) != null ||
                extractTimeOfDay(norm) != null ||
                containsAny(norm, listOf("reminder", "yaad dila", "bata dena", "remind", "kal", "aaj"))
            if (!hasScheduleHint && norm.contains("yaad rakhna ")) return null
        }

        val delaySeconds = extractDurationSeconds(norm)
        val timeOfDay = if (delaySeconds == null) extractTimeOfDay(norm) else null
        val cleanedTask = cleanReminderTitle(norm)

        return DeviceActionIntent.SetReminder(
            title = cleanedTask.ifBlank { "Visitron Reminder" },
            delaySeconds = delaySeconds,
            scheduledHour24 = timeOfDay?.first,
            scheduledMinute = timeOfDay?.second
        )
    }

    private fun cleanReminderTitle(norm: String): String {
        var text = norm
        // Strip leading duration phrases like "10 minute baad", "5 min me"
        text = text.replace(
            Regex("\\b\\d+\\s*(?:hours?|hrs?|ghanta|ghante|minutes?|mins?|min|seconds?|secs?|sec)\\s*(?:baad|bad|me|mein|ka|ki|ke|from now|later)?\\b"),
            " "
        )
        // Strip time expressions like "6:30 baje", "subah 7 am"
        text = text.replace(
            Regex("\\b(?:subah|shaam|sham|dopahar|raat|rat|kal|aaj)?\\s*\\d{1,2}(?::\\d{2})?\\s*(?:am|pm|baje)?\\b"),
            " "
        )
        text = text.replace(
            Regex("\\b(mujhe|mujhko|yaad|dila|dilana|dena|bata|reminder|remind|me|to|that|ki|set|karo|kar|lagao|laga|do|rakhna|ka|ke)\\b"),
            " "
        )
        return text.replace(Regex("\\s+"), " ").trim()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }

    private fun parseScreenGesture(norm: String): DeviceActionIntent.ScreenGesture? {
        return when {
            containsAny(
                norm,
                listOf(
                    "close application", "close the application", "close app", "close current app",
                    "close this app", "application close", "current app close", "app band karo",
                    "ye app band", "yeh app band", "application band", "app hatao", "app close karo",
                    "dismiss app", "exit application", "exit app"
                )
            ) -> DeviceActionIntent.ScreenGesture(ScreenGestureAction.CLOSE_CURRENT_APP)

            containsAny(
                norm,
                listOf("swipe left", "left swipe", "slide left", "left slide", "baye swipe", "bayi swipe")
            ) -> DeviceActionIntent.ScreenGesture(ScreenGestureAction.SWIPE_LEFT)

            containsAny(
                norm,
                listOf("swipe right", "right swipe", "slide right", "right slide", "daye swipe", "dayi swipe")
            ) -> DeviceActionIntent.ScreenGesture(ScreenGestureAction.SWIPE_RIGHT)

            containsAny(
                norm,
                listOf(
                    "scroll down", "niche scroll", "neeche scroll",
                    "next reel", "next short", "next video", "agla reel", "agla video"
                )
            ) -> DeviceActionIntent.ScreenGesture(ScreenGestureAction.SCROLL_DOWN)

            containsAny(
                norm,
                listOf(
                    "scroll up", "upar scroll", "oopar scroll",
                    "previous reel", "previous video", "pichla reel", "pichla video"
                )
            ) -> DeviceActionIntent.ScreenGesture(ScreenGestureAction.SCROLL_UP)

            containsAny(
                norm,
                listOf("slide down", "swipe down", "niche slide", "neeche slide", "niche swipe", "neeche swipe")
            ) -> DeviceActionIntent.ScreenGesture(ScreenGestureAction.SLIDE_DOWN)

            containsAny(
                norm,
                listOf("slide up", "swipe up", "upar slide", "oopar slide", "upar swipe", "oopar swipe")
            ) -> DeviceActionIntent.ScreenGesture(ScreenGestureAction.SLIDE_UP)

            else -> null
        }
    }

    private fun parseSearchAndOpenApp(norm: String): DeviceActionIntent? {
        val target = when {
            containsAny(norm, listOf("youtube", "you tube", "yt par", "yt pe")) -> SearchAppTarget.YOUTUBE
            containsAny(norm, listOf("chrome", "browser")) -> SearchAppTarget.CHROME
            containsAny(norm, listOf("play store", "playstore")) -> SearchAppTarget.PLAY_STORE
            containsAny(norm, listOf("google search", "google par", "google pe", "open google", "google kholo")) ->
                SearchAppTarget.GOOGLE
            else -> null
        }

        if (target != null) {
            val query = extractAppSearchQuery(norm)
            val isExplicitSearch = containsAny(
                norm,
                listOf("search", "dhundo", "dhundho", "khojo", "find", "chalao", "dikhao", "play ", "dekho", "watch")
            )
            return if (query.isNotBlank() && (isExplicitSearch || norm.contains(" and "))) {
                DeviceActionIntent.SearchInApp(target, query)
            } else {
                DeviceActionIntent.OpenInstalledApp(target.displayName, target.packageName)
            }
        }

        // Generic "open <app>" for common phone apps
        val openAppMatch = Regex("^(?:open|launch|kholo|khol|chalu karo)\\s+([a-z0-9\\s]{2,24})$").find(norm)
        val appPhrase = openAppMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
        if (appPhrase.isNotBlank()) {
            return when {
                appPhrase.contains("youtube") -> DeviceActionIntent.OpenInstalledApp("YouTube", SearchAppTarget.YOUTUBE.packageName)
                appPhrase.contains("chrome") -> DeviceActionIntent.OpenInstalledApp("Chrome", SearchAppTarget.CHROME.packageName)
                appPhrase.contains("google") -> DeviceActionIntent.OpenInstalledApp("Google", SearchAppTarget.GOOGLE.packageName)
                appPhrase.contains("play store") || appPhrase.contains("playstore") ->
                    DeviceActionIntent.OpenInstalledApp("Play Store", SearchAppTarget.PLAY_STORE.packageName)
                else -> null
            }
        }

        return null
    }

    private fun extractAppSearchQuery(norm: String): String {
        val afterSearchVerb = Regex("(?:search|dhundo|dhundho|khojo|find|dekho|watch)\\s+(?:for\\s+)?(.+)$")
            .find(norm)
            ?.groupValues
            ?.getOrNull(1)
            ?.replace(Regex("\\b(on youtube|in youtube|youtube par|youtube pe|on google|in google|google par|google pe|on chrome|on play store|karo|kar|do|please)\\b"), " ")
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
        if (!afterSearchVerb.isNullOrBlank()) return afterSearchVerb

        return norm
            .replace(Regex("\\b(open|launch|kholo|khol|chalu|and|aur|par|pe|per|mein|me|on|in|for|youtube|you tube|yt|google|chrome|browser|play store|playstore|search|chalao|dikhao|karo|kar|do)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun parseAccessibilityNav(norm: String): DeviceActionIntent.AccessibilityNav? {
        return when {
            containsAny(norm, listOf("accessibility setting", "accessibility on", "accessibility kholo", "accessibility open")) ->
                DeviceActionIntent.AccessibilityNav(AccessibilityNavTarget.OPEN_ACCESSIBILITY_SETTINGS)
            containsAny(norm, listOf("screenshot", "screen shot", "screen capture")) ->
                DeviceActionIntent.AccessibilityNav(AccessibilityNavTarget.SCREENSHOT)
            containsAny(norm, listOf("notification bar", "notifications kholo", "notification kholo", "show notification", "notification shade", "pull notification")) ->
                DeviceActionIntent.AccessibilityNav(AccessibilityNavTarget.NOTIFICATIONS)
            containsAny(norm, listOf("quick setting", "control panel kholo", "control center")) ->
                DeviceActionIntent.AccessibilityNav(AccessibilityNavTarget.QUICK_SETTINGS)
            containsAny(norm, listOf("recent apps", "recents kholo", "recent dikhao", "app switcher")) ->
                DeviceActionIntent.AccessibilityNav(AccessibilityNavTarget.RECENTS)
            containsAny(norm, listOf("home screen par jao", "go to home screen", "home button dabao", "go home", "home screen jao")) ->
                DeviceActionIntent.AccessibilityNav(AccessibilityNavTarget.HOME)
            containsAny(norm, listOf("back jao", "piche jao", "go back", "back button")) ->
                DeviceActionIntent.AccessibilityNav(AccessibilityNavTarget.BACK)
            else -> null
        }
    }

    private fun parseShortcutTool(norm: String): DeviceActionIntent.ShortcutTool? {
        return when {
            containsAny(norm, listOf("torch off", "torch band", "flashlight off", "flashlight band", "flash off", "light band")) ->
                DeviceActionIntent.ShortcutTool(QuickDeviceTool.TORCH_OFF)
            containsAny(norm, listOf("torch on", "torch jalao", "torch chalu", "flashlight on", "flashlight jalao", "flash on")) ->
                DeviceActionIntent.ShortcutTool(QuickDeviceTool.TORCH_ON)
            containsAny(norm, listOf("wifi panel", "wifi kholo", "wifi setting", "wi fi setting")) ->
                DeviceActionIntent.ShortcutTool(QuickDeviceTool.WIFI_PANEL)
            containsAny(norm, listOf("bluetooth kholo", "bluetooth setting", "bluetooth on")) ->
                DeviceActionIntent.ShortcutTool(QuickDeviceTool.BLUETOOTH_PANEL)
            containsAny(norm, listOf("camera kholo", "open camera", "selfie camera")) ->
                DeviceActionIntent.ShortcutTool(QuickDeviceTool.CAMERA)
            containsAny(norm, listOf("calculator kholo", "open calculator")) ->
                DeviceActionIntent.ShortcutTool(QuickDeviceTool.CALCULATOR)
            containsAny(norm, listOf("calendar kholo", "open calendar")) ->
                DeviceActionIntent.ShortcutTool(QuickDeviceTool.CALENDAR)
            else -> null
        }
    }

    private fun parseKeyboardType(rawInput: String, norm: String): DeviceActionIntent.TypeOnKeyboard? {
        val looksLikeKeyboardCmd = containsAny(
            norm,
            listOf(
                "type karo", "type kar do", "type kar", "type this",
                "keyboard se type", "keyboard open", "keyboard settings",
                "dusre app me likh", "dusre app me type", "ye type kar", "ye likh do",
                "last reply type"
            )
        )
        if (!looksLikeKeyboardCmd) return null

        val extracted = rawInput
            .replace(Regex("(?i)\\b(visitron|hey visitron|please|plz|zara|jara)\\b"), " ")
            .replace(
                Regex("(?i)\\b(keyboard se|dusre app me|dusre app mein|ye|yeh|last reply|type kar do|type karo|type kar|type this|likh do|type)\\b[:\\-]?"),
                " "
            )
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('"', '\'')

        return DeviceActionIntent.TypeOnKeyboard(
            textToType = extracted,
            useLastReplyIfBlank = extracted.isBlank()
        )
    }

    internal fun extractTimeOfDay(norm: String): Pair<Int, Int>? {
        val isPmHint = containsAny(norm, listOf("pm", "shaam", "sham", "dopahar", "raat", "rat", "evening", "night", "afternoon"))
        val isAmHint = containsAny(norm, listOf("am", "subah", "morning", "svere"))

        // Pattern A: "6:30", "6.30", "07:15 pm", "18:45"
        val colonMatch = Regex("\\b(\\d{1,2})[:.](\\d{2})\\s*(am|pm)?\\b").find(norm)
        if (colonMatch != null) {
            val rawH = colonMatch.groupValues[1].toIntOrNull() ?: return null
            if (rawH in 0..23) {
                val min = colonMatch.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
                val suffix = colonMatch.groupValues[3]
                val hour24 = adjustHour24(rawH, suffix == "pm" || (suffix.isBlank() && isPmHint), suffix == "am" || (suffix.isBlank() && isAmHint))
                return hour24 to min
            }
        }

        // Pattern B: "7 bajkar 15 minute" or space-separated STT "6 30 baje"
        val bajkarMatch = Regex("\\b(\\d{1,2})\\s*bajkar\\s*(\\d{1,2})").find(norm)
        if (bajkarMatch != null) {
            val rawH = bajkarMatch.groupValues[1].toIntOrNull() ?: return null
            if (rawH in 0..23) {
                val min = bajkarMatch.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
                return adjustHour24(rawH, isPmHint, isAmHint) to min
            }
        }

        val spaceTimeMatch = Regex("\\b(\\d{1,2})\\s+([0-5]\\d)\\s*(am|pm|baje)\\b").find(norm)
        if (spaceTimeMatch != null) {
            val rawH = spaceTimeMatch.groupValues[1].toIntOrNull() ?: return null
            if (rawH in 0..23) {
                val min = spaceTimeMatch.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
                val suffix = spaceTimeMatch.groupValues[3]
                return adjustHour24(rawH, suffix == "pm" || (suffix == "baje" && isPmHint), suffix == "am" || (suffix == "baje" && isAmHint)) to min
            }
        }

        // Pattern C: "6 baje", "7 am", "9 pm", "at 8"
        val hourOnlyMatch = Regex("(?:\\b(\\d{1,2})\\s*(?:am|pm|baje|o clock|oclock)\\b|\\bat\\s+(\\d{1,2})\\b)").find(norm)
        if (hourOnlyMatch != null) {
            val rawH = (hourOnlyMatch.groupValues[1].ifBlank { hourOnlyMatch.groupValues[2] }).toIntOrNull() ?: return null
            if (rawH !in 0..23) return null
            val fullToken = hourOnlyMatch.value
            val hour24 = adjustHour24(
                rawH,
                fullToken.contains("pm") || (!fullToken.contains("am") && isPmHint),
                fullToken.contains("am") || (!fullToken.contains("pm") && isAmHint)
            )
            return hour24 to 0
        }

        return null
    }

    private fun adjustHour24(rawHour: Int, pmHint: Boolean, amHint: Boolean): Int {
        val h = rawHour.coerceIn(0, 23)
        return when {
            pmHint && h in 1..11 -> h + 12
            amHint && h == 12 -> 0
            else -> h
        }
    }

    internal fun extractDurationSeconds(norm: String): Int? {
        var totalSeconds = 0
        var matched = false

        Regex("(\\d+)\\s*(?:hours?|hrs?|hr|ghanta|ghante)\\b").findAll(norm).forEach { m ->
            val v = m.groupValues[1].toIntOrNull() ?: 0
            totalSeconds += v * 3600
            matched = true
        }
        Regex("(\\d+)\\s*(?:minutes?|mins?|min|mint)\\b").findAll(norm).forEach { m ->
            val v = m.groupValues[1].toIntOrNull() ?: 0
            totalSeconds += v * 60
            matched = true
        }
        Regex("(\\d+)\\s*(?:seconds?|secs?|sec|sekand)\\b").findAll(norm).forEach { m ->
            val v = m.groupValues[1].toIntOrNull() ?: 0
            totalSeconds += v
            matched = true
        }

        return if (matched && totalSeconds > 0) totalSeconds else null
    }

    private fun containsAny(text: String, keywords: List<String>): Boolean {
        return keywords.any { text.contains(it) }
    }
}
