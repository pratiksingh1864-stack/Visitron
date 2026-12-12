package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.model.AssistantState
import com.example.model.ChatMessage
import com.example.model.UiSfxType
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassDockSurface
import com.example.ui.components.GlassIconButton
import com.example.ui.components.GlassPill
import com.example.ui.components.LocalVisitronSfx
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.GlassFrostedDeep
import com.example.ui.theme.GlassFrostedMid
import com.example.ui.theme.GlassSurfaceElevated
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.MistSilver
import com.example.ui.theme.RomanticRose
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.VoidObsidian
import com.example.viewmodel.VisitronUiState

@Composable
fun ConversationScreen(
    uiState: VisitronUiState,
    hasMicPermission: Boolean,
    onRequestMicPermission: () -> Unit,
    onSendMessage: (String) -> Unit,
    onMicToggle: () -> Unit,
    onStopSpeaking: () -> Unit,
    onSpeakMessage: (String) -> Unit,
    onSaveAsDefaultChat: (String, String, String) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by remember { mutableStateOf("") }
    var pendingSavePair by remember { mutableStateOf<Pair<String, String>?>(null) }
    val listState = rememberLazyListState()
    val accent = uiState.settings.selectedAvatarStyle.primaryGlow
    val imeBottomPx = WindowInsets.ime.getBottom(LocalDensity.current)
    val starterPrompts = uiState.chatStarterPrompts
    val sfx = LocalVisitronSfx.current

    LaunchedEffect(uiState.messages.size, uiState.streamingReply, uiState.assistantState, imeBottomPx) {
        val lastIdx = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
        if (uiState.messages.isNotEmpty() || uiState.streamingReply.isNotBlank() || uiState.assistantState == AssistantState.THINKING) {
            listState.animateScrollToItem(lastIdx)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Frosted Glass Header
        GlassCard(
            accentColor = accent,
            shape = RoundedCornerShape(22.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CONVERSATION",
                        style = MaterialTheme.typography.headlineMedium,
                        color = StarlightWhite
                    )
                    Text(
                        text = "Hindi • Hinglish • English (${uiState.assistantState.label})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MistSilver
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (uiState.handsFreeLoopActive) {
                        GlassPill(
                            accentColor = AuroraEmerald,
                            modifier = Modifier.testTag("chat_auto_loop_badge")
                        ) {
                            Text(
                                text = "AUTO LOOP ON",
                                style = MaterialTheme.typography.labelSmall,
                                color = AuroraEmerald,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (uiState.assistantState == AssistantState.SPEAKING) {
                        GlassIconButton(
                            onClick = onStopSpeaking,
                            accentColor = CoralAlert,
                            modifier = Modifier.testTag("chat_stop_voice_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = "Stop speaking",
                                tint = CoralAlert
                            )
                        }
                    }
                    GlassIconButton(
                        onClick = onClearHistory,
                        accentColor = accent,
                        modifier = Modifier.testTag("chat_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Clear conversation history",
                            tint = MistSilver
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Message List
        Box(modifier = Modifier.weight(1f)) {
            if (uiState.messages.isEmpty() &&
                uiState.streamingReply.isBlank() &&
                uiState.assistantState != AssistantState.THINKING
            ) {
                GlassCard(
                    accentColor = RomanticRose,
                    shape = RoundedCornerShape(28.dp),
                    contentPadding = PaddingValues(28.dp),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = StarlightGold,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "\"Jiiii ${uiState.settings.preferredName}... ❤️\"",
                            style = MaterialTheme.typography.headlineMedium,
                            color = StarlightWhite
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Tap the mic or type in Hindi, Hinglish, or English to start chatting.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MistSilver
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(uiState.messages.indices.toList(), key = { idx -> uiState.messages[idx].id }) { idx ->
                        val msg = uiState.messages[idx]
                        val precedingUserMsg = if (msg.role != "user") {
                            uiState.messages.take(idx).lastOrNull { it.role == "user" }?.content.orEmpty()
                        } else ""
                        MessageBubble(
                            message = msg,
                            accent = accent,
                            onSpeak = { onSpeakMessage(msg.content) },
                            onBookmark = if (msg.role != "user") {
                                { pendingSavePair = precedingUserMsg to msg.content }
                            } else null
                        )
                    }

                    if (uiState.assistantState == AssistantState.THINKING) {
                        item {
                            GlassCard(
                                accentColor = accent,
                                shape = RoundedCornerShape(18.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "Visitron soch rahi hai...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = accent
                                )
                            }
                        }
                    } else if (uiState.streamingReply.isNotBlank() &&
                        uiState.messages.lastOrNull()?.content != uiState.streamingReply
                    ) {
                        item {
                            val lastUser = uiState.messages.lastOrNull { it.role == "user" }?.content.orEmpty()
                            val displayStreaming = if (uiState.assistantState == AssistantState.SPEAKING) {
                                "${uiState.streamingReply} ▌"
                            } else {
                                uiState.streamingReply
                            }
                            MessageBubble(
                                message = ChatMessage(
                                    id = -1L,
                                    role = "visitron",
                                    content = displayStreaming
                                ),
                                accent = accent,
                                onSpeak = { onSpeakMessage(uiState.streamingReply) },
                                onBookmark = { pendingSavePair = lastUser to uiState.streamingReply }
                            )
                        }
                    }
                }
            }
        }

        // Live Partial Transcript Glass Pill
        if (uiState.assistantState == AssistantState.LISTENING) {
            GlassCard(
                accentColor = AuroraEmerald,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                Text(
                    text = uiState.liveTranscript.ifBlank {
                        if (uiState.handsFreeLoopActive) {
                            "Continuous Loop Listening... say \"Stop\" to pause, ${uiState.settings.preferredName}"
                        } else {
                            "Listening... Boliye ${uiState.settings.preferredName}"
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = AuroraEmerald
                )
            }
        }

        // Quick Default Chat Frosted Suggestions
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 6.dp)
        ) {
            items(starterPrompts) { prompt ->
                AssistChip(
                    onClick = {
                        sfx(UiSfxType.TAP)
                        onSendMessage(prompt)
                    },
                    label = { Text(prompt, style = MaterialTheme.typography.labelLarge, color = StarlightWhite) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = GlassFrostedDeep),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f))
                )
            }
        }

        // Frosted Glass Composer Bar
        GlassDockSurface(
            accentColor = accent,
            shape = RoundedCornerShape(30.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Type or speak in Hinglish / English...", color = MistSilver) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank()) {
                                onSendMessage(inputText)
                                inputText = ""
                            }
                        }
                    ),
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent.copy(alpha = 0.7f),
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = StarlightWhite,
                        unfocusedTextColor = StarlightWhite,
                        focusedContainerColor = Color.White.copy(alpha = 0.06f),
                        unfocusedContainerColor = Color.Transparent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_text_input")
                )

                Surface(
                    onClick = {
                        if (!hasMicPermission) {
                            onRequestMicPermission()
                        } else {
                            onMicToggle()
                        }
                    },
                    shape = CircleShape,
                    color = if (uiState.assistantState == AssistantState.LISTENING) AuroraEmerald else GlassFrostedMid,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("chat_mic_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Voice input",
                            tint = if (uiState.assistantState == AssistantState.LISTENING) VoidObsidian else accent
                        )
                    }
                }

                Surface(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            sfx(UiSfxType.TAP)
                            onSendMessage(inputText)
                            inputText = ""
                        }
                    },
                    shape = CircleShape,
                    color = HoloCyan,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("chat_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send message",
                            tint = VoidObsidian
                        )
                    }
                }
            }
        }
    }

    pendingSavePair?.let { (initialTrigger, initialReply) ->
        var triggerDraft by remember(initialTrigger) { mutableStateOf(initialTrigger) }
        var variationsDraft by remember { mutableStateOf("") }
        var replyDraft by remember(initialReply) { mutableStateOf(initialReply) }
        AlertDialog(
            onDismissRequest = { pendingSavePair = null },
            containerColor = GlassSurfaceElevated,
            title = { Text("Save to Default Chats Folder", color = StarlightWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = triggerDraft,
                        onValueChange = { triggerDraft = it },
                        label = { Text("Command Trigger") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = variationsDraft,
                        onValueChange = { variationsDraft = it },
                        label = { Text("Variations (comma-separated)") },
                        placeholder = { Text("e.g. kaise ho, haal batao") }
                    )
                    OutlinedTextField(
                        value = replyDraft,
                        onValueChange = { replyDraft = it },
                        label = { Text("Instant Reply") }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (triggerDraft.isNotBlank() && replyDraft.isNotBlank()) {
                            onSaveAsDefaultChat(triggerDraft, variationsDraft, replyDraft)
                            pendingSavePair = null
                        }
                    }
                ) {
                    Text("Save to Folder")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingSavePair = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    accent: Color,
    onSpeak: () -> Unit,
    onBookmark: (() -> Unit)? = null
) {
    val isUser = message.role == "user"
    val borderBrush = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = 0.42f),
            if (isUser) accent.copy(alpha = 0.55f) else RomanticRose.copy(alpha = 0.38f),
            Color.White.copy(alpha = 0.08f)
        )
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 22.dp,
                topEnd = 22.dp,
                bottomStart = if (isUser) 22.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 22.dp
            ),
            color = Color.Transparent,
            border = BorderStroke(1.dp, borderBrush),
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            if (isUser) {
                                listOf(
                                    accent.copy(alpha = 0.28f),
                                    accent.copy(alpha = 0.14f)
                                )
                            } else {
                                listOf(
                                    Color.White.copy(alpha = 0.12f),
                                    GlassFrostedDeep
                                )
                            }
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isUser) "YOU" else "VISITRON ❤️",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUser) accent else RomanticRose
                    )
                    if (!isUser) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (onBookmark != null) {
                                IconButton(
                                    onClick = onBookmark,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.BookmarkAdd,
                                        contentDescription = "Save to Default Chats Folder",
                                        tint = StarlightGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onSpeak,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "Speak reply",
                                    tint = MistSilver,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = StarlightWhite
                )
            }
        }
    }
}
