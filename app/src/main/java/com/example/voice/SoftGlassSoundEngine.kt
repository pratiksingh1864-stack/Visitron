package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log
import com.example.model.UiSfxType
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.EnumMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

private const val TAG = "SoftGlassSoundEngine"

/**
 * Synthesizes futuristic soft glass chimes into compact WAV files loaded in SoundPool
 * so navigation tabs, buttons, toggles, and Visitron orb wake-ups respond in <10ms
 * without jarring ToneGenerator beeps or bundled audio bloat.
 */
object SoftGlassSoundEngine {

    private const val SAMPLE_RATE = 22050
    private val initialized = AtomicBoolean(false)
    private var soundPool: SoundPool? = null
    private val soundIds = EnumMap<UiSfxType, Int>(UiSfxType::class.java)
    private val loadedIds = ConcurrentHashMap.newKeySet<Int>()

    @Volatile
    var soundEnabled: Boolean = true

    fun preload(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        val appCtx = context.applicationContext
        Thread {
            try {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val pool = SoundPool.Builder()
                    .setMaxStreams(4)
                    .setAudioAttributes(attrs)
                    .build()
                pool.setOnLoadCompleteListener { _, sampleId, status ->
                    if (status == 0) {
                        loadedIds.add(sampleId)
                    }
                }
                soundPool = pool

                val dir = File(appCtx.cacheDir, "visitron_glass_sfx").apply { mkdirs() }
                UiSfxType.entries.forEach { type ->
                    val wavFile = File(dir, "${type.name.lowercase()}.wav")
                    if (!wavFile.exists() || wavFile.length() < 64L) {
                        val pcm = synthesizeChimePcm(type)
                        writeWavFile(wavFile, pcm, SAMPLE_RATE)
                    }
                    val id = pool.load(wavFile.absolutePath, 1)
                    if (id > 0) {
                        soundIds[type] = id
                    }
                }
            } catch (e: Throwable) {
                Log.w(TAG, "Unable to preload soft glass chimes", e)
            }
        }.start()
    }

    fun play(context: Context, type: UiSfxType, forceEnabled: Boolean? = null) {
        val allowed = forceEnabled ?: soundEnabled
        if (!allowed) return
        if (!initialized.get()) {
            preload(context)
            return
        }
        val pool = soundPool ?: return
        val id = soundIds[type] ?: return
        if (id !in loadedIds) return
        val volume = when (type) {
            UiSfxType.TAP -> 0.42f
            UiSfxType.TAB_SWITCH -> 0.50f
            UiSfxType.TOGGLE_ON, UiSfxType.TOGGLE_OFF -> 0.52f
            UiSfxType.LISTEN_START, UiSfxType.LISTEN_STOP -> 0.58f
            UiSfxType.ACTION_SUCCESS -> 0.60f
            UiSfxType.WAKE_CHIME -> 0.68f
        }
        try {
            pool.play(id, volume, volume, 1, 0, 1.0f)
        } catch (_: Throwable) {
        }
    }

    internal fun synthesizeChimePcm(type: UiSfxType): ShortArray {
        data class Note(val freqHz: Double, val startSec: Double, val durSec: Double, val amp: Double)

        val notes = when (type) {
            UiSfxType.TAP -> listOf(
                Note(1174.66, 0.0, 0.055, 0.34),   // D6 soft crystal tap
                Note(1760.00, 0.004, 0.045, 0.16)  // A6 shimmer
            )
            UiSfxType.TAB_SWITCH -> listOf(
                Note(659.25, 0.0, 0.055, 0.28),    // E5
                Note(987.77, 0.024, 0.068, 0.30)   // B5 airy fifth glide
            )
            UiSfxType.TOGGLE_ON -> listOf(
                Note(739.99, 0.0, 0.060, 0.30),    // F#5
                Note(1108.73, 0.036, 0.085, 0.32)  // C#6 bright lift
            )
            UiSfxType.TOGGLE_OFF -> listOf(
                Note(987.77, 0.0, 0.055, 0.28),    // B5
                Note(659.25, 0.034, 0.075, 0.26)   // E5 soft settle
            )
            UiSfxType.LISTEN_START -> listOf(
                Note(880.00, 0.0, 0.075, 0.34),    // A5
                Note(1318.51, 0.025, 0.085, 0.26)  // E6 gentle open ping
            )
            UiSfxType.LISTEN_STOP -> listOf(
                Note(698.46, 0.0, 0.055, 0.26),    // F5
                Note(523.25, 0.032, 0.075, 0.24)   // C5 quiet close
            )
            UiSfxType.ACTION_SUCCESS -> listOf(
                Note(783.99, 0.0, 0.070, 0.28),    // G5
                Note(1174.66, 0.042, 0.085, 0.30), // D6
                Note(1567.98, 0.082, 0.090, 0.22)  // G6 harmonic resolve
            )
            UiSfxType.WAKE_CHIME -> listOf(
                Note(659.25, 0.0, 0.095, 0.30),    // E5
                Note(987.77, 0.045, 0.115, 0.32),  // B5
                Note(1318.51, 0.090, 0.125, 0.30)  // E6 iridescent halo
            )
        }

        val totalSec = notes.maxOf { it.startSec + it.durSec } + 0.015
        val totalSamples = (totalSec * SAMPLE_RATE).toInt().coerceAtLeast(256)
        val mix = DoubleArray(totalSamples)

        for (note in notes) {
            val startSample = (note.startSec * SAMPLE_RATE).toInt()
            val lenSamples = (note.durSec * SAMPLE_RATE).toInt().coerceAtLeast(16)
            val attackSamples = (0.008 * SAMPLE_RATE).toInt().coerceAtLeast(8)
            for (i in 0 until lenSamples) {
                val idx = startSample + i
                if (idx >= totalSamples) break
                val t = i.toDouble() / SAMPLE_RATE
                val attack = if (i < attackSamples) {
                    0.5 * (1.0 - kotlin.math.cos(PI * i / attackSamples))
                } else 1.0
                val decay = exp(-t * (5.8 / note.durSec.coerceAtLeast(0.04)) * 0.45)
                // Fundamental + subtle glass overtone (2.01x for soft crystal shimmer)
                val tone = sin(2.0 * PI * note.freqHz * t) +
                    0.22 * sin(2.0 * PI * note.freqHz * 2.005 * t) * exp(-t * 28.0)
                mix[idx] += tone * note.amp * attack * decay
            }
        }

        return ShortArray(totalSamples) { idx ->
            val clamped = mix[idx].coerceIn(-0.92, 0.92)
            (clamped * 32767.0).toInt().toShort()
        }
    }

    private fun writeWavFile(file: File, samples: ShortArray, sampleRate: Int) {
        val dataSize = samples.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1) // PCM
            putShort(1) // Mono
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2) // Block align
            putShort(16) // Bits per sample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }
        FileOutputStream(file).use { out ->
            out.write(header.array())
            val pcmBuf = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) {
                pcmBuf.putShort(s)
            }
            out.write(pcmBuf.array())
        }
    }
}
