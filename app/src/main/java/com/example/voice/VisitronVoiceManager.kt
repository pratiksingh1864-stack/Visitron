package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.audiofx.LoudnessEnhancer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.ai.DefaultChatMatcher
import com.example.model.LanguagePreference
import com.example.model.UiSfxType
import com.example.model.VisitronSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

private const val TAG = "VisitronVoiceManager"

data class VoiceOption(
    val name: String,
    val displayLabel: String,
    val localeTag: String
)

class VisitronVoiceManager(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null

    @Volatile
    private var ttsReady = false

    private var speechRecognizer: SpeechRecognizer? = null
    private var speechPulseJob: Job? = null
    private var speechJob: Job? = null
    private var activeAudioTrack: AudioTrack? = null
    private var referencePlayer: MediaPlayer? = null
    private var userLoweredVolume = false

    private val synthWaiters = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private val directWaiters = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _speechProgress = MutableStateFlow(0f)
    val speechProgress: StateFlow<Float> = _speechProgress.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    private var onFinalTranscriptCallback: ((String) -> Unit)? = null
    private var onPartialTranscriptCallback: ((String) -> Unit)? = null
    private var onSpeechErrorCallback: ((Int, String) -> Unit)? = null
    private var pendingStartRunnable: Runnable? = null

    init {
        SoftGlassSoundEngine.preload(context)
        initTextToSpeech()
    }

    private fun initTextToSpeech() {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                loadVoices()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        if (utteranceId != null && utteranceId.startsWith("direct_")) {
                            _isSpeaking.value = true
                            startSpeakingPulse()
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        utteranceId?.let { id ->
                            synthWaiters.remove(id)?.complete(true)
                            directWaiters.remove(id)?.complete(true)
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        utteranceId?.let { id ->
                            synthWaiters.remove(id)?.complete(false)
                            directWaiters.remove(id)?.complete(false)
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        utteranceId?.let { id ->
                            synthWaiters.remove(id)?.complete(false)
                            directWaiters.remove(id)?.complete(false)
                        }
                    }
                })
            } else {
                Log.e(TAG, "TextToSpeech init failed with status $status")
            }
        }
    }

    private fun isKnownFemaleVoice(voiceName: String): Boolean {
        val n = voiceName.lowercase()
        val femaleCodes = listOf(
            "female", "woman", "f00",
            "hia", "hic", "hif",       // Google TTS Hindi Female (hid/hie are male)
            "ena", "enc", "ahp",       // Google TTS Indian English Female (end/ene are male)
            "sfg", "tpf", "iob", "tpc", "gba", "gbc", "rjs", "sfb"
        )
        return femaleCodes.any { it in n }
    }

    private fun isKnownMaleVoice(voiceName: String): Boolean {
        val n = voiceName.lowercase()
        if ("female" in n) return false
        val maleCodes = listOf(
            "male", "man",
            "hid", "hie", "hib",       // Google TTS Hindi Male
            "end", "ene",              // Google TTS Indian English Male
            "iom", "tpd", "gbb", "gbd", "rjm"
        )
        return maleCodes.any { code ->
            Regex("(^|[^a-z])$code([^a-z]|$)").containsMatchIn(n) || code in n
        }
    }

    private fun scoreFemaleVoice(voice: Voice, preferredLang: LanguagePreference): Int {
        val loc = voice.locale.toLanguageTag().lowercase()
        val name = voice.name.lowercase()
        var score = 0

        if (isKnownFemaleVoice(name)) score += 120
        if (isKnownMaleVoice(name)) score -= 280

        when (preferredLang) {
            LanguagePreference.HINDI -> {
                if (loc.startsWith("hi-in")) score += 95
                else if (loc.startsWith("en-in")) score += 50
                else if (loc.startsWith("en-")) score += 20
            }
            LanguagePreference.HINGLISH -> {
                if (loc.startsWith("hi-in")) score += 95
                else if (loc.startsWith("en-in")) score += 82
                else if (loc.startsWith("en-")) score += 25
            }
            LanguagePreference.ENGLISH -> {
                if (loc.startsWith("en-in")) score += 88
                else if (loc.startsWith("en-")) score += 55
                else if (loc.startsWith("hi-in")) score += 20
            }
        }

        if (!voice.isNetworkConnectionRequired) score += 18
        if (voice.quality >= Voice.QUALITY_VERY_HIGH) score += 32
        else if (voice.quality >= Voice.QUALITY_HIGH) score += 22
        return score
    }

    private fun loadVoices() {
        val engine = tts ?: return
        val voices: Set<Voice> = try {
            engine.voices ?: emptySet()
        } catch (e: Exception) {
            emptySet()
        }

        val filtered = voices
            .filter { voice ->
                val lang = voice.locale.language.lowercase()
                (lang == "hi" || lang == "en") && !isKnownMaleVoice(voice.name)
            }
            .sortedByDescending { scoreFemaleVoice(it, LanguagePreference.HINGLISH) }
            .take(14)
            .map { v ->
                val tag = v.locale.toLanguageTag()
                val genderTag = if (isKnownFemaleVoice(v.name)) "Female" else "Soft"
                val label = "${v.locale.displayLanguage} (${v.locale.country}) • $genderTag • ${v.name.takeLast(10)}"
                VoiceOption(v.name, label, tag)
            }
        _availableVoices.value = filtered
    }

    private fun selectBestVoice(engine: TextToSpeech, settings: VisitronSettings): Boolean {
        val voices = try {
            engine.voices ?: emptySet()
        } catch (e: Exception) {
            emptySet()
        }

        if (settings.voiceName.isNotBlank()) {
            val chosen = voices.firstOrNull { it.name == settings.voiceName }
            if (chosen != null) {
                engine.voice = chosen
                return isKnownFemaleVoice(chosen.name)
            }
        }

        val targetLocale = when (settings.languagePreference) {
            LanguagePreference.HINDI, LanguagePreference.HINGLISH -> Locale.forLanguageTag("hi-IN")
            LanguagePreference.ENGLISH -> Locale.forLanguageTag("en-IN")
        }
        engine.language = targetLocale

        val bestFemale = voices
            .filter { v ->
                val lang = v.locale.language.lowercase()
                lang == "hi" || lang == "en"
            }
            .maxByOrNull { scoreFemaleVoice(it, settings.languagePreference) }

        if (bestFemale != null && !isKnownMaleVoice(bestFemale.name)) {
            engine.voice = bestFemale
            return isKnownFemaleVoice(bestFemale.name)
        }
        return false
    }

    fun speak(
        text: String,
        settings: VisitronSettings,
        interruptCurrent: Boolean = true,
        onProgress: ((Float) -> Unit)? = null,
        onFinished: ((completedFully: Boolean) -> Unit)? = null
    ) {
        val cleanCheck = text.trim()
        if (cleanCheck.isBlank()) {
            onFinished?.invoke(true)
            return
        }

        if (interruptCurrent) {
            stopAudioPlaybackOnly()
        }

        ensureBoostedMediaVolume(settings.voiceBoostGain)
        val completionNotified = AtomicBoolean(false)

        speechJob = scope.launch(Dispatchers.IO) {
            var completedNormally = false
            try {
                // Allow brief cold-start wait if TTS is still initializing
                var waitMs = 0
                while (!ttsReady && waitMs < 1200 && isActive) {
                    delay(80L)
                    waitMs += 80
                }

                val clauses = PronunciationNormalizer.splitIntoExpressiveClauses(cleanCheck)
                    .ifEmpty { listOf(cleanCheck) }
                val totalChars = clauses.sumOf { it.length }.coerceAtLeast(1)

                _isSpeaking.value = true
                _speechProgress.value = 0f

                val engine = tts
                if (engine == null || !ttsReady) {
                    runTimedSpeechFallback(cleanCheck, settings.voiceSpeed, onProgress)
                    completedNormally = true
                    return@launch
                }

                var processedChars = 0
                for ((idx, rawClause) in clauses.withIndex()) {
                    if (!isActive) break
                    val clauseStart = processedChars.toFloat() / totalChars
                    val clauseSpan = rawClause.length.toFloat() / totalChars

                    val prosody = computeClauseProsody(rawClause, settings)
                    val synthSetup = withContext(Dispatchers.Main) {
                        val confirmedFemale = selectBestVoice(engine, settings)
                        val activeLocale = engine.voice?.locale?.language?.lowercase()
                            ?: if (settings.languagePreference == LanguagePreference.ENGLISH) "en" else "hi"
                        val isHindiVoice = activeLocale == "hi"
                        val spokenClause = PronunciationNormalizer.prepareForSpeech(rawClause, isHindiVoice)
                        val effectivePitch = if (confirmedFemale) {
                            prosody.pitch.coerceIn(0.92f, 1.18f)
                        } else {
                            (prosody.pitch + 0.10f).coerceAtMost(1.26f)
                        }
                        engine.setSpeechRate(prosody.speed)
                        engine.setPitch(effectivePitch)

                        val utteranceId = "synth_${System.nanoTime()}"
                        val wavFile = File(context.cacheDir, "$utteranceId.wav")
                        val waiter = CompletableDeferred<Boolean>()
                        synthWaiters[utteranceId] = waiter

                        val params = Bundle().apply {
                            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
                        }
                        val ok = if (spokenClause.isNotBlank()) {
                            engine.synthesizeToFile(spokenClause, params, wavFile, utteranceId) == TextToSpeech.SUCCESS
                        } else false

                        if (!ok) {
                            synthWaiters.remove(utteranceId)
                            wavFile.delete()
                        }
                        Triple(ok, waiter, Pair(wavFile, spokenClause))
                    }

                    val (synthStarted, waiter, fileAndText) = synthSetup
                    val (wavFile, spokenClause) = fileAndText

                    if (spokenClause.isBlank()) {
                        processedChars += rawClause.length
                        continue
                    }

                    val synthesizedOk = if (synthStarted) {
                        withTimeoutOrNull(4500L) { waiter.await() } ?: false
                    } else false

                    val playedFromWav = if (synthesizedOk && wavFile.exists() && wavFile.length() >= 44L) {
                        val parsed = parseWavPcm16(wavFile.readBytes())
                        wavFile.delete()
                        if (parsed != null) {
                            playPcmWithWarmBoost(
                                wavData = parsed,
                                gain = settings.voiceBoostGain.coerceIn(1.0f, 5.0f),
                                clauseStart = clauseStart,
                                clauseSpan = clauseSpan,
                                onProgress = onProgress
                            )
                            true
                        } else false
                    } else {
                        wavFile.delete()
                        false
                    }

                    if (!playedFromWav && isActive) {
                        speakDirectClauseWithProgress(
                            engine = engine,
                            spokenClause = spokenClause,
                            speed = prosody.speed,
                            clauseStart = clauseStart,
                            clauseSpan = clauseSpan,
                            onProgress = onProgress
                        )
                    }

                    processedChars += rawClause.length
                    val endProg = (processedChars.toFloat() / totalChars).coerceIn(0f, 1f)
                    _speechProgress.value = endProg
                    onProgress?.invoke(endProg)

                    if (idx < clauses.lastIndex && isActive) {
                        // Subtle human pause between clauses/sentences
                        val pauseMs = if (rawClause.endsWith("?") || rawClause.endsWith("!")) 170L else 125L
                        delay(pauseMs)
                    }
                }

                if (isActive) {
                    _speechProgress.value = 1f
                    onProgress?.invoke(1f)
                    completedNormally = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Expressive speak failed", e)
                completedNormally = true
            } finally {
                stopSpeakingPulse()
                _audioLevel.value = 0f
                _isSpeaking.value = false
                if (completionNotified.compareAndSet(false, true)) {
                    val finishedOk = completedNormally
                    mainHandler.post {
                        onFinished?.invoke(finishedOk)
                    }
                }
            }
        }
    }

    private data class ClauseProsody(val pitch: Float, val speed: Float)

    private fun computeClauseProsody(clause: String, settings: VisitronSettings): ClauseProsody {
        val basePitch = settings.voicePitch.coerceIn(0.85f, 1.35f)
        val baseSpeed = settings.voiceSpeed.coerceIn(0.75f, 1.35f)
        val lower = clause.lowercase()
        return when {
            clause.endsWith("?") -> ClauseProsody(
                pitch = (basePitch + 0.04f).coerceAtMost(1.30f),
                speed = (baseSpeed * 0.97f).coerceAtLeast(0.75f)
            )
            clause.endsWith("!") ||
                lower.startsWith("jiii") ||
                lower.startsWith("arey") ||
                lower.startsWith("aww") ||
                lower.startsWith("haye") -> ClauseProsody(
                pitch = (basePitch + 0.03f).coerceAtMost(1.30f),
                speed = (baseSpeed * 0.95f).coerceAtLeast(0.75f)
            )
            else -> ClauseProsody(pitch = basePitch, speed = baseSpeed)
        }
    }

    private suspend fun playPcmWithWarmBoost(
        wavData: WavData,
        gain: Float,
        clauseStart: Float,
        clauseSpan: Float,
        onProgress: ((Float) -> Unit)?
    ) {
        var track: AudioTrack? = null
        var enhancer: LoudnessEnhancer? = null
        try {
            val channelConfig = if (wavData.channels == 1) {
                AudioFormat.CHANNEL_OUT_MONO
            } else {
                AudioFormat.CHANNEL_OUT_STEREO
            }

            val minBuf = AudioTrack.getMinBufferSize(
                wavData.sampleRate,
                channelConfig,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(wavData.sampleRate)
                        .setChannelMask(channelConfig)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            activeAudioTrack = track
            track.setVolume(1.0f)

            try {
                val gainMb = ((gain - 1.0f) * 320f).toInt().coerceIn(0, 1280)
                if (gainMb > 0) {
                    enhancer = LoudnessEnhancer(track.audioSessionId).apply {
                        setTargetGain(gainMb)
                        enabled = true
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "LoudnessEnhancer unavailable, using warm tanh PCM gain", e)
            }

            track.play()

            val pcmShorts = wavData.samples
            val totalSamples = pcmShorts.size.coerceAtLeast(1)
            val boostedChunk = ShortArray(1536)
            var offset = 0
            while (coroutineContextIsActive() && offset < pcmShorts.size) {
                val count = minOf(boostedChunk.size, pcmShorts.size - offset)
                var sumSq = 0.0
                // Warm hyperbolic tangent saturation avoids harsh metallic clipping even at 4.5x-5x gain
                val effectiveDrive = gain * 0.88f
                for (i in 0 until count) {
                    val norm = pcmShorts[offset + i] / 32768.0
                    val warmed = tanh(norm * effectiveDrive) * 0.94
                    val clamped = (warmed.coerceIn(-0.97, 0.97) * 32767.0).toInt().toShort()
                    boostedChunk[i] = clamped
                    sumSq += clamped.toDouble() * clamped.toDouble()
                }
                val rms = sqrt(sumSq / count).toFloat()
                _audioLevel.value = (rms / 13500f).coerceIn(0.15f, 1f)

                val progress = (clauseStart + clauseSpan * (offset.toFloat() / totalSamples)).coerceIn(0f, 1f)
                _speechProgress.value = progress
                onProgress?.invoke(progress)

                track.write(boostedChunk, 0, count)
                offset += count
            }

            if (coroutineContextIsActive()) {
                val endProgress = (clauseStart + clauseSpan).coerceIn(0f, 1f)
                _speechProgress.value = endProgress
                onProgress?.invoke(endProgress)
                delay(110L)
            }
        } finally {
            try {
                enhancer?.release()
            } catch (_: Exception) {
            }
            try {
                track?.stop()
                track?.release()
            } catch (_: Exception) {
            }
            if (activeAudioTrack == track) {
                activeAudioTrack = null
            }
        }
    }

    private suspend fun speakDirectClauseWithProgress(
        engine: TextToSpeech,
        spokenClause: String,
        speed: Float,
        clauseStart: Float,
        clauseSpan: Float,
        onProgress: ((Float) -> Unit)?
    ) {
        val id = "direct_${System.nanoTime()}"
        val waiter = CompletableDeferred<Boolean>()
        directWaiters[id] = waiter

        withContext(Dispatchers.Main) {
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
                putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, id)
            }
            val res = engine.speak(spokenClause, TextToSpeech.QUEUE_FLUSH, params, id)
            if (res != TextToSpeech.SUCCESS) {
                directWaiters.remove(id)?.complete(false)
            }
        }

        val estDurationMs = ((spokenClause.length * 64f) / speed).toLong().coerceIn(450L, 9000L)
        val steps = (estDurationMs / 75L).toInt().coerceAtLeast(4)
        for (step in 1..steps) {
            if (!coroutineContextIsActive() || waiter.isCompleted) break
            val p = (clauseStart + clauseSpan * (step.toFloat() / steps)).coerceIn(0f, 1f)
            _speechProgress.value = p
            onProgress?.invoke(p)
            delay(75L)
        }
        withTimeoutOrNull(1800L) { waiter.await() }
    }

    private suspend fun runTimedSpeechFallback(
        text: String,
        speed: Float,
        onProgress: ((Float) -> Unit)?
    ) {
        val words = text.trim().split(Regex("\\s+")).size.coerceAtLeast(1)
        val msPerWord = (240f / speed.coerceIn(0.7f, 1.4f)).toLong().coerceIn(130L, 340L)
        for (i in 1..words) {
            if (!coroutineContextIsActive()) break
            val p = i.toFloat() / words
            _speechProgress.value = p
            _audioLevel.value = 0.4f + 0.35f * sin(i * 1.1f).let { (it + 1f) / 2f }
            onProgress?.invoke(p)
            delay(msPerWord)
        }
    }

    private suspend fun coroutineContextIsActive(): Boolean = kotlin.coroutines.coroutineContext[Job]?.isActive != false

    private class WavData(
        val sampleRate: Int,
        val channels: Int,
        val samples: ShortArray
    )

    private fun parseWavPcm16(bytes: ByteArray): WavData? {
        if (bytes.size < 44) return null
        val header = String(bytes, 0, 4, Charsets.US_ASCII)
        val wave = String(bytes, 8, 4, Charsets.US_ASCII)
        if (header != "RIFF" || wave != "WAVE") return null

        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        var audioFormat = 1
        var channels = 1
        var sampleRate = 22050
        var bitsPerSample = 16
        var dataStart = -1
        var dataSize = 0

        while (pos + 8 <= bytes.size) {
            val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = bb.getInt(pos + 4)
            val payloadPos = pos + 8
            if (chunkSize < 0 || payloadPos + chunkSize > bytes.size) break

            when (chunkId) {
                "fmt " -> {
                    if (chunkSize >= 16) {
                        audioFormat = bb.getShort(payloadPos).toInt() and 0xFFFF
                        channels = bb.getShort(payloadPos + 2).toInt() and 0xFFFF
                        sampleRate = bb.getInt(payloadPos + 4)
                        bitsPerSample = bb.getShort(payloadPos + 14).toInt() and 0xFFFF
                    }
                }
                "data" -> {
                    dataStart = payloadPos
                    dataSize = chunkSize
                    break
                }
            }
            pos = payloadPos + chunkSize + (chunkSize and 1)
        }

        if (audioFormat != 1 || bitsPerSample != 16 || dataStart < 0 || dataSize <= 0) {
            return null
        }

        val sampleCount = dataSize / 2
        val samples = ShortArray(sampleCount)
        val dataBuf = ByteBuffer.wrap(bytes, dataStart, sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until sampleCount) {
            samples[i] = dataBuf.short
        }
        return WavData(sampleRate = sampleRate, channels = channels.coerceIn(1, 2), samples = samples)
    }

    private fun ensureBoostedMediaVolume(boostGain: Float) {
        if (userLoweredVolume || boostGain < 2.5f) return
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val targetFloor = (max * 0.9f).toInt().coerceAtLeast(1)
            if (current < targetFloor) {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, targetFloor, 0)
            }
        } catch (_: Exception) {
        }
    }

    private fun stopAudioPlaybackOnly() {
        speechJob?.cancel()
        speechJob = null
        synthWaiters.values.forEach { it.complete(false) }
        synthWaiters.clear()
        directWaiters.values.forEach { it.complete(false) }
        directWaiters.clear()
        try {
            activeAudioTrack?.pause()
            activeAudioTrack?.flush()
            activeAudioTrack?.stop()
            activeAudioTrack?.release()
        } catch (_: Exception) {
        }
        activeAudioTrack = null
        mainHandler.post {
            tts?.stop()
        }
    }

    fun stopSpeaking() {
        stopAudioPlaybackOnly()
        stopSpeakingPulse()
        _speechProgress.value = 0f
        _isSpeaking.value = false
    }

    fun startListening(
        languagePreference: LanguagePreference,
        playChime: Boolean,
        onPartial: (String) -> Unit,
        onFinal: (String) -> Unit,
        onError: (errorCode: Int, message: String) -> Unit
    ) {
        stopSpeaking()
        pendingStartRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingStartRunnable = null

        onPartialTranscriptCallback = onPartial
        onFinalTranscriptCallback = onFinal
        onSpeechErrorCallback = onError

        if (playChime) {
            playSfxChime(listening = true)
        }

        val startRunnable = Runnable {
            pendingStartRunnable = null
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                onError(
                    SpeechRecognizer.ERROR_CLIENT,
                    "Speech recognition service is unavailable on this device. You can type below, Boss."
                )
                return@Runnable
            }

            try {
                speechRecognizer?.destroy()
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            _isListening.value = true
                        }

                        override fun onBeginningOfSpeech() {
                            _isListening.value = true
                        }

                        override fun onRmsChanged(rmsdB: Float) {
                            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                            _audioLevel.value = normalized
                        }

                        override fun onBufferReceived(buffer: ByteArray?) {}

                        override fun onEndOfSpeech() {
                            _isListening.value = false
                            _audioLevel.value = 0.1f
                        }

                        override fun onError(error: Int) {
                            _isListening.value = false
                            _audioLevel.value = 0f
                            val msg = when (error) {
                                SpeechRecognizer.ERROR_NO_MATCH -> "Mujhe clear sunayi nahi diya, Boss. Dobara boliye?"
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Awaaz nahi aayi, Boss. Mic tap karke phir boliye."
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission needed to listen."
                                SpeechRecognizer.ERROR_AUDIO -> "Audio input busy. Please try again."
                                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                    "Offline voice model unavailable; check network or type below."
                                else -> "Voice capture stopped (code $error)."
                            }
                            onSpeechErrorCallback?.invoke(error, msg)
                        }

                        override fun onResults(results: Bundle?) {
                            _isListening.value = false
                            _audioLevel.value = 0f
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                            val best = if (languagePreference == LanguagePreference.HINGLISH) {
                                HinglishTransliterator.pickBestHypothesis(matches) {
                                    DefaultChatMatcher.scoreHinglishRecognition(it)
                                }
                            } else {
                                matches.firstOrNull().orEmpty().trim()
                            }
                            if (best.isNotBlank()) {
                                onFinalTranscriptCallback?.invoke(best)
                            } else {
                                onSpeechErrorCallback?.invoke(
                                    SpeechRecognizer.ERROR_NO_MATCH,
                                    "Kuch sunayi nahi diya, Boss."
                                )
                            }
                        }

                        override fun onPartialResults(partialResults: Bundle?) {
                            val matches = partialResults
                                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                .orEmpty()
                            val partial = if (languagePreference == LanguagePreference.HINGLISH && matches.size > 1) {
                                HinglishTransliterator.pickBestHypothesis(matches) {
                                    DefaultChatMatcher.scoreHinglishRecognition(it)
                                }
                            } else {
                                matches.firstOrNull().orEmpty()
                            }
                            if (partial.isNotBlank()) {
                                onPartialTranscriptCallback?.invoke(partial)
                            }
                        }

                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, languagePreference.speechLocale)
                    if (languagePreference == LanguagePreference.HINGLISH) {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
                    }
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                }
                speechRecognizer?.startListening(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed starting SpeechRecognizer", e)
                _isListening.value = false
                onError(
                    SpeechRecognizer.ERROR_AUDIO,
                    "Unable to start microphone: ${e.localizedMessage}"
                )
            }
        }
        pendingStartRunnable = startRunnable
        if (playChime && SoftGlassSoundEngine.soundEnabled) {
            mainHandler.postDelayed(startRunnable, 145L)
        } else {
            mainHandler.post(startRunnable)
        }
    }

    fun stopListening() {
        pendingStartRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingStartRunnable = null
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
            } catch (_: Exception) {
            }
        }
        _isListening.value = false
        _audioLevel.value = 0f
    }

    fun lowerMediaVolume(): Int {
        userLoweredVolume = true
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = (current - (max * 0.2f).toInt().coerceAtLeast(1)).coerceAtLeast(1)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
        return (target * 100) / max
    }

    fun playSfxChime(listening: Boolean) {
        val type = if (listening) UiSfxType.LISTEN_START else UiSfxType.LISTEN_STOP
        SoftGlassSoundEngine.play(context, type)
    }

    fun playUiSound(type: UiSfxType, enabled: Boolean) {
        SoftGlassSoundEngine.soundEnabled = enabled
        SoftGlassSoundEngine.play(context, type, forceEnabled = enabled)
    }

    private fun startSpeakingPulse() {
        speechPulseJob?.cancel()
        speechPulseJob = scope.launch {
            var phase = 0f
            while (isActive && _isSpeaking.value) {
                val wave = 0.35f + 0.5f * ((sin(phase) + 1f) / 2f)
                _audioLevel.value = wave
                phase += 0.55f
                delay(55L)
            }
        }
    }

    private fun stopSpeakingPulse() {
        speechPulseJob?.cancel()
        _audioLevel.value = 0f
    }

    fun playRawReferenceClip(rawResId: Int) {
        stopSpeaking()
        mainHandler.post {
            try {
                referencePlayer?.release()
                referencePlayer = MediaPlayer.create(context, rawResId)?.apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    setOnCompletionListener { mp ->
                        mp.release()
                        if (referencePlayer == mp) referencePlayer = null
                    }
                    setOnErrorListener { mp, _, _ ->
                        mp.release()
                        if (referencePlayer == mp) referencePlayer = null
                        true
                    }
                    start()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to play raw reference clip", e)
            }
        }
    }

    fun release() {
        stopSpeaking()
        stopListening()
        mainHandler.post {
            try {
                referencePlayer?.release()
            } catch (_: Exception) {
            }
            referencePlayer = null
            speechRecognizer?.destroy()
            tts?.shutdown()
        }
    }
}
