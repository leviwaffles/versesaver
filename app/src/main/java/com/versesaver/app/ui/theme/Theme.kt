package com.versesaver.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * App theme. Cream (or dark) background, readable text, a main accent and an optional secondary one.
 * The main accent is colorScheme.primary (top bar, buttons, date pickers); the secondary accent is
 * colorScheme.secondary (FAB, tints, tabs, checkboxes, text cursor) and defaults to the main one.
 * Card surfaces are colorScheme.surfaceContainerLow.
 */
@Composable
fun VerseSaverTheme(accent: Color, secondary: Color?, dark: Boolean, content: @Composable () -> Unit) {
    // Very dark accents would vanish on a dark background, so lighten them a bit in dark mode.
    fun forMode(c: Color) = if (dark && c.luminance() < 0.12f) lerp(c, Color.White, 0.45f) else c
    val effective = forMode(accent)
    val animated by animateColorAsState(effective, label = "accent")
    val animatedSecondary by animateColorAsState(forMode(secondary ?: accent), label = "secondary")
    // Text and icons on an accent are white or near-black, whichever reads better (4.5:1 or more where possible).
    val onSecondary = readableOn(animatedSecondary)
    val onAccent = readableOn(animated)
    // The accent as a text color: moved toward the text color until it reads at 4.5:1 on the background.
    val accentText = textSafe(animated, listOf(if (dark) DarkBackground else AppBackground, if (dark) DarkCard else CardSurface), if (dark) DarkTextPrimary else TextPrimary)

    val scheme = if (dark) {
        darkColorScheme(
            primary = animated, onPrimary = onAccent,
            primaryContainer = animated, onPrimaryContainer = onAccent,
            secondary = animatedSecondary, onSecondary = onSecondary,
            tertiary = animatedSecondary,
            background = DarkBackground, onBackground = DarkTextPrimary,
            surface = DarkBackground, onSurface = DarkTextPrimary,
            surfaceVariant = DarkRaised, onSurfaceVariant = DarkTextSecondary,
            outline = DarkOutline,
            surfaceTint = Color.Transparent,
            surfaceContainerLowest = DarkCard, surfaceContainerLow = DarkCard,
            surfaceContainer = DarkCard, surfaceContainerHigh = DarkCard,
            surfaceContainerHighest = DarkRaised,
            inverseSurface = DarkTextPrimary, inverseOnSurface = DarkBackground
        )
    } else {
        lightColorScheme(
            primary = animated, onPrimary = onAccent,
            primaryContainer = animated, onPrimaryContainer = onAccent,
            secondary = animatedSecondary, onSecondary = onSecondary,
            tertiary = animatedSecondary,
            background = AppBackground, onBackground = TextPrimary,
            surface = AppBackground, onSurface = TextPrimary,
            surfaceVariant = Color(0xFFF1F0E8), onSurfaceVariant = TextSecondary,
            outline = Color(0xFFD8D6CC),
            surfaceTint = Color.Transparent,
            surfaceContainerLowest = CardSurface, surfaceContainerLow = CardSurface,
            surfaceContainer = CardSurface, surfaceContainerHigh = CardSurface,
            surfaceContainerHighest = Color(0xFFF1F0E8),
            inverseSurface = Color(0xFF222222), inverseOnSurface = Color.White
        )
    }
    CompositionLocalProvider(
        LocalTextSelectionColors provides TextSelectionColors(animatedSecondary, animatedSecondary.copy(alpha = 0.35f)),
        LocalAccentText provides accentText
    ) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, content = content)
    }
}

/** A very light tint of the secondary accent, as an opaque color (card color blended with the accent). */
@Composable
fun accentTint(fraction: Float = 0.10f): Color =
    lerp(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.colorScheme.secondary, fraction)

/** The accent, adjusted so text in it is readable on the background. Use [accentText] for text. */
val LocalAccentText = androidx.compose.runtime.compositionLocalOf { DefaultAccent }

/** The main accent as a text color (labels, text buttons, links): always 4.5:1 on the background. */
@Composable
@androidx.compose.runtime.ReadOnlyComposable
fun accentText(): Color = LocalAccentText.current

private fun contrast(a: Color, b: Color): Float {
    val x = a.luminance(); val y = b.luminance()
    return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
}

/** White or near-black, whichever stands out more on [bg]. */
private fun readableOn(bg: Color): Color {
    val dark = Color(0xFF111111)
    return if (contrast(Color.White, bg) >= contrast(dark, bg)) Color.White else dark
}

/** [c] stepped toward [ink] until it has 4.5:1 contrast with each of [backgrounds] (screen and cards). */
private fun textSafe(c: Color, backgrounds: List<Color>, ink: Color): Color {
    var out = c
    var step = 0
    while (backgrounds.minOf { contrast(out, it) } < 4.5f && step < 12) { out = lerp(out, ink, 0.1f); step++ }
    return out
}
