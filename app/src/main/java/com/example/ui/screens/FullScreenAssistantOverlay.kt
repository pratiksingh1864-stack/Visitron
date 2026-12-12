package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.AssistantState
import com.example.model.AvatarStyle
import com.example.model.UiSfxType
import com.example.model.VisitronSettings
import com.example.ui.components.FlyingAngelOverlay
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassDockSurface
import com.example.ui.components.GlassIconButton
import com.example.ui.components.GlassPill
import com.example.ui.components.LocalVisitronSfx
import com.example.ui.components.VisitronAvatarCanvas
import com.example.ui.components.VisitronBackdrop
import com.example.ui.components.VoiceVisualizerBars
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.MistSilver
import com.example.ui.theme.RomanticRose
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.VoidObsidian

@Composable
fun FullScreenAssistantOverlay(
    visible: Boolean,
    settings: VisitronSettings,
    assistantState: AssistantState,
    handsFreeLoopActive: Boolean = false,
    audioLevel: Float,
    liveTranscript: String,
    assistantReply: String,
    onMicToggle: () -> Unit,
    onStopSpeaking: () -> Unit,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
            scaleIn(
                initialScale = 0.25f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ),
        exit = fadeOut() + scaleOut(targetScale = 0.25f)
    ) {
        BackHandler(enabled = visible) {
            onDismiss()
        }

        val accent = settings.selectedAvatarStyle.primaryGlow
        val sfx = LocalVisitronSfx.current

        VisitronBackdrop(
            backdropTheme = settings.backdropTheme,
            avatarStyle = settings.selectedAvatarStyle,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Main Glass UI HUD Stage
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                        .widthIn(max = 640.dp)
                        .align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Top Frosted Glass Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassPill(accentColor = accent) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when (assistantState) {
                                                AssistantState.LISTENING -> AuroraEmerald
                                                AssistantState.SPEAKING -> RomanticRose
                                                else -> StarlightGold
                                            }
                                        )
                                )
                                Spacer(Modifier.width(8.dp))
                                val loopSuffix = if (handsFreeLoopActive) " • LOOP ON" else ""
                                Text(
                                    text = "VISITRON • ${assistantState.label.uppercase()}$loopSuffix",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StarlightWhite
                                )
                            }
                        }

                        GlassIconButton(
                            onClick = onDismiss,
                            accentColor = accent,
                            modifier = Modifier.testTag("fullscreen_dismiss_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Minimize full-screen assistant",
                                tint = StarlightWhite
                            )
                        }
                    }

                    // Center Ambient Halo Stage (keeps generous open sky for the Flying Angel)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        if (settings.selectedAvatarStyle != AvatarStyle.FLYING_ANGEL) {
                            Box(
                                modifier = Modifier.padding(bottom = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                VisitronAvatarCanvas(
                                    style = settings.selectedAvatarStyle,
                                    assistantState = assistantState,
                                    audioLevel = audioLevel,
                                    avatarSize = 210.dp
                                )
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }

                        VoiceVisualizerBars(
                            assistantState = assistantState,
                            audioLevel = audioLevel,
                            accentColor = accent,
                            modifier = Modifier
                                .fillMaxWidth(0.78f)
                                .height(32.dp)
                        )

                        Spacer(Modifier.height(14.dp))

                        // Frosted Glass Live Spoken Captions & AI Response Panel
                        GlassCard(
                            accentColor = accent,
                            elevated = true,
                            shape = RoundedCornerShape(26.dp),
                            contentPadding = PaddingValues(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState()),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                if (liveTranscript.isNotBlank()) {
                                    Text(
                                        text = "\"$liveTranscript\"",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MistSilver,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(6.dp))
                                }
                                Text(
                                    text = assistantReply.ifBlank {
                                        "Jiiii ${settings.preferredName}... ❤️ Boliye, main sun rahi hoon."
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = StarlightWhite,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                    }

                    // Bottom Frosted Glass Mic Dock
                    GlassDockSurface(
                        accentColor = accent,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.padding(bottom = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (assistantState == AssistantState.SPEAKING) {
                                Button(
                                    onClick = {
                                        sfx(UiSfxType.LISTEN_STOP)
                                        onStopSpeaking()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CoralAlert.copy(alpha = 0.22f),
                                        contentColor = CoralAlert
                                    ),
                                    border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.65f)),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .height(52.dp)
                                        .testTag("fullscreen_stop_speaking_button")
                                ) {
                                    Icon(Icons.Default.Stop, contentDescription = "Stop speaking")
                                    Spacer(Modifier.width(6.dp))
                                    Text("Stop Voice")
                                }
                                Spacer(Modifier.width(12.dp))
                            }

                            Surface(
                                onClick = onMicToggle,
                                shape = CircleShape,
                                color = Color.Transparent,
                                border = BorderStroke(
                                    1.5.dp,
                                    Brush.linearGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.7f),
                                            if (assistantState == AssistantState.LISTENING) AuroraEmerald else accent
                                        )
                                    )
                                ),
                                shadowElevation = 12.dp,
                                modifier = Modifier
                                    .size(66.dp)
                                    .testTag("fullscreen_mic_button")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.background(
                                        Brush.radialGradient(
                                            listOf(
                                                if (assistantState == AssistantState.LISTENING) AuroraEmerald else HoloCyan,
                                                settings.selectedAvatarStyle.secondaryGlow.copy(alpha = 0.75f)
                                            )
                                        )
                                    )
                                ) {
                                    Icon(
                                        imageVector = if (assistantState == AssistantState.LISTENING)
                                            Icons.Default.Mic else Icons.Default.MicOff,
                                        contentDescription = "Toggle voice input",
                                        tint = VoidObsidian,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Petite Free-Roaming Anime Flying Angel with random flight, word-synced lip-sync, and live emotions!
                FlyingAngelOverlay(
                    assistantState = assistantState,
                    audioLevel = audioLevel,
                    spokenText = assistantReply,
                    liveTranscript = liveTranscript,
                    angelSize = if (settings.selectedAvatarStyle == AvatarStyle.FLYING_ANGEL) 136.dp else 118.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                )
            }
        }
    }
}
