package com.fourcollective.orbit

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

class Palette(val primary: Color, val secondary: Color, val tertiary: Color)

private fun p(a: Long, b: Long, c: Long) = Palette(Color(a), Color(b), Color(c))

val palettes = listOf(
    p(0xFFCCE5FF, 0xFFE0D0F5, 0xFF4A82A8),
    p(0xFFDCE6F0, 0xFFC8D8E8, 0xFF7A8A96),
    p(0xFFCCE5FF, 0xFFCCD4FF, 0xFF3A82B0),
    p(0xFF99F2DE, 0xFFADD8FF, 0xFF138A78),
    p(0xFFB0F0F5, 0xFFCCD8FF, 0xFF3A8888),
    p(0xFFD8E8EC, 0xFFC0DCDC, 0xFF70888A),
    p(0xFF90F0FA, 0xFFA8DCFF, 0xFF008888),
    p(0xFFC0F0A8, 0xFF88E4EC, 0xFF5A8848),
    p(0xFFD8EEB0, 0xFFB0E0DC, 0xFF6A8848),
    p(0xFFE0E8D4, 0xFFD0DAB8, 0xFF7A8870),
    p(0xFFC8EE98, 0xFFA8E4C0, 0xFF5A8838),
    p(0xFFFFDDB8, 0xFFC0E490, 0xFFA87020),
    p(0xFFFFDDB8, 0xFFC8E0B0, 0xFF9A7028),
    p(0xFFF4E0C8, 0xFFECD4B0, 0xFF8A7A60),
    p(0xFFFFDDB8, 0xFFE0DC90, 0xFF9A6818),
    p(0xFFFFD8DC, 0xFFFFCC88, 0xFFB06060)
)

object ThemeState {
    var index by mutableStateOf(0)
}

private fun scheme(palette: Palette) = palette.run {
    fun tone(amount: Float) = lerp(Color(0xFF0B0B10), primary, amount)
    darkColorScheme(
        primary = primary, onPrimary = Color(0xFF10131A),
        secondary = secondary, onSecondary = Color(0xFF10131A),
        tertiary = tertiary, onTertiary = Color(0xFF10131A),
        secondaryContainer = primary.copy(alpha = 0.18f), onSecondaryContainer = Color.White,
        primaryContainer = tone(0.3f), onPrimaryContainer = Color.White,
        background = tone(0.035f), surface = tone(0.05f), onBackground = Color(0xFFE8E8EE), onSurface = Color(0xFFE8E8EE),
        surfaceVariant = tone(0.1f), onSurfaceVariant = lerp(Color(0xFFC8C8D0), primary, 0.25f),
        surfaceContainer = tone(0.11f).copy(alpha = 0.94f), surfaceContainerHigh = tone(0.13f).copy(alpha = 0.92f), surfaceContainerHighest = Color.White.copy(alpha = 0.09f),
        outline = lerp(Color(0xFF8E8E98), primary, 0.3f)
    )
}

@Composable
fun OrbitTheme(content: @Composable () -> Unit) {
    val colors = scheme(palettes[ThemeState.index.coerceIn(palettes.indices)])
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalContentColor provides colors.onSurface, content = content)
    }
}
