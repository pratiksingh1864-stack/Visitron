package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorContainerGemini = androidx.compose.ui.graphics.Color(0xFF142754)
private val ColorContainerRose = androidx.compose.ui.graphics.Color(0xFF451A38)

private val VisitronDarkColorScheme = darkColorScheme(
    primary = GeminiBlue,
    onPrimary = VoidObsidian,
    primaryContainer = ColorContainerGemini,
    onPrimaryContainer = HoloCyanSoft,
    secondary = RomanticRose,
    onSecondary = VoidObsidian,
    secondaryContainer = ColorContainerRose,
    onSecondaryContainer = RoseGlowSoft,
    tertiary = GeminiViolet,
    onTertiary = StarlightWhite,
    background = VoidObsidian,
    onBackground = StarlightWhite,
    surface = DeepNebula,
    onSurface = StarlightWhite,
    surfaceVariant = GlassSurface,
    onSurfaceVariant = MistSilver,
    surfaceContainerHigh = GlassSurfaceElevated,
    outline = GlassBorder,
    error = CoralAlert,
    onError = VoidObsidian
)

val VisitronShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun VisitronTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = VisitronDarkColorScheme,
        typography = Typography,
        shapes = VisitronShapes,
        content = content
    )
}
