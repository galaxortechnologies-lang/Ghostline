package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Ghostline Obsidian Palette
val ObsidianBg = Color(0xFF0B1014)
val ObsidianSurface = Color(0xFF12181E)
val ObsidianSurfaceVariant = Color(0xFF19222B)
val ObsidianSurfaceHigh = Color(0xFF202B36)
val ObsidianBorder = Color(0xFF283542)
val ObsidianTextPrimary = Color(0xFFEDF3F7)
val ObsidianTextSecondary = Color(0xFF8FA3B3)

// AMOLED Pure Black Palette
val AmoledBg = Color(0xFF000000)
val AmoledSurface = Color(0xFF090C0F)
val AmoledSurfaceVariant = Color(0xFF12161B)
val AmoledSurfaceHigh = Color(0xFF1A2027)
val AmoledBorder = Color(0xFF222A33)

// Clean Light Palette
val LightBg = Color(0xFFF4F7F9)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE9EFF4)
val LightSurfaceHigh = Color(0xFFDFE7EE)
val LightBorder = Color(0xFFCFD9E3)
val LightTextPrimary = Color(0xFF0E1720)
val LightTextSecondary = Color(0xFF526677)

// User-selectable cryptographic accents
enum class AccentPreset(
    val displayName: String,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainerDark: Color,
    val primaryContainerLight: Color,
    val secondary: Color
) {
    EMERALD(
        displayName = "Emerald",
        primary = Color(0xFF10E89A),
        onPrimary = Color(0xFF022619),
        primaryContainerDark = Color(0xFF093A28),
        primaryContainerLight = Color(0xFFC8FBE7),
        secondary = Color(0xFF38BDF8)
    ),
    CYAN(
        displayName = "Cipher Cyan",
        primary = Color(0xFF38BDF8),
        onPrimary = Color(0xFF042233),
        primaryContainerDark = Color(0xFF0A3248),
        primaryContainerLight = Color(0xFFD0EEFC),
        secondary = Color(0xFF10E89A)
    ),
    AMBER(
        displayName = "Vault Amber",
        primary = Color(0xFFF59E0B),
        onPrimary = Color(0xFF2B1800),
        primaryContainerDark = Color(0xFF3E2904),
        primaryContainerLight = Color(0xFFFDECC8),
        secondary = Color(0xFFFB7185)
    ),
    VIOLET(
        displayName = "Null Violet",
        primary = Color(0xFFA78BFA),
        onPrimary = Color(0xFF1F1147),
        primaryContainerDark = Color(0xFF2C1D56),
        primaryContainerLight = Color(0xFFE8E1FD),
        secondary = Color(0xFF38BDF8)
    ),
    CRIMSON(
        displayName = "Signal Rose",
        primary = Color(0xFFFB7185),
        onPrimary = Color(0xFF3B0510),
        primaryContainerDark = Color(0xFF4C1120),
        primaryContainerLight = Color(0xFFFFDCE1),
        secondary = Color(0xFFF59E0B)
    );

    companion object {
        fun fromName(raw: String?): AccentPreset =
            entries.firstOrNull { it.name == raw } ?: EMERALD
    }
}

enum class ThemeMode(val displayName: String) {
    OBSIDIAN("Obsidian Dark"),
    AMOLED("AMOLED Black"),
    LIGHT("Clean Light"),
    SYSTEM("System Default");

    companion object {
        fun fromName(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: OBSIDIAN
    }
}

val StatusError = Color(0xFFFF5C6C)
val StatusWarning = Color(0xFFFBBF24)
val StatusSuccess = Color(0xFF10E89A)
