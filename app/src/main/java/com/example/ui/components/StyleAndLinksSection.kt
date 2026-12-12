package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.MarkChatUnread
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.model.EmojiDensity
import com.example.model.MessagingChannel
import com.example.model.PersonalStyleProfile
import com.example.model.StylePreset
import com.example.model.UiSfxType
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.GeminiCyan
import com.example.ui.theme.GeminiViolet
import com.example.ui.theme.GlassSurfaceElevated
import com.example.ui.theme.MistSilver
import com.example.ui.theme.RomanticRose
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.VoidObsidian
import com.example.viewmodel.VisitronUiState

@Composable
fun StyleAndLinksCards(
    uiState: VisitronUiState,
    onRequestContactsPermission: () -> Unit,
    onOpenNotificationListenerSettings: () -> Unit,
    onOpenKeyboardSettings: () -> Unit,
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
    onRemoveSampleMessage: (String) -> Unit
) {
    val style: PersonalStyleProfile = uiState.personalStyle
    var greetingDraft by remember(style.greetingStyle) { mutableStateOf(style.greetingStyle) }
    var signOffDraft by remember(style.signOffStyle) { mutableStateOf(style.signOffStyle) }
    var catchphraseDraft by remember(style.catchphrases) { mutableStateOf(style.catchphrases) }
    var newSampleDraft by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. Links & Bridge Permissions
        Text("APP LINKS & PERMISSIONS", style = MaterialTheme.typography.labelSmall, color = GeminiViolet)
        GlassCard(
            accentColor = GeminiViolet,
            shape = RoundedCornerShape(24.dp),
            contentPadding = PaddingValues(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LinkPermissionRow(
                    icon = Icons.Default.Contacts,
                    title = "Phone Contacts Lookup",
                    subtitle = if (uiState.contactsPermissionGranted) {
                        "Linked — Voice commands auto-resolve names, numbers & emails"
                    } else {
                        "Grant access so \"Rahul ko WhatsApp bhejo\" finds contacts directly"
                    },
                    ok = uiState.contactsPermissionGranted,
                    actionText = if (uiState.contactsPermissionGranted) "Active" else "Grant",
                    onClick = onRequestContactsPermission,
                    testTag = "settings_grant_contacts_btn"
                )
                LinkPermissionRow(
                    icon = Icons.Default.NotificationsActive,
                    title = "Notification Reply Bridge",
                    subtitle = if (uiState.notificationBridgeEnabled) {
                        "Live — Reads incoming WhatsApp, Insta DM, SMS & Gmail alerts for fast direct reply"
                    } else {
                        "Enable Notification Access to read & direct-reply incoming chats in your style"
                    },
                    ok = uiState.notificationBridgeEnabled,
                    actionText = if (uiState.notificationBridgeEnabled) "Manage" else "Enable",
                    onClick = onOpenNotificationListenerSettings,
                    testTag = "settings_enable_notif_bridge_btn"
                )
                LinkPermissionRow(
                    icon = Icons.Default.Keyboard,
                    title = "Visitron AI Keyboard Access",
                    subtitle = when {
                        uiState.keyboardSelected -> "Active — Type voice dictation & style replies directly in WhatsApp, Insta, Gmail"
                        uiState.keyboardEnabled -> "Enabled — Tap Select to switch keyboard for typing in other apps"
                        else -> "Enable to give Visitron keyboard access so she can type inside any app"
                    },
                    ok = uiState.keyboardEnabled,
                    actionText = when {
                        uiState.keyboardSelected -> "Switch"
                        uiState.keyboardEnabled -> "Select"
                        else -> "Enable"
                    },
                    onClick = onOpenKeyboardSettings,
                    testTag = "settings_enable_keyboard_btn"
                )

                Text(
                    text = "Detected Messaging Apps (Tap to Test Compose)",
                    style = MaterialTheme.typography.labelSmall,
                    color = GeminiCyan
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(MessagingChannel.entries) { ch ->
                        val installed = uiState.installedMessagingApps[ch] ?: false
                        OutlinedButton(
                            onClick = { onComposeChannel(ch) },
                            border = BorderStroke(
                                1.dp,
                                (if (installed) AuroraEmerald else StarlightGold).copy(alpha = 0.55f)
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("settings_test_channel_${ch.id}")
                        ) {
                            Text(
                                text = "${ch.shortLabel} • ${if (installed) "Linked" else "Fallback"}",
                                color = StarlightWhite
                            )
                        }
                    }
                }
            }
        }

        // 2. Safety Mode & Channel Controls
        Text("REPLY DELIVERY & CHANNELS", style = MaterialTheme.typography.labelSmall, color = GeminiCyan)
        GlassCard(
            accentColor = GeminiCyan,
            shape = RoundedCornerShape(24.dp),
            contentPadding = PaddingValues(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StyleSwitchRow(
                    title = "Auto Reply Incoming Chats",
                    subtitle = if (uiState.notificationBridgeEnabled) {
                        "Automatically replies to new WhatsApp, IG, SMS & Gmail messages in your personal style (synced with Visitron Keyboard)"
                    } else {
                        "Synced with Visitron Keyboard • Requires Notification Reply Bridge above to read & send live replies"
                    },
                    checked = style.autoReplyEnabled,
                    onCheckedChange = onToggleAutoReply,
                    testTag = "style_auto_reply_switch"
                )
                StyleSwitchRow(
                    title = "Ask Confirmation Before Sending",
                    subtitle = "Shows your drafted message for 1-tap approval before direct-reply or opening the app",
                    checked = style.confirmBeforeSending,
                    onCheckedChange = onToggleConfirmBeforeSending,
                    testTag = "style_confirm_send_switch"
                )
                StyleSwitchRow(
                    title = "WhatsApp Link",
                    subtitle = "Smart Inbox alerts & wa.me direct chat compose",
                    checked = style.whatsappEnabled,
                    onCheckedChange = { onToggleChannelEnabled(MessagingChannel.WHATSAPP, it) },
                    testTag = "link_whatsapp_switch"
                )
                StyleSwitchRow(
                    title = "Instagram DM Link",
                    subtitle = "DM notification quick-reply & clipboard-ready DM compose",
                    checked = style.instagramEnabled,
                    onCheckedChange = { onToggleChannelEnabled(MessagingChannel.INSTAGRAM, it) },
                    testTag = "link_instagram_switch"
                )
                StyleSwitchRow(
                    title = "Messages (SMS) Link",
                    subtitle = "SMS alert direct-reply & zero-permission SMS compose",
                    checked = style.smsEnabled,
                    onCheckedChange = { onToggleChannelEnabled(MessagingChannel.SMS, it) },
                    testTag = "link_sms_switch"
                )
                StyleSwitchRow(
                    title = "Gmail Link",
                    subtitle = "Email notification direct-reply & Gmail subject+body drafts",
                    checked = style.gmailEnabled,
                    onCheckedChange = { onToggleChannelEnabled(MessagingChannel.GMAIL, it) },
                    testTag = "link_gmail_switch"
                )
            }
        }

        // 3. My Personal Writing Style Trainer
        Text("MY PERSONAL STYLE TRAINER", style = MaterialTheme.typography.labelSmall, color = StarlightGold)
        GlassCard(
            accentColor = StarlightGold,
            shape = RoundedCornerShape(24.dp),
            contentPadding = PaddingValues(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Reply Vibe Preset",
                    style = MaterialTheme.typography.labelLarge,
                    color = StarlightWhite
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(StylePreset.entries) { preset ->
                        FilterChip(
                            selected = style.stylePreset == preset,
                            onClick = { onUpdateStylePreset(preset) },
                            label = { Text(preset.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StarlightGold.copy(alpha = 0.24f),
                                selectedLabelColor = StarlightWhite,
                                labelColor = MistSilver
                            ),
                            modifier = Modifier.testTag("style_preset_${preset.id}")
                        )
                    }
                }
                Text(
                    text = style.stylePreset.hint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MistSilver
                )

                Text(
                    text = "Emoji Usage",
                    style = MaterialTheme.typography.labelLarge,
                    color = StarlightWhite
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EmojiDensity.entries.forEach { density ->
                        FilterChip(
                            selected = style.emojiDensity == density,
                            onClick = { onUpdateEmojiDensity(density) },
                            label = { Text(density.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RomanticRose.copy(alpha = 0.25f),
                                selectedLabelColor = StarlightWhite,
                                labelColor = MistSilver
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = greetingDraft,
                    onValueChange = {
                        greetingDraft = it
                        onUpdateGreetingStyle(it)
                    },
                    label = { Text("My Greeting Style (e.g., Haan bhai / Hey)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = catchphraseDraft,
                    onValueChange = {
                        catchphraseDraft = it
                        onUpdateCatchphrases(it)
                    },
                    label = { Text("My Usual Phrases / Slang") },
                    placeholder = { Text("done hai, 10 min me aaya, milte hain") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = signOffDraft,
                    onValueChange = {
                        signOffDraft = it
                        onUpdateSignOffStyle(it)
                    },
                    label = { Text("Gmail Sign-off (optional, e.g., Thanks, Pratik)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Sample Replies Written By You (${style.sampleMessages.size}/8)",
                    style = MaterialTheme.typography.labelLarge,
                    color = AuroraEmerald
                )
                Text(
                    text = "Add real examples of how you text or mail — Visitron clones your exact rhythm & words.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MistSilver
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newSampleDraft,
                        onValueChange = { newSampleDraft = it },
                        label = { Text("Add a sample message in your style") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("style_sample_input")
                    )
                    Button(
                        onClick = {
                            if (newSampleDraft.isNotBlank()) {
                                onAddSampleMessage(newSampleDraft)
                                newSampleDraft = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AuroraEmerald,
                            contentColor = VoidObsidian
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("style_add_sample_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add sample")
                    }
                }

                style.sampleMessages.forEach { sample ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = GlassSurfaceElevated),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MarkChatUnread,
                                    contentDescription = null,
                                    tint = GeminiCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "\"$sample\"",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = StarlightWhite
                                )
                            }
                            IconButton(onClick = { onRemoveSampleMessage(sample) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove sample", tint = CoralAlert)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LinkPermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    ok: Boolean,
    actionText: String,
    onClick: () -> Unit,
    testTag: String
) {
    val sfx = LocalVisitronSfx.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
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
                Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = MistSilver)
            }
        }
        TextButton(
            onClick = {
                sfx(UiSfxType.TAP)
                onClick()
            },
            modifier = Modifier.testTag(testTag)
        ) {
            Text(actionText, color = GeminiCyan)
        }
    }
}

@Composable
private fun StyleSwitchRow(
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
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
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
