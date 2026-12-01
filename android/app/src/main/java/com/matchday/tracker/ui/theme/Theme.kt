package com.matchday.tracker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Bg = Color(0xFF0A0E13)
val Surface = Color(0xFF11171F)
val Surface2 = Color(0xFF17202B)
val Border = Color(0xFF1F2A37)
val TextMain = Color(0xFFE6EDF3)
val Muted = Color(0xFF8B98A8)
val Accent = Color(0xFF2FD27A)
val AccentInk = Color(0xFF04140B)
val LiveRed = Color(0xFFFF4D4F)
val Warn = Color(0xFFF5B301)

private val scheme = darkColorScheme(
    primary = Accent,
    onPrimary = AccentInk,
    secondary = Accent,
    onSecondary = AccentInk,
    background = Bg,
    onBackground = TextMain,
    surface = Bg,
    onSurface = TextMain,
    surfaceVariant = Surface2,
    onSurfaceVariant = Muted,
    surfaceContainer = Surface,
    surfaceContainerLow = Surface,
    surfaceContainerHigh = Surface2,
    surfaceContainerHighest = Surface2,
    outline = Border,
    outlineVariant = Border,
    error = LiveRed,
    secondaryContainer = Surface2,
    onSecondaryContainer = TextMain,
)

@Composable
fun MatchdayTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
