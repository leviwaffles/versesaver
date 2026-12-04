package com.versesaver.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.versesaver.app.R

/** IBM Plex Mono family built from the files in res/font. */
val PlexMono = FontFamily(
    Font(R.font.ibm_plex_mono_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_mono_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.ibm_plex_mono_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_mono_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_mono_bold, FontWeight.Bold)
)

private val base = Typography()

/** Every text style is forced onto PlexMono so nothing falls back to the system font. */
val AppTypography = Typography(
    displayLarge = base.displayLarge.copy(fontFamily = PlexMono),
    displayMedium = base.displayMedium.copy(fontFamily = PlexMono),
    displaySmall = base.displaySmall.copy(fontFamily = PlexMono),
    headlineLarge = base.headlineLarge.copy(fontFamily = PlexMono),
    headlineMedium = base.headlineMedium.copy(fontFamily = PlexMono),
    // Dialog titles
    headlineSmall = TextStyle(fontFamily = PlexMono, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 28.sp),
    // Top app bar titles, verse references
    titleLarge = TextStyle(fontFamily = PlexMono, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 28.sp),
    // Folder names
    titleMedium = TextStyle(fontFamily = PlexMono, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
    titleSmall = base.titleSmall.copy(fontFamily = PlexMono),
    // Verse text: Regular with generous line spacing
    bodyLarge = TextStyle(fontFamily = PlexMono, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 28.sp),
    bodyMedium = TextStyle(fontFamily = PlexMono, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = PlexMono, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 18.sp),
    // Buttons, menu items: Medium
    labelLarge = TextStyle(fontFamily = PlexMono, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = PlexMono, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = base.labelSmall.copy(fontFamily = PlexMono)
)

/** IBM Plex Serif, used only for the words of scripture. Everything else stays in Plex Mono. */
val PlexSerif = FontFamily(
    Font(R.font.ibm_plex_serif_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_serif_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.ibm_plex_serif_semibold, FontWeight.SemiBold)
)

/** Verse text in lists and cards. */
val ScriptureStyle = TextStyle(fontFamily = PlexSerif, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 26.sp)

/** Verse text when it is the main thing on screen (an opened verse, the verse of the day). */
val ScriptureLargeStyle = TextStyle(fontFamily = PlexSerif, fontWeight = FontWeight.Normal, fontSize = 19.sp, lineHeight = 31.sp)
