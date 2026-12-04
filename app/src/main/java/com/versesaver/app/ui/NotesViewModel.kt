package com.versesaver.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.versesaver.app.data.AppDatabase
import com.versesaver.app.data.CategoryWithCount
import com.versesaver.app.data.NotesRepository
import com.versesaver.app.data.Prayer
import com.versesaver.app.data.PrayerCategory
import com.versesaver.app.data.PrayerItem
import com.versesaver.app.data.SermonCategory
import com.versesaver.app.data.SermonNote
import com.versesaver.app.data.SermonNoteItem
import com.versesaver.app.importer.ImportDraft
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Sermon notes, prayers and the scan/PDF import draft. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class NotesViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = NotesRepository(AppDatabase.get(app))
    private val keepAlive = SharingStarted.WhileSubscribed(5_000)

    // ===== Sermon notes (null = still loading) =====
    val sermonCategories: StateFlow<List<CategoryWithCount>?> =
        repo.sermonCategories.stateIn<List<CategoryWithCount>?>(viewModelScope, keepAlive, null)
    val sermonNotes: StateFlow<List<SermonNoteItem>?> =
        repo.sermonNotes.stateIn<List<SermonNoteItem>?>(viewModelScope, keepAlive, null)
    /** Notes with no category, listed loose under the "Uncategorized" header. */
    val uncategorizedSermonNotes: StateFlow<List<SermonNoteItem>> =
        repo.uncategorizedSermonNotes.stateIn(viewModelScope, keepAlive, emptyList())
    val sermonCount: StateFlow<Int> = repo.sermonCount.stateIn(viewModelScope, keepAlive, 0)

    fun sermonCategory(id: Long): Flow<SermonCategory?> = repo.sermonCategory(id)
    fun sermonNotesIn(categoryId: Long): Flow<List<SermonNoteItem>> = repo.sermonNotesIn(categoryId)
    suspend fun sermonNoteOnce(id: Long): SermonNote? = repo.sermonNote(id)
    suspend fun sermonNoteCategoryIds(id: Long): List<Long> = repo.sermonNoteCategoryIds(id)

    /** Creates a category and reports its new id (used by "New category" inside pickers). */
    fun addSermonCategory(name: String, onCreated: (Long) -> Unit = {}) = viewModelScope.launch {
        onCreated(repo.addSermonCategory(name))
    }
    fun renameSermonCategory(id: Long, name: String) = viewModelScope.launch { repo.renameSermonCategory(id, name) }
    fun deleteSermonCategory(id: Long) = viewModelScope.launch { repo.deleteSermonCategory(id) }
    fun setSermonCategoryPinned(id: Long, pinned: Boolean) = viewModelScope.launch { repo.setSermonCategoryPinned(id, pinned) }

    /** [id] = 0 creates a new note. An empty [categoryIds] leaves the note uncategorized. */
    fun saveSermonNote(id: Long, categoryIds: List<Long>, title: String, body: String, epochDay: Long, source: String, onSaved: (Long) -> Unit = {}) =
        viewModelScope.launch {
            onSaved(repo.saveSermonNote(
                SermonNote(id = id, title = title, body = body, dateEpochDay = epochDay, source = source),
                categoryIds
            ))
        }
    fun deleteSermonNote(id: Long) = viewModelScope.launch {
        com.versesaver.app.data.UndoDelete.sermonNote(AppDatabase.get(getApplication()), id)?.let { com.versesaver.app.data.UndoBar.show(it) }
    }
    fun setSermonNotePinned(id: Long, pinned: Boolean) = viewModelScope.launch { repo.setSermonNotePinned(id, pinned) }

    // ===== Prayers =====
    val prayerCategories: StateFlow<List<CategoryWithCount>?> =
        repo.prayerCategories.stateIn<List<CategoryWithCount>?>(viewModelScope, keepAlive, null)
    val pinnedPrayers: StateFlow<List<PrayerItem>?> =
        repo.pinnedPrayers.stateIn<List<PrayerItem>?>(viewModelScope, keepAlive, null)
    val prayerCount: StateFlow<Int> = repo.prayerCount.stateIn(viewModelScope, keepAlive, 0)

    fun prayerCategory(id: Long): Flow<PrayerCategory?> = repo.prayerCategory(id)
    fun prayersIn(categoryId: Long): Flow<List<PrayerItem>> = repo.prayersIn(categoryId)
    suspend fun prayerOnce(id: Long): Prayer? = repo.prayer(id)

    fun addPrayerCategory(name: String, onCreated: (Long) -> Unit = {}) = viewModelScope.launch {
        onCreated(repo.addPrayerCategory(name))
    }
    fun renamePrayerCategory(id: Long, name: String) = viewModelScope.launch { repo.renamePrayerCategory(id, name) }
    fun deletePrayerCategory(id: Long) = viewModelScope.launch { repo.deletePrayerCategory(id) }
    fun setPrayerCategoryPinned(id: Long, pinned: Boolean) = viewModelScope.launch { repo.setPrayerCategoryPinned(id, pinned) }

    fun savePrayer(id: Long, categoryId: Long, title: String, body: String, pinned: Boolean, onSaved: (Long) -> Unit = {}) =
        viewModelScope.launch {
            onSaved(repo.savePrayer(Prayer(id = id, categoryId = categoryId, title = title, body = body, pinned = pinned)))
        }
    fun deletePrayer(id: Long) = viewModelScope.launch {
        com.versesaver.app.data.UndoDelete.prayer(AppDatabase.get(getApplication()), id)?.let { com.versesaver.app.data.UndoBar.show(it) }
    }
    fun setPrayerPinned(id: Long, pinned: Boolean) = viewModelScope.launch { repo.setPrayerPinned(id, pinned) }

    // ===== Daily prayers, the prayer log and answered prayers =====
    private val extras = AppDatabase.get(app).extrasDao()
    private val settings = com.versesaver.app.data.SettingsRepository(app)
    private val day = kotlinx.coroutines.flow.MutableStateFlow(com.versesaver.app.data.DailyPrayers.today())

    /** Today's list: the picked prayers in order, and which of them were prayed today. */
    data class Today(val day: Long, val prayers: List<PrayerItem>, val prayed: Set<Long>)

    val today: StateFlow<Today?> = day.flatMapLatest { d ->
        combine(settings.dailyPick, extras.observeAllPrayers(), extras.observePrayedOn(d)) { pick, all, prayed ->
            if (pick == null || pick.day != d) null
            else {
                val byId = all.associateBy { it.id }
                Today(d, pick.ids.mapNotNull { byId[it] }.filter { it.answeredEpochDay == null }, prayed.toSet())
            }
        }
    }.stateIn(viewModelScope, keepAlive, null)

    /** Picks today's prayers if not done yet, and rolls over to a new day after midnight. */
    fun refreshToday() = viewModelScope.launch {
        val d = com.versesaver.app.data.DailyPrayers.today()
        com.versesaver.app.data.DailyPrayers.ensurePick(getApplication(), d)
        day.value = d
    }

    fun setPrayed(prayerId: Long, prayed: Boolean) = viewModelScope.launch {
        val d = day.value
        if (prayed) extras.logPrayer(com.versesaver.app.data.PrayerLog(prayerId = prayerId, epochDay = d)) else extras.unlogPrayer(prayerId, d)
    }

    /** "Pray another": the next prayer in the rotation joins today. Calls back false when none is left. */
    fun prayAnother(done: (Boolean) -> Unit = {}) = viewModelScope.launch {
        done(com.versesaver.app.data.DailyPrayers.addAnother(getApplication(), day.value))
    }

    val answered: StateFlow<List<PrayerItem>?> = extras.observeAnswered().stateIn(viewModelScope, keepAlive, null)
    val answeredCount: StateFlow<Int> = extras.observeAnsweredCount().stateIn(viewModelScope, keepAlive, 0)
    val prayerStats: StateFlow<Map<Long, com.versesaver.app.data.PrayerStats>> =
        extras.observePrayerStats().map { l -> l.associateBy { it.prayerId } }.stateIn(viewModelScope, keepAlive, emptyMap())

    fun setAnswered(prayerId: Long, day: Long?, note: String, verseRef: String) = viewModelScope.launch {
        extras.setAnswered(prayerId, day, note.trim(), verseRef.trim())
    }

    // ===== Last Sunday =====
    val lastSundaySettings = settings.lastSunday.stateIn(viewModelScope, keepAlive, null)
    val recentNote: StateFlow<com.versesaver.app.data.SermonNote?> = day.flatMapLatest { d ->
        val (from, to) = com.versesaver.app.data.LastSunday.window(d)
        extras.observeRecentNote(from, to)
    }.stateIn(viewModelScope, keepAlive, null)

    fun hideLastSunday(noteId: Long) = viewModelScope.launch {
        settings.setLastSunday(settings.lastSunday.first().copy(hiddenNoteId = noteId))
    }

    // ===== Text handed over from the start screen's Notes box =====
    // Opened in a new prayer or sermon note; the box is emptied once that is saved.
    private var landingHandoff: String? = null
    fun handOffLanding(html: String) { landingHandoff = html }
    fun takeLandingHandoff(): String? = landingHandoff.also { landingHandoff = null }
    fun clearLanding() = viewModelScope.launch { settings.setLandingHtml("") }

    // ===== Import draft (scan / PDF result waiting in the editable preview) =====
    private var draft: ImportDraft? = null
    fun setDraft(value: ImportDraft) { draft = value }
    fun takeDraft(): ImportDraft? = draft.also { draft = null }
}
