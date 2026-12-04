package com.versesaver.app.ui.navigation

import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.versesaver.app.ui.MainViewModel
import com.versesaver.app.ui.NotesViewModel
import com.versesaver.app.ui.screens.FolderScreen
import com.versesaver.app.ui.screens.HomeScreen
import com.versesaver.app.ui.screens.LandingScreen
import com.versesaver.app.ui.screens.MemorizeScreen
import com.versesaver.app.ui.screens.PrayerCategoryScreen
import com.versesaver.app.ui.screens.PrayerEditorScreen
import com.versesaver.app.ui.screens.PrayersScreen
import com.versesaver.app.ui.screens.SermonCategoryScreen
import com.versesaver.app.ui.screens.SermonEditorScreen
import com.versesaver.app.ui.screens.SermonNotesScreen
import com.versesaver.app.ui.screens.SettingsScreen
import com.versesaver.app.ui.screens.VerseDetailScreen

/**
 * Landing -> Sermon Notes / Saved Verses / Prayer Topics, each with back navigation.
 * Subtle fades only.
 */
@Composable
fun AppNavigation(vm: MainViewModel, notesVm: NotesViewModel, openRequest: androidx.compose.runtime.MutableState<String?>? = null) {
    val nav = rememberNavController()
    // Opened from a notification: go to that screen (on top of the start screen).
    val request = openRequest?.value
    androidx.compose.runtime.LaunchedEffect(request) {
        if (request != null) {
            nav.navigate(request) { launchSingleTop = true }
            openRequest.value = null
        }
    }
    val back: () -> Unit = { nav.popBackStack() }
    val longArg = { name: String -> navArgument(name) { type = NavType.LongType } }

    com.versesaver.app.ui.components.WithUndoBar {
    NavHost(
        navController = nav,
        startDestination = "landing",
        enterTransition = { fadeIn(tween(180)) },
        exitTransition = { fadeOut(tween(180)) },
        popEnterTransition = { fadeIn(tween(180)) },
        popExitTransition = { fadeOut(tween(180)) }
    ) {
        composable("landing") {
            LandingScreen(
                vm = vm,
                notesVm = notesVm,
                onSermons = { nav.navigate("sermons") },
                onVerses = { nav.navigate("verses") },
                onPrayers = { nav.navigate("prayers") },
                onSettings = { nav.navigate("settings") },
                onOpenNoteAt = { id, find, hit -> nav.navigate("sermon_edit/$id?categoryId=-1&draft=false&find=${Uri.encode(find)}&hit=$hit") },
                onOpenVerse = { nav.navigate("verse/$it") },
                onNewPrayer = { nav.navigate("prayer_edit/0?categoryId=-1") },
                onNewSermonNote = { nav.navigate("sermon_edit/0?categoryId=-1&draft=false") },
                onBible = { nav.navigate("bible") },
                onSearch = { nav.navigate("search") }
            )
        }

        // ---------- Saved Verses (the original screens) ----------
        composable("verses") {
            HomeScreen(
                vm = vm,
                onOpenFolder = { nav.navigate("folder/$it") },
                onOpenVerse = { nav.navigate("verse/$it") },
                onBack = back,
                onReview = { nav.navigate("memorize?verseId=-1&folderId=-1") }
            )
        }
        composable("folder/{folderId}", arguments = listOf(longArg("folderId"))) { entry ->
            FolderScreen(
                vm = vm,
                folderId = entry.arguments!!.getLong("folderId"),
                onBack = back,
                onOpenVerse = { nav.navigate("verse/$it") },
                onMemorizeFolder = { nav.navigate("memorize?verseId=-1&folderId=${entry.arguments!!.getLong("folderId")}") }
            )
        }
        composable("verse/{verseId}", arguments = listOf(longArg("verseId"))) { entry ->
            val id = entry.arguments!!.getLong("verseId")
            VerseDetailScreen(
                vm = vm, verseId = id, onBack = back, onMemorize = { nav.navigate("memorize?verseId=$id&folderId=-1") },
                onReadChapter = { nav.navigate("bible?ref=${Uri.encode(it)}") },
                onOpenNoteAt = { note, find, hit -> nav.navigate("sermon_edit/$note?categoryId=-1&draft=false&find=${Uri.encode(find)}&hit=$hit") },
                onOpenPrayer = { nav.navigate("prayer_edit/$it?categoryId=-1") }
            )

        }
        composable(
            "memorize?verseId={verseId}&folderId={folderId}",
            arguments = listOf(
                navArgument("verseId") { type = NavType.LongType; defaultValue = -1L },
                navArgument("folderId") { type = NavType.LongType; defaultValue = -1L }
            )
        ) { entry ->
            MemorizeScreen(vm, entry.arguments!!.getLong("verseId"), entry.arguments!!.getLong("folderId"), onBack = back)
        }

        // ---------- Sermon Notes ----------
        composable("sermons") {
            SermonNotesScreen(
                notesVm = notesVm,
                onBack = back,
                onOpenCategory = { nav.navigate("sermon_category/$it") },
                onOpenNote = { nav.navigate("sermon_edit/$it?categoryId=-1&draft=false") },
                onOpenNoteAt = { id, find, hit ->
                    nav.navigate("sermon_edit/$id?categoryId=-1&draft=false&find=${Uri.encode(find)}&hit=$hit")
                },
                onNewNote = { nav.navigate("sermon_edit/0?categoryId=-1&draft=false") },
                onDraftReady = { nav.navigate("sermon_edit/0?categoryId=-1&draft=true") }
            )
        }
        composable("sermon_category/{categoryId}", arguments = listOf(longArg("categoryId"))) { entry ->
            val categoryId = entry.arguments!!.getLong("categoryId")
            SermonCategoryScreen(
                notesVm = notesVm,
                categoryId = categoryId,
                onBack = back,
                onOpenNote = { nav.navigate("sermon_edit/$it?categoryId=-1&draft=false") },
                onNewNote = { nav.navigate("sermon_edit/0?categoryId=$categoryId&draft=false") },
                onDraftReady = { nav.navigate("sermon_edit/0?categoryId=$categoryId&draft=true") }
            )
        }
        composable(
            "sermon_edit/{noteId}?categoryId={categoryId}&draft={draft}&find={find}&hit={hit}",
            arguments = listOf(
                longArg("noteId"),
                navArgument("categoryId") { type = NavType.LongType; defaultValue = -1L },
                navArgument("draft") { type = NavType.BoolType; defaultValue = false },
                navArgument("find") { type = NavType.StringType; defaultValue = "" },
                navArgument("hit") { type = NavType.IntType; defaultValue = 0 }
            )
        ) { entry ->
            SermonEditorScreen(
                notesVm = notesVm,
                noteId = entry.arguments!!.getLong("noteId"),
                presetCategoryId = entry.arguments!!.getLong("categoryId"),
                fromDraft = entry.arguments!!.getBoolean("draft"),
                findText = entry.arguments!!.getString("find").orEmpty(),
                findHit = entry.arguments!!.getInt("hit"),
                onBack = back
            )
        }

        // ---------- Prayer Topics ----------
        composable("prayers") {
            PrayersScreen(
                notesVm = notesVm,
                onBack = back,
                onOpenCategory = { nav.navigate("prayer_category/$it") },
                onOpenPrayer = { nav.navigate("prayer_edit/$it?categoryId=-1") },
                onNewPrayer = { nav.navigate("prayer_edit/0?categoryId=-1") }
            )
        }
        composable("prayer_category/{categoryId}", arguments = listOf(longArg("categoryId"))) { entry ->
            val categoryId = entry.arguments!!.getLong("categoryId")
            PrayerCategoryScreen(
                notesVm = notesVm,
                categoryId = categoryId,
                onBack = back,
                onOpenPrayer = { nav.navigate("prayer_edit/$it?categoryId=-1") },
                onNewPrayer = { nav.navigate("prayer_edit/0?categoryId=$categoryId") }
            )
        }
        composable(
            "prayer_edit/{prayerId}?categoryId={categoryId}",
            arguments = listOf(
                longArg("prayerId"),
                navArgument("categoryId") { type = NavType.LongType; defaultValue = -1L }
            )
        ) { entry ->
            PrayerEditorScreen(
                notesVm = notesVm,
                prayerId = entry.arguments!!.getLong("prayerId"),
                presetCategoryId = entry.arguments!!.getLong("categoryId"),
                onBack = back
            )
        }

        // ---------- Bible and search ----------
        composable("bible?ref={ref}", arguments = listOf(navArgument("ref") { type = NavType.StringType; defaultValue = "" })) { entry ->
            com.versesaver.app.ui.screens.BibleScreen(entry.arguments!!.getString("ref").orEmpty(), onBack = back)
        }
        composable("search") {
            com.versesaver.app.ui.screens.SearchScreen(
                onBack = back,
                onOpenVerse = { nav.navigate("verse/$it") },
                onOpenNoteAt = { id, find, hit -> nav.navigate("sermon_edit/$id?categoryId=-1&draft=false&find=${Uri.encode(find)}&hit=$hit") },
                onOpenPrayer = { nav.navigate("prayer_edit/$it?categoryId=-1") },
                onOpenBible = { nav.navigate("bible?ref=${Uri.encode(it)}") }
            )
        }

        composable("settings") { SettingsScreen(vm = vm, onBack = back) }
    }
    }
}
