package com.versesaver.app.data

import androidx.room.withTransaction

/** Single place the UI layer talks to for sermon notes and prayers. */
class NotesRepository(private val db: AppDatabase) {
    private val dao = db.notesDao()

    // Sermons
    val sermonCategories = dao.observeSermonCategories()
    val sermonNotes = dao.observeSermonNotes()
    val uncategorizedSermonNotes = dao.observeUncategorizedSermonNotes()
    val sermonCount = dao.observeSermonCount()
    fun sermonCategory(id: Long) = dao.observeSermonCategory(id)
    fun sermonNotesIn(categoryId: Long) = dao.observeSermonNotesIn(categoryId)
    suspend fun sermonNote(id: Long) = dao.getSermonNote(id)
    suspend fun sermonNoteCategoryIds(id: Long) = dao.getSermonNoteCategoryIds(id)

    suspend fun addSermonCategory(name: String) = dao.insertSermonCategory(SermonCategory(name = name))
    suspend fun renameSermonCategory(id: Long, name: String) = dao.renameSermonCategory(id, name)
    suspend fun setSermonCategoryPinned(id: Long, pinned: Boolean) = dao.setSermonCategoryPinned(id, pinned)

    /** Deleting a category never deletes notes: notes left with no category become uncategorized. */
    suspend fun deleteSermonCategory(id: Long) = dao.deleteSermonCategory(id)

    /** Saves a note and its categories together. No categories = an uncategorized (loose) note. */
    suspend fun saveSermonNote(note: SermonNote, categoryIds: List<Long>) = db.withTransaction {
        val id = if (note.id == 0L) dao.insertSermonNote(note) else {
            // editing never changes whether the note is pinned
            val pinned = dao.getSermonNote(note.id)?.pinned ?: note.pinned
            dao.updateSermonNote(note.copy(pinned = pinned)); note.id
        }
        dao.clearSermonNoteCategories(id)
        dao.insertSermonNoteCategories(categoryIds.distinct().map { SermonNoteCategory(id, it) })
        id
    }

    suspend fun deleteSermonNote(id: Long) = dao.deleteSermonNote(id)
    suspend fun setSermonNotePinned(id: Long, pinned: Boolean) = dao.setSermonNotePinned(id, pinned)

    // Prayers
    val prayerCategories = dao.observePrayerCategories()
    val pinnedPrayers = dao.observePinnedPrayers()
    val prayerCount = dao.observePrayerCount()
    fun prayerCategory(id: Long) = dao.observePrayerCategory(id)
    fun prayersIn(categoryId: Long) = dao.observePrayersIn(categoryId)
    suspend fun prayer(id: Long) = dao.getPrayer(id)

    suspend fun addPrayerCategory(name: String) = dao.insertPrayerCategory(PrayerCategory(name = name))
    suspend fun renamePrayerCategory(id: Long, name: String) = dao.renamePrayerCategory(id, name)
    suspend fun setPrayerCategoryPinned(id: Long, pinned: Boolean) = dao.setPrayerCategoryPinned(id, pinned)
    suspend fun deletePrayerCategory(id: Long) = dao.deletePrayerCategory(id)

    /** Returns the prayer's id (a new one for a new prayer). */
    suspend fun savePrayer(prayer: Prayer): Long {
        if (prayer.id == 0L) return dao.insertPrayer(prayer)
        // editing the title or text keeps its answered status and when it was created
        val old = dao.getPrayer(prayer.id)
        dao.updatePrayer(
            if (old == null) prayer
            else prayer.copy(createdAt = old.createdAt, answeredEpochDay = old.answeredEpochDay, answerNote = old.answerNote, verseRef = old.verseRef)
        )
        return prayer.id
    }
    suspend fun deletePrayer(id: Long) = dao.deletePrayer(id)
    suspend fun setPrayerPinned(id: Long, pinned: Boolean) = dao.setPrayerPinned(id, pinned)
}
