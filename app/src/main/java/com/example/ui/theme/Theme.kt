package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFFF9800),
    onPrimary = Color(0xFF121212),
    primaryContainer = Color(0xFF3A2400),
    onPrimaryContainer = Color(0xFFFFD180),
    secondary = Color(0xFFD0D4DC),
    onSecondary = Color(0xFF121318),
    tertiary = Color(0xFF00E676),
    background = Color(0xFF07080B),
    onBackground = Color(0xFFECEFF4),
    surface = Color(0xFF0E1015),
    onSurface = Color(0xFFECEFF4),
    surfaceVariant = Color(0xFF161922),
    onSurfaceVariant = Color(0xFFA7AFBE),
    outline = Color(0xFF343946)
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography,
        content = content
    )
}
