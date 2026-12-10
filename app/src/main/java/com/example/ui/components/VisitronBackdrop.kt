package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.model.AvatarStyle
import com.example.model.BackdropTheme
import com.example.ui.theme.GeminiBlue
import com.example.ui.theme.GeminiCyan
import com.example.ui.theme.GeminiIndigo
import com.example.ui.theme.GeminiMint
import com.example.ui.theme.GeminiViolet
import com.example.ui.theme.RomanticRose
import com.example.ui.theme.StarlightGold
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private data class GlassBokehOrb(
    val xFrac: Float,
    val yFrac: Float,
    val radiusFrac: Float,
    val phase: Float,
    val useSecondary: Boolean
)

private data class NeuralNode(
    val xFrac: Float,
    val yFrac: Float,
    val phase: Float,
    val speed: Float
)

@Composable
fun VisitronBackdrop(
    backdropTheme: BackdropTheme,
    avatarStyle: AvatarStyle,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "backdrop_drift")
    val drift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(18000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "drift"
    )

    val topAnimated by animateColorAsState(backdropTheme.topColor, tween(450), label = "top_bg")
    val midAnimated by animateColorAsState(backdropTheme.midColor, tween(450), label = "mid_bg")
    val bottomAnimated by animateColorAsState(backdropTheme.bottomColor, tween(450), label = "bot_bg")

    val bokehOrbs = remember {
        listOf(
            GlassBokehOrb(0.18f, 0.16f, 0.42f, 0.2f, false),
            GlassBokehOrb(0.84f, 0.34f, 0.38f, 1.7f, true),
            GlassBokehOrb(0.24f, 0.78f, 0.46f, 3.1f, true),
            GlassBokehOrb(0.76f, 0.84f, 0.34f, 4.5f, false)
        )
    }

    val neuralNodes = remember {
        List(16) { idx ->
            NeuralNode(
                xFrac = ((idx * 37 + 13) % 88 + 6) / 100f,
                yFrac = ((idx * 59 + 19) % 86 + 7) / 100f,
                phase = idx * 0.55f,
                speed = 0.03f + (idx % 3) * 0.015f
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(topAnimated, midAnimated, bottomAnimated)
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // 1. Base drifting frosted bokeh orbs so glass cards refract rich spectrum glow
            bokehOrbs.forEachIndexed { idx, orb ->
                val center = Offset(
                    x = size.width * (orb.xFrac + 0.08f * cos(drift + orb.phase)),
                    y = size.height * (orb.yFrac + 0.06f * sin(drift * 0.8f + orb.phase))
                )
                val r = size.minDimension * orb.radiusFrac
                val glowColor = when (backdropTheme) {
                    BackdropTheme.GEMINI_AURORA -> if (orb.useSecondary) GeminiCyan else GeminiBlue
                    BackdropTheme.PRISM_WAVE -> if (orb.useSecondary) GeminiViolet else GeminiBlue
                    BackdropTheme.NEURAL_STARFIELD -> if (orb.useSecondary) GeminiCyan else GeminiIndigo
                    BackdropTheme.NEBULA_DRIFT -> if (orb.useSecondary) RomanticRose else GeminiViolet
                    else -> if (orb.useSecondary) avatarStyle.secondaryGlow else avatarStyle.primaryGlow
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowColor.copy(alpha = 0.26f),
                            glowColor.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = r
                    ),
                    radius = r,
                    center = center
                )
                if (idx % 2 == 0) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.05f),
                        radius = r * 0.45f,
                        center = center,
                        style = Stroke(width = 1.5f)
                    )
                }
            }

            // 2. Signature per-theme background animations
            when (backdropTheme) {
                BackdropTheme.GEMINI_AURORA -> drawGeminiAuroraCurtains(drift)
                BackdropTheme.PRISM_WAVE -> drawPrismWaveRibbons(drift)
                BackdropTheme.NEURAL_STARFIELD -> drawNeuralStarfield(drift, neuralNodes)
                BackdropTheme.NEBULA_DRIFT -> drawNebulaDriftClouds(drift)
                BackdropTheme.CYBER_VOID -> drawCyberMatrixGrid(drift, avatarStyle.primaryGlow)
                else -> Unit
            }

            // 3. Soft luminous stardust particles
            for (i in 0 until 24) {
                val px = size.width * (((i * 47 + 19) % 100) / 100f)
                val py = size.height * (((i * 73 + 11) % 100) / 100f)
                val twinkle = 0.14f + 0.40f * ((sin(drift * 2f + i * 0.9f) + 1f) / 2f)
                val starColor = when (i % 4) {
                    0 -> Color.White
                    1 -> GeminiCyan
                    2 -> StarlightGold
                    else -> RomanticRose
                }
                drawCircle(
                    color = starColor.copy(alpha = twinkle),
                    radius = if (i % 4 == 0) 2.6f else 1.5f,
                    center = Offset(px, py)
                )
            }
        }
        content()
    }
}

private fun DrawScope.drawGeminiAuroraCurtains(drift: Float) {
    val ribbonSpecs = listOf(
        Triple(0.26f, GeminiBlue, 0.26f),
        Triple(0.42f, GeminiCyan, 0.20f),
        Triple(0.58f, GeminiViolet, 0.22f)
    )
    ribbonSpecs.forEachIndexed { index, (yRatio, tint, alpha) ->
        val path = Path()
        val steps = 32
        val baseY = size.height * yRatio
        val amp = size.height * 0.065f
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val x = t * size.width
            val y = baseY +
                sin(t * 2.5f * PI.toFloat() + drift + index * 1.1f) * amp +
                cos(t * 1.3f * PI.toFloat() - drift * 0.7f) * (amp * 0.5f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            brush = Brush.horizontalGradient(
                listOf(Color.Transparent, tint.copy(alpha = alpha), GeminiMint.copy(alpha = alpha * 0.8f), Color.Transparent)
            ),
            style = Stroke(width = size.minDimension * 0.12f, cap = StrokeCap.Round)
        )
        drawPath(
            path = path,
            color = Color.White.copy(alpha = alpha * 0.35f),
            style = Stroke(width = 3f, cap = StrokeCap.Round)
        )
    }
}

private fun DrawScope.drawPrismWaveRibbons(drift: Float) {
    val bands = 4
    for (b in 0 until bands) {
        val shift = sin(drift + b * 1.25f) * size.height * 0.10f
        val startY = size.height * (0.15f + b * 0.19f) + shift
        val endY = size.height * (0.34f + b * 0.17f) - shift * 0.8f
        val path = Path().apply {
            moveTo(-size.width * 0.1f, startY)
            cubicTo(
                size.width * 0.32f, startY - size.height * 0.12f,
                size.width * 0.68f, endY + size.height * 0.12f,
                size.width * 1.1f, endY
            )
        }
        drawPath(
            path = path,
            brush = Brush.linearGradient(
                colors = listOf(
                    GeminiBlue.copy(alpha = 0.24f),
                    GeminiCyan.copy(alpha = 0.28f),
                    GeminiViolet.copy(alpha = 0.26f),
                    RomanticRose.copy(alpha = 0.20f)
                )
            ),
            style = Stroke(width = size.minDimension * 0.085f, cap = StrokeCap.Round)
        )
    }
    // Concentric prism optical halos
    val haloCenter = Offset(size.width * (0.5f + 0.08f * cos(drift)), size.height * 0.38f)
    for (ring in 1..3) {
        drawCircle(
            brush = Brush.sweepGradient(
                listOf(GeminiBlue.copy(alpha = 0.18f), GeminiViolet.copy(alpha = 0.16f), GeminiCyan.copy(alpha = 0.18f), GeminiBlue.copy(alpha = 0.18f)),
                center = haloCenter
            ),
            radius = size.minDimension * (0.22f + ring * 0.12f),
            center = haloCenter,
            style = Stroke(width = 2.2f)
        )
    }
}

private fun DrawScope.drawNeuralStarfield(drift: Float, nodes: List<NeuralNode>) {
    val positions = nodes.map { node ->
        Offset(
            x = size.width * (node.xFrac + node.speed * cos(drift + node.phase)),
            y = size.height * (node.yFrac + node.speed * sin(drift * 0.9f + node.phase))
        )
    }
    val linkThreshold = size.minDimension * 0.42f
    for (i in positions.indices) {
        for (j in i + 1 until positions.size) {
            val a = positions[i]
            val b = positions[j]
            val d = hypot(a.x - b.x, a.y - b.y)
            if (d < linkThreshold) {
                val strength = (1f - d / linkThreshold) * 0.34f
                drawLine(
                    brush = Brush.linearGradient(
                        listOf(GeminiBlue.copy(alpha = strength), GeminiCyan.copy(alpha = strength)),
                        start = a,
                        end = b
                    ),
                    start = a,
                    end = b,
                    strokeWidth = 2f
                )
            }
        }
    }
    positions.forEachIndexed { idx, pt ->
        val pulse = 0.45f + 0.55f * ((sin(drift * 2f + idx * 0.7f) + 1f) / 2f)
        val dotColor = if (idx % 2 == 0) GeminiCyan else GeminiIndigo
        drawCircle(
            color = dotColor.copy(alpha = 0.22f * pulse),
            radius = 12f,
            center = pt
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.65f * pulse),
            radius = 3.5f,
            center = pt
        )
    }
}

private fun DrawScope.drawNebulaDriftClouds(drift: Float) {
    val cloudSpecs = listOf(
        Triple(0.30f, 0.28f, GeminiViolet),
        Triple(0.70f, 0.45f, GeminiBlue),
        Triple(0.45f, 0.68f, RomanticRose),
        Triple(0.55f, 0.24f, GeminiCyan)
    )
    cloudSpecs.forEachIndexed { idx, (xf, yf, col) ->
        val cx = size.width * (xf + 0.12f * sin(drift + idx * 1.4f))
        val cy = size.height * (yf + 0.08f * cos(drift * 0.85f + idx * 1.1f))
        val radius = size.minDimension * (0.48f + 0.06f * sin(drift + idx))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    col.copy(alpha = 0.25f),
                    GeminiIndigo.copy(alpha = 0.10f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = radius
            ),
            radius = radius,
            center = Offset(cx, cy)
        )
    }
}

private fun DrawScope.drawCyberMatrixGrid(drift: Float, primaryGlow: Color) {
    val cols = 10
    val stepX = size.width / cols
    for (i in 0..cols) {
        drawLine(
            color = primaryGlow.copy(alpha = 0.08f),
            start = Offset(i * stepX, 0f),
            end = Offset(i * stepX, size.height),
            strokeWidth = 1f
        )
    }
    val scanY = size.height * ((sin(drift) + 1f) / 2f)
    drawLine(
        brush = Brush.horizontalGradient(
            listOf(Color.Transparent, GeminiCyan.copy(alpha = 0.26f), Color.Transparent)
        ),
        start = Offset(0f, scanY),
        end = Offset(size.width, scanY),
        strokeWidth = 3f
    )
}
