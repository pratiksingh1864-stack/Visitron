package com.example.ai

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import com.example.model.RomanticIntensity
import com.example.model.VisitronSettings
import com.example.voice.HinglishTransliterator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.math.sqrt

data class OfflineDeviceSnapshot(
    val nowMillis: Long = System.currentTimeMillis(),
    val batteryPercent: Int? = null,
    val isCharging: Boolean = false,
    val isOnline: Boolean = true,
    val connectionType: String = "Offline",
    val mediaVolumePercent: Int? = null
)

object OfflineSmartUtilities {

    fun captureDeviceSnapshot(context: Context): OfflineDeviceSnapshot {
        val batteryIntent = try {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (_: Exception) {
            null
        }
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else null
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        var online = false
        var connType = "Offline"
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = cm.activeNetwork
            val caps = cm.getNetworkCapabilities(network)
            if (caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                online = true
                connType = when {
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
                    else -> "Connected"
                }
            }
        } catch (_: Exception) {
        }

        val volPct = try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            (cur * 100) / max
        } catch (_: Exception) {
            null
        }

        return OfflineDeviceSnapshot(
            nowMillis = System.currentTimeMillis(),
            batteryPercent = batteryPct,
            isCharging = isCharging,
            isOnline = online,
            connectionType = connType,
            mediaVolumePercent = volPct
        )
    }

    fun tryResolve(
        rawInput: String,
        settings: VisitronSettings,
        snapshot: OfflineDeviceSnapshot
    ): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null

        val hinglish = HinglishTransliterator.toHinglish(trimmed)
        val lower = hinglish.lowercase()
            .replace("visitron", "")
            .replace("?", "")
            .replace(Regex("\\s+"), " ")
            .trim()

        val name = settings.preferredName.ifBlank { "Boss" }
        val heart = if (settings.romanticIntensity == RomanticIntensity.SUBTLE) "" else " ❤️"

        // 1. Offline Math & Percentage Calculator
        tryEvaluateMath(hinglish)?.let { mathReply ->
            return "$name, $mathReply"
        }

        // 2. Time Queries
        if (matchesAny(
                lower,
                listOf(
                    "time kya", "kya time", "kitne baje", "kitna baja", "samay kya",
                    "what time", "current time", "time batao", "time please", "abhi time"
                )
            )
        ) {
            val timeStr = SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date(snapshot.nowMillis))
            val hour = SimpleDateFormat("HH", Locale.ENGLISH).format(Date(snapshot.nowMillis)).toIntOrNull() ?: 12
            val partOfDay = when (hour) {
                in 5..11 -> "subah ke"
                in 12..16 -> "dopahar ke"
                in 17..20 -> "shaam ke"
                else -> "raat ke"
            }
            return "Abhi $partOfDay $timeStr ho rahe hain, $name!$heart"
        }

        // 3. Date & Day Queries
        if (matchesAny(
                lower,
                listOf(
                    "aaj date", "date kya", "aaj tareekh", "tareekh kya", "aaj tarikh",
                    "today date", "todays date", "today's date", "what is the date", "date batao",
                    "kaun sa din", "konsa din", "aaj kya din", "day today", "which day"
                )
            )
        ) {
            val dateStr = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.ENGLISH).format(Date(snapshot.nowMillis))
            return "Aaj $dateStr hai, $name.$heart"
        }

        // 4. Battery & Charging Status
        if (matchesAny(
                lower,
                listOf(
                    "battery", "charge kitna", "charging", "phone charge", "bettry"
                )
            ) && snapshot.batteryPercent != null
        ) {
            val pct = snapshot.batteryPercent
            val chargeNote = when {
                snapshot.isCharging && pct >= 95 -> "aur phone lagbhag full charge ho chuka hai."
                snapshot.isCharging -> "aur abhi charging chal rahi hai."
                pct <= 20 -> "battery kaafi kam hai, please charger laga lijiye!"
                else -> "aur phone abhi battery par chal raha hai."
            }
            return "$name, aapke phone ki battery abhi $pct% hai $chargeNote"
        }

        // 5. Volume & Connectivity Check
        if (matchesAny(lower, listOf("volume kitna", "sound kitna", "awaaz kitni", "volume level")) &&
            snapshot.mediaVolumePercent != null
        ) {
            return "Abhi media volume ${snapshot.mediaVolumePercent}% par set hai, $name."
        }

        if (matchesAny(lower, listOf("internet chal raha", "wifi connected", "network check", "online hoon", "internet status"))) {
            return if (snapshot.isOnline) {
                "Haanji $name, aapka phone ${snapshot.connectionType} se online connected hai!"
            } else {
                "$name, abhi internet off lag raha hai, par main offline fast mode me aapke saath hoon!$heart"
            }
        }

        return null
    }

    private fun matchesAny(text: String, phrases: List<String>): Boolean {
        return phrases.any { text.contains(it) }
    }

    internal fun tryEvaluateMath(rawInput: String): String? {
        val cleaned = rawInput.lowercase()
            .replace("visitron", "")
            .replace("calculate", "")
            .replace("solve", "")
            .replace("what is", "")
            .replace("kitna hoga", "")
            .replace("kitne honge", "")
            .replace("kitna hota hai", "")
            .replace("batao", "")
            .replace("=", "")
            .replace("?", "")
            .trim()

        // Square root pattern: "square root of 144" or "sqrt 144"
        val sqrtRegex = Regex("(?:square root of|sqrt|vargmool)\\s+(\\d+(?:\\.\\d+)?)")
        sqrtRegex.find(cleaned)?.let { match ->
            val num = match.groupValues[1].toDoubleOrNull() ?: return null
            if (num < 0) return "negative number ka real square root nahi nikalta."
            return "${formatNumber(num)} ka square root ${formatNumber(sqrt(num))} hota hai."
        }

        // Percentage patterns: "1500 ka 20 percent" or "20% of 1500"
        val hiPercentRegex = Regex("(\\d+(?:\\.\\d+)?)\\s+ka\\s+(\\d+(?:\\.\\d+)?)\\s*(?:%|percent|pratishat)")
        hiPercentRegex.find(cleaned)?.let { match ->
            val base = match.groupValues[1].toDoubleOrNull() ?: return null
            val pct = match.groupValues[2].toDoubleOrNull() ?: return null
            val result = base * pct / 100.0
            return "${formatNumber(base)} ka ${formatNumber(pct)}% hota hai ${formatNumber(result)}."
        }

        val enPercentRegex = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:%|percent)\\s+(?:of|ka)\\s+(\\d+(?:\\.\\d+)?)")
        enPercentRegex.find(cleaned)?.let { match ->
            val pct = match.groupValues[1].toDoubleOrNull() ?: return null
            val base = match.groupValues[2].toDoubleOrNull() ?: return null
            val result = base * pct / 100.0
            return "${formatNumber(pct)}% of ${formatNumber(base)} is ${formatNumber(result)}."
        }

        // Convert spoken Hinglish/English arithmetic words to operators
        val exprText = cleaned
            .replace("divided by", "/")
            .replace("divide by", "/")
            .replace("multiplied by", "*")
            .replace("into", "*")
            .replace("times", "*")
            .replace("guna", "*")
            .replace("bhag", "/")
            .replace("plus", "+")
            .replace("jodo", "+")
            .replace("minus", "-")
            .replace("ghatao", "-")
            .replace(Regex("(?<=\\d)\\s*x\\s*(?=\\d)|\\bx\\b"), "*")
            .replace("×", "*")
            .replace("÷", "/")
            .replace(Regex("\\s+"), "")

        // Must contain at least one digit and one arithmetic operator, and only valid expression chars
        if (!Regex("^[0-9.+\\-*/()]+$").matches(exprText)) return null
        if (!Regex(".*[+\\-*/].*").matches(exprText)) return null
        if (!Regex(".*\\d.*").matches(exprText)) return null

        val value = evaluateExpression(exprText) ?: return null
        if (value.isNaN() || value.isInfinite()) {
            return "zero se divide nahi kar sakte!"
        }
        return "iska jawab ${formatNumber(value)} hai."
    }

    private fun formatNumber(value: Double): String {
        val rounded = value.roundToLong()
        return if (abs(value - rounded) < 1e-6) {
            rounded.toString()
        } else {
            String.format(Locale.ENGLISH, "%.2f", value).trimEnd('0').trimEnd('.')
        }
    }

    private fun evaluateExpression(expr: String): Double? {
        return try {
            var pos = 0
            fun peek(): Char? = if (pos < expr.length) expr[pos] else null

            var exprParser: (() -> Double?)? = null
            fun factorRec(): Double? {
                val c = peek() ?: return null
                if (c == '+') {
                    pos++
                    return factorRec()
                }
                if (c == '-') {
                    pos++
                    return factorRec()?.let { -it }
                }
                if (c == '(') {
                    pos++
                    val inside = exprParser?.invoke() ?: return null
                    if (peek() != ')') return null
                    pos++
                    return inside
                }
                val start = pos
                while (peek()?.let { it.isDigit() || it == '.' } == true) {
                    pos++
                }
                if (start == pos) return null
                return expr.substring(start, pos).toDoubleOrNull()
            }

            fun termRec(): Double? {
                var left = factorRec() ?: return null
                while (true) {
                    when (peek()) {
                        '*' -> {
                            pos++
                            left *= factorRec() ?: return null
                        }
                        '/' -> {
                            pos++
                            val right = factorRec() ?: return null
                            if (abs(right) < 1e-12) return Double.NaN
                            left /= right
                        }
                        else -> return left
                    }
                }
            }

            fun exprRec(): Double? {
                var left = termRec() ?: return null
                while (true) {
                    when (peek()) {
                        '+' -> {
                            pos++
                            left += termRec() ?: return null
                        }
                        '-' -> {
                            pos++
                            left -= termRec() ?: return null
                        }
                        else -> return left
                    }
                }
            }

            exprParser = ::exprRec
            val res = exprRec() ?: return null
            if (pos != expr.length) null else res
        } catch (_: Exception) {
            null
        }
    }
}
