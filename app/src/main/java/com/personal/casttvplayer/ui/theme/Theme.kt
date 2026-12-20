package com.personal.casttvplayer.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

object TvPalette {
    val Background = Color(0xFF0D0F14)
    val Surface = Color(0xFF171B24)
    val SurfaceFocused = Color(0xFF232936)
    val Accent = Color(0xFFFF7043)
    val TextPrimary = Color(0xFFF3F5F8)
    val TextSecondary = Color(0xFF9AA4B2)
    val OsdScrim = Color(0xCC0A0C10)
    val Error = Color(0xFFEF5350)
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun CastTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = TvPalette.Accent,
            onPrimary = Color.Black,
            background = TvPalette.Background,
            onBackground = TvPalette.TextPrimary,
            surface = TvPalette.Surface,
            onSurface = TvPalette.TextPrimary,
            surfaceVariant = TvPalette.SurfaceFocused,
            onSurfaceVariant = TvPalette.TextSecondary,
            error = TvPalette.Error
        ),
        content = content
    )
}
