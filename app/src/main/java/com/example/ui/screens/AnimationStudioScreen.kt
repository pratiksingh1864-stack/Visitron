package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.AssistantState
import com.example.model.AvatarStyle
import com.example.model.BackdropTheme
import com.example.model.StudioNavigator
import com.example.model.StudioSwipeAction
import com.example.model.UiSfxType
import com.example.model.VisitronSettings
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassDockSurface
import com.example.ui.components.GlassIconButton
import com.example.ui.components.GlassPill
import com.example.ui.components.LocalVisitronSfx
import com.example.ui.components.VisitronAvatarCanvas
import com.example.ui.components.VoiceVisualizerBars
import com.example.ui.theme.GeminiBlue
import com.example.ui.theme.GeminiCyan
import com.example.ui.theme.GeminiViolet
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.MistSilver
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.VoidObsidian
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun AnimationStudioScreen(
    settings: VisitronSettings,
    onSelectAvatarStyle: (AvatarStyle) -> Unit,
    onStepAvatarStyle: (Int) -> Unit,
    onSelectBackdrop: (BackdropTheme) -> Unit,
    onStepBackdrop: (Int) -> Unit,
    onToggleSoundEffects: (Boolean) -> Unit,
    onLaunchFullScreenPreview: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var previewState by remember { mutableStateOf(AssistantState.SPEAKING) }
    var simulatedAudio by remember { mutableFloatStateOf(0.55f) }
    var controlsOpen by remember { mutableStateOf(false) }
    var swipeBanner by remember { mutableStateOf<String?>(null) }

    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }

    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val sfx = LocalVisitronSfx.current
    val swipeThresholdPx = with(density) { 46.dp.toPx() }

    LaunchedEffect(previewState) {
        var tick = 0f
        while (true) {
            simulatedAudio = StudioNavigator.previewAudioLevel(previewState, tick)
            tick += 0.35f
            delay(60L)
        }
    }

    LaunchedEffect(swipeBanner) {
        if (swipeBanner != null) {
            delay(1600L)
            swipeBanner = null
        }
    }

    val activeStyle = settings.selectedAvatarStyle
    val activeBackdrop = settings.backdropTheme
    val animatedDragX by animateFloatAsState(
        targetValue = (dragX * 0.25f).coerceIn(-48f, 48f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "drag_x"
    )
    val animatedDragY by animateFloatAsState(
        targetValue = (dragY * 0.20f).coerceIn(-36f, 36f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "drag_y"
    )

    BackHandler(enabled = controlsOpen) {
        controlsOpen = false
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Studio Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    GlassIconButton(
                        onClick = onBack,
                        accentColor = GeminiBlue,
                        modifier = Modifier.testTag("studio_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = StarlightWhite
                        )
                    }
                    Column {
                        Text(
                            text = "STUDIO STAGE",
                            style = MaterialTheme.typography.headlineMedium,
                            color = StarlightWhite
                        )
                        Text(
                            text = "Swipe L/R Persona • U/D Backdrop",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MistSilver,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                GlassPill(
                    accentColor = GeminiCyan,
                    onClick = onLaunchFullScreenPreview,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("studio_fullscreen_preview_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Launch Fullscreen",
                            tint = GeminiCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Full Screen",
                            style = MaterialTheme.typography.labelLarge,
                            color = StarlightWhite
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Full-Height 2-Axis Swipeable Frosted Glass Stage
            GlassCard(
                accentColor = activeStyle.primaryGlow,
                elevated = true,
                shape = RoundedCornerShape(34.dp),
                contentPadding = PaddingValues(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("studio_swipe_stage")
                    .pointerInput(activeStyle, activeBackdrop) {
                        detectDragGestures(
                            onDragStart = {
                                dragX = 0f
                                dragY = 0f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragX += dragAmount.x
                                dragY += dragAmount.y
                            },
                            onDragEnd = {
                                val action = StudioNavigator.resolveSwipeAction(dragX, dragY, swipeThresholdPx)
                                when (action) {
                                    StudioSwipeAction.NEXT_AVATAR -> {
                                        onStepAvatarStyle(+1)
                                        val next = StudioNavigator.stepAvatarStyle(activeStyle, +1)
                                        swipeBanner = "Persona: ${next.displayName}"
                                        sfx(UiSfxType.TAB_SWITCH)
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    StudioSwipeAction.PREVIOUS_AVATAR -> {
                                        onStepAvatarStyle(-1)
                                        val prev = StudioNavigator.stepAvatarStyle(activeStyle, -1)
                                        swipeBanner = "Persona: ${prev.displayName}"
                                        sfx(UiSfxType.TAB_SWITCH)
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    StudioSwipeAction.NEXT_BACKDROP -> {
                                        onStepBackdrop(+1)
                                        val nextBg = StudioNavigator.stepBackdropTheme(activeBackdrop, +1)
                                        swipeBanner = "Backdrop: ${nextBg.displayName}"
                                        sfx(UiSfxType.TAB_SWITCH)
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    StudioSwipeAction.PREVIOUS_BACKDROP -> {
                                        onStepBackdrop(-1)
                                        val prevBg = StudioNavigator.stepBackdropTheme(activeBackdrop, -1)
                                        swipeBanner = "Backdrop: ${prevBg.displayName}"
                                        sfx(UiSfxType.TAB_SWITCH)
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    null -> Unit
                                }
                                dragX = 0f
                                dragY = 0f
                            },
                            onDragCancel = {
                                dragX = 0f
                                dragY = 0f
                            }
                        )
                    }
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Top Gesture Pill & Quick Backdrop Switcher
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlassPill(accentColor = GeminiViolet) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = GeminiCyan,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = activeBackdrop.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StarlightWhite
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                GlassIconButton(
                                    onClick = {
                                        onStepBackdrop(-1)
                                        val prevBg = StudioNavigator.stepBackdropTheme(activeBackdrop, -1)
                                        swipeBanner = "Backdrop: ${prevBg.displayName}"
                                    },
                                    accentColor = GeminiBlue,
                                    modifier = Modifier.testTag("studio_prev_backdrop_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowUp,
                                        contentDescription = "Previous background animation",
                                        tint = StarlightWhite
                                    )
                                }
                                GlassIconButton(
                                    onClick = {
                                        onStepBackdrop(+1)
                                        val nextBg = StudioNavigator.stepBackdropTheme(activeBackdrop, +1)
                                        swipeBanner = "Backdrop: ${nextBg.displayName}"
                                    },
                                    accentColor = GeminiBlue,
                                    modifier = Modifier.testTag("studio_next_backdrop_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Next background animation",
                                        tint = StarlightWhite
                                    )
                                }
                            }
                        }

                        // Center Avatar Stage with Left/Right Persona Arrows
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            GlassIconButton(
                                onClick = {
                                    onStepAvatarStyle(-1)
                                    val prev = StudioNavigator.stepAvatarStyle(activeStyle, -1)
                                    swipeBanner = "Persona: ${prev.displayName}"
                                },
                                accentColor = activeStyle.primaryGlow,
                                modifier = Modifier.testTag("studio_prev_avatar_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Previous persona",
                                    tint = StarlightWhite
                                )
                            }

                            AnimatedContent(
                                targetState = activeStyle,
                                transitionSpec = {
                                    (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                                        scaleIn(initialScale = 0.88f))
                                        .togetherWith(fadeOut() + scaleOut(targetScale = 0.88f))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .offset {
                                        IntOffset(animatedDragX.roundToInt(), animatedDragY.roundToInt())
                                    },
                                label = "avatar_stage_switch"
                            ) { currentStyle ->
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    VisitronAvatarCanvas(
                                        style = currentStyle,
                                        assistantState = previewState,
                                        audioLevel = simulatedAudio,
                                        avatarSize = 232.dp
                                    )
                                }
                            }

                            GlassIconButton(
                                onClick = {
                                    onStepAvatarStyle(+1)
                                    val next = StudioNavigator.stepAvatarStyle(activeStyle, +1)
                                    swipeBanner = "Persona: ${next.displayName}"
                                },
                                accentColor = activeStyle.primaryGlow,
                                modifier = Modifier.testTag("studio_next_avatar_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Next persona",
                                    tint = StarlightWhite
                                )
                            }
                        }

                        // Visualizer + Persona Identity + Gesture Cue Footer
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            VoiceVisualizerBars(
                                assistantState = previewState,
                                audioLevel = simulatedAudio,
                                accentColor = activeStyle.primaryGlow,
                                modifier = Modifier
                                    .fillMaxWidth(0.72f)
                                    .height(26.dp)
                            )
                            Spacer(Modifier.height(10.dp))

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = activeStyle.primaryGlow.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, activeStyle.primaryGlow.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = activeStyle.badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = activeStyle.primaryGlow,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = "${AvatarStyle.entries.indexOf(activeStyle) + 1}/${AvatarStyle.entries.size} • ${activeBackdrop.displayName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MistSilver
                                )
                            }

                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = activeStyle.displayName,
                                style = MaterialTheme.typography.headlineMedium,
                                color = StarlightWhite,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = activeStyle.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MistSilver,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Transient Swipe Feedback Pill
                    androidx.compose.animation.AnimatedVisibility(
                        visible = swipeBanner != null,
                        enter = fadeIn() + scaleIn(initialScale = 0.85f),
                        exit = fadeOut() + scaleOut(targetScale = 0.85f),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 42.dp)
                    ) {
                        GlassPill(accentColor = GeminiCyan) {
                            Text(
                                text = swipeBanner.orEmpty(),
                                style = MaterialTheme.typography.labelLarge,
                                color = StarlightWhite,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Single Compact Bottom Bar Button (opens all lower controls iPhone-folder style)
            GlassDockSurface(
                accentColor = GeminiBlue,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(28.dp))
                    .clickable {
                        sfx(UiSfxType.TAP)
                        controlsOpen = true
                    }
                    .testTag("studio_expand_controls_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            GeminiBlue.copy(alpha = 0.35f),
                                            GeminiViolet.copy(alpha = 0.35f)
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Open studio controls",
                                tint = GeminiCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Customize Personas & Backdrops",
                                style = MaterialTheme.typography.titleMedium,
                                color = StarlightWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${AvatarStyle.entries.size} Personas • ${BackdropTheme.entries.size} Animations • Preview & SFX",
                                style = MaterialTheme.typography.labelSmall,
                                color = MistSilver,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = GeminiBlue.copy(alpha = 0.24f),
                        border = BorderStroke(1.dp, GeminiCyan.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = "Open",
                            style = MaterialTheme.typography.labelLarge,
                            color = StarlightWhite,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // iPhone-Style File/Folder Spring Zoom-In Glass Overlay
        AnimatedVisibility(
            visible = controlsOpen,
            enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)),
            exit = fadeOut(spring(stiffness = Spring.StiffnessMedium))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(VoidObsidian.copy(alpha = 0.68f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { controlsOpen = false }
                    ),
                contentAlignment = Alignment.Center
            ) {
                AnimatedVisibility(
                    visible = controlsOpen,
                    enter = scaleIn(
                        initialScale = 0.20f,
                        transformOrigin = TransformOrigin(0.5f, 0.94f),
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) + fadeIn(),
                    exit = scaleOut(
                        targetScale = 0.20f,
                        transformOrigin = TransformOrigin(0.5f, 0.94f),
                        animationSpec = spring(stiffness = Spring.StiffnessMedium)
                    ) + fadeOut()
                ) {
                    GlassCard(
                        accentColor = GeminiBlue,
                        elevated = true,
                        shape = RoundedCornerShape(32.dp),
                        contentPadding = PaddingValues(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(0.88f)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {}
                            )
                            .testTag("studio_iphone_drawer_overlay")
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Drawer Header
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "STUDIO TOOLBOX",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = StarlightWhite
                                    )
                                    Text(
                                        text = "Pick persona, animated sky, live state & SFX",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MistSilver
                                    )
                                }
                                GlassIconButton(
                                    onClick = { controlsOpen = false },
                                    accentColor = GeminiCyan,
                                    modifier = Modifier.testTag("studio_close_controls_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close studio toolbox",
                                        tint = StarlightWhite
                                    )
                                }
                            }

                            Spacer(Modifier.height(14.dp))

                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                contentPadding = PaddingValues(bottom = 8.dp)
                            ) {
                                // Live Preview State Selector
                                item {
                                    Text(
                                        text = "LIVE STAGE PREVIEW STATE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GeminiCyan
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        val states = listOf(
                                            AssistantState.IDLE to "Idle",
                                            AssistantState.LISTENING to "Listening",
                                            AssistantState.THINKING to "Thinking",
                                            AssistantState.SPEAKING to "Speaking"
                                        )
                                        items(states) { (st, title) ->
                                            FilterChip(
                                                selected = previewState == st,
                                                onClick = {
                                                    sfx(UiSfxType.TAP)
                                                    previewState = st
                                                },
                                                label = { Text(title) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = GeminiBlue.copy(alpha = 0.28f),
                                                    selectedLabelColor = StarlightWhite,
                                                    labelColor = MistSilver
                                                )
                                            )
                                        }
                                    }
                                }

                                // Sound Effects Toggle
                                item {
                                    GlassCard(
                                        accentColor = GeminiCyan,
                                        shape = RoundedCornerShape(20.dp),
                                        contentPadding = PaddingValues(14.dp)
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
                                                        .size(40.dp)
                                                        .clip(CircleShape)
                                                        .background(GeminiCyan.copy(alpha = 0.16f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = if (settings.soundEffectsEnabled)
                                                            Icons.AutoMirrored.Filled.VolumeUp
                                                        else Icons.AutoMirrored.Filled.VolumeOff,
                                                        contentDescription = "Sound effects",
                                                        tint = GeminiCyan
                                                    )
                                                }
                                                Spacer(Modifier.width(12.dp))
                                                Column {
                                                    Text(
                                                        text = "Holographic Chimes & SFX",
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = StarlightWhite
                                                    )
                                                    Text(
                                                        text = "Subtle activation & transition tones",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MistSilver
                                                    )
                                                }
                                            }
                                            Switch(
                                                checked = settings.soundEffectsEnabled,
                                                onCheckedChange = { enabled ->
                                                    onToggleSoundEffects(enabled)
                                                    if (enabled) sfx(UiSfxType.TOGGLE_ON)
                                                },
                                                colors = SwitchDefaults.colors(
                                                    checkedThumbColor = VoidObsidian,
                                                    checkedTrackColor = GeminiCyan
                                                ),
                                                modifier = Modifier.testTag("studio_sfx_switch")
                                            )
                                        }
                                    }
                                }

                                // Background Animations Section
                                item {
                                    Text(
                                        text = "ANIMATED BACKGROUNDS (${BackdropTheme.entries.size} THEMES)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GeminiViolet
                                    )
                                    Spacer(Modifier.height(10.dp))
                                }

                                items(BackdropTheme.entries.chunked(2)) { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        pair.forEach { theme ->
                                            val selected = theme == activeBackdrop
                                            Card(
                                                shape = MaterialTheme.shapes.medium,
                                                border = BorderStroke(
                                                    if (selected) 2.dp else 1.dp,
                                                    if (selected) GeminiCyan else Color.White.copy(alpha = 0.22f)
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("backdrop_${theme.id}")
                                                    .clip(MaterialTheme.shapes.medium)
                                                    .clickable {
                                                        sfx(UiSfxType.TAP)
                                                        onSelectBackdrop(theme)
                                                    }
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .background(
                                                            Brush.verticalGradient(
                                                                listOf(theme.topColor, theme.midColor, theme.bottomColor)
                                                            )
                                                        )
                                                        .padding(12.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.AutoAwesome,
                                                            contentDescription = null,
                                                            tint = if (selected) GeminiCyan else MistSilver,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        if (selected) {
                                                            Icon(
                                                                imageVector = Icons.Default.CheckCircle,
                                                                contentDescription = "Selected backdrop",
                                                                tint = GeminiCyan,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                    Spacer(Modifier.height(10.dp))
                                                    Text(
                                                        text = theme.displayName,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = StarlightWhite
                                                    )
                                                    Text(
                                                        text = theme.subtitle,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MistSilver,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        if (pair.size == 1) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }

                                // Avatar Personalities Grid
                                item {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "AVATAR PERSONALITIES (${AvatarStyle.entries.size} STYLES)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HoloCyan
                                    )
                                }

                                items(AvatarStyle.entries.chunked(2)) { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        pair.forEach { style ->
                                            val isSelected = style == activeStyle
                                            val glowColor by animateColorAsState(
                                                targetValue = if (isSelected) style.primaryGlow else Color.White.copy(alpha = 0.35f),
                                                label = "card_border"
                                            )
                                            GlassCard(
                                                accentColor = glowColor,
                                                elevated = isSelected,
                                                shape = RoundedCornerShape(20.dp),
                                                contentPadding = PaddingValues(12.dp),
                                                onClick = { onSelectAvatarStyle(style) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("style_card_${style.id}")
                                            ) {
                                                Column(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    Box(contentAlignment = Alignment.TopEnd) {
                                                        VisitronAvatarCanvas(
                                                            style = style,
                                                            assistantState = if (isSelected) AssistantState.SPEAKING else AssistantState.IDLE,
                                                            audioLevel = if (isSelected) simulatedAudio else 0.2f,
                                                            avatarSize = 86.dp
                                                        )
                                                        if (isSelected) {
                                                            Icon(
                                                                imageVector = Icons.Default.CheckCircle,
                                                                contentDescription = "Selected persona",
                                                                tint = style.primaryGlow,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                    Spacer(Modifier.height(6.dp))
                                                    Surface(
                                                        shape = RoundedCornerShape(50),
                                                        color = style.primaryGlow.copy(alpha = 0.16f)
                                                    ) {
                                                        Text(
                                                            text = style.badge,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = style.primaryGlow,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                    Spacer(Modifier.height(4.dp))
                                                    Text(
                                                        text = style.displayName,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = StarlightWhite,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        if (pair.size == 1) {
                                            Spacer(Modifier.weight(1f))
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
}
