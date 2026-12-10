package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AssistantState
import com.example.model.AvatarStyle
import com.example.ui.theme.AmberThinking
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.RomanticRose
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.StarlightWhite
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class StarParticle(
    val angle: Float,
    val radiusRatio: Float,
    val size: Float,
    val speedFactor: Float,
    val phase: Float
)

@Composable
fun VisitronAvatarCanvas(
    style: AvatarStyle,
    assistantState: AssistantState,
    audioLevel: Float,
    modifier: Modifier = Modifier,
    avatarSize: Dp = 260.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "avatar_motion")

    val breath by infiniteTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )

    val orbitPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (assistantState) {
                    AssistantState.THINKING -> 2800
                    AssistantState.SPEAKING -> 4200
                    AssistantState.LISTENING -> 3600
                    else -> 8000
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit"
    )

    val speechWave by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(680, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "speech_wave"
    )

    val blinkValue by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(4200),
            repeatMode = RepeatMode.Restart
        ),
        label = "blink"
    )

    val smoothLevel by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 450f),
        label = "audio_level"
    )

    val stateAccent = when (assistantState) {
        AssistantState.LISTENING -> AuroraEmerald
        AssistantState.THINKING -> AmberThinking
        AssistantState.SPEAKING -> style.secondaryGlow
        AssistantState.SLEEPING -> Color(0xFF56607E)
        AssistantState.IDLE -> style.primaryGlow
    }

    val particles = remember {
        List(28) { idx ->
            StarParticle(
                angle = (idx * 137.5f) % 360f,
                radiusRatio = 0.48f + (idx % 5) * 0.1f,
                size = 2f + (idx % 4) * 1.4f,
                speedFactor = 0.5f + (idx % 3) * 0.4f,
                phase = idx * 0.7f
            )
        }
    }

    Box(
        modifier = modifier.size(avatarSize),
        contentAlignment = Alignment.Center
    ) {
        // Outer Ambient Glow + Voice-Reactive Orbital Rings
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.36f
            val reactiveBoost = when (assistantState) {
                AssistantState.SPEAKING -> (0.06f + smoothLevel * 0.16f) * baseRadius
                AssistantState.LISTENING -> (0.04f + smoothLevel * 0.14f) * baseRadius
                AssistantState.THINKING -> 0.05f * baseRadius
                else -> 0.02f * baseRadius
            }

            // Soft radial ambient glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        style.primaryGlow.copy(alpha = 0.34f + smoothLevel * 0.18f),
                        stateAccent.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = size.minDimension * 0.5f
                ),
                radius = size.minDimension * 0.5f,
                center = center
            )

            when (style) {
                AvatarStyle.FLYING_ANGEL -> {
                    val wingFlap = 0.72f + 0.28f * sin(speechWave * if (assistantState == AssistantState.SPEAKING) 1.6f else 0.75f)
                    val wingSpan = (baseRadius * 1.12f + reactiveBoost * 0.5f) * wingFlap
                    val wingH = baseRadius * 0.78f
                    listOf(-1f, 1f).forEach { dir ->
                        val wing = Path().apply {
                            moveTo(center.x + dir * baseRadius * 0.35f, center.y)
                            cubicTo(
                                center.x + dir * (baseRadius * 0.52f + wingSpan * 0.65f), center.y - wingH * 1.05f,
                                center.x + dir * (baseRadius * 0.55f + wingSpan), center.y - wingH * 0.15f,
                                center.x + dir * (baseRadius * 0.4f + wingSpan * 0.6f), center.y + wingH * 0.52f
                            )
                            close()
                        }
                        drawPath(
                            path = wing,
                            brush = Brush.linearGradient(
                                listOf(StarlightWhite.copy(alpha = 0.78f), StarlightGold.copy(alpha = 0.35f))
                            )
                        )
                        drawPath(
                            path = wing,
                            color = StarlightGold.copy(alpha = 0.75f),
                            style = Stroke(width = 2.2f, cap = StrokeCap.Round)
                        )
                    }
                    // Golden halo ring around angel
                    rotate(orbitPhase * 0.5f, pivot = center) {
                        drawArc(
                            brush = Brush.sweepGradient(
                                listOf(Color.Transparent, StarlightGold, RomanticRose, StarlightGold, Color.Transparent),
                                center = center
                            ),
                            startAngle = 0f,
                            sweepAngle = 260f,
                            useCenter = false,
                            topLeft = Offset(center.x - (baseRadius + 16f), center.y - (baseRadius + 16f)),
                            size = Size((baseRadius + 16f) * 2f, (baseRadius + 16f) * 2f),
                            style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                        )
                    }
                }

                AvatarStyle.HOLOGRAM_GIRL,
                AvatarStyle.ANIME_GIRL,
                AvatarStyle.REALISTIC_GIRL,
                AvatarStyle.CYBER_QUEEN -> {
                    if (style == AvatarStyle.CYBER_QUEEN) {
                        // Royal crown / tiara halo arc at top
                        val crownR = baseRadius + 30f + reactiveBoost * 0.4f
                        drawArc(
                            brush = Brush.horizontalGradient(
                                listOf(ElectricViolet, HoloCyan, RomanticRose)
                            ),
                            startAngle = 222f,
                            sweepAngle = 96f,
                            useCenter = false,
                            topLeft = Offset(center.x - crownR, center.y - crownR),
                            size = Size(crownR * 2f, crownR * 2f),
                            style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                        )
                        val peakOffsets = listOf(-28f to 14f, 0f to 24f, 28f to 14f)
                        peakOffsets.forEach { (dx, height) ->
                            val spireBaseY = center.y - crownR * 0.96f
                            val spire = Path().apply {
                                moveTo(center.x + dx - 8f, spireBaseY)
                                lineTo(center.x + dx, spireBaseY - height - smoothLevel * 8f)
                                lineTo(center.x + dx + 8f, spireBaseY)
                                close()
                            }
                            drawPath(
                                path = spire,
                                color = if (dx == 0f) StarlightGold else HoloCyan
                            )
                        }
                    }

                    // Rotating holographic framing arcs
                    rotate(orbitPhase, pivot = center) {
                        drawArc(
                            brush = Brush.sweepGradient(
                                listOf(
                                    Color.Transparent,
                                    style.primaryGlow,
                                    stateAccent,
                                    Color.Transparent
                                ),
                                center = center
                            ),
                            startAngle = 0f,
                            sweepAngle = 210f,
                            useCenter = false,
                            topLeft = Offset(
                                center.x - (baseRadius + reactiveBoost + 14f),
                                center.y - (baseRadius + reactiveBoost + 14f)
                            ),
                            size = Size(
                                (baseRadius + reactiveBoost + 14f) * 2f,
                                (baseRadius + reactiveBoost + 14f) * 2f
                            ),
                            style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                        )
                    }
                    rotate(-orbitPhase * 0.7f, pivot = center) {
                        drawArc(
                            color = style.secondaryGlow.copy(alpha = 0.65f),
                            startAngle = 40f,
                            sweepAngle = 120f,
                            useCenter = false,
                            topLeft = Offset(
                                center.x - (baseRadius + 24f),
                                center.y - (baseRadius + 24f)
                            ),
                            size = Size(
                                (baseRadius + 24f) * 2f,
                                (baseRadius + 24f) * 2f
                            ),
                            style = Stroke(width = 2f, cap = StrokeCap.Round)
                        )
                    }

                    // Orbiting luminous particles
                    particles.forEach { p ->
                        val angleRad = Math.toRadians((p.angle + orbitPhase * p.speedFactor).toDouble())
                        val r = baseRadius * (p.radiusRatio + 0.52f) + reactiveBoost * 0.5f
                        val px = center.x + (cos(angleRad) * r).toFloat()
                        val py = center.y + (sin(angleRad) * r).toFloat()
                        val alpha = (0.35f + 0.5f * sin(speechWave + p.phase).coerceIn(0f, 1f))
                        drawCircle(
                            color = if (p.phase.toInt() % 2 == 0) style.primaryGlow.copy(alpha = alpha)
                            else style.secondaryGlow.copy(alpha = alpha),
                            radius = p.size,
                            center = Offset(px, py)
                        )
                    }
                }

                AvatarStyle.NEON_ORB -> {
                    // Voice-reactive plasma waveform rings
                    for (ring in 1..3) {
                        val path = Path()
                        val ringRadius = baseRadius * (0.65f + ring * 0.16f) + reactiveBoost * (ring * 0.5f)
                        val steps = 72
                        for (i in 0..steps) {
                            val theta = (i.toFloat() / steps) * (2f * PI.toFloat())
                            val amp = when (assistantState) {
                                AssistantState.SPEAKING -> (8f + smoothLevel * 22f)
                                AssistantState.LISTENING -> (5f + smoothLevel * 16f)
                                AssistantState.THINKING -> 6f
                                else -> 2.5f
                            }
                            val waveOffset = sin(theta * (3 + ring) + speechWave * (if (ring % 2 == 0) 1f else -1f)) * amp
                            val r = ringRadius + waveOffset
                            val x = center.x + cos(theta) * r
                            val y = center.y + sin(theta) * r
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        path.close()
                        drawPath(
                            path = path,
                            color = if (ring == 2) stateAccent.copy(alpha = 0.85f)
                            else style.primaryGlow.copy(alpha = 0.6f / ring + 0.25f),
                            style = Stroke(width = if (ring == 1) 4f else 2.5f)
                        )
                    }

                    // Glowing core sphere
                    val coreRadius = baseRadius * 0.56f * breath + reactiveBoost * 0.35f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                StarlightWhite,
                                HoloCyan,
                                RomanticRose.copy(alpha = 0.85f),
                                ElectricViolet.copy(alpha = 0.35f)
                            ),
                            center = Offset(center.x - coreRadius * 0.22f, center.y - coreRadius * 0.22f),
                            radius = coreRadius * 1.25f
                        ),
                        radius = coreRadius,
                        center = center
                    )

                    particles.take(16).forEach { p ->
                        val angleRad = Math.toRadians((p.angle + orbitPhase * p.speedFactor).toDouble())
                        val r = baseRadius * (0.88f + (p.radiusRatio - 0.5f)) + reactiveBoost
                        drawCircle(
                            color = HoloCyan.copy(alpha = 0.7f),
                            radius = p.size,
                            center = Offset(
                                center.x + (cos(angleRad) * r).toFloat(),
                                center.y + (sin(angleRad) * r).toFloat()
                            )
                        )
                    }
                }

                AvatarStyle.GALAXY_MODE -> {
                    // Cosmic starfield + spiral arms
                    particles.forEachIndexed { idx, p ->
                        val spiralAngle = p.angle + orbitPhase * (0.4f + p.speedFactor * 0.6f)
                        val angleRad = Math.toRadians(spiralAngle.toDouble())
                        val r = baseRadius * (0.35f + (idx / particles.size.toFloat()) * 0.92f) + reactiveBoost * 0.4f
                        val x = center.x + (cos(angleRad) * r).toFloat()
                        val y = center.y + (sin(angleRad) * r).toFloat()
                        val twinkle = 0.35f + 0.65f * ((sin(speechWave + p.phase) + 1f) / 2f)
                        drawCircle(
                            color = when (idx % 3) {
                                0 -> StarlightGold.copy(alpha = twinkle)
                                1 -> HoloCyan.copy(alpha = twinkle)
                                else -> ElectricViolet.copy(alpha = twinkle)
                            },
                            radius = p.size * 1.15f,
                            center = Offset(x, y)
                        )
                    }

                    // Light trails
                    for (arm in 0..2) {
                        rotate(orbitPhase + arm * 120f, pivot = center) {
                            drawArc(
                                brush = Brush.sweepGradient(
                                    listOf(Color.Transparent, ElectricViolet, StarlightGold, Color.Transparent),
                                    center = center
                                ),
                                startAngle = 0f,
                                sweepAngle = 150f,
                                useCenter = false,
                                topLeft = Offset(center.x - baseRadius * 0.95f, center.y - baseRadius * 0.95f),
                                size = Size(baseRadius * 1.9f, baseRadius * 1.9f),
                                style = Stroke(width = 3f, cap = StrokeCap.Round)
                            )
                        }
                    }

                    // Central cosmic core avatar
                    val coreR = baseRadius * 0.46f * breath + reactiveBoost * 0.3f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(StarlightWhite, StarlightGold, ElectricViolet, Color.Transparent),
                            center = center,
                            radius = coreR * 1.4f
                        ),
                        radius = coreR * 1.4f,
                        center = center
                    )
                    drawCircle(
                        color = StarlightWhite.copy(alpha = 0.9f),
                        radius = coreR * 0.42f,
                        center = center
                    )
                }

                AvatarStyle.MINIMAL_MODE -> {
                    // Clean serene breathing halo
                    val ringR = baseRadius * 0.72f * breath + reactiveBoost * 0.45f
                    drawCircle(
                        color = stateAccent.copy(alpha = 0.14f),
                        radius = ringR,
                        center = center
                    )
                    drawCircle(
                        color = stateAccent.copy(alpha = 0.85f),
                        radius = ringR,
                        center = center,
                        style = Stroke(width = 3f)
                    )
                    // Inner subtle harmonic wave line
                    val waveWidth = ringR * 1.1f
                    val path = Path()
                    val segments = 40
                    val amp = when (assistantState) {
                        AssistantState.SPEAKING -> 10f + smoothLevel * 22f
                        AssistantState.LISTENING -> 6f + smoothLevel * 14f
                        AssistantState.THINKING -> 5f
                        else -> 1.5f
                    }
                    for (i in 0..segments) {
                        val t = i.toFloat() / segments
                        val x = center.x - waveWidth / 2f + t * waveWidth
                        val envelope = sin(t * PI.toFloat())
                        val y = center.y + sin(t * 4f * PI.toFloat() + speechWave) * amp * envelope
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = StarlightWhite,
                        style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                    )
                }

                AvatarStyle.HEARTBEAT_PULSE -> {
                    val beatScale = breath + if (assistantState == AssistantState.SPEAKING) {
                        0.06f + smoothLevel * 0.16f + 0.04f * sin(speechWave * 1.5f)
                    } else {
                        0.04f * ((sin(speechWave * 0.7f) + 1f) / 2f)
                    }

                    // Expanding romantic ripple rings
                    for (ring in 1..3) {
                        val rippleProgress = ((orbitPhase / 360f) + ring * 0.33f) % 1f
                        val rippleR = baseRadius * (0.55f + rippleProgress * 0.65f) + reactiveBoost * 0.4f
                        drawCircle(
                            color = RomanticRose.copy(alpha = (1f - rippleProgress) * 0.48f),
                            radius = rippleR,
                            center = center,
                            style = Stroke(width = 2.5f)
                        )
                    }

                    // Beating heart geometry
                    val hSize = baseRadius * 0.78f * beatScale
                    val topY = center.y - hSize * 0.28f
                    val heartPath = Path().apply {
                        moveTo(center.x, center.y + hSize * 0.78f)
                        cubicTo(
                            center.x - hSize * 1.15f, center.y + hSize * 0.15f,
                            center.x - hSize * 0.85f, topY - hSize * 0.65f,
                            center.x, topY + hSize * 0.12f
                        )
                        cubicTo(
                            center.x + hSize * 0.85f, topY - hSize * 0.65f,
                            center.x + hSize * 1.15f, center.y + hSize * 0.15f,
                            center.x, center.y + hSize * 0.78f
                        )
                        close()
                    }
                    drawPath(
                        path = heartPath,
                        brush = Brush.radialGradient(
                            colors = listOf(StarlightWhite.copy(alpha = 0.9f), RomanticRose, ElectricViolet.copy(alpha = 0.7f)),
                            center = Offset(center.x, center.y - hSize * 0.05f),
                            radius = hSize * 1.1f
                        )
                    )
                    drawPath(
                        path = heartPath,
                        color = StarlightGold.copy(alpha = 0.85f),
                        style = Stroke(width = 3f, cap = StrokeCap.Round)
                    )

                    // Live ECG waveform across the heart
                    val ecgPath = Path()
                    val ecgW = baseRadius * 1.45f
                    val ecgLeft = center.x - ecgW / 2f
                    val pulseAmp = when (assistantState) {
                        AssistantState.SPEAKING -> 18f + smoothLevel * 24f
                        AssistantState.LISTENING -> 12f + smoothLevel * 18f
                        else -> 8f
                    }
                    val sweep = ((orbitPhase / 360f) * 2f) % 1f
                    for (i in 0..48) {
                        val t = i / 48f
                        val x = ecgLeft + t * ecgW
                        val dist = kotlin.math.abs(t - sweep)
                        val spike = when {
                            dist < 0.04f -> -pulseAmp
                            dist < 0.08f -> pulseAmp * 0.55f
                            dist < 0.12f -> -pulseAmp * 0.25f
                            else -> sin(t * 6f * PI.toFloat() + speechWave) * 2.5f
                        }
                        val y = center.y + spike
                        if (i == 0) ecgPath.moveTo(x, y) else ecgPath.lineTo(x, y)
                    }
                    drawPath(
                        path = ecgPath,
                        color = StarlightWhite.copy(alpha = 0.92f),
                        style = Stroke(width = 3f, cap = StrokeCap.Round)
                    )
                }

                AvatarStyle.AURORA_BUTTERFLY -> {
                    val flap = 0.68f + 0.32f * ((sin(speechWave * if (assistantState == AssistantState.SPEAKING) 1.5f else 0.6f) + 1f) / 2f)
                    val wingSpan = (baseRadius * 0.98f + reactiveBoost * 0.55f) * flap
                    val wingH = baseRadius * 0.88f

                    listOf(-1f, 1f).forEach { dir ->
                        val upperWing = Path().apply {
                            moveTo(center.x, center.y - 6f)
                            cubicTo(
                                center.x + dir * wingSpan * 0.45f, center.y - wingH * 1.05f,
                                center.x + dir * wingSpan * 1.18f, center.y - wingH * 0.62f,
                                center.x + dir * wingSpan * 0.88f, center.y + 8f
                            )
                            close()
                        }
                        val lowerWing = Path().apply {
                            moveTo(center.x, center.y + 8f)
                            cubicTo(
                                center.x + dir * wingSpan * 0.85f, center.y + wingH * 0.15f,
                                center.x + dir * wingSpan * 0.72f, center.y + wingH * 0.92f,
                                center.x + dir * wingSpan * 0.18f, center.y + wingH * 0.55f
                            )
                            close()
                        }
                        drawPath(
                            path = upperWing,
                            brush = Brush.linearGradient(
                                listOf(ElectricViolet.copy(alpha = 0.78f), HoloCyan.copy(alpha = 0.55f)),
                                start = center,
                                end = Offset(center.x + dir * wingSpan, center.y - wingH)
                            )
                        )
                        drawPath(
                            path = upperWing,
                            color = HoloCyan.copy(alpha = 0.9f),
                            style = Stroke(width = 2.5f)
                        )
                        drawPath(
                            path = lowerWing,
                            brush = Brush.linearGradient(
                                listOf(RomanticRose.copy(alpha = 0.72f), ElectricViolet.copy(alpha = 0.45f)),
                                start = center,
                                end = Offset(center.x + dir * wingSpan * 0.7f, center.y + wingH)
                            )
                        )
                        drawPath(
                            path = lowerWing,
                            color = RomanticRose.copy(alpha = 0.85f),
                            style = Stroke(width = 2f)
                        )
                    }

                    // Glowing butterfly core spine & shimmering wing dust
                    drawLine(
                        color = StarlightWhite,
                        start = Offset(center.x, center.y - baseRadius * 0.34f),
                        end = Offset(center.x, center.y + baseRadius * 0.36f),
                        strokeWidth = 5f,
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = HoloCyan.copy(alpha = 0.9f),
                        radius = 8f + smoothLevel * 4f,
                        center = Offset(center.x, center.y - baseRadius * 0.36f)
                    )
                    particles.take(18).forEachIndexed { idx, p ->
                        val angleRad = Math.toRadians((p.angle + orbitPhase * p.speedFactor).toDouble())
                        val r = baseRadius * (0.45f + (idx % 4) * 0.18f) + reactiveBoost * 0.4f
                        drawCircle(
                            color = if (idx % 2 == 0) HoloCyan.copy(alpha = 0.75f) else RomanticRose.copy(alpha = 0.75f),
                            radius = p.size,
                            center = Offset(
                                center.x + (cos(angleRad) * r).toFloat(),
                                center.y + (sin(angleRad) * r).toFloat()
                            )
                        )
                    }
                }

                AvatarStyle.QUANTUM_MATRIX -> {
                    val gyroR = baseRadius * 0.92f + reactiveBoost * 0.45f
                    val tilts = listOf(0f, 60f, -60f)
                    tilts.forEachIndexed { idx, tiltDeg ->
                        val dynamicTilt = tiltDeg + orbitPhase * (if (idx % 2 == 0) 0.55f else -0.45f)
                        rotate(dynamicTilt, pivot = center) {
                            drawOval(
                                brush = Brush.sweepGradient(
                                    listOf(
                                        Color.Transparent,
                                        if (idx == 1) HoloCyan else StarlightGold,
                                        ElectricViolet,
                                        Color.Transparent
                                    ),
                                    center = center
                                ),
                                topLeft = Offset(center.x - gyroR, center.y - gyroR * 0.36f),
                                size = Size(gyroR * 2f, gyroR * 0.72f),
                                style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                            )
                        }
                    }

                    // Golden-cyan quantum core
                    val coreR = baseRadius * 0.34f * breath + reactiveBoost * 0.32f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(StarlightWhite, StarlightGold, HoloCyan.copy(alpha = 0.7f), Color.Transparent),
                            center = center,
                            radius = coreR * 1.6f
                        ),
                        radius = coreR * 1.6f,
                        center = center
                    )
                    drawCircle(
                        color = StarlightWhite,
                        radius = coreR * 0.45f,
                        center = center
                    )

                    particles.forEachIndexed { idx, p ->
                        val angleRad = Math.toRadians((p.angle + orbitPhase * (0.7f + p.speedFactor * 0.4f)).toDouble())
                        val r = baseRadius * (0.42f + (idx % 5) * 0.14f) + reactiveBoost * 0.5f
                        drawCircle(
                            color = if (idx % 2 == 0) StarlightGold.copy(alpha = 0.85f) else HoloCyan.copy(alpha = 0.8f),
                            radius = p.size,
                            center = Offset(
                                center.x + (cos(angleRad) * r).toFloat(),
                                center.y + (sin(angleRad) * r).toFloat()
                            )
                        )
                    }
                }
            }

            // Speaking / Listening outer luminous sparkle bursts across all styles
            if (assistantState == AssistantState.SPEAKING || assistantState == AssistantState.LISTENING) {
                for (b in 0 until 8) {
                    val burstAngle = Math.toRadians((b * 45f + orbitPhase * 0.9f).toDouble())
                    val pulseDist = ((sin(speechWave + b * 0.8f) + 1f) / 2f)
                    val dist = baseRadius * (0.98f + 0.28f * pulseDist) + reactiveBoost * 0.65f
                    val bx = center.x + (cos(burstAngle) * dist).toFloat()
                    val by = center.y + (sin(burstAngle) * dist).toFloat()
                    drawCircle(
                        color = (if (b % 2 == 0) RomanticRose else HoloCyan).copy(alpha = 0.4f + 0.5f * pulseDist),
                        radius = 2.6f + smoothLevel * 3.5f,
                        center = Offset(bx, by)
                    )
                }
            }
        }

        // Character Portrait Layer for Flying Angel, Hologram Girl, Anime Girl, Realistic AI Girl, and Cyber Queen
        if (style == AvatarStyle.FLYING_ANGEL ||
            style == AvatarStyle.HOLOGRAM_GIRL ||
            style == AvatarStyle.ANIME_GIRL ||
            style == AvatarStyle.REALISTIC_GIRL ||
            style == AvatarStyle.CYBER_QUEEN
        ) {
            val drawableId = when (style) {
                AvatarStyle.FLYING_ANGEL -> if (assistantState == AssistantState.SPEAKING) {
                    R.drawable.angel_emo_happy
                } else {
                    R.drawable.angel_flying_full
                }
                AvatarStyle.HOLOGRAM_GIRL -> R.drawable.img_hologram_avatar_1796816418078
                AvatarStyle.ANIME_GIRL -> R.drawable.img_anime_avatar_1796816417686
                AvatarStyle.REALISTIC_GIRL -> R.drawable.img_realistic_avatar_1796816419657
                AvatarStyle.CYBER_QUEEN -> R.drawable.img_cyber_queen_avatar_1796824571824
                else -> R.drawable.img_hologram_avatar_1796816418078
            }

            val portraitFraction = 0.72f
            BoxWithConstraints(
                modifier = Modifier
                    .size(avatarSize * portraitFraction)
                    .graphicsLayer {
                        val voiceScale = if (assistantState == AssistantState.SPEAKING) {
                            1f + smoothLevel * 0.035f
                        } else 1f
                        scaleX = breath * voiceScale
                        scaleY = breath * voiceScale
                        translationY = (breath - 1f) * 35f
                    }
                    .clip(CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = drawableId),
                    contentDescription = "${style.displayName} animated AI companion portrait",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                // Holographic scanline / reactive lip-sync glow & expression overlay
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Edge feather vignette
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Transparent,
                                Color(0xAA070913)
                            ),
                            center = center,
                            radius = size.minDimension / 2f
                        )
                    )

                    // Hologram & Cyber Queen scanlines / visor sweep
                    if (style == AvatarStyle.HOLOGRAM_GIRL || style == AvatarStyle.CYBER_QUEEN) {
                        val lineCount = if (style == AvatarStyle.CYBER_QUEEN) 12 else 18
                        val step = size.height / lineCount
                        val shift = (orbitPhase / 360f) * step
                        for (i in 0 until lineCount) {
                            val y = (i * step + shift) % size.height
                            drawLine(
                                color = HoloCyan.copy(alpha = 0.12f),
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1.5f
                            )
                        }
                        if (style == AvatarStyle.CYBER_QUEEN) {
                            val visorY = size.height * (0.35f + 0.05f * sin(speechWave))
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    listOf(Color.Transparent, HoloCyan.copy(alpha = 0.45f), RomanticRose.copy(alpha = 0.45f), Color.Transparent)
                                ),
                                start = Offset(size.width * 0.15f, visorY),
                                end = Offset(size.width * 0.85f, visorY),
                                strokeWidth = 2.5f,
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Subtle lip-sync / voice resonance wave near lower face & chest core
                    if (assistantState == AssistantState.SPEAKING || assistantState == AssistantState.LISTENING) {
                        val mouthCenter = Offset(size.width * 0.5f, size.height * 0.635f)
                        val mouthWidth = size.width * (0.09f + smoothLevel * 0.045f)
                        val mouthOpen = when (assistantState) {
                            AssistantState.SPEAKING ->
                                (2.5f + smoothLevel * 8f + (sin(speechWave * 2f) + 1f) * 2.5f)
                            else -> 2f
                        }
                        drawOval(
                            color = stateAccent.copy(alpha = 0.28f + smoothLevel * 0.35f),
                            topLeft = Offset(mouthCenter.x - mouthWidth, mouthCenter.y - mouthOpen),
                            size = Size(mouthWidth * 2f, mouthOpen * 2f)
                        )
                        // Harmonic chin/neck voice waveform
                        val wavePath = Path()
                        val w = size.width * 0.34f
                        val baseY = size.height * 0.85f
                        for (i in 0..24) {
                            val t = i / 24f
                            val x = size.width * 0.5f - w / 2f + t * w
                            val env = sin(t * PI.toFloat())
                            val amp = if (assistantState == AssistantState.SPEAKING) 4f + smoothLevel * 9f else 3f + smoothLevel * 6f
                            val y = baseY + sin(t * 4f * PI.toFloat() + speechWave) * amp * env
                            if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                        }
                        drawPath(
                            path = wavePath,
                            color = stateAccent.copy(alpha = 0.85f),
                            style = Stroke(width = 2.5f, cap = StrokeCap.Round)
                        )
                    }

                    // Thinking shimmer badge across forehead/aura
                    if (assistantState == AssistantState.THINKING) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(AmberThinking.copy(alpha = 0.25f), Color.Transparent),
                                center = Offset(size.width * 0.5f, size.height * 0.35f),
                                radius = size.width * 0.35f
                            )
                        )
                    }

                    // Suppress unused warning on blinkValue while keeping steady frame rhythm
                    if (blinkValue < 0f) {
                        drawCircle(Color.Transparent, radius = 1f)
                    }
                }
            }
        }
    }
}

@Composable
fun VoiceVisualizerBars(
    assistantState: AssistantState,
    audioLevel: Float,
    accentColor: Color,
    modifier: Modifier = Modifier,
    barCount: Int = 18
) {
    val infiniteTransition = rememberInfiniteTransition(label = "bars")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(720, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bars_phase"
    )
    val smoothLevel by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = tween(90),
        label = "bars_level"
    )

    Canvas(modifier = modifier.padding(horizontal = 8.dp)) {
        val spacing = size.width / barCount
        val barWidth = (spacing * 0.52f).coerceAtLeast(3f)
        val centerY = size.height / 2f

        for (i in 0 until barCount) {
            val norm = i.toFloat() / (barCount - 1).coerceAtLeast(1)
            val bell = sin(norm * PI.toFloat())
            val wave = (sin(phase + i * 0.55f) + 1f) / 2f
            val activity = when (assistantState) {
                AssistantState.SPEAKING -> 0.25f + (0.45f + smoothLevel * 0.55f) * wave
                AssistantState.LISTENING -> 0.18f + (0.35f + smoothLevel * 0.65f) * wave
                AssistantState.THINKING -> 0.15f + 0.35f * wave
                AssistantState.SLEEPING -> 0.06f
                AssistantState.IDLE -> 0.08f + 0.12f * wave
            }
            val barHeight = (size.height * activity * (0.4f + 0.6f * bell)).coerceAtLeast(4f)
            val x = i * spacing + (spacing - barWidth) / 2f
            drawLine(
                color = accentColor.copy(alpha = 0.45f + 0.55f * bell),
                start = Offset(x + barWidth / 2f, centerY - barHeight / 2f),
                end = Offset(x + barWidth / 2f, centerY + barHeight / 2f),
                strokeWidth = barWidth,
                cap = StrokeCap.Round
            )
        }
    }
}
