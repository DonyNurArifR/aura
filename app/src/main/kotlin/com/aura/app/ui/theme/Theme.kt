package com.aura.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Dark = darkColorScheme(
    primary = Color(0xFF62E3C2), onPrimary = Color(0xFF00382C),
    primaryContainer = Color(0xFF10423A), onPrimaryContainer = Color(0xFFB8F5E5),
    secondaryContainer = Color(0xFF1F2A33), onSecondaryContainer = Color(0xFFD7E3EC),
    background = Color(0xFF0B0F14), onBackground = Color(0xFFE6EBF0),
    surface = Color(0xFF0B0F14), onSurface = Color(0xFFE6EBF0),
    surfaceVariant = Color(0xFF1A222B), onSurfaceVariant = Color(0xFF9AA8B5),
    surfaceContainerLow = Color(0xFF10161D), surfaceContainer = Color(0xFF131A22),
    surfaceContainerHigh = Color(0xFF1A222B), surfaceContainerHighest = Color(0xFF222C36),
    outline = Color(0xFF3A4653), outlineVariant = Color(0xFF242E38),
    error = Color(0xFFFF8A80), onError = Color(0xFF4A0705),
)

private val Light = lightColorScheme(
    primary = Color(0xFF0B6E5B), onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEFE5), onPrimaryContainer = Color(0xFF05392F),
    secondaryContainer = Color(0xFFE6ECEF), onSecondaryContainer = Color(0xFF17232C),
    background = Color(0xFFF8F7F3), onBackground = Color(0xFF12181E),
    surface = Color(0xFFF8F7F3), onSurface = Color(0xFF12181E),
    surfaceVariant = Color(0xFFEBE9E3), onSurfaceVariant = Color(0xFF52606B),
    surfaceContainerLow = Color(0xFFFFFFFF), surfaceContainer = Color(0xFFF1EFE9),
    surfaceContainerHigh = Color(0xFFEBE9E3), surfaceContainerHighest = Color(0xFFE4E1DA),
    outline = Color(0xFFA9B1B8), outlineVariant = Color(0xFFDCD9D1),
    error = Color(0xFFB3261E),
)

/** Status colours that Material's scheme has no slot for. */
data class StatusColors(val success: Color, val warning: Color)

val LocalStatusColors = staticCompositionLocalOf { StatusColors(Color(0xFF62E3C2), Color(0xFFF2B661)) }

object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
}

private val AuraType = Typography().let {
    it.copy(
        headlineMedium = it.headlineMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
        titleLarge = it.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = it.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp),
    )
}

private val AuraShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun AuraTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val status = if (dark) StatusColors(Color(0xFF62E3C2), Color(0xFFF2B661))
    else StatusColors(Color(0xFF0B6E5B), Color(0xFF8A5300))
    CompositionLocalProvider(LocalStatusColors provides status) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = AuraType, shapes = AuraShapes, content = content)
    }
}
