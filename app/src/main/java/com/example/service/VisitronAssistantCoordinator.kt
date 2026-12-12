package com.example.service

import android.content.Context
import android.net.Uri
import android.speech.SpeechRecognizer
import android.util.Log
import com.example.ai.AiErrorHelper
import com.example.ai.DefaultChatMatcher
import com.example.ai.DeviceActionCommandEngine
import com.example.ai.DeviceActionIntent
import com.example.ai.MessagingCommandEngine
import com.example.ai.MessagingIntent
import com.example.ai.OfflineSmartUtilities
import com.example.ai.PersonalStyleEngine
import com.example.ai.ScreenGestureAction
import com.example.ai.VisitronAiEngine
import com.example.ai.VisitronCommand
import com.example.ai.VisitronPersonality
import com.example.data.local.SettingsDataStore
import com.example.data.local.VisitronDatabase
import com.example.data.local.VisitronLocalRepository
import com.example.model.AssistantState
import com.example.model.IncomingNotificationPreview
import com.example.model.MessagingChannel
import com.example.model.PendingOutboundDraft
import com.example.model.PersonalStyleProfile
import com.example.model.UiSfxType
import com.example.model.VisitronSettings
import com.example.voice.HandsFreeLoopGuard
import com.example.voice.LoopErrorAction
import com.example.voice.SoftGlassSoundEngine
import com.example.voice.VisitronVoiceManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

private const val COORD_TAG = "VisitronCoordinator"

/**
 * Unified process-wide runtime coordinator driving voice recognition, continuous hands-free loop,
 * soft glass chimes, floating glowing orb overlay over apps, and cross-app / Accessibility execution.
 * Shared seamlessly between VisitronViewModel (in-app) and VisitronWakeWordService (over apps).
 */
class VisitronAssistantCoordinator private constructor(context: Context) {

    val appContext: Context = context.applicationContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val settingsStore = SettingsDataStore(appContext)
    val repository = VisitronLocalRepository(VisitronDatabase.getInstance(appContext))
    val aiEngine = VisitronAiEngine()
    val voiceManager = VisitronVoiceManager(appContext, scope)
    private val loopGuard = HandsFreeLoopGuard(maxConsecutiveSilenceErrors = 2)

    val fullScreenOpen = MutableStateFlow(false)
    val floatingOrbVisible = MutableStateFlow(false)
    val handsFreeLoopActive = MutableStateFlow(false)
    val inChatVoiceSession = MutableStateFlow(false)
    val isThinking = MutableStateFlow(false)
    val isSleeping = MutableStateFlow(false)
    val liveTranscript = MutableStateFlow("")
    val streamingReply = MutableStateFlow("")
    val lastReply = MutableStateFlow("")
    val pendingOutboundDraft = MutableStateFlow<PendingOutboundDraft?>(null)
    val activeReminderLabel = MutableStateFlow<String?>(null)
    val errorMessage = MutableStateFlow<String?>(null)
    val statusBanner = MutableStateFlow<String?>(null)
    val spotifyLinkedPulse = MutableStateFlow<Boolean?>(null)

    @Volatile
    private var mainUiForeground: Boolean = false
    @Volatile
    private var lastWakeAtMillis: Long = 0L
    @Volatile
    private var lastWakeCommand: String = ""
    private var activeAiJob: Job? = null
    private var relistenJob: Job? = null
    @Volatile
    private var activeReplyId: Long = 0L

    private val orbOverlay: VisitronFloatingOrbOverlay by lazy {
        VisitronFloatingOrbOverlay(
            context = appContext,
            onToggleMic = { toggleVoiceCapture(fromFloatingOrb = true) },
            onCloseOrb = { dismissFloatingOrb() },
            onExpandApp = {
                floatingOrbVisible.value = false
                orbOverlay.hide()
                openFullScreenAssistant(startListeningImmediately = false)
                try {
                    val bringFront = android.content.Intent(appContext, com.example.MainActivity::class.java).apply {
                        addFlags(
                            android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                                android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                        )
                    }
                    appContext.startActivity(bringFront)
                } catch (_: Exception) {
                }
            }
        )
    }

    val assistantState: StateFlow<AssistantState> = combine(
        voiceManager.isListening,
        isThinking,
        voiceManager.isSpeaking,
        isSleeping
    ) { listening, thinking, speaking, sleeping ->
        when {
            listening -> AssistantState.LISTENING
            thinking -> AssistantState.THINKING
            speaking -> AssistantState.SPEAKING
            sleeping -> AssistantState.SLEEPING
            else -> AssistantState.IDLE
        }
    }.stateIn(scope, SharingStarted.Eagerly, AssistantState.IDLE)

    init {
        SoftGlassSoundEngine.preload(appContext)

        scope.launch {
            settingsStore.settingsFlow.collect { s ->
                SoftGlassSoundEngine.soundEnabled = s.soundEffectsEnabled
            }
        }

        // Sync live voice state & captions continuously into the floating glowing orb
        scope.launch {
            combine(
                assistantState,
                voiceManager.audioLevel,
                liveTranscript,
                combine(streamingReply, lastReply, handsFreeLoopActive) { s, l, loop ->
                    Triple(s, l, loop)
                }
            ) { state, audio, transcript, (stream, last, loop) ->
                val replyText = stream.ifBlank { last }
                listOf(state, audio, transcript, replyText, loop)
            }.collect { packed ->
                val state = packed[0] as AssistantState
                val audio = packed[1] as Float
                val transcript = packed[2] as String
                val replyText = packed[3] as String
                val loop = packed[4] as Boolean
                if (floatingOrbVisible.value || orbOverlay.isShowing()) {
                    orbOverlay.updateState(state, audio, transcript, replyText, loop)
                }
            }
        }
    }

    fun isMainUiVisible(): Boolean = mainUiForeground

    fun setMainUiVisible(visible: Boolean) {
        mainUiForeground = visible
        if (visible) {
            if (floatingOrbVisible.value || orbOverlay.isShowing()) {
                floatingOrbVisible.value = false
                orbOverlay.hide()
            }
        } else {
            // If user leaves Visitron (e.g., Visitron opened YouTube or Instagram) while hands-free loop
            // is running, smoothly summon the Floating Glowing Orb over the new app!
            val keepSessionAlive = handsFreeLoopActive.value ||
                voiceManager.isListening.value ||
                voiceManager.isSpeaking.value
            if (keepSessionAlive) {
                scope.launch {
                    val settings = settingsStore.settingsFlow.first()
                    if (settings.floatingOrbEnabled && BatteryAndPermissionHelper.hasOverlayPermission(appContext)) {
                        showFloatingOrb()
                    }
                }
            }
        }
    }

    fun playUiSound(type: UiSfxType) {
        SoftGlassSoundEngine.play(appContext, type)
    }

    fun showFloatingOrb() {
        if (!BatteryAndPermissionHelper.hasOverlayPermission(appContext)) return
        floatingOrbVisible.value = true
        orbOverlay.show()
        orbOverlay.updateState(
            state = assistantState.value,
            audioLevel = voiceManager.audioLevel.value,
            transcript = liveTranscript.value,
            reply = streamingReply.value.ifBlank { lastReply.value },
            loopActive = handsFreeLoopActive.value
        )
    }

    fun dismissFloatingOrb() {
        floatingOrbVisible.value = false
        orbOverlay.hide()
        stopHandsFreeSession(restoreWakeWord = true)
    }

    fun activateFromWakeWord(
        trailingCommand: String = "",
        preferFloatingOrb: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        val normalizedCmd = trailingCommand.trim().lowercase()
        if (now - lastWakeAtMillis < 950L && normalizedCmd == lastWakeCommand) {
            return
        }
        lastWakeAtMillis = now
        lastWakeCommand = normalizedCmd

        scope.launch {
            val settings = settingsStore.settingsFlow.first()
            val lastIdx = settingsStore.lastGreetingIndexFlow.first()
            val (chosenIdx, greeting) = VisitronPersonality.pickNextGreeting(
                lastIndex = lastIdx,
                favoriteIndex = settings.favoriteGreetingIndex,
                preferredName = settings.preferredName
            )
            settingsStore.setLastGreetingIndex(chosenIdx)

            isSleeping.value = false
            loopGuard.onWakeWordActivated(settings.continuousVoiceLoop)
            handsFreeLoopActive.value = loopGuard.isLoopActive
            liveTranscript.value = if (trailingCommand.isNotBlank()) "Visitron $trailingCommand" else ""

            val canDrawOverlay = BatteryAndPermissionHelper.hasOverlayPermission(appContext)
            val useOrb = (preferFloatingOrb || !mainUiForeground) &&
                settings.floatingOrbEnabled &&
                canDrawOverlay

            if (useOrb) {
                showFloatingOrb()
            } else {
                fullScreenOpen.value = true
            }

            if (settings.soundEffectsEnabled) {
                playUiSound(UiSfxType.WAKE_CHIME)
            }

            if (trailingCommand.isNotBlank()) {
                val quickDisplay = if (useOrb) "Visitron • Processing..." else greeting
                streamingReply.value = quickDisplay
                lastReply.value = quickDisplay
                if (!useOrb) {
                    repository.saveMessage("visitron", greeting, emotionTag = "romantic")
                }
                handleUserUtterance(trailingCommand, speakGreetingFirst = false)
            } else {
                val spokenWakeGreeting = if (useOrb) {
                    "Jiiii ${settings.preferredName}... boliye!"
                } else {
                    greeting
                }
                speakAndStreamReply(
                    fullReply = spokenWakeGreeting,
                    settings = settings,
                    emotionTag = "romantic",
                    interruptCurrent = true,
                    persistMessage = !useOrb
                )
            }
        }
    }

    fun openFullScreenAssistant(startListeningImmediately: Boolean = false) {
        scope.launch {
            val settings = settingsStore.settingsFlow.first()
            isSleeping.value = false
            floatingOrbVisible.value = false
            orbOverlay.hide()
            fullScreenOpen.value = true

            if (lastReply.value.isBlank()) {
                val lastIdx = settingsStore.lastGreetingIndexFlow.first()
                val (chosenIdx, greeting) = VisitronPersonality.pickNextGreeting(
                    lastIndex = lastIdx,
                    favoriteIndex = settings.favoriteGreetingIndex,
                    preferredName = settings.preferredName
                )
                settingsStore.setLastGreetingIndex(chosenIdx)
                if (!startListeningImmediately) {
                    speakAndStreamReply(
                        fullReply = greeting,
                        settings = settings,
                        emotionTag = "romantic",
                        interruptCurrent = true,
                        persistMessage = false
                    )
                } else {
                    lastReply.value = greeting
                    streamingReply.value = greeting
                }
            }

            if (startListeningImmediately && BatteryAndPermissionHelper.hasMicrophonePermission(appContext)) {
                startVoiceCapture(fromInChat = false)
            }
        }
    }

    fun dismissFullScreenAssistant() {
        fullScreenOpen.value = false
        stopHandsFreeSession(restoreWakeWord = true)
    }

    fun stopHandsFreeSession(restoreWakeWord: Boolean = true) {
        relistenJob?.cancel()
        relistenJob = null
        loopGuard.onExplicitStop()
        handsFreeLoopActive.value = false
        inChatVoiceSession.value = false
        voiceManager.stopListening()
        voiceManager.stopSpeaking()
        if (restoreWakeWord) {
            resumeWakeWordIfEnabled()
        }
    }

    fun toggleVoiceCapture(fromFloatingOrb: Boolean = false, fromInChat: Boolean = false) {
        val state = assistantState.value
        when (state) {
            AssistantState.SPEAKING -> {
                voiceManager.stopSpeaking()
                startVoiceCapture(fromFloatingOrb = fromFloatingOrb, fromInChat = fromInChat)
            }
            AssistantState.LISTENING -> {
                playUiSound(UiSfxType.LISTEN_STOP)
                stopHandsFreeSession(restoreWakeWord = true)
            }
            else -> {
                startVoiceCapture(fromFloatingOrb = fromFloatingOrb, fromInChat = fromInChat)
            }
        }
    }

    fun startVoiceCapture(
        fromFloatingOrb: Boolean = false,
        fromInChat: Boolean = false,
        isAutoLoopTurn: Boolean = false
    ) {
        if (!BatteryAndPermissionHelper.hasMicrophonePermission(appContext)) {
            errorMessage.value = "Microphone permission is required so Visitron can hear you, Boss."
            return
        }

        relistenJob?.cancel()
        relistenJob = null

        val wasWakeListening = WakeWordBus.status.value.isRunning && !WakeWordBus.pausedForVoiceSession.value
        if (WakeWordBus.status.value.isRunning) {
            WakeWordBus.setPausedForVoiceSession(true)
        }

        scope.launch {
            val settings = settingsStore.settingsFlow.first()
            if (wasWakeListening) {
                delay(140L)
            }

            if (fromFloatingOrb) {
                showFloatingOrb()
            }
            if (fromInChat) {
                inChatVoiceSession.value = true
            }
            if (!isAutoLoopTurn) {
                loopGuard.onUserStartedVoice(settings.continuousVoiceLoop)
                handsFreeLoopActive.value = loopGuard.isLoopActive
            }

            errorMessage.value = null
            isSleeping.value = false
            liveTranscript.value = ""

            voiceManager.startListening(
                languagePreference = settings.languagePreference,
                playChime = settings.soundEffectsEnabled,
                onPartial = { partial ->
                    liveTranscript.value = partial
                },
                onFinal = { finalTranscript ->
                    loopGuard.onTranscriptReceived()
                    liveTranscript.value = finalTranscript
                    handleUserUtterance(finalTranscript)
                },
                onError = { errorCode, msg ->
                    val isSilence = errorCode == SpeechRecognizer.ERROR_NO_MATCH ||
                        errorCode == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    when (loopGuard.onRecognizerError(isSilence)) {
                        LoopErrorAction.RETRY_SILENTLY -> {
                            liveTranscript.value = "Boliye ${settings.preferredName}..."
                            relistenJob?.cancel()
                            relistenJob = scope.launch {
                                delay(260L)
                                if (loopGuard.isLoopActive && hasActiveVoiceSurface()) {
                                    startVoiceCapture(
                                        fromFloatingOrb = floatingOrbVisible.value,
                                        fromInChat = inChatVoiceSession.value,
                                        isAutoLoopTurn = true
                                    )
                                }
                            }
                        }
                        LoopErrorAction.STOP_ON_SILENCE_LIMIT -> {
                            handsFreeLoopActive.value = false
                            playUiSound(UiSfxType.LISTEN_STOP)
                            streamingReply.value = "Listening paused — say \"Visitron\" or tap mic anytime, ${settings.preferredName}."
                            if (!floatingOrbVisible.value) {
                                statusBanner.value = "Hands-free mic paused after silence."
                            }
                            resumeWakeWordIfEnabled()
                        }
                        LoopErrorAction.STOP_AND_SHOW_ERROR -> {
                            handsFreeLoopActive.value = false
                            errorMessage.value = msg
                            resumeWakeWordIfEnabled()
                        }
                    }
                }
            )
        }
    }

    private fun hasActiveVoiceSurface(): Boolean {
        return fullScreenOpen.value || floatingOrbVisible.value || inChatVoiceSession.value
    }

    fun resumeWakeWordIfEnabled() {
        WakeWordBus.setPausedForVoiceSession(false)
        scope.launch {
            val settings = settingsStore.settingsFlow.first()
            if (settings.wakeWordEnabled &&
                BatteryAndPermissionHelper.hasMicrophonePermission(appContext) &&
                !WakeWordBus.status.value.isRunning
            ) {
                VisitronWakeWordService.start(appContext, settings.screenOffListening)
            }
        }
    }

    fun stopSpeaking() {
        relistenJob?.cancel()
        loopGuard.onExplicitStop()
        handsFreeLoopActive.value = false
        voiceManager.stopSpeaking()
        resumeWakeWordIfEnabled()
    }

    fun speakMessage(text: String) {
        scope.launch {
            val settings = settingsStore.settingsFlow.first()
            voiceManager.speak(text, settings)
        }
    }

    fun sendTextMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return
        liveTranscript.value = trimmed
        handleUserUtterance(trimmed)
    }

    private fun handleUserUtterance(
        rawText: String,
        speakGreetingFirst: Boolean = false
    ) {
        scope.launch {
            val settings = settingsStore.settingsFlow.first()
            errorMessage.value = null

            // Check if user wants to open/close floating orb explicitly
            val lower = rawText.lowercase()
            if (lower.contains("floating orb") || lower.contains("orb dikhao")) {
                if (lower.contains("band") || lower.contains("close") || lower.contains("off") || lower.contains("hide")) {
                    dismissFloatingOrb()
                    return@launch
                } else {
                    if (BatteryAndPermissionHelper.hasOverlayPermission(appContext)) {
                        showFloatingOrb()
                        speakAndStreamReply("Ji ${settings.preferredName}, floating orb activate kar diya hai!", settings, "excited")
                    } else {
                        BatteryAndPermissionHelper.openOverlaySettings(appContext)
                        speakAndStreamReply("${settings.preferredName}, floating orb ke liye Display Over Apps allow kar dijiye!", settings, "warm")
                    }
                    return@launch
                }
            }

            // If a drafted reply sheet is waiting for voice confirmation ("send" / "bhej do")
            val pending = pendingOutboundDraft.value
            if (pending != null && !pending.isGenerating && (
                    lower == "send" || lower == "send it" || lower == "bhej do" ||
                        lower == "haan bhej do" || lower == "confirm" || lower == "yes send"
                    )
            ) {
                confirmAndSendCurrentDraft()
                return@launch
            }

            when (VisitronPersonality.detectVoiceCommand(rawText)) {
                VisitronCommand.ListenPrompt -> {
                    val reply = "Haanji ${settings.preferredName}... main dhyan se sun rahi hoon, boliye!"
                    repository.saveMessage("user", rawText)
                    speakAndStreamReply(reply, settings, "attentive")
                    return@launch
                }
                VisitronCommand.StopSpeaking -> {
                    relistenJob?.cancel()
                    loopGuard.onExplicitStop()
                    handsFreeLoopActive.value = false
                    voiceManager.stopSpeaking()
                    voiceManager.stopListening()
                    playUiSound(UiSfxType.LISTEN_STOP)
                    streamingReply.value = "Ji ${settings.preferredName}, ruk gayi."
                    resumeWakeWordIfEnabled()
                    return@launch
                }
                VisitronCommand.RepeatLast -> {
                    val toRepeat = lastReply.value.ifBlank {
                        repository.getRecentMessages(6).lastOrNull { it.role == "visitron" }?.content
                            ?: "Abhi tak maine kuch kaha nahi tha, ${settings.preferredName}."
                    }
                    speakAndStreamReply(toRepeat, settings, "warm", persistMessage = false)
                    return@launch
                }
                VisitronCommand.LowerVolume -> {
                    val pct = voiceManager.lowerMediaVolume()
                    val reply = "Volume kam kar diya hai ${settings.preferredName}, ab $pct% par hai."
                    repository.saveMessage("user", rawText)
                    speakAndStreamReply(reply, settings, "warm")
                    return@launch
                }
                VisitronCommand.GoodNight -> {
                    relistenJob?.cancel()
                    loopGuard.onExplicitStop()
                    handsFreeLoopActive.value = false
                    val reply = "Good night ${settings.preferredName}... ❤️ Sweet dreams! Jab bhi yaad aaye, bas 'Visitron' bol dena."
                    repository.saveMessage("user", rawText)
                    isSleeping.value = true
                    speakAndStreamReply(reply, settings, "romantic")
                    return@launch
                }
                null -> Unit
            }

            val customChats = repository.getCustomDefaultChats()

            // 0A. Messaging, Instagram DM, Auto-Reply & "Reply This Person"
            val messagingIntent = MessagingCommandEngine.parse(rawText)
            if (messagingIntent != null) {
                val matchingCustom = DefaultChatMatcher.matchCustomDefault(rawText, customChats)
                if (matchingCustom != null) {
                    repository.incrementCustomChatUsage(matchingCustom.id)
                }
                repository.saveMessage("user", rawText)
                handleMessagingIntent(
                    intent = messagingIntent,
                    settings = settings,
                    speakGreetingFirst = speakGreetingFirst
                )
                return@launch
            }

            // 0B. Screen Gestures, Close Application, YouTube Search, Spotify, Alarms, Accessibility
            val actionIntent = DeviceActionCommandEngine.parse(rawText)
            if (actionIntent != null) {
                val matchingCustom = DefaultChatMatcher.matchCustomDefault(rawText, customChats)
                if (matchingCustom != null) {
                    repository.incrementCustomChatUsage(matchingCustom.id)
                }
                val outcome = DeviceActionExecutor.execute(
                    context = appContext,
                    intentAction = actionIntent,
                    settings = settings,
                    fallbackDraftText = pendingOutboundDraft.value?.draftedBody.orEmpty().ifBlank { lastReply.value }
                )
                outcome.spotifyLinked?.let { spotifyLinkedPulse.value = it }
                outcome.localReminderToSchedule?.let { scheduleLocalReminder(it, settings) }
                if (settings.memoryEnabled && actionIntent is DeviceActionIntent.SetReminder) {
                    repository.saveMemoryFact("Reminder", actionIntent.title)
                }
                if (settings.soundEffectsEnabled) {
                    playUiSound(UiSfxType.ACTION_SUCCESS)
                }
                repository.saveMessage("user", rawText)
                // For quick visual screen swipes, keep speech concise so continuous loop feels lightning fast!
                val spokenReply = if (actionIntent is DeviceActionIntent.ScreenGesture &&
                    actionIntent.gesture != ScreenGestureAction.CLOSE_CURRENT_APP &&
                    floatingOrbVisible.value
                ) {
                    "Done!"
                } else {
                    outcome.replyText
                }
                speakAndStreamReply(
                    fullReply = spokenReply,
                    settings = settings,
                    emotionTag = "excited",
                    interruptCurrent = !speakGreetingFirst
                )
                return@launch
            }

            // 1. Saved Default Chats Folder
            val customHit = DefaultChatMatcher.matchCustomDefault(rawText, customChats)
            if (customHit != null) {
                val chosenCustomReply = DefaultChatMatcher.pickReplyFromCustomChat(customHit, lastReply.value)
                repository.incrementCustomChatUsage(customHit.id)
                repository.saveMessage("user", rawText)
                speakAndStreamReply(
                    fullReply = chosenCustomReply,
                    settings = settings,
                    emotionTag = "romantic",
                    interruptCurrent = !speakGreetingFirst
                )
                return@launch
            }

            // 2. Offline Smart Utilities
            val deviceSnapshot = OfflineSmartUtilities.captureDeviceSnapshot(appContext)
            val utilityReply = OfflineSmartUtilities.tryResolve(rawText, settings, deviceSnapshot)
            if (utilityReply != null) {
                repository.saveMessage("user", rawText)
                speakAndStreamReply(
                    fullReply = utilityReply,
                    settings = settings,
                    emotionTag = "warm",
                    interruptCurrent = !speakGreetingFirst
                )
                return@launch
            }

            // 3. Built-in Hinglish Conversational Matcher
            val builtInRefreshes = repository.getBuiltInRefreshes()
            val defaultReply = DefaultChatMatcher.match(
                rawInput = rawText,
                settings = settings,
                lastReply = lastReply.value,
                builtInRefreshes = builtInRefreshes
            )
            if (defaultReply != null) {
                repository.saveMessage("user", rawText)
                speakAndStreamReply(
                    fullReply = defaultReply,
                    settings = settings,
                    emotionTag = "romantic",
                    interruptCurrent = !speakGreetingFirst
                )
                return@launch
            }

            // 4. Optional Memory + Live Gemini AI
            if (settings.memoryEnabled) {
                extractOptionalMemory(rawText)?.let { (k, v) ->
                    repository.saveMemoryFact(k, v)
                }
            }
            repository.saveMessage("user", rawText)

            activeAiJob?.cancel()
            activeAiJob = scope.launch {
                isThinking.value = true
                streamingReply.value = ""
                try {
                    val history = repository.getRecentMessages(14).dropLast(1)
                    val facts = if (settings.memoryEnabled) repository.getMemoryFacts() else emptyList()
                    val reply = aiEngine.streamReply(
                        userMessage = rawText,
                        history = history,
                        settings = settings,
                        memoryFacts = facts,
                        onPartialText = { _ -> }
                    )
                    isThinking.value = false

                    val trimmedWords = rawText.trim().split(Regex("\\s+")).size
                    if (settings.autoSaveQuickChats &&
                        trimmedWords in 1..6 &&
                        reply.length in 4..260
                    ) {
                        repository.saveCustomDefaultChat(
                            triggerPhrase = rawText.trim(),
                            variations = "",
                            replyText = reply
                        )
                    }

                    speakAndStreamReply(
                        fullReply = reply,
                        settings = settings,
                        emotionTag = "warm",
                        interruptCurrent = !speakGreetingFirst
                    )
                } catch (e: TimeoutCancellationException) {
                    isThinking.value = false
                    Log.e(COORD_TAG, "Gemini request timed out", e)
                    errorMessage.value = "Network slow lag raha hai, Boss. Request timed out — please try again."
                } catch (e: CancellationException) {
                    isThinking.value = false
                    throw e
                } catch (e: Exception) {
                    isThinking.value = false
                    val detail = AiErrorHelper.describeFailure(e)
                    Log.e(COORD_TAG, "Gemini response failed: $detail", e)
                    errorMessage.value = detail
                }
            }
        }
    }

    private fun speakAndStreamReply(
        fullReply: String,
        settings: VisitronSettings,
        emotionTag: String = "romantic",
        interruptCurrent: Boolean = true,
        persistMessage: Boolean = true,
        syncToKeyboard: Boolean = true
    ) {
        val replyId = System.nanoTime()
        activeReplyId = replyId
        val savedFlag = AtomicBoolean(false)
        val words = fullReply.trim().split(Regex("\\s+")).filter { it.isNotBlank() }

        lastReply.value = fullReply
        if (syncToKeyboard) {
            VisitronKeyboardBus.updateLatestDraft(fullReply)
        }
        streamingReply.value = if (words.isNotEmpty()) words.first() else fullReply

        voiceManager.speak(
            text = fullReply,
            settings = settings,
            interruptCurrent = interruptCurrent,
            onProgress = { progress ->
                if (activeReplyId != replyId || words.isEmpty()) return@speak
                val revealedCount = if (progress >= 0.98f) {
                    words.size
                } else {
                    ((progress * words.size).toInt() + 1).coerceIn(1, words.size)
                }
                streamingReply.value = words.take(revealedCount).joinToString(" ")
            },
            onFinished = { completedFully ->
                if (savedFlag.compareAndSet(false, true)) {
                    val shownText = if (completedFully) {
                        fullReply
                    } else {
                        streamingReply.value.ifBlank { fullReply }
                    }
                    if (activeReplyId == replyId) {
                        streamingReply.value = shownText
                    }
                    if (persistMessage) {
                        scope.launch {
                            repository.saveMessage("visitron", shownText, emotionTag)
                        }
                    }

                    // Continuous hands-free loop: automatically reopen mic after finishing reply!
                    val shouldLoop = loopGuard.shouldAutoRelistenAfterReply(
                        completedFully = completedFully,
                        isSleeping = isSleeping.value,
                        hasActiveSurface = hasActiveVoiceSurface()
                    )
                    if (shouldLoop) {
                        relistenJob?.cancel()
                        relistenJob = scope.launch {
                            delay(340L)
                            if (loopGuard.isLoopActive &&
                                !isSleeping.value &&
                                !voiceManager.isSpeaking.value &&
                                !voiceManager.isListening.value &&
                                hasActiveVoiceSurface()
                            ) {
                                startVoiceCapture(
                                    fromFloatingOrb = floatingOrbVisible.value,
                                    fromInChat = inChatVoiceSession.value,
                                    isAutoLoopTurn = true
                                )
                            }
                        }
                    } else if (!loopGuard.isLoopActive) {
                        resumeWakeWordIfEnabled()
                    }
                }
            }
        )
    }

    private fun scheduleLocalReminder(
        scheduled: ScheduledLocalReminder,
        settings: VisitronSettings
    ) {
        activeReminderLabel.value = scheduled.title
        scope.launch {
            delay(scheduled.delayMillis.coerceAtLeast(1000L))
            activeReminderLabel.value = null
            val alertSpeech = if (scheduled.isTimerCountdown) {
                "${settings.preferredName}! Aapka timer complete ho gaya hai: ${scheduled.title}"
            } else {
                "${settings.preferredName}, yaad dila rahi hoon ❤️ ${scheduled.title}"
            }
            statusBanner.value = alertSpeech
            speakAndStreamReply(
                fullReply = alertSpeech,
                settings = settings,
                emotionTag = "excited",
                interruptCurrent = true,
                persistMessage = true
            )
        }
    }

    private fun extractOptionalMemory(input: String): Pair<String, String>? {
        val lower = input.lowercase()
        return when {
            lower.startsWith("remember ") -> "Note" to input.drop(9).trim()
            lower.contains("yaad rakhna ") -> "Preference" to input.substringAfter("yaad rakhna ").trim()
            lower.contains("mera naam ") -> "Owner Name" to input.substringAfter("mera naam ").trim()
            else -> null
        }
    }

    private suspend fun handleMessagingIntent(
        intent: MessagingIntent,
        settings: VisitronSettings,
        speakGreetingFirst: Boolean
    ) {
        val styleProfile = settingsStore.personalStyleFlow.first()
        val ownerName = settings.preferredName.ifBlank { "Boss" }

        when (intent) {
            is MessagingIntent.OpenMessagingApp -> {
                val ok = MessagingChannelExecutor.openChannelApp(
                    context = appContext,
                    channel = intent.channel,
                    preferDirectInbox = intent.preferDirectInbox
                )
                val label = if (intent.preferDirectInbox && intent.channel == MessagingChannel.INSTAGRAM) {
                    "Instagram DM"
                } else {
                    intent.channel.displayName
                }
                val msg = if (ok) {
                    if (settings.soundEffectsEnabled) playUiSound(UiSfxType.ACTION_SUCCESS)
                    "Ji $ownerName, $label open kar diya hai!"
                } else {
                    "Sorry $ownerName, device par $label app nahi mila."
                }
                speakAndStreamReply(msg, settings, "warm", interruptCurrent = !speakGreetingFirst)
            }

            is MessagingIntent.SetAutoReply -> {
                settingsStore.setAutoReplyEnabled(intent.enabled)
                val notifOk = VisitronNotificationListenerService.isNotificationAccessEnabled(appContext)
                val msg = if (intent.enabled) {
                    if (notifOk) {
                        "Ji $ownerName, Auto Reply ON kar diya hai! Ab WhatsApp, Instagram, SMS aur Gmail par aane wali chats ka reply aapki style me khud jayega."
                    } else {
                        VisitronNotificationListenerService.openNotificationAccessSettings(appContext)
                        "Ji $ownerName, Auto Reply ON kar diya hai — bas ab Notification Access allow kar dijiye taaki aane wali chats par khud reply ho sake."
                    }
                } else {
                    "Ji $ownerName, Auto Reply OFF kar diya hai. Ab koi bhi message aapki permission ke bina nahi jayega."
                }
                speakAndStreamReply(msg, settings, "warm", interruptCurrent = !speakGreetingFirst)
            }

            MessagingIntent.ReadIncomingInbox -> {
                val items = filterEnabledIncoming(NotificationInboxBus.notifications.value, styleProfile)
                val reply = if (items.isEmpty()) {
                    if (!VisitronNotificationListenerService.isNotificationAccessEnabled(appContext)) {
                        "$ownerName, naye WhatsApp, Instagram, SMS ya Gmail alerts padhne ke liye Settings -> Style & Links se Notification Bridge enable kar dijiye!"
                    } else {
                        "$ownerName, abhi koi naya unread message notification nahi hai."
                    }
                } else {
                    val summary = items.take(3).joinToString(" ") { item ->
                        "${item.channel.displayName} par ${item.senderName} ne likha hai: \"${item.messageText.take(80)}\"."
                    }
                    "$ownerName, abhi ${items.size} incoming messages hain. $summary Kisi ka reply aapki style me bheju?"
                }
                speakAndStreamReply(reply, settings, "attentive", interruptCurrent = !speakGreetingFirst)
            }

            is MessagingIntent.ReplyToLatestIncoming -> {
                val items = filterEnabledIncoming(NotificationInboxBus.notifications.value, styleProfile)
                val matched = items.firstOrNull { item ->
                    val channelOk = intent.channel == null || item.channel == intent.channel
                    val senderOk = intent.senderHint.isBlank() ||
                        item.senderName.contains(intent.senderHint, ignoreCase = true)
                    channelOk && senderOk
                } ?: items.firstOrNull { intent.channel == null || it.channel == intent.channel }

                if (matched == null) {
                    // Contextual fallback: if user is already viewing a chat ("reply this person saying ...")
                    if (intent.instructionHint.isNotBlank()) {
                        val drafted = generateStyledDraftWithFallback(
                            profile = styleProfile,
                            ownerName = ownerName,
                            channel = intent.channel ?: MessagingChannel.INSTAGRAM,
                            recipientName = intent.senderHint.ifBlank { "Friend" },
                            instructionOrTopic = intent.instructionHint,
                            incomingMessage = ""
                        )
                        val kbResult = VisitronKeyboardBus.typeOrCopyText(appContext, drafted.body)
                        val replyMsg = if (kbResult.typedDirectly) {
                            "Done $ownerName ❤️ Visitron Keyboard se seedha reply type kar diya hai: \"${drafted.body}\""
                        } else {
                            "Ji $ownerName, reply clipboard aur Visitron Keyboard par ready kar diya hai: \"${drafted.body}\". Chat box me 1-tap paste ya Type Draft kar dein!"
                        }
                        speakAndStreamReply(replyMsg, settings, "warm", interruptCurrent = !speakGreetingFirst, syncToKeyboard = false)
                        return
                    }

                    if (intent.channel != null && intent.senderHint.isNotBlank()) {
                        prepareOutboundCompose(
                            channel = intent.channel,
                            recipientQuery = intent.senderHint,
                            topicOrText = intent.instructionHint,
                            settings = settings,
                            styleProfile = styleProfile,
                            speakGreetingFirst = speakGreetingFirst
                        )
                        return
                    }

                    val missingMsg = if (!VisitronNotificationListenerService.isNotificationAccessEnabled(appContext)) {
                        "$ownerName, active incoming message par reply karne ke liye Notification Bridge enable karein, ya bolein 'reply this person saying ...'!"
                    } else {
                        "$ownerName, abhi koi unread message notification pending nahi hai — bolein 'reply this person saying ...' toh main keyboard par type kar dungi!"
                    }
                    speakAndStreamReply(missingMsg, settings, "curious", interruptCurrent = !speakGreetingFirst)
                    return
                }

                // When floating orb is open over apps and user provided specific reply instruction or autoSend,
                // send directly via notification RemoteInput without dragging the user back to Visitron UI.
                val sendDirectly = intent.autoSendRequested ||
                    !styleProfile.confirmBeforeSending ||
                    (floatingOrbVisible.value && intent.instructionHint.isNotBlank() && matched.canDirectReply)

                prepareIncomingNotificationReply(
                    preview = matched,
                    extraInstruction = intent.instructionHint,
                    autoSendIfPossible = sendDirectly,
                    settings = settings,
                    styleProfile = styleProfile,
                    speakGreetingFirst = speakGreetingFirst
                )
            }

            is MessagingIntent.ComposeMessage -> {
                prepareOutboundCompose(
                    channel = intent.channel,
                    recipientQuery = intent.recipientQuery,
                    topicOrText = intent.messageTopicOrText,
                    settings = settings,
                    styleProfile = styleProfile,
                    speakGreetingFirst = speakGreetingFirst
                )
            }
        }
    }

    fun startComposeDraftFromUi(channel: MessagingChannel) {
        scope.launch {
            val settings = settingsStore.settingsFlow.first()
            val profile = settingsStore.personalStyleFlow.first()
            prepareOutboundCompose(
                channel = channel,
                recipientQuery = "",
                topicOrText = "",
                settings = settings,
                styleProfile = profile,
                speakGreetingFirst = false
            )
        }
    }

    fun prepareReplyForNotification(preview: IncomingNotificationPreview) {
        scope.launch {
            val settings = settingsStore.settingsFlow.first()
            val profile = settingsStore.personalStyleFlow.first()
            prepareIncomingNotificationReply(
                preview = preview,
                extraInstruction = "",
                autoSendIfPossible = false,
                settings = settings,
                styleProfile = profile,
                speakGreetingFirst = false
            )
        }
    }

    fun regenerateCurrentDraft() {
        val current = pendingOutboundDraft.value ?: return
        scope.launch {
            val settings = settingsStore.settingsFlow.first()
            val profile = settingsStore.personalStyleFlow.first()
            pendingOutboundDraft.value = current.copy(isGenerating = true)
            val topicPrompt = if (current.originalIncomingText.isNotBlank()) {
                "Write a slightly fresh variation of this reply: ${current.draftedBody}"
            } else {
                current.draftedBody
            }
            val regenerated = generateStyledDraftWithFallback(
                profile = profile,
                ownerName = settings.preferredName.ifBlank { "Boss" },
                channel = current.channel,
                recipientName = current.recipientName,
                instructionOrTopic = topicPrompt,
                incomingMessage = current.originalIncomingText
            )
            pendingOutboundDraft.value = pendingOutboundDraft.value?.copy(
                subject = regenerated.subject.ifBlank { current.subject },
                draftedBody = regenerated.body,
                isGenerating = false
            )
        }
    }

    fun confirmAndSendCurrentDraft() {
        val draft = pendingOutboundDraft.value ?: return
        scope.launch {
            val settings = settingsStore.settingsFlow.first()
            val outcome = MessagingChannelExecutor.sendDraft(appContext, draft, settings.preferredName)
            pendingOutboundDraft.value = null
            statusBanner.value = outcome.announcement
            if (outcome.dispatched && settings.soundEffectsEnabled) {
                playUiSound(UiSfxType.ACTION_SUCCESS)
            }
            speakAndStreamReply(outcome.announcement, settings, "excited", interruptCurrent = true)
        }
    }

    private suspend fun prepareIncomingNotificationReply(
        preview: IncomingNotificationPreview,
        extraInstruction: String,
        autoSendIfPossible: Boolean,
        settings: VisitronSettings,
        styleProfile: PersonalStyleProfile,
        speakGreetingFirst: Boolean
    ) {
        val ownerName = settings.preferredName.ifBlank { "Boss" }
        pendingOutboundDraft.value = PendingOutboundDraft(
            channel = preview.channel,
            recipientName = preview.senderName,
            recipientHandle = if (preview.canDirectReply) "Notification Direct Reply" else preview.senderName,
            subject = if (preview.channel == MessagingChannel.GMAIL) {
                preview.suggestedSubject.ifBlank { "Re: ${preview.messageText.take(36)}" }
            } else "",
            draftedBody = "",
            originalIncomingText = preview.messageText,
            sourceNotificationKey = preview.key,
            canDirectReply = preview.canDirectReply,
            isGenerating = true
        )

        val generated = generateStyledDraftWithFallback(
            profile = styleProfile,
            ownerName = ownerName,
            channel = preview.channel,
            recipientName = preview.senderName,
            instructionOrTopic = extraInstruction,
            incomingMessage = preview.messageText
        )

        val readyDraft = pendingOutboundDraft.value?.copy(
            subject = generated.subject.ifBlank { pendingOutboundDraft.value?.subject.orEmpty() },
            draftedBody = generated.body,
            isGenerating = false
        ) ?: return

        if (autoSendIfPossible && preview.canDirectReply) {
            pendingOutboundDraft.value = null
            val outcome = MessagingChannelExecutor.sendDraft(appContext, readyDraft, ownerName)
            if (outcome.dispatched && settings.soundEffectsEnabled) {
                playUiSound(UiSfxType.ACTION_SUCCESS)
            }
            speakAndStreamReply(outcome.announcement, settings, "excited", interruptCurrent = !speakGreetingFirst)
            return
        }

        pendingOutboundDraft.value = readyDraft
        VisitronKeyboardBus.updateLatestDraft(readyDraft.draftedBody)
        val spoken = if (floatingOrbVisible.value) {
            "$ownerName, ${preview.senderName} ke liye reply tayyar hai: \"${generated.body}\". Bhejne ke liye 'send' bolein!"
        } else {
            "$ownerName, ${preview.channel.displayName} par ${preview.senderName} ke liye aapki style me reply tayyar hai: \"${generated.body}\". Screen par check karke Send dabaiye!"
        }
        speakAndStreamReply(spoken, settings, "warm", interruptCurrent = !speakGreetingFirst, syncToKeyboard = false)
    }

    private suspend fun prepareOutboundCompose(
        channel: MessagingChannel,
        recipientQuery: String,
        topicOrText: String,
        settings: VisitronSettings,
        styleProfile: PersonalStyleProfile,
        speakGreetingFirst: Boolean
    ) {
        val ownerName = settings.preferredName.ifBlank { "Boss" }
        val candidates = ContactsLookupHelper.searchContacts(appContext, recipientQuery)
        val primary = candidates.firstOrNull()
        val chosenName = primary?.displayName ?: recipientQuery.ifBlank { "Contact" }
        val handle = when (channel) {
            MessagingChannel.GMAIL -> primary?.email.orEmpty()
            MessagingChannel.WHATSAPP, MessagingChannel.SMS -> primary?.phoneNumber.orEmpty()
            MessagingChannel.INSTAGRAM -> primary?.displayName ?: recipientQuery
        }

        pendingOutboundDraft.value = PendingOutboundDraft(
            channel = channel,
            recipientName = chosenName,
            recipientHandle = handle,
            subject = "",
            draftedBody = "",
            candidateContacts = candidates,
            isGenerating = true
        )

        val generated = generateStyledDraftWithFallback(
            profile = styleProfile,
            ownerName = ownerName,
            channel = channel,
            recipientName = chosenName,
            instructionOrTopic = topicOrText,
            incomingMessage = ""
        )

        pendingOutboundDraft.value = pendingOutboundDraft.value?.copy(
            subject = generated.subject,
            draftedBody = generated.body,
            isGenerating = false
        )
        VisitronKeyboardBus.updateLatestDraft(generated.body)

        val contactHint = if (primary == null && recipientQuery.isNotBlank() && !ContactsLookupHelper.hasContactsPermission(appContext)) {
            " Contacts access dene par number/email auto-fill ho jayega."
        } else ""
        val spoken = "$ownerName, ${channel.displayName} ke liye aapki style me message tayyar hai: \"${generated.body}\".$contactHint"
        speakAndStreamReply(spoken, settings, "warm", interruptCurrent = !speakGreetingFirst, syncToKeyboard = false)
    }

    suspend fun generateStyledDraftWithFallback(
        profile: PersonalStyleProfile,
        ownerName: String,
        channel: MessagingChannel,
        recipientName: String,
        instructionOrTopic: String,
        incomingMessage: String
    ) = try {
        if (BatteryAndPermissionHelper.isDeviceOnline(appContext)) {
            aiEngine.generateStyledMessageDraft(
                profile = profile,
                ownerName = ownerName,
                channel = channel,
                recipientName = recipientName,
                instructionOrTopic = instructionOrTopic,
                incomingMessage = incomingMessage
            )
        } else {
            PersonalStyleEngine.buildOfflineFallbackDraft(
                profile = profile,
                ownerName = ownerName,
                channel = channel,
                recipientName = recipientName,
                instructionOrTopic = instructionOrTopic,
                incomingMessage = incomingMessage
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(COORD_TAG, "Falling back to offline personal style template", e)
        PersonalStyleEngine.buildOfflineFallbackDraft(
            profile = profile,
            ownerName = ownerName,
            channel = channel,
            recipientName = recipientName,
            instructionOrTopic = instructionOrTopic,
            incomingMessage = incomingMessage
        )
    }

    private fun filterEnabledIncoming(
        items: List<IncomingNotificationPreview>,
        profile: PersonalStyleProfile
    ): List<IncomingNotificationPreview> {
        return items.filter { item ->
            when (item.channel) {
                MessagingChannel.WHATSAPP -> profile.whatsappEnabled
                MessagingChannel.INSTAGRAM -> profile.instagramEnabled
                MessagingChannel.SMS -> profile.smsEnabled
                MessagingChannel.GMAIL -> profile.gmailEnabled
            }
        }
    }

    companion object {
        @Volatile
        private var instance: VisitronAssistantCoordinator? = null

        fun getInstance(context: Context): VisitronAssistantCoordinator {
            return instance ?: synchronized(this) {
                instance ?: VisitronAssistantCoordinator(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }
}
