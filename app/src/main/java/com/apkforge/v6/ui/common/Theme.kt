package com.apkforge.v6.ui.common

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary          = Color(0xFFBB86FC),
    onPrimary        = Color(0xFF000000),
    primaryContainer = Color(0xFF6200EE),
    secondary        = Color(0xFF03DAC6),
    tertiary         = Color(0xFFCF6679),
    background       = Color(0xFF121212),
    surface          = Color(0xFF1E1E1E),
    surfaceVariant   = Color(0xFF2D2D2D),
    onBackground     = Color(0xFFE1E1E1),
    onSurface        = Color(0xFFE1E1E1)
)

private val LightColorScheme = lightColorScheme(
    primary          = Color(0xFF6200EE),
    onPrimary        = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEADDFF),
    secondary        = Color(0xFF018786),
    tertiary         = Color(0xFFB00020),
    background       = Color(0xFFF5F5F5),
    surface          = Color(0xFFFFFFFF),
    surfaceVariant   = Color(0xFFF0F0F0),
    onBackground     = Color(0xFF1C1B1F),
    onSurface        = Color(0xFF1C1B1F)
)

@Composable
fun APKForgeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography  = Typography(),
        content     = content
    )
}
