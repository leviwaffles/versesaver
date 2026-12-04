package com.versesaver.app.ui.theme

import androidx.compose.ui.graphics.Color

val AppBackground = Color(0xFFFCFBF4)   // primary / background
val CardSurface = Color(0xFFFFFFFF)
val TextPrimary = Color(0xFF000000)
val TextSecondary = Color(0xFF6B6B6B)

/** The one accent color: buttons, active states, highlights. Default is #2F4A3A. */
val DefaultAccent = Color(0xFF2F4A3A)

/** Accent choices shown in Settings. The first one is the default. */
val AccentOptions = listOf(
    Color(0xFF2F4A3A), // deep green (default)
    Color(0xFFC77398), // rose
    Color(0xFF6C8EBF), // muted blue
    Color(0xFF4F9A94), // teal
    Color(0xFF9A86C2), // lavender
    Color(0xFFD9826B), // coral
    Color(0xFFB8923F), // gold
    Color(0xFF6B7A8F), // slate
    Color(0xFF8A4F7D), // plum
    Color(0xFF36454F), // charcoal blue
    Color(0xFF333333), // graphite
    Color(0xFF051436)  // midnight
)

// ----- Dark mode: warm, like the cream pages by lamplight -----
val DarkBackground = Color(0xFF16140F)
val DarkCard = Color(0xFF211E18)
val DarkTextPrimary = Color(0xFFEDE6D6)
val DarkTextSecondary = Color(0xFFB8AE9C)
val DarkRaised = Color(0xFF2C2820)   // chips, selected rows
val DarkOutline = Color(0xFF4A443A)
