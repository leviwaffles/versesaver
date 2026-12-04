package com.versesaver.app

import android.database.ContentObserver
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.content.Intent
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.versesaver.app.reminders.Reminders
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.versesaver.app.data.LauncherAccent
import com.versesaver.app.data.LocalBible
import com.versesaver.app.ui.MainViewModel
import com.versesaver.app.ui.NotesViewModel
import com.versesaver.app.ui.navigation.AppNavigation
import com.versesaver.app.ui.theme.VerseSaverTheme

class MainActivity : ComponentActivity() {
    private var accentObserver: ContentObserver? = null
    /** A screen a notification asked to open ("today", or a note at a line), picked up by the navigation. */
    private val openRequest = androidx.compose.runtime.mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Follow Themed Launcher's accent: read it now, and again whenever the launcher changes it.
        LauncherAccent.refresh(this)
        accentObserver = LauncherAccent.observe(this)
        Reminders.createChannel(this)
        com.versesaver.app.data.OfflineBible.init(this)
        com.versesaver.app.update.AppUpdater.init(this)
        lifecycleScope.launch { Reminders.sync(applicationContext) }
        openRequest.value = routeFor(intent)
        setContent {
            val vm: MainViewModel = viewModel()
            val notesVm: NotesViewModel = viewModel()
            val accent by vm.accentColor.collectAsStateWithLifecycle()
            val appearance by vm.appearance.collectAsStateWithLifecycle()
            val secondary by vm.secondaryAccent.collectAsStateWithLifecycle()
            val bible by vm.bibleChoice.collectAsStateWithLifecycle()

            // Wait for the saved settings to load so the app never flashes the wrong colors.
            val accentColor = accent
            // Light or dark: Automatic follows the phone's setting; Light and Dark override it (Settings).
            val phoneDark = androidx.compose.foundation.isSystemInDarkTheme()
            val isDark = when (appearance) { "light" -> false; "dark" -> true; else -> phoneDark }
            if (accentColor != null && appearance != null) {
                // The top bar is the page background, so the bar icons follow light or dark.
                DisposableEffect(isDark) {
                    enableEdgeToEdge(
                        statusBarStyle = if (isDark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                        else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                        navigationBarStyle = if (isDark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                        else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    )
                    onDispose { }
                }
                VerseSaverTheme(accent = accentColor, secondary = secondary, dark = isDark) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        CompositionLocalProvider(LocalBible provides bible) {
                            AppNavigation(vm, notesVm, openRequest)
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        routeFor(intent)?.let { openRequest.value = it }
    }

    /** The navigation route for a notification tap, or null. */
    private fun routeFor(intent: Intent?): String? = when (intent?.getStringExtra(Reminders.EXTRA_OPEN)) {
        Reminders.OPEN_TODAY -> "prayers"
        Reminders.OPEN_VERSE -> intent.getLongExtra(Reminders.EXTRA_VERSE_ID, 0).let { if (it > 0) "verse/$it" else null }
        Reminders.OPEN_NOTE -> {
            val id = intent.getLongExtra(Reminders.EXTRA_NOTE_ID, 0)
            val find = android.net.Uri.encode(intent.getStringExtra(Reminders.EXTRA_FIND).orEmpty())
            if (id > 0) "sermon_edit/$id?categoryId=-1&draft=false&find=$find&hit=${intent.getIntExtra(Reminders.EXTRA_HIT, 0)}" else null
        }
        else -> null
    }

    override fun onResume() {
        super.onResume()
        // Catches changes made while we were in the background, in case the launcher doesn't notify.
        LauncherAccent.refresh(this)
        // Looks for a newer version (at most every half hour) and carries on an update waiting on a permission.
        com.versesaver.app.update.AppUpdater.onResume()
        lifecycleScope.launch { com.versesaver.app.update.AppUpdater.check() }
    }

    override fun onStop() {
        super.onStop()
        // The widget shows what was just changed here.
        com.versesaver.app.widget.VerseWidgets.refresh(this)
    }

    override fun onDestroy() {
        LauncherAccent.stopObserving(this, accentObserver)
        accentObserver = null
        super.onDestroy()
    }
}
