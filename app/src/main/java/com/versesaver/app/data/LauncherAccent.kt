package com.versesaver.app.data

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The accent color Themed Launcher (com.themedlauncher) publishes through its AccentProvider.
 * One row: accent (ARGB int), primary, dark.
 */
object LauncherAccent {
    private val uri: Uri = Uri.parse("content://com.themedlauncher.accent")

    private val state = MutableStateFlow<Color?>(null)
    private val secondaryState = MutableStateFlow<Color?>(null)

    /** Last accent read; null when the launcher isn't installed or doesn't answer. */
    val current: StateFlow<Color?> = state

    /**
     * The launcher's second accent (its optional "secondary" column); null when it has none set,
     * or is a version that doesn't share it.
     */
    val secondary: StateFlow<Color?> = secondaryState

    private fun read(context: Context): Pair<Color?, Color?> = try {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (!c.moveToFirst()) return@use null to null
            fun color(name: String): Color? {
                val column = c.getColumnIndex(name)
                return if (column >= 0 && c.getInt(column) != 0) Color(c.getInt(column)) else null
            }
            color("accent") to color("secondary")
        } ?: (null to null)
    } catch (e: Exception) {
        // Launcher missing, provider changed or refused: fall back to the picked accents.
        null to null
    }

    fun refresh(context: Context): Color? {
        val (accent, second) = read(context)
        state.value = accent
        secondaryState.value = second
        return accent
    }

    /** Re-reads whenever the launcher reports a change. Returns the observer so it can be unregistered. */
    fun observe(context: Context): ContentObserver? {
        val app = context.applicationContext
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                refresh(app)
            }
        }
        return try {
            app.contentResolver.registerContentObserver(uri, true, observer)
            observer
        } catch (e: SecurityException) {
            // Not observable; refreshes on app start and resume still apply.
            null
        }
    }

    fun stopObserving(context: Context, observer: ContentObserver?) {
        observer?.let { context.applicationContext.contentResolver.unregisterContentObserver(it) }
    }
}
