package com.makersphere.biomapleyte.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Maps our palette onto Material 3's color "slots", so built-in components
// (text fields, switches...) pick up Sentinel colors automatically.
private val SentinelColors = lightColorScheme(
    primary = Gold,            // main action
    onPrimary = Ink,
    secondary = Brown,         // structure
    onSecondary = Color.White,
    background = Paper,
    onBackground = Ink,
    surface = CardWhite,
    onSurface = Ink,
    surfaceVariant = Tint,
    onSurfaceVariant = Muted,
    outline = LineStrong,
    outlineVariant = Line,
    error = DangerText,
    errorContainer = DangerBg,
)

// Wrap every screen in SentinelTheme { ... } (MainActivity already does this).
// Light theme only for now, and no "dynamic color" so the eagle palette always shows.
@Composable
fun SentinelTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SentinelColors,
        typography = SentinelTypography,
        content = content,
    )
}
