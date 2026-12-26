package com.damda.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.damda.core.model.AppThemeMode

object DamdaColors {
    val DeepIndigo = Color(0xFF152242)
    val AccentIndigo = Color(0xFF3B5BDB)
    val DarkAccentIndigo = Color(0xFF748FFC)
    val SoftOffWhite = Color(0xFFF8F9FC)
    val SurfaceGray = Color(0xFFEBEEF5)
    val DarkBackground = Color(0xFF0F172A)
    val DarkSurface = Color(0xFF1E293B)
    val DarkSurfaceVariant = Color(0xFF334155)
    val MutedText = Color(0xFF647087)
    val DarkMutedText = Color(0xFF94A3B8)
    val SuccessMint = Color(0xFF0CA678)
    val ErrorCoral = Color(0xFFE03131)
}

private val DamdaLightColorScheme = lightColorScheme(
    primary = DamdaColors.AccentIndigo,
    onPrimary = Color.White,
    secondary = DamdaColors.DeepIndigo,
    onSecondary = Color.White,
    background = DamdaColors.SoftOffWhite,
    onBackground = DamdaColors.DeepIndigo,
    surface = Color.White,
    onSurface = DamdaColors.DeepIndigo,
    surfaceVariant = DamdaColors.SurfaceGray,
    onSurfaceVariant = DamdaColors.MutedText,
    error = DamdaColors.ErrorCoral,
    onError = Color.White,
)

private val DamdaDarkColorScheme = darkColorScheme(
    primary = DamdaColors.DarkAccentIndigo,
    onPrimary = DamdaColors.DeepIndigo,
    secondary = Color(0xFF91A7FF),
    onSecondary = DamdaColors.DeepIndigo,
    background = DamdaColors.DarkBackground,
    onBackground = Color(0xFFF1F5F9),
    surface = DamdaColors.DarkSurface,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = DamdaColors.DarkSurfaceVariant,
    onSurfaceVariant = DamdaColors.DarkMutedText,
    error = Color(0xFFFF6B6B),
    onError = DamdaColors.DeepIndigo,
)

@Composable
fun DamdaTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (useDark) DamdaDarkColorScheme else DamdaLightColorScheme,
        content = content,
    )
}
