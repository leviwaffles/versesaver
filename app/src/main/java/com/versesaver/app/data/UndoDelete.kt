package com.versesaver.app.data

import androidx.room.withTransaction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Deleting a prayer, note or verse keeps a copy of it (and the rows that go with it: prayer log,
 * note categories, memory progress) so the Undo bar can put it back exactly as it was, same id.
 */
class Deleted(val label: String, private val restoreBlock: suspend () -> Unit) {
    fun restore() { scope.launch { restoreBlock() } }
    private companion object { val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO) }
}

/** The most recent delete, shown as "… deleted  Undo" at the bottom of the screen. */
object UndoBar {
    private val _current = MutableStateFlow<Deleted?>(null)
    val current: StateFlow<Deleted?> = _current
    fun show(deleted: Deleted) { _current.value = deleted }
    fun clear(deleted: Deleted) { if (_current.value === deleted) _current.value = null }
}

object UndoDelete {
    suspend fun prayer(db: AppDatabase, id: Long): Deleted? = db.withTransaction {
        val notes = db.notesDao(); val extras = db.extrasDao()
        val prayer = notes.getPrayer(id) ?: return@withTransaction null
        val log = extras.prayerLogFor(id)
        notes.deletePrayer(id)
        Deleted("Prayer deleted") {
            db.withTransaction { extras.insertPrayer(prayer); log.forEach { extras.insertPrayerLog(it) } }
        }
    }

    suspend fun sermonNote(db: AppDatabase, id: Long): Deleted? = db.withTransaction {
        val notes = db.notesDao(); val extras = db.extrasDao()
        val note = notes.getSermonNote(id) ?: return@withTransaction null
        val links = extras.sermonLinksFor(id)
        notes.deleteSermonNote(id)
        Deleted("Note deleted") {
            db.withTransaction { extras.insertSermonNote(note); links.forEach { extras.insertSermonLink(it) } }
        }
    }

    suspend fun verse(db: AppDatabase, id: Long): Deleted? = db.withTransaction {
        val extras = db.extrasDao()
        val verse = extras.verseById(id) ?: return@withTransaction null
        val memory = extras.memory(id)
        db.dao().deleteVerse(id)
        Deleted("Verse deleted") {
            db.withTransaction { extras.insertVerse(verse); memory?.let { extras.insertMemory(it) } }
        }
    }
}
