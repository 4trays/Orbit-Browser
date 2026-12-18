package com.fourcollective.orbit

import androidx.compose.material3.MaterialTheme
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
    p(0xFF8B5CF6, 0xFF22D3EE, 0xFFF0ABFC),
    p(0xFFA78BFA, 0xFFF0ABFC, 0xFF60A5FA),
    p(0xFFFB923C, 0xFFFBBF24, 0xFFF43F5E),
    p(0xFF34D399, 0xFF22D3EE, 0xFFA78BFA),
    p(0xFFFDA4AF, 0xFFFCD34D, 0xFFC4B5FD),
    p(0xFF38BDF8, 0xFF2DD4BF, 0xFF818CF8),
    p(0xFFF97316, 0xFFEC4899, 0xFFFACC15),
    p(0xFFA3E635, 0xFF22D3EE, 0xFFE879F9),
    p(0xFFCBD5E1, 0xFF94A3B8, 0xFF7DD3FC),
    p(0xFFF43F5E, 0xFFFB7185, 0xFFFDBA74),
    p(0xFF4ADE80, 0xFFA3E635, 0xFF2DD4BF),
    p(0xFFC4B5FD, 0xFFF9A8D4, 0xFF93C5FD),
    p(0xFFFACC15, 0xFFFB923C, 0xFFFDE68A),
    p(0xFF2DD4BF, 0xFF5EEAD4, 0xFF38BDF8),
    p(0xFFE879F9, 0xFFC084FC, 0xFFF472B6),
    p(0xFFEF4444, 0xFFF97316, 0xFFFCA5A5)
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
        primaryContainer = tone(0.35f), onPrimaryContainer = Color.White,
        background = tone(0.04f), surface = tone(0.06f), onBackground = Color(0xFFE8E8EE), onSurface = Color(0xFFE8E8EE),
        surfaceVariant = tone(0.14f), onSurfaceVariant = lerp(Color(0xFFC8C8D0), primary, 0.25f),
        surfaceContainer = tone(0.09f), surfaceContainerHigh = tone(0.12f), surfaceContainerHighest = tone(0.16f),
        outline = lerp(Color(0xFF8E8E98), primary, 0.3f)
    )
}

@Composable
fun OrbitTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme(palettes[ThemeState.index.coerceIn(palettes.indices)]), content = content)
}
