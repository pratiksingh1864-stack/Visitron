package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.AssistantState
import com.example.ui.theme.GlassFrostedDeep
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.RomanticRose
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.StarlightWhite
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private data class TrailSparkle(
    val xFrac: Float,
    val yFrac: Float,
    val radius: Float,
    val color: Color,
    val birthMs: Long
)

/**
 * Full-screen free-roaming chibi anime angel overlay.
 * - Flies across the entire screen along unfixed random cubic-Bezier curves
 * - Flaps glowing wings smoothly and leaves a stardust trail
 * - Syncs lips dynamically to active spoken words & audio RMS
 * - Shifts facial expressions mid-speech across 20 expressive angel emotions
 */
@Composable
fun FlyingAngelOverlay(
    assistantState: AssistantState,
    audioLevel: Float,
    spokenText: String,
    liveTranscript: String,
    modifier: Modifier = Modifier,
    angelSize: Dp = 122.dp
) {
    val density = LocalDensity.current
    val angelPx = with(density) { angelSize.toPx() }

    // Random flight waypoint state (fractions of safe full-screen bounds)
    var posX by remember { mutableFloatStateOf(0.50f) }
    var posY by remember { mutableFloatStateOf(0.24f) }
    var facingSign by remember { mutableFloatStateOf(1f) }
    var bankTiltDeg by remember { mutableFloatStateOf(0f) }
    var isSwooping by remember { mutableStateOf(false) }

    // Ambient mood tick + playful tap reaction
    var moodTick by remember { mutableIntStateOf(0) }
    var tapReactionEmotion by remember { mutableStateOf<AngelEmotion?>(null) }
    var boostSpeedCounter by remember { mutableIntStateOf(0) }

    val trail = remember { mutableStateListOf<TrailSparkle>() }

    LaunchedEffect(Unit) {
        while (true) {
            delay(2600L)
            moodTick++
        }
    }

    LaunchedEffect(tapReactionEmotion) {
        if (tapReactionEmotion != null) {
            delay(1700L)
            tapReactionEmotion = null
        }
    }

    // Random unfixed Bezier flight loop across the entire screen
    LaunchedEffect(boostSpeedCounter) {
        var curX = posX
        var curY = posY
        while (true) {
            // Choose a genuinely random waypoint far enough from current location
            var targetX: Float
            var targetY: Float
            var attempts = 0
            do {
                targetX = Random.nextFloat() * 0.78f + 0.11f
                targetY = Random.nextFloat() * 0.66f + 0.10f
                attempts++
            } while (attempts < 8 && (kotlin.math.abs(targetX - curX) + kotlin.math.abs(targetY - curY) < 0.28f))

            // Random organic Bezier control points (never repeats a fixed loop)
            val ctrl1X = (curX + (Random.nextFloat() - 0.5f) * 0.55f).coerceIn(0.06f, 0.94f)
            val ctrl1Y = (curY + (Random.nextFloat() - 0.5f) * 0.45f).coerceIn(0.08f, 0.78f)
            val ctrl2X = (targetX + (Random.nextFloat() - 0.5f) * 0.55f).coerceIn(0.06f, 0.94f)
            val ctrl2Y = (targetY + (Random.nextFloat() - 0.5f) * 0.45f).coerceIn(0.08f, 0.78f)

            val durationMs = when (assistantState) {
                AssistantState.SPEAKING -> Random.nextLong(2100L, 3400L)
                AssistantState.SLEEPING -> Random.nextLong(3800L, 5200L)
                else -> Random.nextLong(1600L, 2900L)
            }

            isSwooping = true
            val startMs = withFrameMillis { it }
            var lastSparkleMs = startMs

            while (true) {
                val frameMs = withFrameMillis { it }
                val rawT = ((frameMs - startMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                // Smooth ease-in-out S-curve
                val t = rawT * rawT * (3f - 2f * rawT)
                val u = 1f - t

                val nx = (u * u * u * curX) +
                    (3f * u * u * t * ctrl1X) +
                    (3f * u * t * t * ctrl2X) +
                    (t * t * t * targetX)
                val ny = (u * u * u * curY) +
                    (3f * u * u * t * ctrl1Y) +
                    (3f * u * t * t * ctrl2Y) +
                    (t * t * t * targetY)

                val dx = nx - posX
                if (kotlin.math.abs(dx) > 0.0005f) {
                    facingSign = if (dx >= 0f) 1f else -1f
                    bankTiltDeg = (dx * 420f).coerceIn(-16f, 16f)
                }

                posX = nx
                posY = ny

                if (frameMs - lastSparkleMs >= 75L) {
                    lastSparkleMs = frameMs
                    val sparkColor = when (trail.size % 3) {
                        0 -> StarlightGold
                        1 -> RomanticRose
                        else -> HoloCyan
                    }
                    trail.add(
                        TrailSparkle(
                            xFrac = nx,
                            yFrac = ny,
                            radius = 2.5f + Random.nextFloat() * 3.5f,
                            color = sparkColor,
                            birthMs = frameMs
                        )
                    )
                    trail.removeAll { frameMs - it.birthMs > 1200L }
                }

                if (rawT >= 1f) break
            }

            curX = posX
            curY = posY
            isSwooping = false
            bankTiltDeg *= 0.25f

            val hoverPauseMs = if (assistantState == AssistantState.SPEAKING) {
                Random.nextLong(450L, 1100L)
            } else {
                Random.nextLong(220L, 750L)
            }
            delay(hoverPauseMs)
        }
    }

    val infinite = rememberInfiniteTransition(label = "flying_angel_anim")
    val wingFlap by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(if (isSwooping) 460 else 820, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wing_flap"
    )
    val hoverBob by infinite.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hover_bob"
    )
    val syllablePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(290, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "syllable_phase"
    )

    val resolvedEmotion = tapReactionEmotion ?: AngelEmotionEngine.resolveEmotion(
        assistantState = assistantState,
        spokenText = spokenText,
        liveTranscript = liveTranscript,
        idleCycleIndex = moodTick
    )

    // When gliding silently in IDLE and FLYING mood is active, show full-body flying angel;
    // when speaking or reacting emotionally, show crystal-clear expressive emotion portrait with wings!
    val activeEmotion = if (assistantState == AssistantState.SPEAKING && resolvedEmotion == AngelEmotion.FLYING) {
        AngelEmotion.HAPPY
    } else {
        resolvedEmotion
    }

    val activeWord = remember(spokenText) {
        spokenText.trim().split(Regex("\\s+")).lastOrNull().orEmpty()
    }
    val lipFrame = AngelEmotionEngine.computeLipSync(
        isSpeaking = assistantState == AssistantState.SPEAKING,
        activeWord = activeWord,
        audioLevel = audioLevel,
        syllablePhase = syllablePhase
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        // Glowing Angel Wing Dust Trail Canvas (non-blocking visual layer)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val nowMs = System.currentTimeMillis()
            trail.forEach { spark ->
                val age = ((nowMs - spark.birthMs).coerceAtLeast(0L) / 1200f).coerceIn(0f, 1f)
                val alpha = (1f - age) * 0.72f
                drawCircle(
                    color = spark.color.copy(alpha = alpha),
                    radius = spark.radius * (1f - age * 0.45f),
                    center = Offset(
                        x = spark.xFrac * size.width,
                        y = spark.yFrac * size.height
                    )
                )
            }
        }

        val centerX = (posX * widthPx).coerceIn(angelPx * 0.48f, (widthPx - angelPx * 0.48f).coerceAtLeast(angelPx * 0.48f))
        val centerY = (posY * heightPx).coerceIn(angelPx * 0.55f, (heightPx - angelPx * 0.65f).coerceAtLeast(angelPx * 0.55f))

        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = (centerX - angelPx / 2f).roundToInt(),
                        y = (centerY - angelPx / 2f + hoverBob).roundToInt()
                    )
                }
                .size(angelSize + 28.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    tapReactionEmotion = listOf(
                        AngelEmotion.LOVE_HEART,
                        AngelEmotion.SURPRISED,
                        AngelEmotion.TEASING,
                        AngelEmotion.EXCITED
                    ).random()
                    boostSpeedCounter++
                }
                .testTag("fullscreen_flying_angel"),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Emotion Tag Pill floating above angel's golden halo during conversation
                if (assistantState != AssistantState.IDLE || tapReactionEmotion != null) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = GlassFrostedDeep.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, activeEmotion.auraColor.copy(alpha = 0.75f)),
                        modifier = Modifier.padding(bottom = 2.dp)
                    ) {
                        Text(
                            text = activeEmotion.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = StarlightWhite,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(angelSize)
                        .graphicsLayer {
                            rotationZ = bankTiltDeg
                            val bounce = if (assistantState == AssistantState.SPEAKING) {
                                1f + lipFrame.openness * 0.045f
                            } else 1f
                            scaleX = bounce
                            scaleY = bounce
                        },
                    contentAlignment = Alignment.Center
                ) {
                    // Animated translucent feathered wings + golden aura behind the angel sprite
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val flapRatio = 0.74f + 0.26f * sin(wingFlap)
                        val wingW = size.width * 0.48f * flapRatio
                        val wingH = size.height * 0.34f

                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    activeEmotion.auraColor.copy(alpha = 0.42f + lipFrame.openness * 0.2f),
                                    StarlightGold.copy(alpha = 0.16f),
                                    Color.Transparent
                                ),
                                center = c,
                                radius = size.minDimension * 0.56f
                            ),
                            radius = size.minDimension * 0.56f,
                            center = c
                        )

                        listOf(-1f, 1f).forEach { dir ->
                            val wingPath = Path().apply {
                                moveTo(c.x + dir * size.width * 0.14f, c.y)
                                cubicTo(
                                    c.x + dir * (size.width * 0.24f + wingW * 0.6f), c.y - wingH * 1.1f,
                                    c.x + dir * (size.width * 0.28f + wingW), c.y - wingH * 0.2f,
                                    c.x + dir * (size.width * 0.18f + wingW * 0.65f), c.y + wingH * 0.55f
                                )
                                close()
                            }
                            drawPath(
                                path = wingPath,
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.68f),
                                        activeEmotion.auraColor.copy(alpha = 0.32f)
                                    ),
                                    start = c,
                                    end = Offset(c.x + dir * size.width * 0.5f, c.y - wingH)
                                )
                            )
                            drawPath(
                                path = wingPath,
                                color = StarlightGold.copy(alpha = 0.65f),
                                style = Stroke(width = 1.6f, cap = StrokeCap.Round)
                            )
                        }
                    }

                    // Frosted Glass Angel Medallion + Live Emotion Expression Crossfade
                    val coreFraction = 0.74f
                    Surface(
                        shape = CircleShape,
                        color = Color.Transparent,
                        border = BorderStroke(
                            1.5.dp,
                            Brush.linearGradient(
                                listOf(
                                    StarlightGold,
                                    Color.White.copy(alpha = 0.85f),
                                    activeEmotion.auraColor
                                )
                            )
                        ),
                        shadowElevation = 10.dp,
                        modifier = Modifier
                            .size(angelSize * coreFraction)
                            .clip(CircleShape)
                            .graphicsLayer {
                                if (activeEmotion.isFullBody) {
                                    scaleX = facingSign
                                }
                            }
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AnimatedContent(
                                targetState = activeEmotion,
                                transitionSpec = {
                                    fadeIn(tween(240)) togetherWith fadeOut(tween(240))
                                },
                                label = "angel_emotion_crossfade"
                            ) { emo ->
                                Image(
                                    painter = painterResource(id = emo.drawableRes),
                                    contentDescription = "Flying Angel Visitron feeling ${emo.label}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            // Word-synced lip-sync animation + luminous speaking aura + vignette feather
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                // Gentle edge glass sheen
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.Transparent,
                                            activeEmotion.auraColor.copy(alpha = 0.26f)
                                        ),
                                        center = center,
                                        radius = size.minDimension / 2f
                                    )
                                )

                                if (assistantState == AssistantState.SPEAKING) {
                                    // Mouth coordinates tuned to full-body vs portrait framing
                                    val mouthCenter = if (activeEmotion.isFullBody) {
                                        Offset(size.width * 0.605f, size.height * 0.27f)
                                    } else {
                                        Offset(size.width * 0.515f, size.height * 0.43f)
                                    }

                                    val maxMouthW = size.width * 0.092f * lipFrame.widthFactor
                                    val mouthH = size.height * (0.014f + 0.046f * lipFrame.openness)

                                    // Delicate rosy inner mouth opening synced to phonemes
                                    drawOval(
                                        color = Color(0xCC6B1228),
                                        topLeft = Offset(mouthCenter.x - maxMouthW, mouthCenter.y - mouthH),
                                        size = Size(maxMouthW * 2f, mouthH * 2f)
                                    )
                                    // Soft upper/lower petal lip highlight
                                    drawOval(
                                        color = RomanticRose.copy(alpha = 0.62f),
                                        topLeft = Offset(mouthCenter.x - maxMouthW * 1.06f, mouthCenter.y - mouthH * 1.08f),
                                        size = Size(maxMouthW * 2.12f, mouthH * 2.16f),
                                        style = Stroke(width = 1.8f)
                                    )
                                    // Warm cheek glow pulse while speaking
                                    drawCircle(
                                        color = RomanticRose.copy(alpha = 0.14f * lipFrame.openness),
                                        radius = size.width * 0.07f,
                                        center = Offset(mouthCenter.x - size.width * 0.14f, mouthCenter.y - size.height * 0.03f)
                                    )
                                    drawCircle(
                                        color = RomanticRose.copy(alpha = 0.14f * lipFrame.openness),
                                        radius = size.width * 0.07f,
                                        center = Offset(mouthCenter.x + size.width * 0.14f, mouthCenter.y - size.height * 0.03f)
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
