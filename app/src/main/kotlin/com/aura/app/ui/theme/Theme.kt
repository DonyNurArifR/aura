package com.aura.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Ink on paper, in both themes. Red is only for failure and deletion. */
private fun scheme(ink: Color, paper: Color, muted: Color, line: Color, fill: Color, sheet: Color, danger: Color, dark: Boolean) =
    (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = ink, onPrimary = paper,
        primaryContainer = fill, onPrimaryContainer = ink,
        secondary = ink, onSecondary = paper,
        secondaryContainer = fill, onSecondaryContainer = ink,
        background = paper, onBackground = ink,
        surface = paper, onSurface = ink,
        surfaceVariant = fill, onSurfaceVariant = muted,
        surfaceContainerLowest = paper, surfaceContainerLow = sheet, surfaceContainer = sheet,
        surfaceContainerHigh = sheet, surfaceContainerHighest = fill,
        outline = muted, outlineVariant = line,
        error = danger, onError = paper,
    )

private val Light = scheme(
    ink = Color(0xFF111111), paper = Color(0xFFFFFFFF), muted = Color(0xFF6B6B6B), line = Color(0xFFEBEBEB),
    fill = Color(0xFFF5F5F5), sheet = Color(0xFFFFFFFF), danger = Color(0xFFB42318), dark = false,
)

private val Dark = scheme(
    ink = Color(0xFFF2F2F2), paper = Color(0xFF0B0B0C), muted = Color(0xFF9A9A9A), line = Color(0xFF333336),
    fill = Color(0xFF1A1A1A), sheet = Color(0xFF1C1C1E), danger = Color(0xFFFF8A80), dark = true,
)

private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, spacing: Float = 0f) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = spacing.sp)

private val AuraType = Typography(
    displaySmall = style(30, 36, FontWeight.SemiBold, -0.8f),
    headlineMedium = style(28, 34, FontWeight.SemiBold, -0.6f),
    headlineSmall = style(24, 30, FontWeight.Medium, -0.3f),
    titleLarge = style(20, 28, FontWeight.SemiBold, -0.2f),
    titleMedium = style(17, 24, FontWeight.SemiBold),
    bodyLarge = style(15, 22),
    bodyMedium = style(15, 22),
    bodySmall = style(13, 18),
    labelLarge = style(15, 20, FontWeight.Medium),
    labelMedium = style(13, 18, FontWeight.Medium),
    labelSmall = style(12, 16),
)

@Composable
fun AuraTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = AuraType, content = content)
}
