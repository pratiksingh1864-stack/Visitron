package com.example.service

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import com.example.ai.AccessibilityNavTarget
import com.example.ai.DeviceActionIntent
import com.example.ai.QuickDeviceTool
import com.example.ai.ScreenGestureAction
import com.example.ai.SearchAppTarget
import com.example.ai.SpotifyAction
import com.example.model.VisitronSettings

data class ScheduledLocalReminder(
    val title: String,
    val delayMillis: Long,
    val isTimerCountdown: Boolean = false
)

data class DeviceActionOutcome(
    val replyText: String,
    val localReminderToSchedule: ScheduledLocalReminder? = null,
    val spotifyLinked: Boolean? = null
)

object DeviceActionExecutor {

    private const val SPOTIFY_PACKAGE = "com.spotify.music"

    fun isSpotifyInstalled(context: Context): Boolean {
        return try {
            context.packageManager.getPackageInfo(SPOTIFY_PACKAGE, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openAccessibilitySettings(context: Context): Boolean {
        return launchActivitySafely(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun execute(
        context: Context,
        intentAction: DeviceActionIntent,
        settings: VisitronSettings,
        fallbackDraftText: String = ""
    ): DeviceActionOutcome {
        val name = settings.preferredName.ifBlank { "Boss" }
        return when (intentAction) {
            is DeviceActionIntent.SetAlarm -> handleSetAlarm(context, intentAction, name)
            is DeviceActionIntent.SetTimer -> handleSetTimer(context, intentAction, name)
            DeviceActionIntent.OpenStopwatch -> handleStopwatch(context, name)
            is DeviceActionIntent.SetReminder -> handleSetReminder(context, intentAction, name)
            is DeviceActionIntent.SpotifyCommand -> handleSpotify(context, intentAction, name)
            is DeviceActionIntent.AccessibilityNav -> handleAccessibilityNav(context, intentAction, name)
            is DeviceActionIntent.ScreenGesture -> handleScreenGesture(context, intentAction.gesture, name)
            is DeviceActionIntent.SearchInApp -> handleSearchInApp(context, intentAction, name)
            is DeviceActionIntent.OpenInstalledApp -> handleOpenInstalledApp(context, intentAction, name)
            is DeviceActionIntent.ShortcutTool -> handleShortcutTool(context, intentAction.tool, name)
            is DeviceActionIntent.TypeOnKeyboard -> handleTypeOnKeyboard(context, intentAction, name, fallbackDraftText)
        }
    }

    private fun handleSetAlarm(
        context: Context,
        cmd: DeviceActionIntent.SetAlarm,
        name: String
    ): DeviceActionOutcome {
        if (cmd.showAlarmsOnly) {
            val launched = launchActivitySafely(context, Intent(AlarmClock.ACTION_SHOW_ALARMS))
            return DeviceActionOutcome(
                replyText = if (launched) {
                    "Ji $name, aapke saare alarms open kar diye hain!"
                } else {
                    "Sorry $name, is device par Clock app open nahi ho paya."
                }
            )
        }

        val hasExplicitTime = cmd.hour24 in 0..23 && cmd.minute in 0..59
        val alarmIntent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            if (hasExplicitTime) {
                putExtra(AlarmClock.EXTRA_HOUR, cmd.hour24)
                putExtra(AlarmClock.EXTRA_MINUTES, cmd.minute)
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            } else {
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            }
            putExtra(AlarmClock.EXTRA_MESSAGE, cmd.label)
        }

        val launched = launchActivitySafely(context, alarmIntent)
        val formattedTime = if (hasExplicitTime) formatTime12(cmd.hour24, cmd.minute) else null
        return if (launched) {
            DeviceActionOutcome(
                replyText = if (formattedTime != null) {
                    "Ji $name ❤️ $formattedTime ka alarm set kar diya hai (${cmd.label})!"
                } else {
                    "Ji $name, Clock ka alarm setup khol diya hai — time confirm kar dijiye!"
                }
            )
        } else {
            DeviceActionOutcome(
                replyText = "$name, device par compatible Clock app nahi mila — aap settings se Clock enable kar sakte hain."
            )
        }
    }

    private fun handleSetTimer(
        context: Context,
        cmd: DeviceActionIntent.SetTimer,
        name: String
    ): DeviceActionOutcome {
        val timerIntent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            if (cmd.durationSeconds > 0) {
                putExtra(AlarmClock.EXTRA_LENGTH, cmd.durationSeconds)
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            } else {
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            }
            putExtra(AlarmClock.EXTRA_MESSAGE, cmd.label)
        }
        val launched = launchActivitySafely(context, timerIntent)
        val localSchedule = if (cmd.durationSeconds in 1..7200) {
            ScheduledLocalReminder(
                title = "${formatDurationText(cmd.durationSeconds)} timer complete!",
                delayMillis = cmd.durationSeconds * 1000L,
                isTimerCountdown = true
            )
        } else null

        val durationLabel = if (cmd.durationSeconds > 0) formatDurationText(cmd.durationSeconds) else ""
        val reply = when {
            launched && durationLabel.isNotBlank() ->
                "Done $name! $durationLabel ka timer chalu kar diya hai, main bhi yaad dila dungi!"
            launched ->
                "Ji $name, timer screen open kar di hai!"
            localSchedule != null ->
                "Clock app nahi mila, par maine $name ke liye $durationLabel ka in-app timer laga diya hai!"
            else ->
                "$name, device par Clock timer app available nahi mila."
        }
        return DeviceActionOutcome(replyText = reply, localReminderToSchedule = localSchedule)
    }

    private fun handleStopwatch(context: Context, name: String): DeviceActionOutcome {
        val showTimersIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(AlarmClock.ACTION_SHOW_TIMERS)
        } else {
            Intent(AlarmClock.ACTION_SET_TIMER)
        }
        val launched = launchActivitySafely(context, showTimersIntent) ||
            launchActivitySafely(context, Intent(AlarmClock.ACTION_SHOW_ALARMS))

        return DeviceActionOutcome(
            replyText = if (launched) {
                "Ji $name, Clock stopwatch aur timers open kar diye hain!"
            } else {
                "Sorry $name, is phone par Clock app nahi mil paya."
            }
        )
    }

    private fun handleSetReminder(
        context: Context,
        cmd: DeviceActionIntent.SetReminder,
        name: String
    ): DeviceActionOutcome {
        if (cmd.delaySeconds != null && cmd.delaySeconds > 0) {
            val pretty = formatDurationText(cmd.delaySeconds)
            return DeviceActionOutcome(
                replyText = "Zaroor $name ❤️ $pretty baad main aapko yaad dila dungi: \"${cmd.title}\".",
                localReminderToSchedule = ScheduledLocalReminder(
                    title = cmd.title,
                    delayMillis = cmd.delaySeconds * 1000L,
                    isTimerCountdown = false
                )
            )
        }

        val calIntent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, cmd.title)
            putExtra(CalendarContract.Events.DESCRIPTION, "Added via VISITRON Voice Assistant")
        }
        val calOpened = launchActivitySafely(context, calIntent)
        val timeHint = if (cmd.scheduledHour24 != null && cmd.scheduledMinute != null) {
            " (${formatTime12(cmd.scheduledHour24, cmd.scheduledMinute)})"
        } else ""

        return DeviceActionOutcome(
            replyText = if (calOpened) {
                "Ji $name, \"${cmd.title}\"$timeHint ke liye reminder open kar diya hai aur memory me bhi save kar rahi hoon!"
            } else {
                "Maine \"${cmd.title}\"$timeHint aapke reminders aur memory me save kar liya hai, $name!"
            }
        )
    }

    private fun handleSpotify(
        context: Context,
        cmd: DeviceActionIntent.SpotifyCommand,
        name: String
    ): DeviceActionOutcome {
        val installed = isSpotifyInstalled(context)
        return when (cmd.action) {
            SpotifyAction.OPEN_APP -> {
                val launch = context.packageManager.getLaunchIntentForPackage(SPOTIFY_PACKAGE)
                val opened = (launch != null && launchActivitySafely(context, launch)) ||
                    launchActivitySafely(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://open.spotify.com")))
                DeviceActionOutcome(
                    replyText = if (opened && installed) {
                        "Ji $name, Spotify open kar diya hai! Kaunsa gaana bajau?"
                    } else if (opened) {
                        "$name, Spotify app install nahi hai isliye Spotify Web Player open kiya hai!"
                    } else {
                        "Sorry $name, Spotify launch nahi ho paya."
                    },
                    spotifyLinked = installed
                )
            }

            SpotifyAction.PLAY_QUERY -> {
                val query = cmd.query.ifBlank { "Trending Hindi Hits" }
                val searchIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                    setPackage(SPOTIFY_PACKAGE)
                    putExtra(SearchManager.QUERY, query)
                    putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                }
                val deepLinkIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("spotify:search:${Uri.encode(query)}")
                ).apply {
                    setPackage(SPOTIFY_PACKAGE)
                }
                val webFallback = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://open.spotify.com/search/${Uri.encode(query)}")
                )

                val appPlayed = installed &&
                    (launchActivitySafely(context, searchIntent) || launchActivitySafely(context, deepLinkIntent))
                val reply = when {
                    appPlayed -> "Ji $name ❤️ Spotify par \"$query\" chala rahi hoon!"
                    launchActivitySafely(context, webFallback) ->
                        "$name, device par Spotify app nahi mila, isliye browser me Spotify par \"$query\" open kiya hai!"
                    else -> "Sorry $name, Spotify link open nahi ho paya."
                }
                DeviceActionOutcome(replyText = reply, spotifyLinked = installed)
            }

            SpotifyAction.PAUSE -> {
                sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PAUSE)
                DeviceActionOutcome(replyText = "Ji $name, Spotify playback pause kar diya hai.", spotifyLinked = installed)
            }

            SpotifyAction.RESUME -> {
                sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY)
                DeviceActionOutcome(replyText = "Ji $name, Spotify music resume kar diya hai!", spotifyLinked = installed)
            }

            SpotifyAction.NEXT -> {
                sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
                DeviceActionOutcome(replyText = "Next song laga diya hai $name!", spotifyLinked = installed)
            }

            SpotifyAction.PREVIOUS -> {
                sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                DeviceActionOutcome(replyText = "Pichla gaana wapas laga diya hai $name!", spotifyLinked = installed)
            }
        }
    }

    private fun handleAccessibilityNav(
        context: Context,
        cmd: DeviceActionIntent.AccessibilityNav,
        name: String
    ): DeviceActionOutcome {
        if (cmd.target == AccessibilityNavTarget.OPEN_ACCESSIBILITY_SETTINGS) {
            val opened = openAccessibilitySettings(context)
            return DeviceActionOutcome(
                replyText = if (opened) {
                    "Ji $name, Android Accessibility Settings open kar di hai. 'VISITRON Voice & Quick Navigation' on kar dijiye!"
                } else {
                    "Sorry $name, Accessibility Settings open nahi ho payi."
                }
            )
        }

        val performed = VisitronAccessibilityService.performNavAction(cmd.target)
        if (performed) {
            val actionLabel = when (cmd.target) {
                AccessibilityNavTarget.HOME -> "Home screen par aa gayi hoon"
                AccessibilityNavTarget.BACK -> "Back kar diya hai"
                AccessibilityNavTarget.RECENTS -> "Recent apps khol diye hain"
                AccessibilityNavTarget.NOTIFICATIONS -> "Notification panel khol diya hai"
                AccessibilityNavTarget.QUICK_SETTINGS -> "Quick settings khol diya hai"
                AccessibilityNavTarget.SCREENSHOT -> "Screenshot le liya hai"
                AccessibilityNavTarget.OPEN_ACCESSIBILITY_SETTINGS -> "Accessibility Settings khol di hai"
            }
            return DeviceActionOutcome(replyText = "Done $name! $actionLabel.")
        }

        openAccessibilitySettings(context)
        return DeviceActionOutcome(
            replyText = "$name, ye system action chalane ke liye Accessibility access chahiye. Maine Settings khol di hai — wahan se VISITRON ko enable kar dijiye!"
        )
    }

    private fun handleScreenGesture(
        context: Context,
        gesture: ScreenGestureAction,
        name: String
    ): DeviceActionOutcome {
        val dispatched = VisitronAccessibilityService.performGestureAction(gesture)
        if (dispatched) {
            val reply = when (gesture) {
                ScreenGestureAction.SWIPE_LEFT -> "Done $name, left swipe kar diya!"
                ScreenGestureAction.SWIPE_RIGHT -> "Done $name, right swipe kar diya!"
                ScreenGestureAction.SLIDE_DOWN -> "Done $name, screen slide down kar diya!"
                ScreenGestureAction.SLIDE_UP -> "Done $name, screen slide up kar diya!"
                ScreenGestureAction.SCROLL_DOWN -> "Done $name, neeche scroll kar diya!"
                ScreenGestureAction.SCROLL_UP -> "Done $name, upar scroll kar diya!"
                ScreenGestureAction.CLOSE_CURRENT_APP -> "Done $name, Recents me swipe up karke application close kar rahi hoon!"
            }
            return DeviceActionOutcome(replyText = reply)
        }

        openAccessibilitySettings(context)
        return DeviceActionOutcome(
            replyText = "$name, screen gestures aur Recents se app close karne ke liye 'VISITRON Voice & Quick Navigation' Accessibility ON kar dijiye — maine Settings khol di hai!"
        )
    }

    private fun handleSearchInApp(
        context: Context,
        cmd: DeviceActionIntent.SearchInApp,
        name: String
    ): DeviceActionOutcome {
        val query = cmd.query.trim()
        val encoded = Uri.encode(query)
        val ok = when (cmd.appTarget) {
            SearchAppTarget.YOUTUBE -> {
                val ytSearchIntent = Intent(Intent.ACTION_SEARCH).apply {
                    setPackage(SearchAppTarget.YOUTUBE.packageName)
                    putExtra(SearchManager.QUERY, query)
                }
                val ytResultsAppIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.youtube.com/results?search_query=$encoded")
                ).apply {
                    setPackage(SearchAppTarget.YOUTUBE.packageName)
                }
                val ytWebIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.youtube.com/results?search_query=$encoded")
                )
                launchActivitySafely(context, ytSearchIntent) ||
                    launchActivitySafely(context, ytResultsAppIntent) ||
                    launchActivitySafely(context, ytWebIntent)
            }
            SearchAppTarget.CHROME -> {
                val chromeIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/search?q=$encoded")
                ).apply {
                    setPackage(SearchAppTarget.CHROME.packageName)
                }
                val fallbackWeb = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/search?q=$encoded")
                )
                launchActivitySafely(context, chromeIntent) || launchActivitySafely(context, fallbackWeb)
            }
            SearchAppTarget.GOOGLE -> {
                val webSearch = Intent(Intent.ACTION_WEB_SEARCH).apply {
                    putExtra(SearchManager.QUERY, query)
                }
                val fallbackWeb = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/search?q=$encoded")
                )
                launchActivitySafely(context, webSearch) || launchActivitySafely(context, fallbackWeb)
            }
            SearchAppTarget.PLAY_STORE -> {
                val storeIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("market://search?q=$encoded&c=apps")
                )
                val webFallback = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/search?q=$encoded&c=apps")
                )
                launchActivitySafely(context, storeIntent) || launchActivitySafely(context, webFallback)
            }
        }

        return DeviceActionOutcome(
            replyText = if (ok) {
                "Ji $name ❤️ ${cmd.appTarget.displayName} par \"$query\" search kar diya hai!"
            } else {
                "Sorry $name, ${cmd.appTarget.displayName} open nahi ho paya."
            }
        )
    }

    private fun handleOpenInstalledApp(
        context: Context,
        cmd: DeviceActionIntent.OpenInstalledApp,
        name: String
    ): DeviceActionOutcome {
        val pkgIntent = if (cmd.packageHint.isNotBlank()) {
            context.packageManager.getLaunchIntentForPackage(cmd.packageHint)
        } else null

        val launched = (pkgIntent != null && launchActivitySafely(context, pkgIntent)) ||
            when (cmd.packageHint) {
                SearchAppTarget.YOUTUBE.packageName ->
                    launchActivitySafely(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com")))
                SearchAppTarget.GOOGLE.packageName, SearchAppTarget.CHROME.packageName ->
                    launchActivitySafely(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")))
                SearchAppTarget.PLAY_STORE.packageName ->
                    launchActivitySafely(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store")))
                else -> false
            }

        return DeviceActionOutcome(
            replyText = if (launched) {
                "Ji $name, ${cmd.appName} open kar diya hai!"
            } else {
                "Sorry $name, device par ${cmd.appName} launch nahi ho paya."
            }
        )
    }

    private fun handleTypeOnKeyboard(
        context: Context,
        cmd: DeviceActionIntent.TypeOnKeyboard,
        name: String,
        fallbackDraftText: String
    ): DeviceActionOutcome {
        val targetText = cmd.textToType.ifBlank {
            if (cmd.useLastReplyIfBlank) fallbackDraftText.trim() else ""
        }
        if (targetText.isBlank()) {
            val keyboardEnabled = VisitronKeyboardBus.isKeyboardEnabled(context)
            if (!keyboardEnabled) {
                VisitronKeyboardBus.openInputMethodSettings(context)
                return DeviceActionOutcome(
                    replyText = "$name, dusre app me type karne ke liye Settings me 'Visitron AI Keyboard' ON kar dijiye — maine Keyboard Settings khol di hai!"
                )
            }
            return DeviceActionOutcome(
                replyText = "$name, bataiye kya type karna hai? Jaise bolein: 'type karo main 5 minute me aa raha hoon'."
            )
        }

        val result = VisitronKeyboardBus.typeOrCopyText(context, targetText)
        val keyboardEnabled = VisitronKeyboardBus.isKeyboardEnabled(context)
        val reply = when {
            result.typedDirectly ->
                "Done $name ❤️ Visitron AI Keyboard se type kar diya hai: \"${result.text.take(60)}\""
            keyboardEnabled ->
                "Ji $name! Text ready hai aur copy kar diya hai — kisi bhi app ke box me Visitron Keyboard par 'Type Draft' dabate hi likh jayega."
            else ->
                "$name, maine text copy karke Visitron Keyboard queue me save kar diya hai! Settings -> Wake se 'Visitron AI Keyboard' ON karke kisi bhi app me 1-tap type kar sakte hain."
        }
        return DeviceActionOutcome(replyText = reply)
    }

    private fun handleShortcutTool(
        context: Context,
        tool: QuickDeviceTool,
        name: String
    ): DeviceActionOutcome {
        return when (tool) {
            QuickDeviceTool.TORCH_ON, QuickDeviceTool.TORCH_OFF -> {
                val turnOn = tool == QuickDeviceTool.TORCH_ON
                val toggled = toggleFlashlight(context, turnOn)
                DeviceActionOutcome(
                    replyText = if (toggled) {
                        "Ji $name, flashlight ${if (turnOn) "on" else "off"} kar di hai!"
                    } else {
                        "Sorry $name, is device par camera flashlight toggle nahi ho paya."
                    }
                )
            }
            QuickDeviceTool.WIFI_PANEL -> {
                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(Settings.Panel.ACTION_WIFI)
                } else {
                    Intent(Settings.ACTION_WIFI_SETTINGS)
                }
                val ok = launchActivitySafely(context, intent)
                DeviceActionOutcome(
                    replyText = if (ok) "Ji $name, Wi-Fi controls open kar diye hain!" else "Wi-Fi settings open nahi ho payi."
                )
            }
            QuickDeviceTool.BLUETOOTH_PANEL -> {
                val ok = launchActivitySafely(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                DeviceActionOutcome(
                    replyText = if (ok) "Ji $name, Bluetooth settings open kar di hain!" else "Bluetooth settings open nahi ho payi."
                )
            }
            QuickDeviceTool.CAMERA -> {
                val ok = launchActivitySafely(context, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
                DeviceActionOutcome(
                    replyText = if (ok) "Ji $name, Camera open kar diya hai!" else "Camera app open nahi ho paya."
                )
            }
            QuickDeviceTool.CALCULATOR -> {
                val intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR)
                val ok = launchActivitySafely(context, intent)
                DeviceActionOutcome(
                    replyText = if (ok) "Ji $name, Calculator open kar diya hai!" else "Calculator app open nahi ho paya."
                )
            }
            QuickDeviceTool.CALENDAR -> {
                val intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
                val ok = launchActivitySafely(context, intent)
                DeviceActionOutcome(
                    replyText = if (ok) "Ji $name, Calendar open kar diya hai!" else "Calendar app open nahi ho paya."
                )
            }
        }
    }

    private fun toggleFlashlight(context: Context, enabled: Boolean): Boolean {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val isBack = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                hasFlash && isBack
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return false

            cm.setTorchMode(cameraId, enabled)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun sendMediaKey(context: Context, keyCode: Int) {
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val eventTime = SystemClock.uptimeMillis()
            am.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0))
            am.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0))
        } catch (_: Exception) {
        }
    }

    private fun launchActivitySafely(context: Context, intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun formatTime12(hour24: Int, minute: Int): String {
        val period = if (hour24 >= 12) "PM" else "AM"
        val h12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        val minStr = minute.toString().padStart(2, '0')
        return "$h12:$minStr $period"
    }

    private fun formatDurationText(seconds: Int): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return buildList {
            if (h > 0) add("$h ghante")
            if (m > 0) add("$m minute")
            if (s > 0) add("$s second")
        }.joinToString(" ").ifBlank { "few seconds" }
    }
}
