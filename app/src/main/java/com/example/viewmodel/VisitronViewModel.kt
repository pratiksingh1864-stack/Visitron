package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiErrorHelper
import com.example.ai.DailyCommandRefreshEngine
import com.example.ai.DefaultChatMatcher
import com.example.ai.DeviceActionCommandEngine
import com.example.ai.MessagingCommandEngine
import com.example.ai.VisitronPersonality
import com.example.model.AssistantState
import com.example.model.AutoReplyRecord
import com.example.model.AvatarStyle
import com.example.model.BackdropTheme
import com.example.model.BuiltInCommandRefresh
import com.example.model.ChatMessage
import com.example.model.CustomDefaultChat
import com.example.model.IncomingNotificationPreview
import com.example.model.LanguagePreference
import com.example.model.MemoryFact
import com.example.model.MessagingChannel
import com.example.model.PendingOutboundDraft
import com.example.model.PersonalStyleProfile
import com.example.model.ResolvedContact
import com.example.model.RomanticIntensity
import com.example.model.StudioNavigator
import com.example.model.UiSfxType
import com.example.model.VisitronSettings
import com.example.service.BatteryAndPermissionHelper
import com.example.service.ContactsLookupHelper
import com.example.service.DeviceActionExecutor
import com.example.service.MessagingChannelExecutor
import com.example.service.NotificationInboxBus
import com.example.service.VisitronAccessibilityService
import com.example.service.VisitronAssistantCoordinator
import com.example.service.VisitronKeyboardBus
import com.example.service.VisitronNotificationListenerService
import com.example.service.VisitronWakeWordService
import com.example.service.WakeWordBus
import com.example.service.WakeWordServiceStatus
import com.example.voice.AcousticWakeWordEngine
import com.example.voice.SoftGlassSoundEngine
import com.example.voice.TrainedPhraseProfile
import com.example.voice.VoiceOption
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

private const val TAG = "VisitronViewModel"

data class VisitronUiState(
    val settings: VisitronSettings = VisitronSettings(),
    val personalStyle: PersonalStyleProfile = PersonalStyleProfile(),
    val assistantState: AssistantState = AssistantState.IDLE,
    val audioLevel: Float = 0f,
    val fullScreenAssistantOpen: Boolean = false,
    val handsFreeLoopActive: Boolean = false,
    val floatingOrbVisible: Boolean = false,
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
    private val coordinator = VisitronAssistantCoordinator.getInstance(appContext)
    private val settingsStore = coordinator.settingsStore
    private val repository = coordinator.repository
    private val voiceManager = coordinator.voiceManager
    private val dailyRefreshEngine = DailyCommandRefreshEngine()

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
    private val _wakeProfile = MutableStateFlow<TrainedPhraseProfile?>(null)
    private val _trainedHinglish = MutableStateFlow<List<TrainedPhraseProfile>>(emptyList())

    private val refreshMutex = Mutex()
    private val seedingJob: Job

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
        val assistantState: AssistantState,
        val voiceAudio: Float,
        val isListeningOrSpeaking: Boolean,
        val handsFreeLoopActive: Boolean,
        val floatingOrbVisible: Boolean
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
            coordinator.pendingOutboundDraft,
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
        coordinator.assistantState,
        voiceManager.audioLevel,
        coordinator.handsFreeLoopActive,
        coordinator.floatingOrbVisible
    ) { state, audio, loopActive, orbVisible ->
        val activeVoice = state == AssistantState.LISTENING || state == AssistantState.SPEAKING
        InteractionSnapshot(
            assistantState = state,
            voiceAudio = audio,
            isListeningOrSpeaking = activeVoice,
            handsFreeLoopActive = loopActive,
            floatingOrbVisible = orbVisible
        )
    }

    private val dailyRefreshFlow = combine(
        combine(_isRefreshingDaily, settingsStore.lastDailyRefreshDateFlow, settingsStore.lastDailyRefreshSummaryFlow) { r, d, s ->
            Triple(r, d, s)
        },
        _accessibilityEnabled,
        _spotifyInstalled,
        coordinator.activeReminderLabel,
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
        combine(
            coordinator.fullScreenOpen,
            coordinator.liveTranscript,
            coordinator.streamingReply,
            coordinator.lastReply
        ) { fs, tr, sr, lr ->
            listOf(fs, tr, sr, lr)
        },
        combine(
            coordinator.errorMessage,
            coordinator.statusBanner,
            _isOnline,
            _wakeProfile,
            _trainedHinglish
        ) { err, banner, online, wakeProf, trainedList ->
            listOf(err, banner, online, wakeProf, trainedList)
        },
        dailyRefreshFlow
    ) { core, interact, uiMeta, alerts, daily ->
        val fullScreen = uiMeta[0] as Boolean
        val transcript = uiMeta[1] as String
        val streaming = uiMeta[2] as String
        val lastReply = uiMeta[3] as String

        val effectiveAudio = if (interact.isListeningOrSpeaking) {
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
            assistantState = interact.assistantState,
            audioLevel = effectiveAudio,
            fullScreenAssistantOpen = fullScreen,
            handsFreeLoopActive = interact.handsFreeLoopActive,
            floatingOrbVisible = interact.floatingOrbVisible,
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
            coordinator.spotifyLinkedPulse.collect { linked ->
                if (linked != null) {
                    _spotifyInstalled.value = linked
                }
            }
        }
        viewModelScope.launch {
            WakeWordBus.events.collect { event ->
                if (!event.handledByOrb) {
                    coordinator.activateFromWakeWord(event.trailingCommand)
                }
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

    fun setMainUiVisible(visible: Boolean) {
        coordinator.setMainUiVisible(visible)
    }

    fun playUiSound(type: UiSfxType) {
        coordinator.playUiSound(type)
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
            coordinator.statusBanner.value = if (addedCount > 0) {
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
            coordinator.errorMessage.value = "Internet offline hai, Boss. Net milte hi default commands refresh ho jayengi."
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
                    coordinator.statusBanner.value = outcome.summary
                }
            } catch (e: TimeoutCancellationException) {
                Log.w(TAG, "Daily command refresh timed out", e)
                if (force) {
                    coordinator.errorMessage.value = "Daily refresh timed out. Please try again on a faster connection."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val detail = AiErrorHelper.describeFailure(e)
                if (force) {
                    Log.e(TAG, "Daily command refresh failed: $detail", e)
                    coordinator.errorMessage.value = detail
                } else {
                    Log.w(TAG, "Auto daily command refresh deferred: $detail", e)
                }
            } finally {
                _isRefreshingDaily.value = false
                refreshMutex.unlock()
            }
        }
    }

    fun clearAlerts() {
        coordinator.errorMessage.value = null
        coordinator.statusBanner.value = null
    }

    fun activateFromWakeWord(trailingCommand: String = "") {
        coordinator.activateFromWakeWord(trailingCommand = trailingCommand, preferFloatingOrb = false)
    }

    fun openFullScreenAssistant(startListeningImmediately: Boolean = false) {
        coordinator.openFullScreenAssistant(startListeningImmediately = startListeningImmediately)
    }

    fun dismissFullScreenAssistant() {
        coordinator.dismissFullScreenAssistant()
    }

    fun showFloatingOrbNow() {
        if (!BatteryAndPermissionHelper.hasOverlayPermission(appContext)) {
            BatteryAndPermissionHelper.openOverlaySettings(appContext)
            coordinator.statusBanner.value = "Allow 'Display over other apps' so the glowing Visitron orb floats over all screens."
            return
        }
        coordinator.showFloatingOrb()
        if (BatteryAndPermissionHelper.hasMicrophonePermission(appContext)) {
            coordinator.startVoiceCapture(fromFloatingOrb = true)
        }
    }

    fun dismissFloatingOrb() {
        coordinator.dismissFloatingOrb()
    }

    fun toggleVoiceCapture(fromInChat: Boolean = false) {
        coordinator.toggleVoiceCapture(fromFloatingOrb = false, fromInChat = fromInChat)
    }

    fun startVoiceCapture(fromInChat: Boolean = false) {
        coordinator.startVoiceCapture(fromFloatingOrb = false, fromInChat = fromInChat)
    }

    fun stopSpeaking() {
        coordinator.stopSpeaking()
    }

    fun speakMessage(text: String) {
        coordinator.speakMessage(text)
    }

    fun sendTextMessage(text: String) {
        coordinator.sendTextMessage(text)
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && !BatteryAndPermissionHelper.hasMicrophonePermission(appContext)) {
                coordinator.errorMessage.value = "Please grant Microphone permission before enabling background wake-word listening."
                return@launch
            }
            settingsStore.setWakeWordEnabled(enabled)
            val screenOff = settingsStore.settingsFlow.first().screenOffListening
            if (enabled) {
                VisitronWakeWordService.start(appContext, screenOff)
                coordinator.statusBanner.value = "Wake-word listener active locally for \"Visitron\"."
            } else {
                VisitronWakeWordService.stop(appContext)
                coordinator.statusBanner.value = "Background wake-word listening stopped."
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
        SoftGlassSoundEngine.soundEnabled = enabled
        viewModelScope.launch { settingsStore.setSoundEffectsEnabled(enabled) }
    }

    fun setContinuousVoiceLoop(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setContinuousVoiceLoop(enabled)
            if (!enabled && coordinator.handsFreeLoopActive.value) {
                coordinator.stopHandsFreeSession(restoreWakeWord = true)
            }
            coordinator.statusBanner.value = if (enabled) {
                "Continuous hands-free voice loop enabled — no repeated mic taps needed!"
            } else {
                "Single-turn mic mode enabled."
            }
        }
    }

    fun setFloatingOrbEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setFloatingOrbEnabled(enabled)
            if (enabled && !BatteryAndPermissionHelper.hasOverlayPermission(appContext)) {
                BatteryAndPermissionHelper.openOverlaySettings(appContext)
                coordinator.statusBanner.value = "Grant 'Display over other apps' so the Visitron orb floats over Home & apps."
            } else if (!enabled && coordinator.floatingOrbVisible.value) {
                coordinator.dismissFloatingOrb()
            }
        }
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
            coordinator.statusBanner.value = "All saved personal memories cleared."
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
            coordinator.statusBanner.value = "Saved \"$triggerPhrase\" to Default Chats Folder!"
        }
    }

    fun deleteCustomDefaultChat(id: Long) {
        viewModelScope.launch { repository.deleteCustomDefaultChat(id) }
    }

    fun clearCustomDefaultChats() {
        viewModelScope.launch {
            repository.clearCustomDefaultChats()
            coordinator.statusBanner.value = "Saved Default Chats Folder cleared."
        }
    }

    fun clearConversationHistory() {
        viewModelScope.launch {
            repository.clearConversationHistory()
            coordinator.lastReply.value = ""
            coordinator.streamingReply.value = ""
            coordinator.statusBanner.value = "Conversation history cleared."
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

    fun startComposeDraftFromUi(channel: MessagingChannel) {
        coordinator.startComposeDraftFromUi(channel)
    }

    fun prepareReplyForNotification(preview: IncomingNotificationPreview) {
        coordinator.prepareReplyForNotification(preview)
    }

    fun selectDraftContact(contact: ResolvedContact) {
        val current = coordinator.pendingOutboundDraft.value ?: return
        val handle = when (current.channel) {
            MessagingChannel.GMAIL -> contact.email.orEmpty().ifBlank { contact.phoneNumber.orEmpty() }
            MessagingChannel.WHATSAPP, MessagingChannel.SMS -> contact.phoneNumber.orEmpty()
            MessagingChannel.INSTAGRAM -> contact.displayName
        }
        coordinator.pendingOutboundDraft.value = current.copy(
            recipientName = contact.displayName,
            recipientHandle = handle
        )
    }

    fun applyPickedContactUri(uri: Uri) {
        viewModelScope.launch {
            val resolved = ContactsLookupHelper.resolveContactFromUri(appContext, uri)
            if (resolved != null) {
                selectDraftContact(resolved)
                coordinator.statusBanner.value = "Selected ${resolved.displayName} from Contacts."
            } else {
                coordinator.errorMessage.value = "Could not read phone or email from the selected contact."
            }
        }
    }

    fun updateDraftBody(newBody: String) {
        coordinator.pendingOutboundDraft.value =
            coordinator.pendingOutboundDraft.value?.copy(draftedBody = newBody)
    }

    fun updateDraftSubject(newSubject: String) {
        coordinator.pendingOutboundDraft.value =
            coordinator.pendingOutboundDraft.value?.copy(subject = newSubject)
    }

    fun updateDraftChannel(channel: MessagingChannel) {
        val current = coordinator.pendingOutboundDraft.value ?: return
        val matching = current.candidateContacts.firstOrNull()
        val handle = when (channel) {
            MessagingChannel.GMAIL -> matching?.email.orEmpty()
            MessagingChannel.WHATSAPP, MessagingChannel.SMS -> matching?.phoneNumber.orEmpty()
            MessagingChannel.INSTAGRAM -> current.recipientName
        }
        coordinator.pendingOutboundDraft.value = current.copy(
            channel = channel,
            recipientHandle = handle
        )
    }

    fun regenerateCurrentDraft() {
        coordinator.regenerateCurrentDraft()
    }

    fun confirmAndSendCurrentDraft() {
        coordinator.confirmAndSendCurrentDraft()
    }

    fun dismissCurrentDraft() {
        coordinator.pendingOutboundDraft.value = null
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
                    coordinator.statusBanner.value = "⚡ Auto Reply ON — incoming chats will reply automatically in your style!"
                } else {
                    coordinator.statusBanner.value = "⚡ Auto Reply ON — allow Notification Access so Visitron can reply to incoming chats."
                    openNotificationListenerSettings()
                }
            } else {
                coordinator.statusBanner.value = "Auto Reply turned OFF."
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
        coordinator.statusBanner.value = "Sample style message added!"
    }

    fun removeStyleSampleMessage(sample: String) {
        updatePersonalStyle { profile ->
            profile.copy(sampleMessages = profile.sampleMessages.filterNot { it == sample })
        }
    }
}
