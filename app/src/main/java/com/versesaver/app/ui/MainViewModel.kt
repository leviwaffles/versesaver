package com.versesaver.app.ui

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.versesaver.app.data.AppDatabase
import com.versesaver.app.data.BibleChoice
import com.versesaver.app.data.BuiltInTranslations
import com.versesaver.app.data.DEFAULT_TRANSLATION
import com.versesaver.app.data.Translation
import com.versesaver.app.data.Folder
import com.versesaver.app.data.LauncherAccent
import com.versesaver.app.data.FolderWithCount
import com.versesaver.app.data.SettingsRepository
import com.versesaver.app.data.Verse
import com.versesaver.app.data.VerseRepository
import com.versesaver.app.data.YouVersion
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Verses, settings and landing-page state. (Sermon notes and prayers live in NotesViewModel.) */
@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = VerseRepository(AppDatabase.get(app).dao())
    private val settings = SettingsRepository(app)
    private val keepAlive = SharingStarted.WhileSubscribed(5_000)

    // null means "still loading"
    val folders: StateFlow<List<FolderWithCount>?> =
        repo.folders.stateIn<List<FolderWithCount>?>(viewModelScope, keepAlive, null)

    val verseCount: StateFlow<Int> = repo.verseCount.stateIn(viewModelScope, keepAlive, 0)

    // ----- Accent color + landing quick notes -----
    /** The color picked in Settings (used when not matching the launcher, or the launcher isn't there). */
    val pickedAccent: StateFlow<Color?> =
        settings.accentColor.stateIn<Color?>(viewModelScope, keepAlive, null)

    val matchLauncher: StateFlow<Boolean?> =
        settings.matchLauncher.stateIn<Boolean?>(viewModelScope, keepAlive, null)

    fun setMatchLauncher(enabled: Boolean) = viewModelScope.launch { settings.setMatchLauncher(enabled) }

    /** Secondary accent picked in Settings; null = same as the main one. */
    val pickedSecondary: StateFlow<Color?> =
        settings.secondaryAccent.stateIn(viewModelScope, keepAlive, null)

    /**
     * Secondary accent the app actually uses for highlights (FAB, tabs, tints, cursor, checkboxes).
     * When matching the launcher it's the launcher's second accent (or the main one if it has none).
     * null = same as the main accent.
     */
    val secondaryAccent: StateFlow<Color?> =
        combine(settings.secondaryAccent, settings.matchLauncher, LauncherAccent.current, LauncherAccent.secondary) { picked, match, launcher, launcherSecond ->
            if (match && launcher != null) launcherSecond else picked
        }.stateIn(viewModelScope, keepAlive, null)

    fun setSecondaryAccent(color: Color?) = viewModelScope.launch { settings.setSecondaryAccent(color) }

    /** Translation used to look verses up. */
    val translation: StateFlow<String> =
        settings.translation.stateIn(viewModelScope, keepAlive, DEFAULT_TRANSLATION)

    fun setTranslation(id: String) = viewModelScope.launch { settings.setTranslation(id) }

    // ----- API.Bible (licensed translations with your own key) -----
    val apiBibleKey: StateFlow<String> = settings.apiBibleKey.stateIn(viewModelScope, keepAlive, "")
    val apiBibles: StateFlow<List<Translation>> =
        settings.apiBibles.stateIn(viewModelScope, keepAlive, emptyList())

    fun setApiBibleKey(key: String) = viewModelScope.launch { settings.setApiBibleKey(key) }
    fun setApiBibles(list: List<Translation>) = viewModelScope.launch { settings.setApiBibles(list) }

    // ----- YouVersion Platform (NIV with your own key) -----
    val youVersion: StateFlow<SettingsRepository.YouVersionSettings?> =
        settings.youVersion.stateIn(viewModelScope, keepAlive, null)

    fun setYouVersion(key: String, niv: Boolean) = viewModelScope.launch { settings.setYouVersion(key, niv) }
    suspend fun installId(): String = settings.installId()

    /** Chosen translation + every translation available + the keys, for screens that look verses up. */
    val bibleChoice: StateFlow<BibleChoice> =
        combine(settings.translation, settings.apiBibleKey, settings.apiBibles, settings.youVersion) { selected, key, added, yv ->
            val builtIn = BuiltInTranslations
            // NIV from YouVersion comes first among the added ones, when it's switched on.
            val niv = if (yv.niv && yv.key.isNotBlank()) {
                listOf(Translation("NIV", "New International Version", youVersionId = YouVersion.NIV_ID))
            } else emptyList()
            val extra = (niv + added).distinctBy { it.id.uppercase() }
            val all = builtIn + extra.filter { a -> builtIn.none { it.id.equals(a.id, ignoreCase = true) } }
            BibleChoice(
                selected = if (all.any { it.id == selected }) selected else DEFAULT_TRANSLATION,
                all = all,
                apiKey = key,
                youVersionKey = yv.key,
                installId = yv.installId
            )
        }.stateIn(viewModelScope, keepAlive, BibleChoice())

    /** When the last backup was made (millis), or null. */
    val lastBackup: StateFlow<Long?> = settings.lastBackup.stateIn(viewModelScope, keepAlive, null)

    /** Themed Launcher's accent, or null when it isn't installed. */
    val launcherAccent: StateFlow<Color?> = LauncherAccent.current

    /** The accent the app actually uses. */
    val accentColor: StateFlow<Color?> =
        combine(settings.accentColor, settings.matchLauncher, LauncherAccent.current) { picked, match, launcher ->
            if (match && launcher != null) launcher else picked
        }.stateIn<Color?>(viewModelScope, keepAlive, null)

    fun setAccentColor(color: Color) = viewModelScope.launch { settings.setAccentColor(color) }
    fun resetAccentColor() = viewModelScope.launch { settings.resetAccentColor() }

    /** "system", "light" or "dark"; null until loaded. */
    val appearance: StateFlow<String?> =
        settings.appearance.stateIn<String?>(viewModelScope, keepAlive, null)

    fun setAppearance(value: String) = viewModelScope.launch { settings.setAppearance(value) }
    val toolbarStyle: StateFlow<String?> = settings.toolbarStyle.stateIn<String?>(viewModelScope, keepAlive, null)
    fun setToolbarStyle(value: String) = viewModelScope.launch { settings.setToolbarStyle(value) }

    /** One of your saved verses for today: the same all day, a different one tomorrow. Null when none are saved. */
    val verseOfDay: StateFlow<Verse?> = repo.allVerses
        .map { all -> com.versesaver.app.data.VerseOfDay.pick(all, java.time.LocalDate.now().toEpochDay()) }
        .stateIn(viewModelScope, keepAlive, null)

    val landingHtml: StateFlow<String?> =
        settings.landingHtml.stateIn<String?>(viewModelScope, keepAlive, null)

    fun setLandingHtml(html: String) = viewModelScope.launch { settings.setLandingHtml(html) }

    // ----- Memory mode -----
    private val extras = AppDatabase.get(app).extrasDao()
    val memory: StateFlow<List<com.versesaver.app.data.MemoryProgress>> =
        extras.observeMemory().stateIn(viewModelScope, keepAlive, emptyList())

    /** How many verses are due for review today (changes at midnight when the screen is reopened). */
    val dueCount: StateFlow<Int> = MutableStateFlow(java.time.LocalDate.now().toEpochDay())
        .flatMapLatest { extras.observeDueCount(it) }
        .stateIn(viewModelScope, keepAlive, 0)

    suspend fun memoryOnce(verseId: Long) = extras.memory(verseId)
    fun rate(verseId: Long, rating: com.versesaver.app.data.Rating) = viewModelScope.launch {
        val today = java.time.LocalDate.now().toEpochDay()
        extras.saveMemory(com.versesaver.app.data.Memory.schedule(extras.memory(verseId), verseId, rating, today))
    }
    fun resetMemory(verseId: Long) = viewModelScope.launch { extras.resetMemory(verseId) }
    val memorizedByFolder: StateFlow<Map<Long, Int>> = extras.observeMemorizedByFolder()
        .map { list -> list.associate { it.folderId to it.memorized } }
        .stateIn(viewModelScope, keepAlive, emptyMap())

    /** Verses for a practice session: one verse, a folder (due first, then new), or everything due. */
    suspend fun sessionVerses(verseId: Long, folderId: Long): List<com.versesaver.app.data.Verse> {
        val today = java.time.LocalDate.now().toEpochDay()
        val progress = extras.allMemory().associateBy { it.verseId }
        return when {
            verseId > 0 -> listOfNotNull(extras.verse(verseId))
            folderId > 0 -> {
                val all = extras.versesIn(folderId)
                val due = all.filter { (progress[it.id]?.dueEpochDay ?: Long.MAX_VALUE) <= today }.sortedBy { progress[it.id]!!.dueEpochDay }
                val fresh = all.filter { it.id !in progress }
                (due + fresh).ifEmpty { all }
            }
            else -> extras.dueVerses(today)
        }
    }

    // ----- Search -----
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query
    fun setQuery(value: String) { _query.value = value }

    val results: StateFlow<List<Verse>> = _query
        .flatMapLatest { q -> if (q.isBlank()) flowOf(emptyList()) else repo.search(q.trim()) }
        .stateIn(viewModelScope, keepAlive, emptyList())

    // ----- Streams for individual screens -----
    fun folder(id: Long): Flow<Folder?> = repo.folder(id)
    fun verses(folderId: Long): Flow<List<Verse>> = repo.verses(folderId)
    fun verse(id: Long): Flow<Verse?> = repo.verse(id)

    // ----- Folder actions -----
    fun addFolder(name: String) = viewModelScope.launch { repo.addFolder(name) }
    /** Creates a folder and hands back its id. */
    fun addFolder(name: String, onCreated: (Long) -> Unit) = viewModelScope.launch { onCreated(repo.addFolder(name)) }
    fun renameFolder(id: Long, name: String) = viewModelScope.launch { repo.renameFolder(id, name) }
    fun deleteFolder(id: Long) = viewModelScope.launch { repo.deleteFolder(id) }
    fun setFolderPinned(id: Long, pinned: Boolean) = viewModelScope.launch { repo.setFolderPinned(id, pinned) }

    // ----- Verse actions -----
    fun addVerse(folderId: Long, reference: String, text: String, note: String, translation: String) =
        viewModelScope.launch {
            repo.addVerse(Verse(folderId = folderId, reference = reference, text = text, note = note, translation = translation))
        }

    fun updateVerse(verse: Verse) = viewModelScope.launch { repo.updateVerse(verse) }
    fun deleteVerse(id: Long) = viewModelScope.launch {
        com.versesaver.app.data.UndoDelete.verse(com.versesaver.app.data.AppDatabase.get(getApplication()), id)?.let { com.versesaver.app.data.UndoBar.show(it) }
    }
    fun setVersePinned(id: Long, pinned: Boolean) = viewModelScope.launch { repo.setVersePinned(id, pinned) }
    fun moveVerse(id: Long, folderId: Long) = viewModelScope.launch { repo.moveVerse(id, folderId) }
    /** A folder's verses in the order dragged, top to bottom. */
    fun reorderVerses(ids: List<Long>) = viewModelScope.launch { repo.reorder(ids) }
}
