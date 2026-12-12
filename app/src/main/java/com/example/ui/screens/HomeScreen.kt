package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BubbleChart
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AssistantState
import com.example.model.AvatarStyle
import com.example.model.IncomingNotificationPreview
import com.example.model.MessagingChannel
import com.example.model.UiSfxType
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassIconButton
import com.example.ui.components.GlassPill
import com.example.ui.components.LocalVisitronSfx
import com.example.ui.components.SmartInboxGlassCard
import com.example.ui.components.VisitronAvatarCanvas
import com.example.ui.components.VoiceVisualizerBars
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.GlassFrostedDeep
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.MistSilver
import com.example.ui.theme.RomanticRose
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.VoidObsidian
import com.example.viewmodel.VisitronUiState

@Composable
fun HomeScreen(
    uiState: VisitronUiState,
    hasMicPermission: Boolean,
    onRequestMicPermission: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onStartVoiceConversation: () -> Unit,
    onOpenFullScreen: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStyleSettings: () -> Unit,
    onComposeChannel: (MessagingChannel) -> Unit,
    onReplyNotification: (IncomingNotificationPreview) -> Unit,
    onDismissNotification: (String) -> Unit,
    onRequestContactsPermission: () -> Unit,
    onOpenNotificationBridgeSettings: () -> Unit,
    onToggleAutoReply: (Boolean) -> Unit,
    onQuickPrompt: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onLaunchFloatingOrb: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = uiState.settings
    val accent = settings.selectedAvatarStyle.primaryGlow
    val quickPrompts = uiState.homeQuickPrompts
    val sfx = LocalVisitronSfx.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Frosted Glass Header: VISITRON Logo + Online/Offline + Settings
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "VISITRON",
                            style = MaterialTheme.typography.displayLarge,
                            color = StarlightWhite
                        )
                        Spacer(Modifier.width(10.dp))
                        GlassPill(
                            accentColor = if (uiState.isOnline) AuroraEmerald else CoralAlert
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (uiState.isOnline) AuroraEmerald else CoralAlert)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (uiState.isOnline) "ONLINE" else "OFFLINE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (uiState.isOnline) AuroraEmerald else CoralAlert
                                )
                            }
                        }
                    }
                    Text(
                        text = "Your Personal AI Companion • Hey ${settings.preferredName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MistSilver
                    )
                }

                GlassIconButton(
                    onClick = onOpenSettings,
                    accentColor = accent,
                    modifier = Modifier.testTag("home_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Open settings",
                        tint = StarlightWhite
                    )
                }
            }
        }

        // Clear Mic-Active Glass Privacy Indicator
        if (uiState.wakeWordStatus.isRunning || uiState.assistantState == AssistantState.LISTENING || uiState.handsFreeLoopActive) {
            item {
                GlassCard(
                    accentColor = AuroraEmerald,
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = "Microphone active indicator",
                            tint = AuroraEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = when {
                                uiState.handsFreeLoopActive ->
                                    "Hands-Free Loop Active — Speak continuously (say \"Stop\" anytime)"
                                uiState.assistantState == AssistantState.LISTENING ->
                                    "Mic Active — Listening to you, ${settings.preferredName}"
                                else ->
                                    "Local Mic Active — Waiting for \"Visitron\" (0 audio uploaded)"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = AuroraEmerald
                        )
                    }
                }
            }
        }

        // Scheduled In-App Reminder / Timer Live Banner
        uiState.activeReminderLabel?.let { activeReminder ->
            item {
                GlassCard(
                    accentColor = StarlightGold,
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = "Active reminder",
                            tint = StarlightGold,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Reminder / Timer Active: $activeReminder",
                            style = MaterialTheme.typography.labelLarge,
                            color = StarlightGold
                        )
                    }
                }
            }
        }

        // Hero Frosted Glass Companion Stage
        item {
            GlassCard(
                accentColor = accent,
                elevated = true,
                shape = RoundedCornerShape(34.dp),
                contentPadding = PaddingValues(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassPill(accentColor = accent) {
                            Text(
                                text = settings.selectedAvatarStyle.displayName.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = StarlightWhite,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlassPill(
                                accentColor = if (uiState.overlayPermissionGranted) HoloCyan else StarlightGold,
                                onClick = onLaunchFloatingOrb,
                                modifier = Modifier.testTag("home_floating_orb_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.BubbleChart,
                                        contentDescription = "Launch floating Visitron orb over apps",
                                        tint = if (uiState.overlayPermissionGranted) HoloCyan else StarlightGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (uiState.overlayPermissionGranted) "Orb Mode" else "Allow Orb",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StarlightWhite
                                    )
                                }
                            }

                            GlassIconButton(
                                onClick = onOpenFullScreen,
                                accentColor = StarlightGold,
                                modifier = Modifier.testTag("home_fullscreen_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.OpenInFull,
                                    contentDescription = "Open full screen avatar",
                                    tint = StarlightWhite
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                sfx(UiSfxType.TAP)
                                onOpenFullScreen()
                            }
                            .testTag("home_avatar_tap"),
                        contentAlignment = Alignment.Center
                    ) {
                        VisitronAvatarCanvas(
                            style = settings.selectedAvatarStyle,
                            assistantState = uiState.assistantState,
                            audioLevel = uiState.audioLevel,
                            avatarSize = 232.dp
                        )
                    }

                    Spacer(Modifier.height(6.dp))

                    VoiceVisualizerBars(
                        assistantState = uiState.assistantState,
                        audioLevel = uiState.audioLevel,
                        accentColor = accent,
                        modifier = Modifier
                            .fillMaxWidth(0.7f)
                            .height(26.dp)
                    )

                    Spacer(Modifier.height(10.dp))

                    Text(
                        text = uiState.lastAssistantReply.ifBlank {
                            "\"Jiiii ${settings.preferredName}... ❤️ Aaj apni Visitron se kya baat karni hai?\""
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = StarlightWhite,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = {
                                if (!hasMicPermission) {
                                    sfx(UiSfxType.TAP)
                                    onRequestMicPermission()
                                } else {
                                    sfx(UiSfxType.LISTEN_START)
                                    onStartVoiceConversation()
                                }
                            },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = VoidObsidian
                            ),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .testTag("home_talk_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when {
                                    !hasMicPermission -> "Grant Mic & Talk"
                                    settings.continuousVoiceLoop -> "Talk Hands-Free"
                                    else -> "Talk to Visitron"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (uiState.assistantState == AssistantState.SPEAKING) {
                            Button(
                                onClick = {
                                    sfx(UiSfxType.LISTEN_STOP)
                                    onStopSpeaking()
                                },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CoralAlert.copy(alpha = 0.24f),
                                    contentColor = CoralAlert
                                ),
                                border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .height(54.dp)
                                    .testTag("home_stop_voice_button")
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = "Stop speaking")
                            }
                        }
                    }
                }
            }
        }

        // Background Wake-Word Activation Glass Card
        item {
            GlassCard(
                accentColor = if (settings.wakeWordEnabled) AuroraEmerald else HoloCyan,
                shape = RoundedCornerShape(24.dp),
                contentPadding = PaddingValues(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            HoloCyan.copy(alpha = 0.28f),
                                            RomanticRose.copy(alpha = 0.28f)
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (settings.wakeWordEnabled) Icons.Default.Mic else Icons.Default.MicOff,
                                contentDescription = "Wake word toggle",
                                tint = if (settings.wakeWordEnabled) AuroraEmerald else MistSilver
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Wake Word: \"VISITRON\"",
                                style = MaterialTheme.typography.titleMedium,
                                color = StarlightWhite
                            )
                            Text(
                                text = if (settings.wakeWordEnabled)
                                    uiState.wakeWordStatus.statusText
                                else
                                    "Offline background listener is off",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MistSilver
                            )
                        }
                    }
                    Switch(
                        checked = settings.wakeWordEnabled,
                        onCheckedChange = { wantEnable ->
                            sfx(if (wantEnable) UiSfxType.TOGGLE_ON else UiSfxType.TOGGLE_OFF)
                            if (wantEnable && !hasMicPermission) {
                                onRequestMicPermission()
                            } else {
                                onToggleWakeWord(wantEnable)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = VoidObsidian,
                            checkedTrackColor = AuroraEmerald
                        ),
                        modifier = Modifier.testTag("home_wake_word_switch")
                    )
                }
            }
        }

        // Animation Studio Frosted Glass Shortcut Card
        item {
            GlassCard(
                accentColor = RomanticRose,
                shape = RoundedCornerShape(24.dp),
                contentPadding = PaddingValues(16.dp),
                onClick = onOpenStudio,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_studio_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(RomanticRose.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = "Animation Studio",
                                tint = RomanticRose
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Animation Studio",
                                style = MaterialTheme.typography.titleMedium,
                                color = StarlightWhite
                            )
                            Text(
                                text = "Active: ${settings.selectedAvatarStyle.displayName} • ${AvatarStyle.entries.size} Styles • ${com.example.model.BackdropTheme.entries.size} Backdrops",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MistSilver
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = StarlightGold
                    )
                }
            }
        }

        // Quick Accessibility Actions & Spotify Bridge Card
        item {
            GlassCard(
                accentColor = HoloCyan,
                shape = RoundedCornerShape(24.dp),
                contentPadding = PaddingValues(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "FAST ACTIONS & SPOTIFY",
                            style = MaterialTheme.typography.labelSmall,
                            color = HoloCyan
                        )
                        Text(
                            text = if (uiState.spotifyInstalled) "Spotify Linked" else "Spotify Web Ready",
                            style = MaterialTheme.typography.labelSmall,
                            color = AuroraEmerald
                        )
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            AssistChip(
                                onClick = {
                                    sfx(UiSfxType.TAP)
                                    onQuickPrompt("Subah 6:30 ka alarm set karo")
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Alarm, contentDescription = null, tint = StarlightGold, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Alarm", color = StarlightWhite) },
                                colors = AssistChipDefaults.assistChipColors(containerColor = GlassFrostedDeep),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                modifier = Modifier.testTag("quick_action_alarm")
                            )
                        }
                        item {
                            AssistChip(
                                onClick = {
                                    sfx(UiSfxType.TAP)
                                    onQuickPrompt("5 minute ka timer lagao")
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Timer, contentDescription = null, tint = HoloCyan, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Timer", color = StarlightWhite) },
                                colors = AssistChipDefaults.assistChipColors(containerColor = GlassFrostedDeep),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                modifier = Modifier.testTag("quick_action_timer")
                            )
                        }
                        item {
                            AssistChip(
                                onClick = {
                                    sfx(UiSfxType.TAP)
                                    onQuickPrompt("Stopwatch chalu karo")
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Timer, contentDescription = null, tint = RomanticRose, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Stopwatch", color = StarlightWhite) },
                                colors = AssistChipDefaults.assistChipColors(containerColor = GlassFrostedDeep),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                modifier = Modifier.testTag("quick_action_stopwatch")
                            )
                        }
                        item {
                            AssistChip(
                                onClick = {
                                    sfx(UiSfxType.TAP)
                                    onQuickPrompt("Spotify par Hindi romantic gana bajao")
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = AuroraEmerald, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Spotify Play", color = StarlightWhite) },
                                colors = AssistChipDefaults.assistChipColors(containerColor = GlassFrostedDeep),
                                border = BorderStroke(1.dp, AuroraEmerald.copy(alpha = 0.45f)),
                                modifier = Modifier.testTag("quick_action_spotify_play")
                            )
                        }
                        item {
                            AssistChip(
                                onClick = {
                                    sfx(UiSfxType.TAP)
                                    onQuickPrompt("Spotify next song")
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.SkipNext, contentDescription = null, tint = AuroraEmerald, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Next", color = StarlightWhite) },
                                colors = AssistChipDefaults.assistChipColors(containerColor = GlassFrostedDeep),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                modifier = Modifier.testTag("quick_action_spotify_next")
                            )
                        }
                        item {
                            AssistChip(
                                onClick = {
                                    sfx(UiSfxType.TAP)
                                    onQuickPrompt("Spotify pause karo")
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Pause, contentDescription = null, tint = CoralAlert, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Pause", color = StarlightWhite) },
                                colors = AssistChipDefaults.assistChipColors(containerColor = GlassFrostedDeep),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                modifier = Modifier.testTag("quick_action_spotify_pause")
                            )
                        }
                        item {
                            AssistChip(
                                onClick = {
                                    sfx(UiSfxType.TAP)
                                    onQuickPrompt("Torch on karo")
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.FlashlightOn, contentDescription = null, tint = StarlightGold, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Torch", color = StarlightWhite) },
                                colors = AssistChipDefaults.assistChipColors(containerColor = GlassFrostedDeep),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                modifier = Modifier.testTag("quick_action_torch")
                            )
                        }
                    }
                }
            }
        }

        // Omni-Channel Messaging Hub (WhatsApp, Contacts, Instagram DM, SMS, Gmail + My Style)
        item {
            SmartInboxGlassCard(
                uiState = uiState,
                onComposeChannel = onComposeChannel,
                onReplyNotification = onReplyNotification,
                onDismissNotification = onDismissNotification,
                onRequestContactsPermission = onRequestContactsPermission,
                onOpenNotificationBridgeSettings = onOpenNotificationBridgeSettings,
                onToggleAutoReply = onToggleAutoReply,
                onOpenStyleTrainer = onOpenStyleSettings
            )
        }

        // Quick Voice / Hinglish Frosted Chips
        item {
            Text(
                text = "QUICK VOICE & HINGLISH COMMANDS",
                style = MaterialTheme.typography.labelSmall,
                color = HoloCyan
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(quickPrompts) { prompt ->
                    AssistChip(
                        onClick = {
                            sfx(UiSfxType.TAP)
                            onQuickPrompt(prompt)
                        },
                        label = { Text(prompt, color = StarlightWhite) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = GlassFrostedDeep
                        ),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                        modifier = Modifier.testTag("quick_prompt_${prompt.hashCode()}")
                    )
                }
            }
        }
    }
}
