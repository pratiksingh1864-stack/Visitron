package com.example.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiErrorHelper
import com.example.ai.DailyCommandRefreshEngine
import com.example.ai.DefaultChatMatcher
import com.example.ai.DeviceActionCommandEngine
import com.example.ai.DeviceActionIntent
import com.example.ai.MessagingCommandEngine
import com.example.ai.MessagingIntent
import com.example.ai.OfflineSmartUtilities
import com.example.ai.PersonalStyleEngine
import com.example.ai.VisitronAiEngine
import com.example.ai.VisitronCommand
import com.example.ai.VisitronPersonality
import com.example.data.local.SettingsDataStore
import com.example.data.local.VisitronDatabase
import com.example.data.local.VisitronLocalRepository
import com.example.model.AssistantState
import com.example.model.AutoReplyRecord
import com.example.model.AvatarStyle
import com.example.model.BackdropTheme
import com.example.model.BuiltInCommandRefresh
import com.example.model.ChatMessage
import com.example.model.CustomDefaultChat
import com.example.model.EmojiDensity
import com.example.model.IncomingNotificationPreview
import com.example.model.LanguagePreference
import com.example.model.MemoryFact
import com.example.model.MessagingChannel
import com.example.model.PendingOutboundDraft
import com.example.model.PersonalStyleProfile
import com.example.model.ResolvedContact
import com.example.model.RomanticIntensity
import com.example.model.StudioNavigator
import com.example.model.StylePreset
import com.example.model.VisitronSettings
import com.example.service.BatteryAndPermissionHelper
import com.example.service.ContactsLookupHelper
import com.example.service.DeviceActionExecutor
import com.example.service.MessagingChannelExecutor
import com.example.service.NotificationInboxBus
import com.example.service.ScheduledLocalReminder
import com.example.service.VisitronAccessibilityService
import com.example.service.VisitronKeyboardBus
import com.example.service.VisitronNotificationListenerService
import com.example.service.VisitronWakeWordService
import com.example.service.WakeWordBus
import com.example.service.WakeWordServiceStatus
import com.example.voice.AcousticWakeWordEngine
import com.example.voice.TrainedPhraseProfile
import com.example.voice.VisitronVoiceManager
import com.example.voice.VoiceOption
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "VisitronViewModel"

data class VisitronUiState(
    val settings: VisitronSettings = VisitronSettings(),
    val personalStyle: PersonalStyleProfile = PersonalStyleProfile(),
    val assistantState: AssistantState = AssistantState.IDLE,
    val audioLevel: Float = 0f,
    val fullScreenAssistantOpen: Boolean = false,
    val liveTranscript: String = "",
    val streamingReply: String = "",
    val lastAssistantReply: String = "",
    val messages: List<ChatMessage> = emptyList(),
    val memoryFacts: List<MemoryFact> = emptyList(),
    val customDefaultChats: List<CustomDefaultChat> = emptyList(),
    val builtInFreshCount: Int = 0,
    val isRefreshingDailyCommands: Boolean = false,
    val lastDailyRefreshDate: String = "",
    val lastDailyRefreshSummary: String = "",
    val homeQuickPrompts: List<String> = emptyList(),
    val chatStarterPrompts: List<String> = emptyList(),
    val greetingOptions: List<String> = emptyList(),
    val availableVoices: List<VoiceOption> = emptyList(),
    val wakeWordStatus: WakeWordServiceStatus = WakeWordServiceStatus(),
    val wakeWordProfile: TrainedPhraseProfile? = null,
    val hinglishTrainingProfiles: List<TrainedPhraseProfile> = emptyList(),
    val isOnline: Boolean = true,
    val accessibilityEnabled: Boolean = false,
    val overlayPermissionGranted: Boolean = false,
    val keyboardEnabled: Boolean = false,
    val keyboardSelected: Boolean = false,
    val spotifyInstalled: Boolean = false,
    val contactsPermissionGranted: Boolean = false,
    val notificationBridgeEnabled: Boolean = false,
    val installedMessagingApps: Map<MessagingChannel, Boolean> = emptyMap(),
    val incomingNotifications: List<IncomingNotificationPreview> = emptyList(),
    val lastAutoReply: AutoReplyRecord? = null,
    val pendingOutboundDraft: PendingOutboundDraft? = null,
    val activeReminderLabel: String? = null,
    val errorMessage: String? = null,
    val statusBanner: String? = null
)

class VisitronViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val settingsStore = SettingsDataStore(appContext)
    private val repository = VisitronLocalRepository(VisitronDatabase.getInstance(appContext))
    private val aiEngine = VisitronAiEngine()
    private val dailyRefreshEngine = DailyCommandRefreshEngine()
    private val voiceManager = VisitronVoiceManager(appContext, viewModelScope)

    private val _fullScreenOpen = MutableStateFlow(false)
    private val _isThinking = MutableStateFlow(false)
    private val _isSleeping = MutableStateFlow(false)
    private val _liveTranscript = MutableStateFlow("")
    private val _streamingReply = MutableStateFlow("")
    private val _lastReply = MutableStateFlow("")
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _statusBanner = MutableStateFlow<String?>(null)
    private val _isOnline = MutableStateFlow(BatteryAndPermissionHelper.isDeviceOnline(appContext))
    private val _isRefreshingDaily = MutableStateFlow(false)
    private val _accessibilityEnabled = MutableStateFlow(VisitronAccessibilityService.isAccessibilityEnabled(appContext))
    private val _overlayGranted = MutableStateFlow(BatteryAndPermissionHelper.hasOverlayPermission(appContext))
    private val _keyboardEnabled = MutableStateFlow(VisitronKeyboardBus.isKeyboardEnabled(appContext))
    private val _keyboardSelected = MutableStateFlow(VisitronKeyboardBus.isKeyboardSelected(appContext))
    private val _spotifyInstalled = MutableStateFlow(DeviceActionExecutor.isSpotifyInstalled(appContext))
    private val _contactsPermissionGranted = MutableStateFlow(ContactsLookupHelper.hasContactsPermission(appContext))
    private val _notificationBridgeEnabled = MutableStateFlow(
        VisitronNotificationListenerService.isNotificationAccessEnabled(appContext)
    )
    private val _installedMessagingApps = MutableStateFlow(
        MessagingChannelExecutor.installedChannelsSnapshot(appContext)
    )
    private val _pendingOutboundDraft = MutableStateFlow<PendingOutboundDraft?>(null)
    private val _activeReminderLabel = MutableStateFlow<String?>(null)
    private val _wakeProfile = MutableStateFlow<TrainedPhraseProfile?>(null)
    private val _trainedHinglish = MutableStateFlow<List<TrainedPhraseProfile>>(emptyList())

    private var activeAiJob: Job? = null
    private val refreshMutex = Mutex()
    private val seedingJob: Job
    @Volatile
    private var activeReplyId: Long = 0L

    private data class CoreFlowSnapshot(
        val settings: VisitronSettings,
        val messages: List<ChatMessage>,
        val facts: List<MemoryFact>,
        val customChats: List<CustomDefaultChat>,
        val builtInRefreshes: List<BuiltInCommandRefresh>,
        val wakeStatus: WakeWordServiceStatus,
        val voices: List<VoiceOption>
    )

    private data class InteractionSnapshot(
        val isSpeaking: Boolean,
        val isListening: Boolean,
        val voiceAudio: Float,
        val isThinking: Boolean,
        val isSleeping: Boolean
    )

    private data class MessagingUiSnapshot(
        val personalStyle: PersonalStyleProfile,
        val contactsPermissionGranted: Boolean,
        val notificationBridgeEnabled: Boolean,
        val installedMessagingApps: Map<MessagingChannel, Boolean>,
        val incomingNotifications: List<IncomingNotificationPreview>,
        val lastAutoReply: AutoReplyRecord?,
        val pendingDraft: PendingOutboundDraft?,
        val overlayPermissionGranted: Boolean,
        val keyboardEnabled: Boolean,
        val keyboardSelected: Boolean
    )

    private data class DailyRefreshSnapshot(
        val isRefreshing: Boolean,
        val lastDate: String,
        val lastSummary: String,
        val accessibilityEnabled: Boolean,
        val spotifyInstalled: Boolean,
        val activeReminderLabel: String?,
        val messaging: MessagingUiSnapshot
    )

    private val messagingFlow = combine(
        settingsStore.personalStyleFlow,
        _contactsPermissionGranted,
        _notificationBridgeEnabled,
        combine(NotificationInboxBus.notifications, NotificationInboxBus.lastAutoReply) { inc, lastAuto ->
            inc to lastAuto
        },
        combine(
            _installedMessagingApps,
            _pendingOutboundDraft,
            combine(_overlayGranted, _keyboardEnabled, _keyboardSelected) { ov, kbEn, kbSel ->
                Triple(ov, kbEn, kbSel)
            }
        ) { apps, draft, kbTuple -> Triple(apps, draft, kbTuple) }
    ) { style, contactsOk, notifOk, (incoming, lastAuto), (apps, draft, kbTuple) ->
        val filteredIncoming = incoming.filter { item ->
            when (item.channel) {
                MessagingChannel.WHATSAPP -> style.whatsappEnabled
                MessagingChannel.INSTAGRAM -> style.instagramEnabled
                MessagingChannel.SMS -> style.smsEnabled
                MessagingChannel.GMAIL -> style.gmailEnabled
            }
        }
        MessagingUiSnapshot(
            personalStyle = style,
            contactsPermissionGranted = contactsOk,
            notificationBridgeEnabled = notifOk,
            installedMessagingApps = apps,
            incomingNotifications = filteredIncoming,
            lastAutoReply = lastAuto,
            pendingDraft = draft,
            overlayPermissionGranted = kbTuple.first,
            keyboardEnabled = kbTuple.second,
            keyboardSelected = kbTuple.third
        )
    }

    private val coreFlow = combine(
        combine(
            settingsStore.settingsFlow,
            repository.messagesFlow,
            repository.memoryFactsFlow,
            repository.customDefaultChatsFlow,
            repository.builtInRefreshesFlow
        ) { settings, messages, facts, customChats, builtIns ->
            listOf(settings, messages, facts, customChats, builtIns)
        },
        WakeWordBus.status,
        voiceManager.availableVoices
    ) { packed, wakeStatus, voices ->
        @Suppress("UNCHECKED_CAST")
        CoreFlowSnapshot(
            settings = packed[0] as VisitronSettings,
            messages = packed[1] as List<ChatMessage>,
            facts = packed[2] as List<MemoryFact>,
            customChats = packed[3] as List<CustomDefaultChat>,
            builtInRefreshes = packed[4] as List<BuiltInCommandRefresh>,
            wakeStatus = wakeStatus,
            voices = voices
        )
    }

    private val interactionFlow = combine(
        voiceManager.isSpeaking,
        voiceManager.isListening,
        voiceManager.audioLevel,
        _isThinking,
        _isSleeping
    ) { speaking, listening, audio, thinking, sleeping ->
        InteractionSnapshot(speaking, listening, audio, thinking, sleeping)
    }

    private val dailyRefreshFlow = combine(
        combine(_isRefreshingDaily, settingsStore.lastDailyRefreshDateFlow, settingsStore.lastDailyRefreshSummaryFlow) { r, d, s ->
            Triple(r, d, s)
        },
        _accessibilityEnabled,
        _spotifyInstalled,
        _activeReminderLabel,
        messagingFlow
    ) { (refreshing, lastDate, lastSummary), a11yOn, spotifyOk, reminderLabel, messaging ->
        DailyRefreshSnapshot(
            isRefreshing = refreshing,
            lastDate = lastDate,
            lastSummary = lastSummary,
            accessibilityEnabled = a11yOn,
            spotifyInstalled = spotifyOk,
            activeReminderLabel = reminderLabel,
            messaging = messaging
        )
    }

    val uiState: StateFlow<VisitronUiState> = combine(
        coreFlow,
        interactionFlow,
        combine(_fullScreenOpen, _liveTranscript, _streamingReply, _lastReply) { fs, tr, sr, lr ->
            listOf(fs, tr, sr, lr)
        },
        combine(_errorMessage, _statusBanner, _isOnline, _wakeProfile, _trainedHinglish) { err, banner, online, wakeProf, trainedList ->
            listOf(err, banner, online, wakeProf, trainedList)
        },
        dailyRefreshFlow
    ) { core, interact, uiMeta, alerts, daily ->
        val fullScreen = uiMeta[0] as Boolean
        val transcript = uiMeta[1] as String
        val streaming = uiMeta[2] as String
        val lastReply = uiMeta[3] as String

        val assistantState = when {
            interact.isListening -> AssistantState.LISTENING
            interact.isThinking -> AssistantState.THINKING
            interact.isSpeaking -> AssistantState.SPEAKING
            interact.isSleeping -> AssistantState.SLEEPING
            else -> AssistantState.IDLE
        }

        val effectiveAudio = if (interact.isListening || interact.isSpeaking) {
            interact.voiceAudio
        } else {
            core.wakeStatus.micLevel * 0.45f
        }

        val todayKey = DailyCommandRefreshEngine.todayDateKey()
        val promptSeedDate = daily.lastDate.ifBlank { todayKey }

        @Suppress("UNCHECKED_CAST")
        VisitronUiState(
            settings = core.settings,
            personalStyle = daily.messaging.personalStyle,
            assistantState = assistantState,
            audioLevel = effectiveAudio,
            fullScreenAssistantOpen = fullScreen,
            liveTranscript = transcript,
            streamingReply = streaming,
            lastAssistantReply = lastReply.ifBlank {
                core.messages.lastOrNull { it.role == "visitron" }?.content.orEmpty()
            },
            messages = core.messages,
            memoryFacts = core.facts,
            customDefaultChats = core.customChats,
            builtInFreshCount = core.builtInRefreshes.count { it.lastRefreshedDate == todayKey },
            isRefreshingDailyCommands = daily.isRefreshing,
            lastDailyRefreshDate = daily.lastDate,
            lastDailyRefreshSummary = daily.lastSummary,
            homeQuickPrompts = DefaultChatMatcher.curateHomeQuickPrompts(core.customChats, promptSeedDate),
            chatStarterPrompts = DefaultChatMatcher.curateChatStarterPrompts(core.customChats, promptSeedDate),
            greetingOptions = VisitronPersonality.greetingTemplates(core.settings.preferredName),
            availableVoices = core.voices,
            wakeWordStatus = core.wakeStatus,
            wakeWordProfile = alerts[3] as TrainedPhraseProfile?,
            hinglishTrainingProfiles = alerts[4] as List<TrainedPhraseProfile>,
            isOnline = alerts[2] as Boolean,
            accessibilityEnabled = daily.accessibilityEnabled,
            overlayPermissionGranted = daily.messaging.overlayPermissionGranted,
            keyboardEnabled = daily.messaging.keyboardEnabled,
            keyboardSelected = daily.messaging.keyboardSelected,
            spotifyInstalled = daily.spotifyInstalled,
            contactsPermissionGranted = daily.messaging.contactsPermissionGranted,
            notificationBridgeEnabled = daily.messaging.notificationBridgeEnabled,
            installedMessagingApps = daily.messaging.installedMessagingApps,
            incomingNotifications = daily.messaging.incomingNotifications,
            lastAutoReply = daily.messaging.lastAutoReply,
            pendingOutboundDraft = daily.messaging.pendingDraft,
            activeReminderLabel = daily.activeReminderLabel,
            errorMessage = alerts[0] as String?,
            statusBanner = alerts[1] as String?
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = VisitronUiState(
            isOnline = BatteryAndPermissionHelper.isDeviceOnline(appContext),
            accessibilityEnabled = VisitronAccessibilityService.isAccessibilityEnabled(appContext),
            overlayPermissionGranted = BatteryAndPermissionHelper.hasOverlayPermission(appContext),
            keyboardEnabled = VisitronKeyboardBus.isKeyboardEnabled(appContext),
            keyboardSelected = VisitronKeyboardBus.isKeyboardSelected(appContext),
            spotifyInstalled = DeviceActionExecutor.isSpotifyInstalled(appContext),
            contactsPermissionGranted = ContactsLookupHelper.hasContactsPermission(appContext),
            notificationBridgeEnabled = VisitronNotificationListenerService.isNotificationAccessEnabled(appContext),
            installedMessagingApps = MessagingChannelExecutor.installedChannelsSnapshot(appContext),
            homeQuickPrompts = DefaultChatMatcher.curateHomeQuickPrompts(emptyList(), DailyCommandRefreshEngine.todayDateKey()),
            chatStarterPrompts = DefaultChatMatcher.curateChatStarterPrompts(emptyList(), DailyCommandRefreshEngine.todayDateKey()),
            greetingOptions = VisitronPersonality.greetingTemplates("Boss")
        )
    )

    init {
        viewModelScope.launch {
            AcousticWakeWordEngine.initializeFromBundledSamples(appContext)
            _wakeProfile.value = AcousticWakeWordEngine.getWakeWordProfile()
            _trainedHinglish.value = AcousticWakeWordEngine.getTrainedHinglishProfiles()
        }
        seedingJob = viewModelScope.launch {
            seedDefaultActionCommandsIfNeeded()
            seedMessagingActionCommandsIfNeeded()
        }
        viewModelScope.launch {
            VisitronAccessibilityService.isConnected.collect {
                _accessibilityEnabled.value = it || VisitronAccessibilityService.isAccessibilityEnabled(appContext)
            }
        }
        viewModelScope.launch {
            NotificationInboxBus.listenerConnected.collect { connected ->
                _notificationBridgeEnabled.value =
                    connected || VisitronNotificationListenerService.isNotificationAccessEnabled(appContext)
            }
        }
        viewModelScope.launch {
            WakeWordBus.events.collect { event ->
                activateFromWakeWord(event.trailingCommand)
            }
        }
        viewModelScope.launch {
            BatteryAndPermissionHelper.observeConnectivity(appContext).collect { online ->
                _isOnline.value = online
                if (online) {
                    refreshDefaultCommandsIfDue(force = false)
                }
            }
        }
    }

    fun refreshConnectivity() {
        val online = BatteryAndPermissionHelper.isDeviceOnline(appContext)
        _isOnline.value = online
        _accessibilityEnabled.value = VisitronAccessibilityService.isAccessibilityEnabled(appContext)
        _spotifyInstalled.value = DeviceActionExecutor.isSpotifyInstalled(appContext)
        refreshMessagingPermissions()
        if (online) {
            refreshDefaultCommandsIfDue(force = false)
        }
    }

    fun refreshMessagingPermissions() {
        _contactsPermissionGranted.value = ContactsLookupHelper.hasContactsPermission(appContext)
        _notificationBridgeEnabled.value = VisitronNotificationListenerService.isNotificationAccessEnabled(appContext)
        _installedMessagingApps.value = MessagingChannelExecutor.installedChannelsSnapshot(appContext)
        _overlayGranted.value = BatteryAndPermissionHelper.hasOverlayPermission(appContext)
        _keyboardEnabled.value = VisitronKeyboardBus.isKeyboardEnabled(appContext)
        _keyboardSelected.value = VisitronKeyboardBus.isKeyboardSelected(appContext)
    }

    private suspend fun seedDefaultActionCommandsIfNeeded() {
        val alreadySeeded = settingsStore.isActionDefaultsSeededFlow.first()
        if (alreadySeeded) return
        val existingTriggers = repository.getCustomDefaultChats().map { it.triggerPhrase.lowercase() }.toSet()
        DeviceActionCommandEngine.defaultQuickActionPresets().forEach { spec ->
            if (spec.triggerPhrase.lowercase() !in existingTriggers) {
                repository.saveCustomDefaultChat(
                    triggerPhrase = spec.triggerPhrase,
                    variations = spec.variations,
                    replyText = spec.previewReply
                )
            }
        }
        settingsStore.markActionDefaultsSeeded()
    }

    private suspend fun seedMessagingActionCommandsIfNeeded() {
        val alreadySeeded = settingsStore.isMessagingDefaultsSeededFlow.first()
        if (alreadySeeded) return
        val existingTriggers = repository.getCustomDefaultChats().map { it.triggerPhrase.lowercase() }.toSet()
        MessagingCommandEngine.defaultMessagingPresets().forEach { spec ->
            if (spec.triggerPhrase.lowercase() !in existingTriggers) {
                repository.saveCustomDefaultChat(
                    triggerPhrase = spec.triggerPhrase,
                    variations = spec.variations,
                    replyText = spec.previewReply
                )
            }
        }
        settingsStore.markMessagingDefaultsSeeded()
    }

    fun restoreDefaultActionPresets() {
        viewModelScope.launch {
            val existingTriggers = repository.getCustomDefaultChats().map { it.triggerPhrase.lowercase() }.toSet()
            var addedCount = 0
            (DeviceActionCommandEngine.defaultQuickActionPresets() + MessagingCommandEngine.defaultMessagingPresets()).forEach { spec ->
                if (spec.triggerPhrase.lowercase() !in existingTriggers) {
                    repository.saveCustomDefaultChat(
                        triggerPhrase = spec.triggerPhrase,
                        variations = spec.variations,
                        replyText = spec.previewReply
                    )
                    addedCount++
                }
            }
            _statusBanner.value = if (addedCount > 0) {
                "$addedCount fast action, Spotify & messaging commands added!"
            } else {
                "All fast action, Spotify & messaging commands are already active!"
            }
        }
    }

    fun openAccessibilitySettings() {
        DeviceActionExecutor.openAccessibilitySettings(appContext)
    }

    fun openOverlaySettings() {
        BatteryAndPermissionHelper.openOverlaySettings(appContext)
    }

    fun openKeyboardSettings() {
        if (VisitronKeyboardBus.isKeyboardEnabled(appContext)) {
            VisitronKeyboardBus.showInputMethodPicker(appContext)
        } else {
            VisitronKeyboardBus.openInputMethodSettings(appContext)
        }
    }

    fun openInputMethodEnableSettings() {
        VisitronKeyboardBus.openInputMethodSettings(appContext)
    }

    fun openNotificationListenerSettings() {
        VisitronNotificationListenerService.openNotificationAccessSettings(appContext)
    }

    fun runSpotifyPrompt(query: String) {
        val trimmed = query.trim()
        val command = if (trimmed.isBlank()) "Spotify kholo" else "Spotify par $trimmed bajao"
        sendTextMessage(command)
    }

    fun refreshDefaultCommandsNow() {
        refreshConnectivity()
        if (!BatteryAndPermissionHelper.isDeviceOnline(appContext)) {
            _errorMessage.value = "Internet offline hai, Boss. Net milte hi default commands refresh ho jayengi."
            return
        }
        refreshDefaultCommandsIfDue(force = true)
    }

    private fun refreshDefaultCommandsIfDue(force: Boolean) {
        viewModelScope.launch {
            if (!refreshMutex.tryLock()) return@launch
            try {
                seedingJob.join()
                if (!force) {
                    // Let App Check and emulator network validation settle on cold start.
                    delay(2_500L)
                }
                if (!BatteryAndPermissionHelper.isDeviceOnline(appContext)) return@launch
                val settings = settingsStore.settingsFlow.first()
                val lastDate = settingsStore.lastDailyRefreshDateFlow.first()
                val todayKey = DailyCommandRefreshEngine.todayDateKey()

                val shouldRun = force || DailyCommandRefreshEngine.shouldAutoRefresh(
                    isOnline = true,
                    autoRefreshEnabled = settings.dailyRefreshEnabled,
                    lastRefreshDate = lastDate,
                    todayKey = todayKey
                )
                if (!shouldRun) return@launch

                _isRefreshingDaily.value = true
                val outcome = dailyRefreshEngine.refreshAllDueCommands(
                    repository = repository,
                    settings = settings,
                    todayKey = todayKey,
                    force = force
                )
                settingsStore.setLastDailyRefreshInfo(outcome.dateKey, outcome.summary)
                if (force) {
                    _statusBanner.value = outcome.summary
                }
            } catch (e: TimeoutCancellationException) {
                Log.w(TAG, "Daily command refresh timed out", e)
                if (force) {
                    _errorMessage.value = "Daily refresh timed out. Please try again on a faster connection."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val detail = AiErrorHelper.describeFailure(e)
                if (force) {
                    Log.e(TAG, "Daily command refresh failed: $detail", e)
                    _errorMessage.value = detail
                } else {
                    // Background daily refresh is optional; built-in replies remain fully available locally.
                    Log.w(TAG, "Auto daily command refresh deferred: $detail", e)
                }
            } finally {
                _isRefreshingDaily.value = false
                refreshMutex.unlock()
            }
        }
    }

    fun clearAlerts() {
        _errorMessage.value = null
        _statusBanner.value = null
    }

    fun activateFromWakeWord(trailingCommand: String = "") {
        viewModelScope.launch {
            val settings = settingsStore.settingsFlow.first()
            val lastIdx = settingsStore.lastGreetingIndexFlow.first()
            val (chosenIdx, greeting) = VisitronPersonality.pickNextGreeting(
                lastIndex = lastIdx,
                favoriteIndex = settings.favoriteGreetingIndex,
                preferredName = settings.preferredName
            )
            settingsStore.setLastGreetingIndex(chosenIdx)

            _isSleeping.value = false
            _fullScreenOpen.value = true
            _liveTranscript.value = if (trailingCommand.isNotBlank()) "Visitron $trailingCommand" else ""

            if (settings.soundEffectsEnabled) {
                voiceManager.playSfxChime(listening = true)
            }

            if (trailingCommand.isNotBlank()) {
                _streamingReply.value = greeting
                _lastReply.value = greeting
                repository.saveMessage("visitron", greeting, emotionTag = "romantic")
                handleUserUtterance(trailingCommand, speakGreetingFirst = false)
            } else {
                speakAndStreamReply(
                    fullReply = greeting,
                    settings = settings,
                    emotionTag = "romantic",
                    interruptCurrent = true,
                    persistMessage = true
                )
            }
        }
    }

    fun openFullScreenAssistant(startListeningImmediately: Boolean = false) {
        viewModelScope.launch {
            val settings = settingsStore.settingsFlow.first()
            _isSleeping.value = false
            _fullScreenOpen.value = true

            if (_lastReply.value.isBlank()) {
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
                    _lastReply.value = greeting
                    _streamingReply.value = greeting
                }
            }

            if (startListeningImmediately && BatteryAndPermissionHelper.hasMicrophonePermission(appContext)) {
                startVoiceCapture()
            }
        }
    }

    fun dismissFullScreenAssistant() {
        _fullScreenOpen.value = false
        voiceManager.stopListening()
        viewModelScope.launch {
            val settings = settingsStore.settingsFlow.first()
            if (settings.wakeWordEnabled && BatteryAndPermissionHelper.hasMicrophonePermission(appContext)) {
                VisitronWakeWordService.start(appContext, settings.screenOffListening)
            }
        }
    }

    fun toggleVoiceCapture() {
        val state = uiState.value.assistantState
        when (state) {
            AssistantState.SPEAKING -> {
                voiceManager.stopSpeaking()
                startVoiceCapture()
            }
            AssistantState.LISTENING -> {
                voiceManager.stopListening()
            }
            else -> {
                startVoiceCapture()
            }
        }
    }

    fun startVoiceCapture() {
        if (!BatteryAndPermissionHelper.hasMicrophonePermission(appContext)) {
            _errorMessage.value = "Microphone permission is required so Visitron can hear you, Boss."
            return
        }

        if (WakeWordBus.status.value.isRunning) {
            VisitronWakeWordService.stop(appContext)
        }

        val currentSettings = uiState.value.settings
        _errorMessage.value = null
        _isSleeping.value = false
        _liveTranscript.value = ""

        voiceManager.startListening(
            languagePreference = currentSettings.languagePreference,
            playChime = currentSettings.soundEffectsEnabled,
            onPartial = { partial ->
                _liveTranscript.value = partial
            },
            onFinal = { finalTranscript ->
                _liveTranscript.value = finalTranscript
                handleUserUtterance(finalTranscript)
            },
            onError = { err ->
                _errorMessage.value = err
            }
        )
    }

    fun stopSpeaking() {
        voiceManager.stopSpeaking()
    }

    fun speakMessage(text: String) {
        voiceManager.speak(text, uiState.value.settings)
    }

    fun sendTextMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return
        _liveTranscript.value = trimmed
        handleUserUtterance(trimmed)
    }

    private fun handleUserUtterance(
        rawText: String,
        speakGreetingFirst: Boolean = false
    ) {
        viewModelScope.launch {
            val settings = settingsStore.settingsFlow.first()
            _errorMessage.value = null

            when (VisitronPersonality.detectVoiceCommand(rawText)) {
                VisitronCommand.ListenPrompt -> {
                    val reply = "Haanji ${settings.preferredName}... main dhyan se sun rahi hoon, boliye!"
                    repository.saveMessage("user", rawText)
                    speakAndStreamReply(reply, settings, "attentive")
                    return@launch
                }
                VisitronCommand.StopSpeaking -> {
                    voiceManager.stopSpeaking()
                    _streamingReply.value = "Ji ${settings.preferredName}, ruk gayi."
                    return@launch
                }
                VisitronCommand.RepeatLast -> {
                    val toRepeat = _lastReply.value.ifBlank {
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
                    val reply = "Good night ${settings.preferredName}... ❤️ Sweet dreams! Jab bhi yaad aaye, bas 'Visitron' bol dena."
                    repository.saveMessage("user", rawText)
                    _isSleeping.value = true
                    speakAndStreamReply(reply, settings, "romantic")
                    return@launch
                }
                null -> Unit
            }

            val customChats = repository.getCustomDefaultChats()

            // 0A. Check WhatsApp, Contacts, Instagram DM, SMS Messages & Gmail Personal-Style Commands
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

            // 0B. Check Accessibility, Clock (Alarm / Timer / Stopwatch), Reminder & Spotify Actions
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
                    fallbackDraftText = _pendingOutboundDraft.value?.draftedBody.orEmpty().ifBlank { _lastReply.value }
                )
                outcome.spotifyLinked?.let { _spotifyInstalled.value = it }
                outcome.localReminderToSchedule?.let { scheduleLocalReminder(it, settings) }
                if (settings.memoryEnabled && actionIntent is DeviceActionIntent.SetReminder) {
                    repository.saveMemoryFact("Reminder", actionIntent.title)
                }
                repository.saveMessage("user", rawText)
                speakAndStreamReply(
                    fullReply = outcome.replyText,
                    settings = settings,
                    emotionTag = "excited",
                    interruptCurrent = !speakGreetingFirst
                )
                return@launch
            }

            // 1. Check user's Saved Default Chats Folder (rotates across daily refreshed replyPool)
            val customHit = DefaultChatMatcher.matchCustomDefault(rawText, customChats)
            if (customHit != null) {
                val chosenCustomReply = DefaultChatMatcher.pickReplyFromCustomChat(customHit, _lastReply.value)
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

            // 2. Check Offline Smart Utilities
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

            // 3. Built-in instant match prioritizing daily refreshed replies from Room
            val builtInRefreshes = repository.getBuiltInRefreshes()
            val defaultReply = DefaultChatMatcher.match(
                rawInput = rawText,
                settings = settings,
                lastReply = _lastReply.value,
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

            // 4. Optional memory extraction + Firebase AI Logic live response
            if (settings.memoryEnabled) {
                extractOptionalMemory(rawText)?.let { (k, v) ->
                    repository.saveMemoryFact(k, v)
                }
            }

            repository.saveMessage("user", rawText)
            refreshConnectivity()

            activeAiJob?.cancel()
            activeAiJob = viewModelScope.launch {
                _isThinking.value = true
                _streamingReply.value = ""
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
                    _isThinking.value = false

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
                    _isThinking.value = false
                    Log.e(TAG, "Gemini request timed out", e)
                    _errorMessage.value = "Network slow lag raha hai, Boss. Request timed out — please try again."
                } catch (e: CancellationException) {
                    _isThinking.value = false
                    throw e
                } catch (e: Exception) {
                    _isThinking.value = false
                    val detail = AiErrorHelper.describeFailure(e)
                    Log.e(TAG, "Gemini response failed: $detail", e)
                    _errorMessage.value = detail
                }
            }
        }
    }

    private fun scheduleLocalReminder(
        scheduled: ScheduledLocalReminder,
        settings: VisitronSettings
    ) {
        _activeReminderLabel.value = scheduled.title
        viewModelScope.launch {
            delay(scheduled.delayMillis.coerceAtLeast(1000L))
            _activeReminderLabel.value = null
            val alertSpeech = if (scheduled.isTimerCountdown) {
                "${settings.preferredName}! Aapka timer complete ho gaya hai: ${scheduled.title}"
            } else {
                "${settings.preferredName}, yaad dila rahi hoon ❤️ ${scheduled.title}"
            }
            _statusBanner.value = alertSpeech
            speakAndStreamReply(
                fullReply = alertSpeech,
                settings = settings,
                emotionTag = "excited",
                interruptCurrent = true,
                persistMessage = true
            )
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

        _lastReply.value = fullReply
        if (syncToKeyboard) {
            VisitronKeyboardBus.updateLatestDraft(fullReply)
        }
        _streamingReply.value = if (words.isNotEmpty()) words.first() else fullReply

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
                _streamingReply.value = words.take(revealedCount).joinToString(" ")
            },
            onFinished = { completedFully ->
                if (savedFlag.compareAndSet(false, true)) {
                    val shownText = if (completedFully) {
                        fullReply
                    } else {
                        _streamingReply.value.ifBlank { fullReply }
                    }
                    if (activeReplyId == replyId) {
                        _streamingReply.value = shownText
                    }
                    if (persistMessage) {
                        viewModelScope.launch {
                            repository.saveMessage("visitron", shownText, emotionTag)
                        }
                    }
                }
            }
        )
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

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && !BatteryAndPermissionHelper.hasMicrophonePermission(appContext)) {
                _errorMessage.value = "Please grant Microphone permission before enabling background wake-word listening."
                return@launch
            }
            settingsStore.setWakeWordEnabled(enabled)
            val screenOff = settingsStore.settingsFlow.first().screenOffListening
            if (enabled) {
                VisitronWakeWordService.start(appContext, screenOff)
                _statusBanner.value = "Wake-word listener active locally for \"Visitron\"."
            } else {
                VisitronWakeWordService.stop(appContext)
                _statusBanner.value = "Background wake-word listening stopped."
            }
        }
    }

    fun selectAvatarStyle(style: AvatarStyle) {
        viewModelScope.launch { settingsStore.setAvatarStyle(style) }
    }

    fun stepAvatarStyle(delta: Int) {
        viewModelScope.launch {
            val current = settingsStore.settingsFlow.first().selectedAvatarStyle
            settingsStore.setAvatarStyle(StudioNavigator.stepAvatarStyle(current, delta))
        }
    }

    fun selectBackdropTheme(theme: BackdropTheme) {
        viewModelScope.launch { settingsStore.setBackdropTheme(theme) }
    }

    fun stepBackdropTheme(delta: Int) {
        viewModelScope.launch {
            val current = settingsStore.settingsFlow.first().backdropTheme
            settingsStore.setBackdropTheme(StudioNavigator.stepBackdropTheme(current, delta))
        }
    }

    fun setSoundEffectsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setSoundEffectsEnabled(enabled) }
    }

    fun setPreferredName(name: String) {
        viewModelScope.launch { settingsStore.setPreferredName(name) }
    }

    fun setLanguagePreference(lang: LanguagePreference) {
        viewModelScope.launch { settingsStore.setLanguagePreference(lang) }
    }

    fun setFavoriteGreetingIndex(index: Int) {
        viewModelScope.launch { settingsStore.setFavoriteGreetingIndex(index) }
    }

    fun setVoiceName(name: String) {
        viewModelScope.launch { settingsStore.setVoiceName(name) }
    }

    fun setVoiceSpeed(speed: Float) {
        viewModelScope.launch { settingsStore.setVoiceSpeed(speed) }
    }

    fun setVoicePitch(pitch: Float) {
        viewModelScope.launch { settingsStore.setVoicePitch(pitch) }
    }

    fun setVoiceBoostGain(gain: Float) {
        viewModelScope.launch { settingsStore.setVoiceBoostGain(gain) }
    }

    fun setRomanticIntensity(intensity: RomanticIntensity) {
        viewModelScope.launch { settingsStore.setRomanticIntensity(intensity) }
    }

    fun setMemoryEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setMemoryEnabled(enabled) }
    }

    fun setScreenOffListening(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setScreenOffListening(enabled)
            if (uiState.value.settings.wakeWordEnabled &&
                BatteryAndPermissionHelper.hasMicrophonePermission(appContext)
            ) {
                VisitronWakeWordService.start(appContext, enabled)
            }
        }
    }

    fun setPorcupineAccessKey(key: String) {
        viewModelScope.launch { settingsStore.setPorcupineAccessKey(key) }
    }

    fun addMemoryFact(key: String, value: String) {
        viewModelScope.launch { repository.saveMemoryFact(key, value) }
    }

    fun deleteMemoryFact(id: Long) {
        viewModelScope.launch { repository.deleteMemoryFact(id) }
    }

    fun clearAllMemory() {
        viewModelScope.launch {
            repository.clearAllMemory()
            settingsStore.resetPersonalization()
            _statusBanner.value = "All saved personal memories cleared."
        }
    }

    fun setAutoSaveQuickChats(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoSaveQuickChats(enabled) }
    }

    fun setDailyRefreshEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setDailyRefreshEnabled(enabled)
            if (enabled && BatteryAndPermissionHelper.isDeviceOnline(appContext)) {
                refreshDefaultCommandsIfDue(force = false)
            }
        }
    }

    fun togglePinCustomDefaultChat(id: Long) {
        viewModelScope.launch {
            repository.togglePinCustomDefaultChat(id)
        }
    }

    fun saveCustomDefaultChat(
        id: Long = 0,
        triggerPhrase: String,
        variations: String,
        replyText: String
    ) {
        viewModelScope.launch {
            repository.saveCustomDefaultChat(id, triggerPhrase, variations, replyText)
            _statusBanner.value = "Saved \"$triggerPhrase\" to Default Chats Folder!"
        }
    }

    fun deleteCustomDefaultChat(id: Long) {
        viewModelScope.launch { repository.deleteCustomDefaultChat(id) }
    }

    fun clearCustomDefaultChats() {
        viewModelScope.launch {
            repository.clearCustomDefaultChats()
            _statusBanner.value = "Saved Default Chats Folder cleared."
        }
    }

    fun clearConversationHistory() {
        viewModelScope.launch {
            repository.clearConversationHistory()
            _lastReply.value = ""
            _streamingReply.value = ""
            _statusBanner.value = "Conversation history cleared."
        }
    }

    fun playTrainedAudioSample(rawResId: Int) {
        voiceManager.playRawReferenceClip(rawResId)
    }

    fun testCurrentVoice() {
        val settings = uiState.value.settings
        val sample = "Jiiii ${settings.preferredName}... ❤️ Main aapki Visitron hoon. Meri awaaz ab kaisi lag rahi hai?"
        voiceManager.speak(sample, settings)
    }

    // ---- Omni-Channel Messaging & Personal Style Engine ----

    private suspend fun handleMessagingIntent(
        intent: MessagingIntent,
        settings: VisitronSettings,
        speakGreetingFirst: Boolean
    ) {
        val styleProfile = settingsStore.personalStyleFlow.first()
        val ownerName = settings.preferredName.ifBlank { "Boss" }

        when (intent) {
            is MessagingIntent.OpenMessagingApp -> {
                val ok = MessagingChannelExecutor.openChannelApp(appContext, intent.channel)
                val msg = if (ok) {
                    "Ji $ownerName, ${intent.channel.displayName} open kar diya hai!"
                } else {
                    "Sorry $ownerName, device par ${intent.channel.displayName} app nahi mila."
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
                        openNotificationListenerSettings()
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
                        "$ownerName, incoming messages par direct reply karne ke liye Notification Bridge enable karein, ya kisi contact ka naam bolkar message draft karein!"
                    } else {
                        "$ownerName, abhi ${intent.channel?.displayName ?: "koi bhi"} incoming message notification pending nahi mila."
                    }
                    speakAndStreamReply(missingMsg, settings, "curious", interruptCurrent = !speakGreetingFirst)
                    return
                }

                prepareIncomingNotificationReply(
                    preview = matched,
                    extraInstruction = intent.instructionHint,
                    autoSendIfPossible = intent.autoSendRequested || !styleProfile.confirmBeforeSending,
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

    fun startComposeDraftFromUi(channel: MessagingChannel) {
        viewModelScope.launch {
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
        viewModelScope.launch {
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

    private suspend fun prepareIncomingNotificationReply(
        preview: IncomingNotificationPreview,
        extraInstruction: String,
        autoSendIfPossible: Boolean,
        settings: VisitronSettings,
        styleProfile: PersonalStyleProfile,
        speakGreetingFirst: Boolean
    ) {
        val ownerName = settings.preferredName.ifBlank { "Boss" }
        _pendingOutboundDraft.value = PendingOutboundDraft(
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

        val readyDraft = _pendingOutboundDraft.value?.copy(
            subject = generated.subject.ifBlank { _pendingOutboundDraft.value?.subject.orEmpty() },
            draftedBody = generated.body,
            isGenerating = false
        ) ?: return

        if (autoSendIfPossible && preview.canDirectReply) {
            _pendingOutboundDraft.value = null
            val outcome = MessagingChannelExecutor.sendDraft(appContext, readyDraft, ownerName)
            speakAndStreamReply(outcome.announcement, settings, "excited", interruptCurrent = !speakGreetingFirst)
            return
        }

        _pendingOutboundDraft.value = readyDraft
        VisitronKeyboardBus.updateLatestDraft(readyDraft.draftedBody)
        val spoken = "$ownerName, ${preview.channel.displayName} par ${preview.senderName} ke liye aapki style me reply tayyar hai: \"${generated.body}\". Screen par check karke Send dabaiye!"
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

        _pendingOutboundDraft.value = PendingOutboundDraft(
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

        _pendingOutboundDraft.value = _pendingOutboundDraft.value?.copy(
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

    private suspend fun generateStyledDraftWithFallback(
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
        Log.w(TAG, "Falling back to offline personal style template", e)
        PersonalStyleEngine.buildOfflineFallbackDraft(
            profile = profile,
            ownerName = ownerName,
            channel = channel,
            recipientName = recipientName,
            instructionOrTopic = instructionOrTopic,
            incomingMessage = incomingMessage
        )
    }

    fun selectDraftContact(contact: ResolvedContact) {
        val current = _pendingOutboundDraft.value ?: return
        val handle = when (current.channel) {
            MessagingChannel.GMAIL -> contact.email.orEmpty().ifBlank { contact.phoneNumber.orEmpty() }
            MessagingChannel.WHATSAPP, MessagingChannel.SMS -> contact.phoneNumber.orEmpty()
            MessagingChannel.INSTAGRAM -> contact.displayName
        }
        _pendingOutboundDraft.value = current.copy(
            recipientName = contact.displayName,
            recipientHandle = handle
        )
    }

    fun applyPickedContactUri(uri: Uri) {
        viewModelScope.launch {
            val resolved = ContactsLookupHelper.resolveContactFromUri(appContext, uri)
            if (resolved != null) {
                selectDraftContact(resolved)
                _statusBanner.value = "Selected ${resolved.displayName} from Contacts."
            } else {
                _errorMessage.value = "Could not read phone or email from the selected contact."
            }
        }
    }

    fun updateDraftBody(newBody: String) {
        _pendingOutboundDraft.value = _pendingOutboundDraft.value?.copy(draftedBody = newBody)
    }

    fun updateDraftSubject(newSubject: String) {
        _pendingOutboundDraft.value = _pendingOutboundDraft.value?.copy(subject = newSubject)
    }

    fun updateDraftChannel(channel: MessagingChannel) {
        val current = _pendingOutboundDraft.value ?: return
        val matching = current.candidateContacts.firstOrNull()
        val handle = when (channel) {
            MessagingChannel.GMAIL -> matching?.email.orEmpty()
            MessagingChannel.WHATSAPP, MessagingChannel.SMS -> matching?.phoneNumber.orEmpty()
            MessagingChannel.INSTAGRAM -> current.recipientName
        }
        _pendingOutboundDraft.value = current.copy(
            channel = channel,
            recipientHandle = handle
        )
    }

    fun regenerateCurrentDraft() {
        val current = _pendingOutboundDraft.value ?: return
        viewModelScope.launch {
            val settings = settingsStore.settingsFlow.first()
            val profile = settingsStore.personalStyleFlow.first()
            _pendingOutboundDraft.value = current.copy(isGenerating = true)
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
            _pendingOutboundDraft.value = _pendingOutboundDraft.value?.copy(
                subject = regenerated.subject.ifBlank { current.subject },
                draftedBody = regenerated.body,
                isGenerating = false
            )
        }
    }

    fun confirmAndSendCurrentDraft() {
        val draft = _pendingOutboundDraft.value ?: return
        viewModelScope.launch {
            val settings = settingsStore.settingsFlow.first()
            val outcome = MessagingChannelExecutor.sendDraft(appContext, draft, settings.preferredName)
            _pendingOutboundDraft.value = null
            _statusBanner.value = outcome.announcement
            speakAndStreamReply(outcome.announcement, settings, "excited", interruptCurrent = true)
        }
    }

    fun dismissCurrentDraft() {
        _pendingOutboundDraft.value = null
    }

    fun dismissIncomingNotification(key: String) {
        NotificationInboxBus.dismissPreview(key)
    }

    fun updatePersonalStyle(transform: (PersonalStyleProfile) -> PersonalStyleProfile) {
        viewModelScope.launch {
            val current = settingsStore.personalStyleFlow.first()
            settingsStore.updatePersonalStyleProfile(transform(current))
        }
    }

    fun setAutoReplyEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setAutoReplyEnabled(enabled)
            if (enabled) {
                if (VisitronNotificationListenerService.isNotificationAccessEnabled(appContext)) {
                    _statusBanner.value = "⚡ Auto Reply ON — incoming chats will reply automatically in your style!"
                } else {
                    _statusBanner.value = "⚡ Auto Reply ON — allow Notification Access so Visitron can reply to incoming chats."
                    openNotificationListenerSettings()
                }
            } else {
                _statusBanner.value = "Auto Reply turned OFF."
            }
        }
    }

    fun addStyleSampleMessage(sample: String) {
        val trimmed = sample.trim()
        if (trimmed.isBlank()) return
        updatePersonalStyle { profile ->
            val updated = (listOf(trimmed) + profile.sampleMessages).distinct().take(8)
            profile.copy(sampleMessages = updated)
        }
        _statusBanner.value = "Sample style message added!"
    }

    fun removeStyleSampleMessage(sample: String) {
        updatePersonalStyle { profile ->
            profile.copy(sampleMessages = profile.sampleMessages.filterNot { it == sample })
        }
    }

    override fun onCleared() {
        voiceManager.release()
        super.onCleared()
    }
}
