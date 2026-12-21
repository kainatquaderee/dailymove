package dev.dailymove.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object DMPalette {
    val Accent = Color(0xFF0066DC)
    val AccentDim = Color(0xFF0A4E9E)
    val Background = Color(0xFF0A0A12)
    val Surface = Color(0xFF12121C)
    val SurfaceHigh = Color(0xFF1C1C28)
    val Text = Color(0xFFF2F2F5)
    val Muted = Color(0xFF9A9AA8)
}

private val DarkScheme = darkColorScheme(
    primary = DMPalette.Accent,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = DMPalette.AccentDim,
    onPrimaryContainer = Color(0xFFD6E6FF),
    secondary = DMPalette.Accent,
    background = DMPalette.Background,
    onBackground = DMPalette.Text,
    surface = DMPalette.Surface,
    onSurface = DMPalette.Text,
    surfaceVariant = DMPalette.SurfaceHigh,
    onSurfaceVariant = DMPalette.Muted,
)

private val AppTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    ),
)

@Composable
fun DailymoveTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkScheme,
        typography = AppTypography,
        content = content,
    )
}
