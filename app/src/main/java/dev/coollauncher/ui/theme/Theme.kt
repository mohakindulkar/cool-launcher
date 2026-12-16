package dev.coollauncher.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import dev.coollauncher.data.Palette

/** Olive and amber, taken from the setup this launcher replaces. Used when wallpaper colors are off. */
private val OliveDark = darkColorScheme(
    primary = Color(0xFFC3D88A), onPrimary = Color(0xFF2C3505),
    primaryContainer = Color(0xFF424D1E), onPrimaryContainer = Color(0xFFDFF4A3),
    secondary = Color(0xFFC4C9AE), onSecondary = Color(0xFF2E3322),
    secondaryContainer = Color(0xFF44483A), onSecondaryContainer = Color(0xFFE0E5C9),
    tertiary = Color(0xFFF2B84B), onTertiary = Color(0xFF432C00),
    tertiaryContainer = Color(0xFF5F4100), onTertiaryContainer = Color(0xFFFFDDB0),
    background = Color(0xFF13160D), onBackground = Color(0xFFE3E4D6),
    surface = Color(0xFF13160D), onSurface = Color(0xFFE3E4D6),
    surfaceVariant = Color(0xFF46483C), onSurfaceVariant = Color(0xFFC6C8B6),
    surfaceContainerLowest = Color(0xFF0E1108), surfaceContainerLow = Color(0xFF1B1E15),
    surfaceContainer = Color(0xFF1F2318), surfaceContainerHigh = Color(0xFF2A2E22),
    surfaceContainerHighest = Color(0xFF34392C),
    outline = Color(0xFF909284), outlineVariant = Color(0xFF46483C),
    primaryFixed = Color(0xFFE4EFC4), primaryFixedDim = Color(0xFFC3D88A),
    onPrimaryFixed = Color(0xFF181F00), onPrimaryFixedVariant = Color(0xFF424D1E),
    tertiaryFixed = Color(0xFFFFDDB0), tertiaryFixedDim = Color(0xFFF2B84B),
)

private val OliveLight = lightColorScheme(
    primary = Color(0xFF56651F), onPrimary = Color.White,
    primaryContainer = Color(0xFFD9EC9E), onPrimaryContainer = Color(0xFF181F00),
    secondary = Color(0xFF5C6148), secondaryContainer = Color(0xFFE0E5C9), onSecondaryContainer = Color(0xFF191D0C),
    tertiary = Color(0xFF7D5800), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDDB0), onTertiaryContainer = Color(0xFF281800),
    background = Color(0xFFFAFAEE), onBackground = Color(0xFF1B1C14),
    surface = Color(0xFFFAFAEE), onSurface = Color(0xFF1B1C14),
    surfaceVariant = Color(0xFFE3E4D3), onSurfaceVariant = Color(0xFF46483C),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF4F5E8),
    surfaceContainer = Color(0xFFEEEFE2), surfaceContainerHigh = Color(0xFFE8E9DC),
    surfaceContainerHighest = Color(0xFFE3E4D6),
    outline = Color(0xFF76786B), outlineVariant = Color(0xFFC6C8B6),
    primaryFixed = Color(0xFFE4EFC4), primaryFixedDim = Color(0xFFC3D88A),
    onPrimaryFixed = Color(0xFF181F00), onPrimaryFixedVariant = Color(0xFF424D1E),
    tertiaryFixed = Color(0xFFFFDDB0), tertiaryFixedDim = Color(0xFFF2B84B),
)

@Composable
fun launcherColors(palette: Palette): ColorScheme {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    return when (palette) {
        Palette.Wallpaper -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        Palette.Olive -> if (dark) OliveDark else OliveLight
    }
}

@Composable
fun LauncherTheme(palette: Palette, content: @Composable () -> Unit) {
    MaterialExpressiveTheme(
        colorScheme = launcherColors(palette),
        motionScheme = MotionScheme.expressive(),
        typography = LauncherTypography,
        content = content,
    )
}
