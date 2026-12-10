package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.IncomingNotificationPreview
import com.example.model.MessagingChannel
import com.example.model.PendingOutboundDraft
import com.example.model.ResolvedContact
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.GeminiCyan
import com.example.ui.theme.GeminiViolet
import com.example.ui.theme.GlassFrostedDeep
import com.example.ui.theme.GlassSurfaceElevated
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.MistSilver
import com.example.ui.theme.RomanticRose
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.VoidObsidian
import com.example.viewmodel.VisitronUiState

private fun channelColor(channel: MessagingChannel): Color = when (channel) {
    MessagingChannel.WHATSAPP -> AuroraEmerald
    MessagingChannel.INSTAGRAM -> RomanticRose
    MessagingChannel.SMS -> GeminiCyan
    MessagingChannel.GMAIL -> StarlightGold
}

@Composable
fun SmartInboxGlassCard(
    uiState: VisitronUiState,
    onComposeChannel: (MessagingChannel) -> Unit,
    onReplyNotification: (IncomingNotificationPreview) -> Unit,
    onDismissNotification: (String) -> Unit,
    onRequestContactsPermission: () -> Unit,
    onOpenNotificationBridgeSettings: () -> Unit,
    onToggleAutoReply: (Boolean) -> Unit,
    onOpenStyleTrainer: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(
        accentColor = GeminiViolet,
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(16.dp),
        modifier = modifier.testTag("home_smart_inbox_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MESSAGING HUB • MY STYLE",
                        style = MaterialTheme.typography.labelSmall,
                        color = GeminiCyan
                    )
                    Text(
                        text = "Style: ${uiState.personalStyle.stylePreset.displayName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MistSilver
                    )
                }
                TextButton(
                    onClick = onOpenStyleTrainer,
                    modifier = Modifier.testTag("home_open_style_trainer")
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = StarlightGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Style Trainer", color = StarlightGold)
                }
            }

            // Bridge & Contacts Setup Badges
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    AssistChip(
                        onClick = onRequestContactsPermission,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Contacts,
                                contentDescription = null,
                                tint = if (uiState.contactsPermissionGranted) AuroraEmerald else CoralAlert,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = if (uiState.contactsPermissionGranted) "Contacts Linked" else "Link Contacts",
                                color = StarlightWhite
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(containerColor = GlassFrostedDeep),
                        border = BorderStroke(
                            1.dp,
                            (if (uiState.contactsPermissionGranted) AuroraEmerald else CoralAlert).copy(alpha = 0.55f)
                        ),
                        modifier = Modifier.testTag("home_contacts_link_chip")
                    )
                }
                item {
                    AssistChip(
                        onClick = onOpenNotificationBridgeSettings,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = if (uiState.notificationBridgeEnabled) AuroraEmerald else StarlightGold,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = if (uiState.notificationBridgeEnabled) "Reply Bridge Live" else "Enable Notif Reply",
                                color = StarlightWhite
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(containerColor = GlassFrostedDeep),
                        border = BorderStroke(
                            1.dp,
                            (if (uiState.notificationBridgeEnabled) AuroraEmerald else StarlightGold).copy(alpha = 0.55f)
                        ),
                        modifier = Modifier.testTag("home_notif_bridge_chip")
                    )
                }
                item {
                    val autoOn = uiState.personalStyle.autoReplyEnabled
                    val chipAccent = when {
                        autoOn && uiState.notificationBridgeEnabled -> AuroraEmerald
                        autoOn -> StarlightGold
                        else -> MistSilver
                    }
                    AssistChip(
                        onClick = { onToggleAutoReply(!autoOn) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = null,
                                tint = chipAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = when {
                                    autoOn && uiState.notificationBridgeEnabled -> "Auto Reply: ON"
                                    autoOn -> "Auto: Needs Notif"
                                    else -> "Auto Reply: OFF"
                                },
                                color = StarlightWhite
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (autoOn) chipAccent.copy(alpha = 0.16f) else GlassFrostedDeep
                        ),
                        border = BorderStroke(1.dp, chipAccent.copy(alpha = 0.65f)),
                        modifier = Modifier.testTag("home_auto_reply_chip")
                    )
                }
            }

            uiState.lastAutoReply?.let { lastAuto ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AuroraEmerald.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, AuroraEmerald.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "⚡ Auto-replied to ${lastAuto.senderName} (${lastAuto.channel.shortLabel}): \"${lastAuto.sentReply}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StarlightWhite,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // 1-Tap Channel Compose Pills (WhatsApp, Instagram DM, SMS, Gmail)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(MessagingChannel.entries) { channel ->
                    val installed = uiState.installedMessagingApps[channel] ?: false
                    val accent = channelColor(channel)
                    AssistChip(
                        onClick = { onComposeChannel(channel) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (installed) accent else MistSilver.copy(alpha = 0.5f))
                            )
                        },
                        label = {
                            Text(
                                text = channel.displayName,
                                color = StarlightWhite
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(containerColor = GlassFrostedDeep),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                        modifier = Modifier.testTag("home_compose_${channel.id}")
                    )
                }
            }

            // Live Incoming Notification Queue
            if (uiState.incomingNotifications.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = GlassSurfaceElevated,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.MarkChatRead,
                            contentDescription = null,
                            tint = HoloCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (uiState.notificationBridgeEnabled) {
                                "Listening for WhatsApp, Instagram DM, SMS & Gmail alerts. Tap any app pill above to draft in your style!"
                            } else {
                                "Enable Notification Bridge above so Visitron can read incoming WhatsApp, Insta DM, SMS & Gmail alerts and reply in your style."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MistSilver
                        )
                    }
                }
            } else {
                uiState.incomingNotifications.take(3).forEach { item ->
                    val chColor = channelColor(item.channel)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = GlassSurfaceElevated),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, chColor.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = chColor.copy(alpha = 0.18f)
                                    ) {
                                        Text(
                                            text = item.channel.shortLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = chColor,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = item.senderName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = StarlightWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onDismissNotification(item.key) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Dismiss notification",
                                        tint = MistSilver,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = item.messageText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MistSilver,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Button(
                                onClick = { onReplyNotification(item) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = chColor.copy(alpha = 0.9f),
                                    contentColor = VoidObsidian
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("reply_notification_${item.channel.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Reply,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (item.canDirectReply) "Reply Directly in My Style" else "Draft Reply in My Style",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OutboundDraftGlassSheet(
    draft: PendingOutboundDraft?,
    onSelectChannel: (MessagingChannel) -> Unit,
    onSelectContact: (ResolvedContact) -> Unit,
    onPickContact: () -> Unit,
    onUpdateSubject: (String) -> Unit,
    onUpdateBody: (String) -> Unit,
    onRegenerate: () -> Unit,
    onSpeakDraft: (String) -> Unit,
    onSendDraft: () -> Unit,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(
        visible = draft != null,
        enter = fadeIn() + scaleIn(initialScale = 0.92f),
        exit = fadeOut() + scaleOut(targetScale = 0.92f)
    ) {
        if (draft == null) return@AnimatedVisibility
        BackHandler(onBack = onDismiss)

        val accent = channelColor(draft.channel)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable(onClick = onDismiss)
                .padding(16.dp)
                .imePadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            GlassCard(
                accentColor = accent,
                shape = RoundedCornerShape(28.dp),
                contentPadding = PaddingValues(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .clickable(enabled = false) {}
                    .testTag("outbound_draft_sheet")
            ) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${draft.channel.displayName.uppercase()} • PERSONAL STYLE DRAFT",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent
                            )
                            Text(
                                text = buildString {
                                    append("To: ${draft.recipientName}")
                                    if (draft.recipientHandle.isNotBlank() && draft.recipientHandle != draft.recipientName) {
                                        append(" (${draft.recipientHandle})")
                                    }
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = StarlightWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("draft_dismiss_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close draft", tint = StarlightWhite)
                        }
                    }

                    // Channel switcher when composing
                    if (draft.sourceNotificationKey == null) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(MessagingChannel.entries) { ch ->
                                val selected = ch == draft.channel
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectChannel(ch) },
                                    label = { Text(ch.shortLabel) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = channelColor(ch).copy(alpha = 0.25f),
                                        selectedLabelColor = StarlightWhite,
                                        labelColor = MistSilver
                                    ),
                                    modifier = Modifier.testTag("draft_channel_${ch.id}")
                                )
                            }
                        }
                    }

                    // Contact picker + multi-match chips
                    if (draft.sourceNotificationKey == null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onPickContact,
                                border = BorderStroke(1.dp, GeminiCyan.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("draft_pick_contact_button")
                            ) {
                                Icon(Icons.Default.PersonSearch, contentDescription = null, tint = GeminiCyan, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Pick Contact", color = StarlightWhite)
                            }
                            if (draft.recipientHandle.isBlank() && draft.channel != MessagingChannel.INSTAGRAM) {
                                Text(
                                    text = "Pick contact or app will ask inside ${draft.channel.shortLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MistSilver,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        if (draft.candidateContacts.size > 1) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(draft.candidateContacts) { contact ->
                                    val isChosen = contact.displayName == draft.recipientName
                                    FilterChip(
                                        selected = isChosen,
                                        onClick = { onSelectContact(contact) },
                                        label = {
                                            Text(
                                                text = contact.displayName,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Quoted incoming message
                    if (draft.originalIncomingText.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = GlassSurfaceElevated,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("Incoming Message", style = MaterialTheme.typography.labelSmall, color = MistSilver)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "\"${draft.originalIncomingText}\"",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = StarlightWhite
                                )
                            }
                        }
                    }

                    if (draft.isGenerating) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = accent, strokeWidth = 2.dp)
                            Text(
                                text = "Crafting reply in your personal style...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = StarlightWhite
                            )
                        }
                    }

                    if (draft.channel == MessagingChannel.GMAIL) {
                        OutlinedTextField(
                            value = draft.subject,
                            onValueChange = onUpdateSubject,
                            label = { Text("Email Subject") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("draft_subject_input")
                        )
                    }

                    OutlinedTextField(
                        value = draft.draftedBody,
                        onValueChange = onUpdateBody,
                        label = { Text("Reply / Message (My Style)") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("draft_body_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onRegenerate,
                            enabled = !draft.isGenerating,
                            border = BorderStroke(1.dp, StarlightGold.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("draft_regenerate_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = StarlightGold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Fresh Style", color = StarlightWhite)
                        }

                        IconButton(
                            onClick = { onSpeakDraft(draft.draftedBody) },
                            enabled = draft.draftedBody.isNotBlank(),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("draft_speak_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Speak draft", tint = GeminiCyan)
                        }

                        Button(
                            onClick = onSendDraft,
                            enabled = !draft.isGenerating && draft.draftedBody.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = VoidObsidian
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("draft_send_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (draft.canDirectReply && !draft.sourceNotificationKey.isNullOrBlank()) {
                                    "Direct Reply"
                                } else {
                                    "Send on ${draft.channel.shortLabel}"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
