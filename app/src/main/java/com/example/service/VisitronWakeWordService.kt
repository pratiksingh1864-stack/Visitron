package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.voice.AcousticWakeWordEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

private const val TAG = "VisitronWakeWordService"

data class WakeWordEvent(
    val source: String,
    val trailingCommand: String = "",
    val handledByOrb: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

data class WakeWordServiceStatus(
    val isRunning: Boolean = false,
    val statusText: String = "Background listening paused",
    val engineLabel: String = "Owner Voice Template + On-Device Spotter",
    val micLevel: Float = 0f,
    val lastDetectedAt: Long? = null
)

object WakeWordBus {
    private val _status = MutableStateFlow(WakeWordServiceStatus())
    val status: StateFlow<WakeWordServiceStatus> = _status.asStateFlow()

    private val _events = MutableSharedFlow<WakeWordEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<WakeWordEvent> = _events.asSharedFlow()

    private val _pausedForVoiceSession = MutableStateFlow(false)
    val pausedForVoiceSession: StateFlow<Boolean> = _pausedForVoiceSession.asStateFlow()

    internal fun updateStatus(block: (WakeWordServiceStatus) -> WakeWordServiceStatus) {
        _status.value = block(_status.value)
    }

    fun setPausedForVoiceSession(paused: Boolean) {
        _pausedForVoiceSession.value = paused
    }

    fun emitWakeWord(event: WakeWordEvent) {
        _events.tryEmit(event)
    }
}

class VisitronWakeWordService : Service() {

    companion object {
        const val ACTION_START = "com.example.visitron.ACTION_START_WAKE_WORD"
        const val ACTION_STOP = "com.example.visitron.ACTION_STOP_WAKE_WORD"
        const val EXTRA_SCREEN_OFF = "extra_screen_off"
        const val EXTRA_WAKE_TRIGGERED = "extra_wake_triggered"
        const val EXTRA_TRAILING_COMMAND = "extra_trailing_command"

        private const val CHANNEL_LISTENING_ID = "visitron_listening_channel"
        private const val CHANNEL_ALERT_ID = "visitron_activation_channel"
        private const val FOREGROUND_NOTIFICATION_ID = 4101
        private const val ALERT_NOTIFICATION_ID = 4102

        fun start(context: Context, screenOffListening: Boolean) {
            val intent = Intent(context, VisitronWakeWordService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_SCREEN_OFF, screenOffListening)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, VisitronWakeWordService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                context.stopService(intent)
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var vadJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var spotterRecognizer: SpeechRecognizer? = null
    @Volatile
    private var spotterActive = false
    @Volatile
    private var floatingOrbEnabledPref = true
    private var lastTriggerMillis = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        serviceScope.launch {
            AcousticWakeWordEngine.initializeFromBundledSamples(applicationContext)
        }
        serviceScope.launch {
            com.example.data.local.SettingsDataStore(applicationContext).settingsFlow.collect { s ->
                floatingOrbEnabledPref = s.floatingOrbEnabled
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                if (!hasRecordPermission()) {
                    Log.w(TAG, "RECORD_AUDIO missing; stopping foreground service.")
                    stopSelf()
                    return START_NOT_STICKY
                }
                val screenOff = intent?.getBooleanExtra(EXTRA_SCREEN_OFF, true) ?: true
                promoteToForeground()
                if (screenOff) acquireWakeLock() else releaseWakeLock()
                startLocalVadLoop()
                return START_STICKY
            }
        }
    }

    private fun hasRecordPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun promoteToForeground() {
        val notification = buildListeningNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                FOREGROUND_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(FOREGROUND_NOTIFICATION_ID, notification)
        }
        WakeWordBus.updateStatus {
            it.copy(
                isRunning = true,
                statusText = "Listening locally for \"Visitron\""
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocalVadLoop() {
        if (vadJob?.isActive == true) return
        vadJob = serviceScope.launch {
            val sampleRate = 16000
            val minBuffer = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            var audioRecord: AudioRecord? = null
            try {
                fun acquireAudioRecord(): AudioRecord? {
                    val rec = AudioRecord(
                        MediaRecorder.AudioSource.VOICE_RECOGNITION,
                        sampleRate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        minBuffer
                    )
                    return if (rec.state == AudioRecord.STATE_INITIALIZED) {
                        rec.startRecording()
                        rec
                    } else {
                        try {
                            rec.release()
                        } catch (_: Exception) {
                        }
                        null
                    }
                }

                val buffer = ShortArray(minBuffer / 2)
                val ringCapacity = sampleRate * 2 // 2 seconds rolling PCM at 16kHz
                val ringBuffer = ShortArray(ringCapacity)
                var ringWritePos = 0
                var ringFilled = 0
                var consecutiveVoiceFrames = 0

                while (isActive) {
                    // Yield microphone cleanly whenever interactive/loop voice recognition is active
                    if (WakeWordBus.pausedForVoiceSession.value) {
                        try {
                            audioRecord?.stop()
                            audioRecord?.release()
                        } catch (_: Exception) {
                        }
                        audioRecord = null
                        consecutiveVoiceFrames = 0
                        WakeWordBus.updateStatus {
                            it.copy(
                                micLevel = 0f,
                                statusText = "Paused while Visitron is talking with you"
                            )
                        }
                        while (isActive && WakeWordBus.pausedForVoiceSession.value) {
                            delay(160L)
                        }
                        if (!isActive) break
                        WakeWordBus.updateStatus {
                            it.copy(statusText = "Listening locally for \"Visitron\"")
                        }
                        continue
                    }

                    if (audioRecord == null) {
                        if (!hasRecordPermission()) {
                            delay(300L)
                            continue
                        }
                        audioRecord = acquireAudioRecord()
                        if (audioRecord == null) {
                            WakeWordBus.updateStatus {
                                it.copy(statusText = "Waiting for microphone hardware")
                            }
                            delay(500L)
                            continue
                        }
                    }

                    if (spotterActive) {
                        delay(140L)
                        continue
                    }

                    val read = audioRecord.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val sample = buffer[i]
                            val s = sample.toDouble()
                            sumSq += s * s
                            ringBuffer[ringWritePos] = sample
                            ringWritePos = (ringWritePos + 1) % ringCapacity
                            if (ringFilled < ringCapacity) ringFilled++
                        }
                        val rms = sqrt(sumSq / read).toFloat()
                        val normalized = (rms / 3600f).coerceIn(0f, 1f)
                        WakeWordBus.updateStatus { it.copy(micLevel = normalized) }

                        if (rms > 650f) {
                            consecutiveVoiceFrames++
                        } else {
                            // If a short voiced phrase just ended, test against owner's bundled Visitron voice sample
                            if (consecutiveVoiceFrames >= 3 &&
                                ringFilled >= sampleRate / 2 &&
                                System.currentTimeMillis() - lastTriggerMillis > 3200L &&
                                !WakeWordBus.pausedForVoiceSession.value
                            ) {
                                val windowLen = minOf(ringFilled, (sampleRate * 1.75f).toInt())
                                val recentPcm = ShortArray(windowLen)
                                val startIdx = (ringWritePos - windowLen + ringCapacity) % ringCapacity
                                for (k in 0 until windowLen) {
                                    recentPcm[k] = ringBuffer[(startIdx + k) % ringCapacity]
                                }
                                val similarity = AcousticWakeWordEngine.computeWakeWordSimilarity(recentPcm)
                                if (similarity >= 0.87f) {
                                    consecutiveVoiceFrames = 0
                                    triggerFromAcousticTemplate(similarity)
                                    delay(1400L)
                                    continue
                                }
                            }
                            consecutiveVoiceFrames = (consecutiveVoiceFrames - 1).coerceAtLeast(0)
                        }

                        // Voice activity detected locally -> briefly yield mic to on-device spotter
                        if (consecutiveVoiceFrames >= 2 &&
                            System.currentTimeMillis() - lastTriggerMillis > 2800L &&
                            !WakeWordBus.pausedForVoiceSession.value
                        ) {
                            consecutiveVoiceFrames = 0
                            try {
                                audioRecord.stop()
                                audioRecord.release()
                            } catch (_: Exception) {
                            }
                            audioRecord = null

                            triggerOnDeviceSpotter()
                            var waitedMs = 0L
                            while (isActive &&
                                spotterActive &&
                                !WakeWordBus.pausedForVoiceSession.value &&
                                waitedMs < 4400L
                            ) {
                                delay(120L)
                                waitedMs += 120L
                            }
                            if (spotterActive) {
                                spotterActive = false
                                mainHandler.post {
                                    try {
                                        spotterRecognizer?.cancel()
                                    } catch (_: Exception) {
                                    }
                                }
                            }
                        }
                    } else {
                        delay(80L)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Local VAD loop encountered error", e)
            } finally {
                try {
                    audioRecord?.stop()
                    audioRecord?.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun triggerFromAcousticTemplate(similarity: Float) {
        val now = System.currentTimeMillis()
        if (now - lastTriggerMillis < 3500L) return
        lastTriggerMillis = now
        Log.i(TAG, "Activated via owner Visitron voice template (similarity=$similarity)")
        WakeWordBus.updateStatus { it.copy(lastDetectedAt = now) }
        val handledByOrb = notifyOrLaunchAssistant("")
        WakeWordBus.emitWakeWord(
            WakeWordEvent(
                source = "owner_voice_wake_sample",
                trailingCommand = "",
                handledByOrb = handledByOrb,
                timestamp = now
            )
        )
    }

    private fun triggerOnDeviceSpotter() {
        spotterActive = true
        mainHandler.post {
            try {
                spotterRecognizer?.destroy()
                val recognizer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
                ) {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
                } else if (SpeechRecognizer.isRecognitionAvailable(this)) {
                    SpeechRecognizer.createSpeechRecognizer(this)
                } else {
                    spotterActive = false
                    return@post
                }

                spotterRecognizer = recognizer
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}

                    override fun onError(error: Int) {
                        spotterActive = false
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val text = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                        checkMatchAndActivate(text, isFinal = false)
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val matched = matches?.any { checkMatchAndActivate(it, isFinal = true) } ?: false
                        if (!matched) {
                            spotterActive = false
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
                recognizer.startListening(intent)
            } catch (e: Exception) {
                Log.e(TAG, "On-device spotter failed", e)
                spotterActive = false
            }
        }
    }

    private fun checkMatchAndActivate(candidate: String, isFinal: Boolean): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastTriggerMillis < 3500L) return false
        val result = WakeWordMatcher.evaluate(candidate)
        if (!result.matched) return false

        // Wait briefly for full trailing command if user only spoke "Visitron" in partial text
        if (!isFinal && result.trailingCommand.isBlank()) {
            return false
        }

        lastTriggerMillis = now
        spotterActive = false
        mainHandler.post {
            try {
                spotterRecognizer?.cancel()
            } catch (_: Exception) {
            }
        }

        WakeWordBus.updateStatus { it.copy(lastDetectedAt = now) }
        val handledByOrb = notifyOrLaunchAssistant(result.trailingCommand)
        WakeWordBus.emitWakeWord(
            WakeWordEvent(
                source = "voice_wake_word",
                trailingCommand = result.trailingCommand,
                handledByOrb = handledByOrb,
                timestamp = now
            )
        )
        return true
    }

    /**
     * Returns true when Visitron opened directly as a floating glowing orb over another app
     * so we don't also hijack the user's current screen with MainActivity.
     */
    private fun notifyOrLaunchAssistant(trailingCommand: String): Boolean {
        val coordinator = VisitronAssistantCoordinator.getInstance(applicationContext)
        val canUseFloatingOrb = !coordinator.isMainUiVisible() &&
            floatingOrbEnabledPref &&
            BatteryAndPermissionHelper.hasOverlayPermission(this)

        if (canUseFloatingOrb) {
            WakeWordBus.setPausedForVoiceSession(true)
            coordinator.activateFromWakeWord(
                trailingCommand = trailingCommand,
                preferFloatingOrb = true
            )
            return true
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            putExtra(EXTRA_WAKE_TRIGGERED, true)
            putExtra(EXTRA_TRAILING_COMMAND, trailingCommand)
        }
        val pendingLaunch = PendingIntent.getActivity(
            this,
            101,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Post actionable high-priority notification (respects Android background activity & Android 14+ intent restrictions)
        val alertNotification = NotificationCompat.Builder(this, CHANNEL_ALERT_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.wake_word_triggered_title))
            .setContentText(getString(R.string.wake_word_triggered_body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(pendingLaunch)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(ALERT_NOTIFICATION_ID, alertNotification)

        try {
            startActivity(launchIntent)
        } catch (e: Exception) {
            // Android 10+ may restrict background starts; actionable notification remains visible.
            Log.i(TAG, "Direct activity launch restricted by OS; posted actionable activation notification.", e)
        }
        return false
    }

    private fun buildListeningNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_WAKE_TRIGGERED, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, VisitronWakeWordService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_LISTENING_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.wake_word_listening_title))
            .setContentText(getString(R.string.wake_word_listening_body))
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .addAction(0, "Activate", openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val listeningChannel = NotificationChannel(
                CHANNEL_LISTENING_ID,
                getString(R.string.wake_word_notification_channel),
                NotificationManager.IMPORTANCE_LOW
            )
            val alertChannel = NotificationChannel(
                CHANNEL_ALERT_ID,
                getString(R.string.wake_word_alert_channel),
                NotificationManager.IMPORTANCE_HIGH
            )
            nm.createNotificationChannel(listeningChannel)
            nm.createNotificationChannel(alertChannel)
        }
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Visitron::WakeWordLock").apply {
            acquire(30 * 60 * 1000L) // bounded 30-min wake lock refreshable while service active
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        }
        wakeLock = null
    }

    override fun onDestroy() {
        vadJob?.cancel()
        releaseWakeLock()
        mainHandler.post {
            try {
                spotterRecognizer?.destroy()
            } catch (_: Exception) {
            }
        }
        WakeWordBus.updateStatus {
            it.copy(
                isRunning = false,
                statusText = "Background listening paused",
                micLevel = 0f
            )
        }
        serviceScope.cancel()
        super.onDestroy()
    }
}
