package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.CustomDefaultChat
import com.example.model.EmojiDensity
import com.example.model.LanguagePreference
import com.example.model.MessagingChannel
import com.example.model.RomanticIntensity
import com.example.model.StylePreset
import com.example.model.UiSfxType
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassDockSurface
import com.example.ui.components.LocalVisitronSfx
import com.example.ui.components.StyleAndLinksCards
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.GeminiBlue
import com.example.ui.theme.GeminiCyan
import com.example.ui.theme.GeminiViolet
import com.example.ui.theme.GlassSurfaceElevated
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.MistSilver
import com.example.ui.theme.RomanticRose
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.VoidObsidian
import com.example.viewmodel.VisitronUiState

private enum class SettingsCategory(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val accent: Color
) {
    WAKE_SYSTEM("wake", "Wake", Icons.Default.Mic, GeminiCyan),
    VOICE_VIBE("voice", "Voice", Icons.Default.RecordVoiceOver, RomanticRose),
    STYLE_LINKS("style", "Style & Links", Icons.Default.AutoAwesome, GeminiViolet),
    COMMANDS("commands", "Commands", Icons.Default.Bolt, StarlightGold),
    MEMORY("memory", "Memory", Icons.Default.Psychology, AuroraEmerald)
}

@Composable
fun SettingsAndMemoryScreen(
    uiState: VisitronUiState,
    initialCategoryId: String? = null,
    hasMicPermission: Boolean,
    hasNotificationPermission: Boolean,
    isIgnoringBatteryOpt: Boolean,
    onRequestMicPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestContactsPermission: () -> Unit,
    onOpenNotificationListenerSettings: () -> Unit,
    onComposeChannel: (MessagingChannel) -> Unit,
    onUpdateStylePreset: (StylePreset) -> Unit,
    onUpdateEmojiDensity: (EmojiDensity) -> Unit,
    onUpdateGreetingStyle: (String) -> Unit,
    onUpdateSignOffStyle: (String) -> Unit,
    onUpdateCatchphrases: (String) -> Unit,
    onToggleConfirmBeforeSending: (Boolean) -> Unit,
    onToggleAutoReply: (Boolean) -> Unit,
    onToggleChannelEnabled: (MessagingChannel, Boolean) -> Unit,
    onAddSampleMessage: (String) -> Unit,
    onRemoveSampleMessage: (String) -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenKeyboardSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onTestSpotifyLink: () -> Unit,
    onRestoreActionPresets: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onToggleScreenOff: (Boolean) -> Unit,
    onToggleContinuousVoiceLoop: (Boolean) -> Unit,
    onToggleFloatingOrb: (Boolean) -> Unit,
    onLaunchFloatingOrb: () -> Unit,
    onToggleSoundEffects: (Boolean) -> Unit,
    onPreferredNameChange: (String) -> Unit,
    onLanguageChange: (LanguagePreference) -> Unit,
    onRomanticIntensityChange: (RomanticIntensity) -> Unit,
    onFavoriteGreetingChange: (Int) -> Unit,
    onVoiceNameChange: (String) -> Unit,
    onVoiceSpeedChange: (Float) -> Unit,
    onVoicePitchChange: (Float) -> Unit,
    onVoiceBoostGainChange: (Float) -> Unit,
    onTestVoice: () -> Unit,
    onToggleAutoSaveQuickChats: (Boolean) -> Unit,
    onToggleDailyRefresh: (Boolean) -> Unit,
    onManualDailyRefresh: () -> Unit,
    onTogglePinCustomDefaultChat: (Long) -> Unit,
    onSaveCustomDefaultChat: (Long, String, String, String) -> Unit,
    onDeleteCustomDefaultChat: (Long) -> Unit,
    onClearCustomDefaultChats: () -> Unit,
    onRunCustomDefaultChat: (String) -> Unit,
    onToggleMemory: (Boolean) -> Unit,
    onAddMemoryFact: (String, String) -> Unit,
    onDeleteMemoryFact: (Long) -> Unit,
    onClearAllMemory: () -> Unit,
    onPorcupineKeyChange: (String) -> Unit,
    onPlayTrainedAudioSample: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = uiState.settings
    val sfx = LocalVisitronSfx.current
    var selectedCategory by remember(initialCategoryId) {
        mutableStateOf(
            SettingsCategory.entries.find { it.id == initialCategoryId } ?: SettingsCategory.WAKE_SYSTEM
        )
    }
    var showAddMemoryDialog by remember { mutableStateOf(false) }
    var folderExpanded by remember { mutableStateOf(true) }
    var editingDefaultChat by remember { mutableStateOf<CustomDefaultChat?>(null) }
    var showDefaultChatDialog by remember { mutableStateOf(false) }
    var nameDraft by remember(settings.preferredName) { mutableStateOf(settings.preferredName) }
    var porcupineDraft by remember(settings.porcupineAccessKey) { mutableStateOf(settings.porcupineAccessKey) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        // Clean Header
        Text(
            text = "SETTINGS",
            style = MaterialTheme.typography.headlineMedium,
            color = StarlightWhite
        )
        Text(
            text = "Focused controls for wake-word, voice, commands & privacy",
            style = MaterialTheme.typography.bodyMedium,
            color = MistSilver
        )

        Spacer(Modifier.height(12.dp))

        // Top Category Filter Bar (Gemini Frosted Dock)
        GlassDockSurface(
            accentColor = selectedCategory.accent,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(SettingsCategory.entries) { category ->
                    val selected = category == selectedCategory
                    Surface(
                        onClick = {
                            if (selectedCategory != category) {
                                sfx(UiSfxType.TAB_SWITCH)
                                selectedCategory = category
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) category.accent.copy(alpha = 0.24f) else Color.Transparent,
                        border = if (selected) BorderStroke(1.dp, category.accent.copy(alpha = 0.65f)) else null,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_tab_${category.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = category.icon,
                                contentDescription = category.title,
                                tint = if (selected) category.accent else MistSilver,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = category.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) StarlightWhite else MistSilver
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Category Content Area
        AnimatedContent(
            targetState = selectedCategory,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.weight(1f),
            label = "settings_category_switch"
        ) { activeTab ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (activeTab) {
                    SettingsCategory.WAKE_SYSTEM -> {
                        item {
                            SectionLabel("WAKE-WORD ENGINE", GeminiCyan)
                            GlassCard(
                                accentColor = GeminiCyan,
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    SwitchRow(
                                        title = "Enable \"Visitron\" Wake Word",
                                        subtitle = uiState.wakeWordStatus.statusText,
                                        checked = settings.wakeWordEnabled,
                                        onCheckedChange = {
                                            if (it && !hasMicPermission) onRequestMicPermission() else onToggleWakeWord(it)
                                        },
                                        testTag = "settings_wake_word_switch"
                                    )
                                    SwitchRow(
                                        title = "Continuous Hands-Free Loop",
                                        subtitle = "Auto re-opens mic after every Visitron reply until you say \"Stop\"",
                                        checked = settings.continuousVoiceLoop,
                                        onCheckedChange = onToggleContinuousVoiceLoop,
                                        testTag = "settings_continuous_loop_switch"
                                    )
                                    SwitchRow(
                                        title = "Floating Glowing Orb Over Apps",
                                        subtitle = "Shows draggable orb HUD over Home, YouTube & IG without hijacking screen",
                                        checked = settings.floatingOrbEnabled,
                                        onCheckedChange = onToggleFloatingOrb,
                                        testTag = "settings_floating_orb_switch"
                                    )
                                    SwitchRow(
                                        title = "Futuristic Soft Glass Chimes",
                                        subtitle = "Bell-glass chime sounds on tab switches, buttons, toggles & wake-ups",
                                        checked = settings.soundEffectsEnabled,
                                        onCheckedChange = onToggleSoundEffects,
                                        testTag = "settings_glass_sfx_switch"
                                    )
                                    SwitchRow(
                                        title = "Screen-Off Listening (where supported)",
                                        subtitle = "Holds partial wake lock only while service runs",
                                        checked = settings.screenOffListening,
                                        onCheckedChange = onToggleScreenOff,
                                        testTag = "settings_screen_off_switch"
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            sfx(UiSfxType.WAKE_CHIME)
                                            onLaunchFloatingOrb()
                                        },
                                        shape = RoundedCornerShape(50),
                                        border = BorderStroke(1.dp, GeminiCyan.copy(alpha = 0.65f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("settings_launch_orb_button")
                                    ) {
                                        Icon(Icons.Default.Layers, contentDescription = null, tint = GeminiCyan, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = if (uiState.overlayPermissionGranted) "Launch Floating Visitron Orb Now" else "Allow Overlay & Launch Orb",
                                            color = StarlightWhite
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            SectionLabel("PERMISSIONS & SYSTEM HEALTH", GeminiBlue)
                            GlassCard(
                                accentColor = GeminiBlue,
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    StatusActionRow(
                                        icon = Icons.Default.Mic,
                                        title = "Microphone Permission",
                                        status = if (hasMicPermission) "Granted" else "Required for voice & wake word",
                                        ok = hasMicPermission,
                                        actionLabel = if (hasMicPermission) "App Info" else "Grant",
                                        onClick = { if (hasMicPermission) onOpenAppSettings() else onRequestMicPermission() }
                                    )
                                    StatusActionRow(
                                        icon = Icons.Default.Notifications,
                                        title = "Notification Permission",
                                        status = if (hasNotificationPermission) "Granted" else "Needed for background alerts",
                                        ok = hasNotificationPermission,
                                        actionLabel = if (hasNotificationPermission) "Settings" else "Grant",
                                        onClick = {
                                            if (hasNotificationPermission) onOpenAppSettings() else onRequestNotificationPermission()
                                        }
                                    )
                                    StatusActionRow(
                                        icon = Icons.Default.BatteryChargingFull,
                                        title = "Battery Optimization",
                                        status = if (isIgnoringBatteryOpt) "Unrestricted (Best reliability)"
                                        else "Optimized — tap for uninterrupted wake-word",
                                        ok = isIgnoringBatteryOpt,
                                        actionLabel = "Configure",
                                        onClick = onOpenBatterySettings
                                    )
                                    StatusActionRow(
                                        icon = Icons.Default.Layers,
                                        title = "Display Over Other Apps",
                                        status = if (uiState.overlayPermissionGranted)
                                            "Granted — \"Visitron\" pops up over Home & other apps"
                                        else
                                            "Allow so \"Visitron\" opens over Home & other apps",
                                        ok = uiState.overlayPermissionGranted,
                                        actionLabel = if (uiState.overlayPermissionGranted) "Manage" else "Allow",
                                        onClick = onOpenOverlaySettings
                                    )
                                    StatusActionRow(
                                        icon = Icons.Default.Keyboard,
                                        title = "Visitron AI Keyboard",
                                        status = when {
                                            uiState.keyboardSelected -> "Active Keyboard — Voice & Draft typing ready in all apps"
                                            uiState.keyboardEnabled -> "Enabled — tap Switch to type with Visitron in other apps"
                                            else -> "Optional — enable to let Visitron type in other apps"
                                        },
                                        ok = uiState.keyboardSelected || uiState.keyboardEnabled,
                                        actionLabel = when {
                                            uiState.keyboardSelected -> "Switch"
                                            uiState.keyboardEnabled -> "Select"
                                            else -> "Enable"
                                        },
                                        onClick = onOpenKeyboardSettings
                                    )
                                    StatusActionRow(
                                        icon = Icons.Default.AccessibilityNew,
                                        title = "Hands-Free Accessibility",
                                        status = if (uiState.accessibilityEnabled) "Active (Home, Back, Screenshot, Recents)"
                                        else "Optional — enable for system navigation by voice",
                                        ok = uiState.accessibilityEnabled,
                                        actionLabel = if (uiState.accessibilityEnabled) "Manage" else "Enable",
                                        onClick = onOpenAccessibilitySettings
                                    )
                                    StatusActionRow(
                                        icon = Icons.Default.MusicNote,
                                        title = "Spotify Music Bridge",
                                        status = if (uiState.spotifyInstalled) "Spotify App Detected — Voice Playback Ready"
                                        else "Web Fallback Active (install Spotify app for direct play)",
                                        ok = uiState.spotifyInstalled,
                                        actionLabel = "Test Play",
                                        onClick = onTestSpotifyLink
                                    )
                                }
                            }
                        }

                        item {
                            SectionLabel("TRAINED VOICE & HINGLISH MODEL", AuroraEmerald)
                            GlassCard(
                                accentColor = AuroraEmerald,
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    val wakeProf = uiState.wakeWordProfile
                                    if (wakeProf != null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Wake Word: \"Visitron\"",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = StarlightWhite
                                                )
                                                Text(
                                                    text = "Owner template active (${wakeProf.durationMs}ms, ${wakeProf.frames.size} frames)",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MistSilver
                                                )
                                            }
                                            IconButton(
                                                onClick = { onPlayTrainedAudioSample(wakeProf.rawResId) },
                                                modifier = Modifier.testTag("play_wake_sample_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.PlayArrow,
                                                    contentDescription = "Play wake word sample",
                                                    tint = GeminiCyan
                                                )
                                            }
                                        }
                                    }
                                    uiState.hinglishTrainingProfiles.forEach { sample ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Hinglish: \"${sample.expectedHinglish}\"",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = StarlightWhite
                                                )
                                                Text(
                                                    text = "${sample.label} • Devanagari + N-best active",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MistSilver
                                                )
                                            }
                                            Row {
                                                IconButton(onClick = { onPlayTrainedAudioSample(sample.rawResId) }) {
                                                    Icon(
                                                        imageVector = Icons.Default.PlayArrow,
                                                        contentDescription = "Play training sample",
                                                        tint = StarlightGold
                                                    )
                                                }
                                                TextButton(onClick = { onRunCustomDefaultChat(sample.expectedHinglish) }) {
                                                    Text("Test", color = AuroraEmerald)
                                                }
                                            }
                                        }
                                    }
                                    OutlinedTextField(
                                        value = porcupineDraft,
                                        onValueChange = {
                                            porcupineDraft = it
                                            onPorcupineKeyChange(it)
                                        },
                                        label = { Text("Optional Picovoice AccessKey") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }

                    SettingsCategory.VOICE_VIBE -> {
                        item {
                            SectionLabel("COMPANION IDENTITY & LANGUAGE", RomanticRose)
                            GlassCard(
                                accentColor = RomanticRose,
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = nameDraft,
                                            onValueChange = { nameDraft = it },
                                            label = { Text("Preferred Owner Name") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("settings_name_input")
                                        )
                                        Button(
                                            onClick = { onPreferredNameChange(nameDraft) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = GeminiBlue,
                                                contentColor = VoidObsidian
                                            ),
                                            modifier = Modifier.height(52.dp)
                                        ) {
                                            Text("Save")
                                        }
                                    }

                                    Text("Language Preference", style = MaterialTheme.typography.labelLarge, color = StarlightWhite)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(LanguagePreference.entries) { lang ->
                                            FilterChip(
                                                selected = settings.languagePreference == lang,
                                                onClick = { onLanguageChange(lang) },
                                                label = { Text(lang.displayName) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = GeminiBlue.copy(alpha = 0.28f),
                                                    selectedLabelColor = StarlightWhite,
                                                    labelColor = MistSilver
                                                )
                                            )
                                        }
                                    }

                                    Text("Personality Warmth", style = MaterialTheme.typography.labelLarge, color = StarlightWhite)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(RomanticIntensity.entries) { intensity ->
                                            FilterChip(
                                                selected = settings.romanticIntensity == intensity,
                                                onClick = { onRomanticIntensityChange(intensity) },
                                                label = { Text(intensity.displayName) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = RomanticRose.copy(alpha = 0.28f),
                                                    selectedLabelColor = StarlightWhite,
                                                    labelColor = MistSilver
                                                )
                                            )
                                        }
                                    }

                                    Text("Favorite Greeting", style = MaterialTheme.typography.labelLarge, color = StarlightWhite)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        item {
                                            FilterChip(
                                                selected = settings.favoriteGreetingIndex == -1,
                                                onClick = { onFavoriteGreetingChange(-1) },
                                                label = { Text("Randomized") }
                                            )
                                        }
                                        items(uiState.greetingOptions.indices.toList()) { idx ->
                                            FilterChip(
                                                selected = settings.favoriteGreetingIndex == idx,
                                                onClick = { onFavoriteGreetingChange(idx) },
                                                label = { Text("Greeting #${idx + 1}") }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            SectionLabel("VOICE ENGINE TUNING", GeminiViolet)
                            GlassCard(
                                accentColor = GeminiViolet,
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (uiState.availableVoices.isNotEmpty()) {
                                        Text("Female TTS Voice", style = MaterialTheme.typography.labelLarge, color = StarlightWhite)
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            item {
                                                FilterChip(
                                                    selected = settings.voiceName.isBlank(),
                                                    onClick = { onVoiceNameChange("") },
                                                    label = { Text("Auto Female (IN)") }
                                                )
                                            }
                                            items(uiState.availableVoices) { voice ->
                                                FilterChip(
                                                    selected = settings.voiceName == voice.name,
                                                    onClick = { onVoiceNameChange(voice.name) },
                                                    label = { Text(voice.displayLabel) }
                                                )
                                            }
                                        }
                                    }

                                    Text("Voice Speed: ${"%.2f".format(settings.voiceSpeed)}x", style = MaterialTheme.typography.labelLarge, color = StarlightWhite)
                                    Slider(
                                        value = settings.voiceSpeed,
                                        onValueChange = onVoiceSpeedChange,
                                        valueRange = 0.7f..1.4f,
                                        colors = SliderDefaults.colors(thumbColor = GeminiCyan, activeTrackColor = GeminiCyan)
                                    )

                                    Text("Female Voice Pitch: ${"%.2f".format(settings.voicePitch)}x", style = MaterialTheme.typography.labelLarge, color = StarlightWhite)
                                    Slider(
                                        value = settings.voicePitch,
                                        onValueChange = onVoicePitchChange,
                                        valueRange = 0.85f..1.45f,
                                        colors = SliderDefaults.colors(thumbColor = RomanticRose, activeTrackColor = RomanticRose)
                                    )

                                    Text("Voice Output Boost: ${"%.1f".format(settings.voiceBoostGain)}x Loudness", style = MaterialTheme.typography.labelLarge, color = StarlightWhite)
                                    Slider(
                                        value = settings.voiceBoostGain,
                                        onValueChange = onVoiceBoostGainChange,
                                        valueRange = 1.0f..5.0f,
                                        colors = SliderDefaults.colors(thumbColor = AuroraEmerald, activeTrackColor = AuroraEmerald)
                                    )

                                    OutlinedButton(
                                        onClick = onTestVoice,
                                        shape = RoundedCornerShape(50),
                                        border = BorderStroke(1.dp, GeminiCyan),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("settings_test_voice_button")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = GeminiCyan)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Preview Visitron Voice", color = StarlightWhite)
                                    }
                                }
                            }
                        }
                    }

                    SettingsCategory.COMMANDS -> {
                        item {
                            SectionLabel("DAILY AUTO-REFRESH & SYNC", GeminiCyan)
                            GlassCard(
                                accentColor = GeminiCyan,
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    SwitchRow(
                                        title = "Daily Online Auto-Refresh",
                                        subtitle = "Refreshes built-in & saved commands once daily with fresh replies",
                                        checked = settings.dailyRefreshEnabled,
                                        onCheckedChange = onToggleDailyRefresh,
                                        testTag = "settings_daily_refresh_switch"
                                    )
                                    SwitchRow(
                                        title = "Auto-Save New Quick Chats",
                                        subtitle = "Saves short new replies automatically for offline instant use",
                                        checked = settings.autoSaveQuickChats,
                                        onCheckedChange = onToggleAutoSaveQuickChats,
                                        testTag = "settings_autosave_chats_switch"
                                    )

                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = GlassSurfaceElevated),
                                        border = BorderStroke(1.dp, GeminiCyan.copy(alpha = 0.28f)),
                                        shape = RoundedCornerShape(16.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                Text(
                                                    text = if (uiState.isRefreshingDailyCommands) {
                                                        "Refreshing fresh replies..."
                                                    } else if (uiState.lastDailyRefreshDate.isNotBlank()) {
                                                        "Last Sync: ${uiState.lastDailyRefreshDate} (${uiState.builtInFreshCount}/20 fresh)"
                                                    } else {
                                                        "Pending first online sync (${uiState.builtInFreshCount}/20 fresh)"
                                                    },
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = if (uiState.builtInFreshCount > 0) AuroraEmerald else StarlightGold
                                                )
                                                if (uiState.lastDailyRefreshSummary.isNotBlank()) {
                                                    Text(
                                                        text = uiState.lastDailyRefreshSummary,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MistSilver
                                                    )
                                                }
                                            }
                                            Button(
                                                onClick = onManualDailyRefresh,
                                                enabled = !uiState.isRefreshingDailyCommands,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = GeminiCyan,
                                                    contentColor = VoidObsidian
                                                ),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                                modifier = Modifier
                                                    .height(48.dp)
                                                    .testTag("settings_refresh_now_button")
                                            ) {
                                                if (uiState.isRefreshingDailyCommands) {
                                                    CircularProgressIndicator(
                                                        strokeWidth = 2.dp,
                                                        color = VoidObsidian,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                } else {
                                                    Icon(Icons.Default.Sync, contentDescription = "Refresh commands", modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Refresh")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            SectionLabel("FAST COMMANDS VAULT", StarlightGold)
                            GlassCard(
                                accentColor = StarlightGold,
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .clickable { folderExpanded = !folderExpanded }
                                            .testTag("settings_default_chats_folder_header"),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Icon(
                                                imageVector = if (folderExpanded) Icons.Default.FolderOpen else Icons.Default.Folder,
                                                contentDescription = "Saved Default Chats Folder",
                                                tint = StarlightGold,
                                                modifier = Modifier.size(24.dp)
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = "Saved Fast Commands (${uiState.customDefaultChats.size})",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = StarlightWhite
                                                )
                                                Text(
                                                    text = "Runs instantly offline without waiting for network",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MistSilver
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = if (folderExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = if (folderExpanded) "Collapse folder" else "Expand folder",
                                            tint = StarlightGold
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                editingDefaultChat = null
                                                showDefaultChatDialog = true
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("settings_add_default_chat_button"),
                                            border = BorderStroke(1.dp, StarlightGold)
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, tint = StarlightGold)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Add", color = StarlightWhite)
                                        }

                                        OutlinedButton(
                                            onClick = onRestoreActionPresets,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("settings_restore_presets_button"),
                                            border = BorderStroke(1.dp, GeminiCyan)
                                        ) {
                                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = GeminiCyan)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Presets", color = StarlightWhite)
                                        }

                                        if (uiState.customDefaultChats.isNotEmpty()) {
                                            OutlinedButton(
                                                onClick = onClearCustomDefaultChats,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp),
                                                border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.6f))
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = null, tint = CoralAlert)
                                                Spacer(Modifier.width(4.dp))
                                                Text("Clear", color = CoralAlert)
                                            }
                                        }
                                    }

                                    AnimatedVisibility(visible = folderExpanded) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (uiState.customDefaultChats.isEmpty()) {
                                                Text(
                                                    text = "No custom commands saved yet. Tap \"Add Command\" or bookmark any Visitron reply from Chat.",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MistSilver
                                                )
                                            } else {
                                                uiState.customDefaultChats.forEach { item ->
                                                    CustomCommandRowCard(
                                                        item = item,
                                                        onTogglePin = { onTogglePinCustomDefaultChat(item.id) },
                                                        onRun = { onRunCustomDefaultChat(item.triggerPhrase) },
                                                        onEdit = {
                                                            editingDefaultChat = item
                                                            showDefaultChatDialog = true
                                                        },
                                                        onDelete = { onDeleteCustomDefaultChat(item.id) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SettingsCategory.STYLE_LINKS -> {
                        item {
                            StyleAndLinksCards(
                                uiState = uiState,
                                onRequestContactsPermission = onRequestContactsPermission,
                                onOpenNotificationListenerSettings = onOpenNotificationListenerSettings,
                                onOpenKeyboardSettings = onOpenKeyboardSettings,
                                onComposeChannel = onComposeChannel,
                                onUpdateStylePreset = onUpdateStylePreset,
                                onUpdateEmojiDensity = onUpdateEmojiDensity,
                                onUpdateGreetingStyle = onUpdateGreetingStyle,
                                onUpdateSignOffStyle = onUpdateSignOffStyle,
                                onUpdateCatchphrases = onUpdateCatchphrases,
                                onToggleConfirmBeforeSending = onToggleConfirmBeforeSending,
                                onToggleAutoReply = onToggleAutoReply,
                                onToggleChannelEnabled = onToggleChannelEnabled,
                                onAddSampleMessage = onAddSampleMessage,
                                onRemoveSampleMessage = onRemoveSampleMessage
                            )
                        }
                    }

                    SettingsCategory.MEMORY -> {
                        item {
                            SectionLabel("AI MEMORY & PRIVACY VAULT", AuroraEmerald)
                            GlassCard(
                                accentColor = AuroraEmerald,
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    SwitchRow(
                                        title = "Personal Memory Enabled",
                                        subtitle = "Stores only non-sensitive preferences you approve",
                                        checked = settings.memoryEnabled,
                                        onCheckedChange = onToggleMemory,
                                        testTag = "settings_memory_switch"
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { showAddMemoryDialog = true },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("settings_add_memory_button"),
                                            border = BorderStroke(1.dp, GeminiCyan)
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, tint = GeminiCyan)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Add Memory", color = StarlightWhite)
                                        }

                                        OutlinedButton(
                                            onClick = onClearAllMemory,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("settings_wipe_memory_button"),
                                            border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.6f))
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = null, tint = CoralAlert)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Wipe Memory", color = CoralAlert)
                                        }
                                    }

                                    if (uiState.memoryFacts.isEmpty()) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Psychology, contentDescription = null, tint = MistSilver)
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = "No saved personal memories yet.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MistSilver
                                            )
                                        }
                                    } else {
                                        uiState.memoryFacts.forEach { fact ->
                                            Card(
                                                colors = CardDefaults.cardColors(containerColor = GlassSurfaceElevated),
                                                shape = RoundedCornerShape(14.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = fact.key,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = GeminiCyan
                                                        )
                                                        Text(
                                                            text = fact.value,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = StarlightWhite
                                                        )
                                                    }
                                                    IconButton(onClick = { onDeleteMemoryFact(fact.id) }) {
                                                        Icon(
                                                            imageVector = Icons.Default.Delete,
                                                            contentDescription = "Delete memory",
                                                            tint = CoralAlert
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = AuroraEmerald.copy(alpha = 0.1f)),
                                        border = BorderStroke(1.dp, AuroraEmerald.copy(alpha = 0.35f)),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.Lock, contentDescription = null, tint = AuroraEmerald)
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = "Privacy First: Wake-word detection runs locally on-device. Raw microphone audio is never recorded, saved, or uploaded in the background.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = StarlightWhite
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddMemoryDialog) {
        var keyText by remember { mutableStateOf("") }
        var valText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddMemoryDialog = false },
            containerColor = GlassSurfaceElevated,
            title = { Text("Add Personal Preference", color = StarlightWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = keyText,
                        onValueChange = { keyText = it },
                        label = { Text("Label (e.g., Favorite Drink)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = valText,
                        onValueChange = { valText = it },
                        label = { Text("Value (e.g., Masala Chai)") }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (keyText.isNotBlank() && valText.isNotBlank()) {
                            onAddMemoryFact(keyText, valText)
                            showAddMemoryDialog = false
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddMemoryDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDefaultChatDialog) {
        var triggerDraft by remember(editingDefaultChat) {
            mutableStateOf(editingDefaultChat?.triggerPhrase.orEmpty())
        }
        var variationsDraft by remember(editingDefaultChat) {
            mutableStateOf(editingDefaultChat?.variations.orEmpty())
        }
        var replyDraft by remember(editingDefaultChat) {
            mutableStateOf(editingDefaultChat?.replyText.orEmpty())
        }
        AlertDialog(
            onDismissRequest = { showDefaultChatDialog = false },
            containerColor = GlassSurfaceElevated,
            title = {
                Text(
                    text = if (editingDefaultChat == null) "Add Fast Default Chat" else "Edit Fast Default Chat",
                    color = StarlightWhite
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = triggerDraft,
                        onValueChange = { triggerDraft = it },
                        label = { Text("Main Trigger (e.g., Chai pilo)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = variationsDraft,
                        onValueChange = { variationsDraft = it },
                        label = { Text("Variations (comma-separated)") },
                        placeholder = { Text("chai pi lo, tea time, chai") }
                    )
                    OutlinedTextField(
                        value = replyDraft,
                        onValueChange = { replyDraft = it },
                        label = { Text("Visitron Instant Reply") }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (triggerDraft.isNotBlank() && replyDraft.isNotBlank()) {
                            onSaveCustomDefaultChat(
                                editingDefaultChat?.id ?: 0L,
                                triggerDraft,
                                variationsDraft,
                                replyDraft
                            )
                            showDefaultChatDialog = false
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDefaultChatDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun CustomCommandRowCard(
    item: CustomDefaultChat,
    onTogglePin: () -> Unit,
    onRun: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val totalReplies = 1 + item.replyPool.size
    Card(
        colors = CardDefaults.cardColors(containerColor = GlassSurfaceElevated),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (item.isPinned) StarlightGold.copy(alpha = 0.55f) else StarlightGold.copy(alpha = 0.2f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "\"${item.triggerPhrase}\"",
                    style = MaterialTheme.typography.titleMedium,
                    color = StarlightGold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = buildString {
                        append("${totalReplies}x replies • Used ${item.usageCount}x")
                        if (item.lastRefreshedDate.isNotBlank()) {
                            append(" • ${item.lastRefreshedDate}")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = HoloCyan
                )
            }
            if (item.variations.isNotBlank()) {
                Text(
                    text = "Triggers: ${item.variations}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MistSilver
                )
            }
            Text(
                text = item.replyText,
                style = MaterialTheme.typography.bodyMedium,
                color = StarlightWhite
            )
            if (item.replyPool.isNotEmpty()) {
                Text(
                    text = "Fresh alt: ${item.replyPool.first()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MistSilver
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onTogglePin,
                    modifier = Modifier.testTag("pin_custom_chat_${item.id}")
                ) {
                    Icon(
                        imageVector = if (item.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        contentDescription = if (item.isPinned) "Unpin favorite reply" else "Pin primary reply",
                        tint = if (item.isPinned) StarlightGold else MistSilver
                    )
                }
                IconButton(onClick = onRun) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Run command", tint = AuroraEmerald)
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit command", tint = HoloCyan)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete command", tint = CoralAlert)
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String, color: Color = GeminiCyan) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = Modifier.padding(bottom = 6.dp)
    )
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val sfx = LocalVisitronSfx.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = StarlightWhite)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = MistSilver)
        }
        Switch(
            checked = checked,
            onCheckedChange = { next ->
                sfx(if (next) UiSfxType.TOGGLE_ON else UiSfxType.TOGGLE_OFF)
                onCheckedChange(next)
            },
            colors = SwitchDefaults.colors(
                checkedThumbColor = VoidObsidian,
                checkedTrackColor = GeminiCyan
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun StatusActionRow(
    icon: ImageVector,
    title: String,
    status: String,
    ok: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    val sfx = LocalVisitronSfx.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (ok) AuroraEmerald else CoralAlert,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(text = title, style = MaterialTheme.typography.labelLarge, color = StarlightWhite)
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (ok) AuroraEmerald else MistSilver
                )
            }
        }
        TextButton(
            onClick = {
                sfx(UiSfxType.TAP)
                onClick()
            }
        ) {
            Text(actionLabel, color = GeminiCyan)
        }
    }
}
