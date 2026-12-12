package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.UiSfxType
import com.example.ui.theme.GeminiBlue
import com.example.ui.theme.GeminiCyan
import com.example.ui.theme.GeminiViolet
import com.example.ui.theme.GlassFrostedDeep
import com.example.ui.theme.GlassFrostedMid
import com.example.ui.theme.GlassSpecularEdge
import com.example.ui.theme.GlassSpecularTop
import com.example.ui.theme.HoloCyan

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    accentColor: Color = GeminiBlue,
    shape: Shape = RoundedCornerShape(24.dp),
    elevated: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            GlassSpecularTop,
            accentColor.copy(alpha = if (elevated) 0.56f else 0.34f),
            GeminiViolet.copy(alpha = if (elevated) 0.35f else 0.18f),
            GlassSpecularEdge
        )
    )

    val sfx = LocalVisitronSfx.current
    val cardBaseColor = if (elevated) GlassFrostedMid else GlassFrostedDeep
    val baseModifier = modifier
        .clip(shape)
        .let {
            if (onClick != null) {
                it.clickable {
                    sfx(UiSfxType.TAP)
                    onClick()
                }
            } else it
        }

    Surface(
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(1.1.dp, borderBrush),
        shadowElevation = if (elevated) 10.dp else 4.dp,
        modifier = baseModifier
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (elevated) 0.14f else 0.09f),
                            cardBaseColor,
                            Color(0x90070D21)
                        )
                    )
                )
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = if (elevated) 0.18f else 0.11f),
                                GeminiViolet.copy(alpha = 0.04f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.12f, 0f),
                            radius = size.maxDimension * 0.72f
                        ),
                        radius = size.maxDimension * 0.72f,
                        center = Offset(size.width * 0.12f, 0f)
                    )
                    drawLine(
                        brush = Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.30f),
                                GeminiCyan.copy(alpha = 0.28f),
                                GeminiViolet.copy(alpha = 0.20f),
                                Color.Transparent
                            )
                        ),
                        start = Offset(size.width * 0.08f, 1.5f),
                        end = Offset(size.width * 0.92f, 1.5f),
                        strokeWidth = 2f
                    )
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content
            )
        }
    }
}

@Composable
fun GlassPill(
    modifier: Modifier = Modifier,
    accentColor: Color = GeminiBlue,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(50)
    val borderBrush = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = 0.48f),
            accentColor.copy(alpha = 0.45f),
            GeminiViolet.copy(alpha = 0.25f)
        )
    )
    val sfx = LocalVisitronSfx.current
    Surface(
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderBrush),
        modifier = modifier
            .clip(shape)
            .let {
                if (onClick != null) {
                    it.clickable {
                        sfx(UiSfxType.TAP)
                        onClick()
                    }
                } else it
            }
    ) {
        Box(
            modifier = Modifier.background(
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.14f),
                        accentColor.copy(alpha = 0.16f),
                        GlassFrostedDeep
                    )
                )
            ),
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}

@Composable
fun GlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = HoloCyan,
    size: Dp = 48.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val sfx = LocalVisitronSfx.current
    Surface(
        onClick = {
            sfx(UiSfxType.TAP)
            onClick()
        },
        shape = CircleShape,
        color = Color.Transparent,
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.50f),
                    accentColor.copy(alpha = 0.38f),
                    GeminiViolet.copy(alpha = 0.16f)
                )
            )
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(size)
    ) {
        Box(
            modifier = Modifier.background(
                Brush.radialGradient(
                    listOf(
                        Color.White.copy(alpha = 0.16f),
                        GlassFrostedMid
                    )
                )
            ),
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}

@Composable
fun GlassDockSurface(
    modifier: Modifier = Modifier,
    accentColor: Color = GeminiBlue,
    shape: Shape = RoundedCornerShape(28.dp),
    content: @Composable BoxScope.() -> Unit
) {
    Surface(
        shape = shape,
        color = Color.Transparent,
        shadowElevation = 14.dp,
        border = BorderStroke(
            1.1.dp,
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.44f),
                    accentColor.copy(alpha = 0.42f),
                    GeminiViolet.copy(alpha = 0.28f)
                )
            )
        ),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xAE17244B),
                            Color(0xCA0B1126)
                        )
                    )
                )
                .drawBehind {
                    drawLine(
                        brush = Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.34f),
                                GeminiCyan.copy(alpha = 0.34f),
                                GeminiViolet.copy(alpha = 0.28f),
                                Color.Transparent
                            )
                        ),
                        start = Offset(size.width * 0.1f, 1.5f),
                        end = Offset(size.width * 0.9f, 1.5f),
                        strokeWidth = 2f
                    )
                },
            content = content
        )
    }
}
