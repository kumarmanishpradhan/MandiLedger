package com.example.mandiledger.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF375F36),
    onPrimary = Color.White,
    secondary = Color(0xFF8A4F24),
    background = Color(0xFFFFFBF4),
    surface = Color(0xFFFFFBF4),
    surfaceVariant = Color(0xFFE9E6DC)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB4D7A8),
    secondary = Color(0xFFFFB77D)
)

@Composable
fun MandiLedgerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography,
        content = content
    )
}
