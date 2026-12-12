package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.model.MessagingChannel
import com.example.model.UiSfxType
import com.example.service.BatteryAndPermissionHelper
import com.example.service.VisitronWakeWordService
import com.example.ui.components.GlassDockSurface
import com.example.ui.components.LocalVisitronSfx
import com.example.ui.components.OutboundDraftGlassSheet
import com.example.ui.components.VisitronBackdrop
import com.example.ui.screens.AnimationStudioScreen
import com.example.ui.screens.ConversationScreen
import com.example.ui.screens.FullScreenAssistantOverlay
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsAndMemoryScreen
import com.example.ui.theme.GlassFrostedDeep
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.MistSilver
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.VisitronTheme
import com.example.viewmodel.VisitronViewModel

private object VisitronRoutes {
    const val HOME = "home"
    const val CHAT = "chat"
    const val STUDIO = "studio"
    const val SETTINGS = "settings"
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {

    private val viewModel: VisitronViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        handleWakeIntent(intent)

        setContent {
            VisitronTheme {
                CompositionLocalProvider(
                    LocalVisitronSfx provides { type -> viewModel.playUiSound(type) }
                ) {
                    VisitronAppRoot(viewModel = viewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasExtra("FIREBASE_APPCHECK_DEBUG_TOKEN")) {
            configureAppCheck(this, intent)
        }
        handleWakeIntent(intent)
    }

    private fun handleWakeIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(VisitronWakeWordService.EXTRA_WAKE_TRIGGERED, false) == true) {
            val trailing = intent.getStringExtra(VisitronWakeWordService.EXTRA_TRAILING_COMMAND).orEmpty()
            intent.removeExtra(VisitronWakeWordService.EXTRA_WAKE_TRIGGERED)
            viewModel.activateFromWakeWord(trailing)
        }
    }
}

@Composable
private fun VisitronAppRoot(viewModel: VisitronViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    var hasMicPermission by remember {
        mutableStateOf(BatteryAndPermissionHelper.hasMicrophonePermission(context))
    }
    var hasNotifPermission by remember {
        mutableStateOf(BatteryAndPermissionHelper.hasNotificationPermission(context))
    }
    var isIgnoringBatteryOpt by remember {
        mutableStateOf(BatteryAndPermissionHelper.isIgnoringBatteryOptimizations(context))
    }
    var pendingSettingsTabId by remember { mutableStateOf<String?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setMainUiVisible(true)
                Lifecycle.Event.ON_STOP -> viewModel.setMainUiVisible(false)
                Lifecycle.Event.ON_RESUME -> {
                    hasMicPermission = BatteryAndPermissionHelper.hasMicrophonePermission(context)
                    hasNotifPermission = BatteryAndPermissionHelper.hasNotificationPermission(context)
                    isIgnoringBatteryOpt = BatteryAndPermissionHelper.isIgnoringBatteryOptimizations(context)
                    viewModel.refreshMessagingPermissions()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            viewModel.setMainUiVisible(false)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (!granted) {
            viewModel.setWakeWordEnabled(false)
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    val contactsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshMessagingPermissions()
    }

    val contactPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickContact()
    ) { uri ->
        if (uri != null) {
            viewModel.applyPickedContactUri(uri)
        }
    }

    LaunchedEffect(uiState.errorMessage, uiState.statusBanner) {
        val msg = uiState.errorMessage ?: uiState.statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearAlerts()
        }
    }

    val tabs = remember {
        listOf(
            NavTab(VisitronRoutes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home),
            NavTab(VisitronRoutes.CHAT, "Chat", Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline),
            NavTab(VisitronRoutes.STUDIO, "Studio", Icons.Filled.Palette, Icons.Outlined.Palette),
            NavTab(VisitronRoutes.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
        )
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: VisitronRoutes.HOME

    fun navigateTo(route: String) {
        if (route != currentRoute) {
            viewModel.playUiSound(UiSfxType.TAB_SWITCH)
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
        isIgnoringBatteryOpt = BatteryAndPermissionHelper.isIgnoringBatteryOptimizations(context)
        hasMicPermission = BatteryAndPermissionHelper.hasMicrophonePermission(context)
        hasNotifPermission = BatteryAndPermissionHelper.hasNotificationPermission(context)
        viewModel.refreshConnectivity()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        VisitronBackdrop(
            backdropTheme = uiState.settings.backdropTheme,
            avatarStyle = uiState.settings.selectedAvatarStyle
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp
                val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .imePadding()
                                .navigationBarsPadding()
                        )
                    },
                    bottomBar = {
                        if (!useRail && !isImeVisible) {
                            val accent = uiState.settings.selectedAvatarStyle.primaryGlow
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                GlassDockSurface(
                                    accentColor = accent,
                                    shape = RoundedCornerShape(30.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        tabs.forEach { tab ->
                                            val selected = currentRoute == tab.route
                                            Surface(
                                                shape = RoundedCornerShape(22.dp),
                                                color = if (selected) accent.copy(alpha = 0.22f) else Color.Transparent,
                                                border = if (selected) {
                                                    BorderStroke(1.dp, accent.copy(alpha = 0.55f))
                                                } else null,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .minimumInteractiveComponentSize()
                                                    .clip(RoundedCornerShape(22.dp))
                                                    .clickable { navigateTo(tab.route) }
                                            ) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.Center,
                                                    modifier = Modifier.padding(vertical = 8.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = tab.label,
                                                        tint = if (selected) accent else MistSilver,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        text = tab.label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (selected) StarlightWhite else MistSilver
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                            .imePadding()
                            .statusBarsPadding()
                    ) {
                        if (useRail) {
                            NavigationRail(
                                containerColor = GlassFrostedDeep,
                                contentColor = StarlightWhite
                            ) {
                                tabs.forEach { tab ->
                                    val selected = currentRoute == tab.route
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateTo(tab.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label) },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = HoloCyan,
                                            selectedTextColor = HoloCyan,
                                            unselectedIconColor = MistSilver,
                                            unselectedTextColor = MistSilver,
                                            indicatorColor = HoloCyan.copy(alpha = 0.16f)
                                        )
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = VisitronRoutes.HOME
                            ) {
                                composable(VisitronRoutes.HOME) {
                                    HomeScreen(
                                        uiState = uiState,
                                        hasMicPermission = hasMicPermission,
                                        onRequestMicPermission = {
                                            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        },
                                        onToggleWakeWord = { enabled ->
                                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            }
                                            viewModel.setWakeWordEnabled(enabled)
                                        },
                                        onStartVoiceConversation = {
                                            viewModel.openFullScreenAssistant(startListeningImmediately = true)
                                        },
                                        onOpenFullScreen = {
                                            viewModel.openFullScreenAssistant(startListeningImmediately = false)
                                        },
                                        onOpenStudio = { navigateTo(VisitronRoutes.STUDIO) },
                                        onOpenSettings = {
                                            pendingSettingsTabId = null
                                            navigateTo(VisitronRoutes.SETTINGS)
                                        },
                                        onOpenStyleSettings = {
                                            pendingSettingsTabId = "style"
                                            navigateTo(VisitronRoutes.SETTINGS)
                                        },
                                        onComposeChannel = viewModel::startComposeDraftFromUi,
                                        onReplyNotification = viewModel::prepareReplyForNotification,
                                        onDismissNotification = viewModel::dismissIncomingNotification,
                                        onRequestContactsPermission = {
                                            contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
                                        },
                                        onOpenNotificationBridgeSettings = viewModel::openNotificationListenerSettings,
                                        onToggleAutoReply = viewModel::setAutoReplyEnabled,
                                        onQuickPrompt = { prompt ->
                                            viewModel.sendTextMessage(prompt)
                                            navigateTo(VisitronRoutes.CHAT)
                                        },
                                        onStopSpeaking = { viewModel.stopSpeaking() },
                                        onLaunchFloatingOrb = { viewModel.showFloatingOrbNow() }
                                    )
                                }

                                composable(VisitronRoutes.CHAT) {
                                    ConversationScreen(
                                        uiState = uiState,
                                        hasMicPermission = hasMicPermission,
                                        onRequestMicPermission = {
                                            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        },
                                        onSendMessage = viewModel::sendTextMessage,
                                        onMicToggle = { viewModel.toggleVoiceCapture(fromInChat = true) },
                                        onStopSpeaking = viewModel::stopSpeaking,
                                        onSpeakMessage = viewModel::speakMessage,
                                        onSaveAsDefaultChat = { trigger, variations, reply ->
                                            viewModel.saveCustomDefaultChat(0L, trigger, variations, reply)
                                        },
                                        onClearHistory = viewModel::clearConversationHistory
                                    )
                                }

                                composable(VisitronRoutes.STUDIO) {
                                    AnimationStudioScreen(
                                        settings = uiState.settings,
                                        onSelectAvatarStyle = viewModel::selectAvatarStyle,
                                        onStepAvatarStyle = viewModel::stepAvatarStyle,
                                        onSelectBackdrop = viewModel::selectBackdropTheme,
                                        onStepBackdrop = viewModel::stepBackdropTheme,
                                        onToggleSoundEffects = viewModel::setSoundEffectsEnabled,
                                        onLaunchFullScreenPreview = {
                                            viewModel.openFullScreenAssistant(startListeningImmediately = false)
                                        },
                                        onBack = { navigateTo(VisitronRoutes.HOME) }
                                    )
                                }

                                composable(VisitronRoutes.SETTINGS) {
                                    SettingsAndMemoryScreen(
                                        uiState = uiState,
                                        initialCategoryId = pendingSettingsTabId,
                                        hasMicPermission = hasMicPermission,
                                        hasNotificationPermission = hasNotifPermission,
                                        isIgnoringBatteryOpt = isIgnoringBatteryOpt,
                                        onRequestMicPermission = {
                                            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        },
                                        onRequestNotificationPermission = {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            }
                                        },
                                        onRequestContactsPermission = {
                                            contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
                                        },
                                        onOpenNotificationListenerSettings = viewModel::openNotificationListenerSettings,
                                        onComposeChannel = viewModel::startComposeDraftFromUi,
                                        onUpdateStylePreset = { preset ->
                                            viewModel.updatePersonalStyle { it.copy(stylePreset = preset) }
                                        },
                                        onUpdateEmojiDensity = { density ->
                                            viewModel.updatePersonalStyle { it.copy(emojiDensity = density) }
                                        },
                                        onUpdateGreetingStyle = { greeting ->
                                            viewModel.updatePersonalStyle { it.copy(greetingStyle = greeting) }
                                        },
                                        onUpdateSignOffStyle = { signOff ->
                                            viewModel.updatePersonalStyle { it.copy(signOffStyle = signOff) }
                                        },
                                        onUpdateCatchphrases = { phrases ->
                                            viewModel.updatePersonalStyle { it.copy(catchphrases = phrases) }
                                        },
                                        onToggleConfirmBeforeSending = { confirm ->
                                            viewModel.updatePersonalStyle { it.copy(confirmBeforeSending = confirm) }
                                        },
                                        onToggleAutoReply = viewModel::setAutoReplyEnabled,
                                        onToggleChannelEnabled = { channel, enabled ->
                                            viewModel.updatePersonalStyle { profile ->
                                                when (channel) {
                                                    MessagingChannel.WHATSAPP -> profile.copy(whatsappEnabled = enabled)
                                                    MessagingChannel.INSTAGRAM -> profile.copy(instagramEnabled = enabled)
                                                    MessagingChannel.SMS -> profile.copy(smsEnabled = enabled)
                                                    MessagingChannel.GMAIL -> profile.copy(gmailEnabled = enabled)
                                                }
                                            }
                                        },
                                        onAddSampleMessage = viewModel::addStyleSampleMessage,
                                        onRemoveSampleMessage = viewModel::removeStyleSampleMessage,
                                        onOpenAppSettings = { BatteryAndPermissionHelper.openAppSettings(context) },
                                        onOpenBatterySettings = { BatteryAndPermissionHelper.openBatteryOptimizationSettings(context) },
                                        onOpenOverlaySettings = viewModel::openOverlaySettings,
                                        onOpenKeyboardSettings = viewModel::openKeyboardSettings,
                                        onOpenAccessibilitySettings = viewModel::openAccessibilitySettings,
                                        onTestSpotifyLink = {
                                            viewModel.runSpotifyPrompt("Hindi Romantic Hits")
                                            navigateTo(VisitronRoutes.CHAT)
                                        },
                                        onRestoreActionPresets = viewModel::restoreDefaultActionPresets,
                                        onToggleWakeWord = { enabled ->
                                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            }
                                            viewModel.setWakeWordEnabled(enabled)
                                        },
                                        onToggleScreenOff = viewModel::setScreenOffListening,
                                        onToggleContinuousVoiceLoop = viewModel::setContinuousVoiceLoop,
                                        onToggleFloatingOrb = viewModel::setFloatingOrbEnabled,
                                        onLaunchFloatingOrb = viewModel::showFloatingOrbNow,
                                        onToggleSoundEffects = viewModel::setSoundEffectsEnabled,
                                        onPreferredNameChange = viewModel::setPreferredName,
                                        onLanguageChange = viewModel::setLanguagePreference,
                                        onRomanticIntensityChange = viewModel::setRomanticIntensity,
                                        onFavoriteGreetingChange = viewModel::setFavoriteGreetingIndex,
                                        onVoiceNameChange = viewModel::setVoiceName,
                                        onVoiceSpeedChange = viewModel::setVoiceSpeed,
                                        onVoicePitchChange = viewModel::setVoicePitch,
                                        onVoiceBoostGainChange = viewModel::setVoiceBoostGain,
                                        onTestVoice = viewModel::testCurrentVoice,
                                        onToggleAutoSaveQuickChats = viewModel::setAutoSaveQuickChats,
                                        onToggleDailyRefresh = viewModel::setDailyRefreshEnabled,
                                        onManualDailyRefresh = viewModel::refreshDefaultCommandsNow,
                                        onTogglePinCustomDefaultChat = viewModel::togglePinCustomDefaultChat,
                                        onSaveCustomDefaultChat = viewModel::saveCustomDefaultChat,
                                        onDeleteCustomDefaultChat = viewModel::deleteCustomDefaultChat,
                                        onClearCustomDefaultChats = viewModel::clearCustomDefaultChats,
                                        onRunCustomDefaultChat = { trigger ->
                                            viewModel.sendTextMessage(trigger)
                                            navigateTo(VisitronRoutes.CHAT)
                                        },
                                        onToggleMemory = viewModel::setMemoryEnabled,
                                        onAddMemoryFact = viewModel::addMemoryFact,
                                        onDeleteMemoryFact = viewModel::deleteMemoryFact,
                                        onClearAllMemory = viewModel::clearAllMemory,
                                        onPorcupineKeyChange = viewModel::setPorcupineAccessKey,
                                        onPlayTrainedAudioSample = viewModel::playTrainedAudioSample
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Full-Screen Cinematic Assistant Experience
        FullScreenAssistantOverlay(
            visible = uiState.fullScreenAssistantOpen,
            settings = uiState.settings,
            assistantState = uiState.assistantState,
            handsFreeLoopActive = uiState.handsFreeLoopActive,
            audioLevel = uiState.audioLevel,
            liveTranscript = uiState.liveTranscript,
            assistantReply = uiState.streamingReply.ifBlank { uiState.lastAssistantReply },
            onMicToggle = {
                if (!hasMicPermission) {
                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                } else {
                    viewModel.toggleVoiceCapture()
                }
            },
            onStopSpeaking = viewModel::stopSpeaking,
            onDismiss = viewModel::dismissFullScreenAssistant
        )

        // Personal-Style Messaging Draft & Confirmation Sheet (WhatsApp / IG / SMS / Gmail)
        OutboundDraftGlassSheet(
            draft = uiState.pendingOutboundDraft,
            onSelectChannel = viewModel::updateDraftChannel,
            onSelectContact = viewModel::selectDraftContact,
            onPickContact = { contactPickerLauncher.launch(null) },
            onUpdateSubject = viewModel::updateDraftSubject,
            onUpdateBody = viewModel::updateDraftBody,
            onRegenerate = viewModel::regenerateCurrentDraft,
            onSpeakDraft = viewModel::speakMessage,
            onSendDraft = viewModel::confirmAndSendCurrentDraft,
            onDismiss = viewModel::dismissCurrentDraft
        )
    }
}
