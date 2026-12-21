package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val GhostlineShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun GhostlineTheme(
    themeMode: ThemeMode = ThemeMode.OBSIDIAN,
    accentPreset: AccentPreset = AccentPreset.EMERALD,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.OBSIDIAN, ThemeMode.AMOLED -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val useAmoled = themeMode == ThemeMode.AMOLED

    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = accentPreset.primary,
            onPrimary = accentPreset.onPrimary,
            primaryContainer = accentPreset.primaryContainerDark,
            onPrimaryContainer = accentPreset.primary,
            secondary = accentPreset.secondary,
            onSecondary = Color(0xFF041C24),
            secondaryContainer = Color(0xFF152834),
            onSecondaryContainer = accentPreset.secondary,
            tertiary = StatusWarning,
            onTertiary = Color(0xFF281700),
            background = if (useAmoled) AmoledBg else ObsidianBg,
            onBackground = ObsidianTextPrimary,
            surface = if (useAmoled) AmoledSurface else ObsidianSurface,
            onSurface = ObsidianTextPrimary,
            surfaceVariant = if (useAmoled) AmoledSurfaceVariant else ObsidianSurfaceVariant,
            onSurfaceVariant = ObsidianTextSecondary,
            surfaceContainerLowest = if (useAmoled) AmoledBg else ObsidianBg,
            surfaceContainerLow = if (useAmoled) AmoledSurface else ObsidianSurface,
            surfaceContainer = if (useAmoled) AmoledSurfaceVariant else ObsidianSurfaceVariant,
            surfaceContainerHigh = if (useAmoled) AmoledSurfaceHigh else ObsidianSurfaceHigh,
            outline = if (useAmoled) AmoledBorder else ObsidianBorder,
            outlineVariant = if (useAmoled) Color(0xFF181F26) else Color(0xFF1F2A35),
            error = StatusError,
            onError = Color(0xFF2C0207),
            errorContainer = Color(0xFF471219),
            onErrorContainer = Color(0xFFFFB8C0)
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF007F52).takeIf { accentPreset == AccentPreset.EMERALD } ?: accentPreset.primary,
            onPrimary = Color.White,
            primaryContainer = accentPreset.primaryContainerLight,
            onPrimaryContainer = LightTextPrimary,
            secondary = accentPreset.secondary,
            onSecondary = Color.White,
            background = LightBg,
            onBackground = LightTextPrimary,
            surface = LightSurface,
            onSurface = LightTextPrimary,
            surfaceVariant = LightSurfaceVariant,
            onSurfaceVariant = LightTextSecondary,
            surfaceContainerLowest = LightSurface,
            surfaceContainerLow = LightBg,
            surfaceContainer = LightSurfaceVariant,
            surfaceContainerHigh = LightSurfaceHigh,
            outline = LightBorder,
            outlineVariant = Color(0xFFE0E8EF),
            error = Color(0xFFC92A3D),
            onError = Color.White,
            errorContainer = Color(0xFFFFDDE1),
            onErrorContainer = Color(0xFF5D0A14)
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = GhostlineTypography,
        shapes = GhostlineShapes,
        content = content
    )
}
