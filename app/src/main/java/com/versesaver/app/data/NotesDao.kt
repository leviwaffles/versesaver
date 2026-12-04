package com.versesaver.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface NotesDao {

    // ----- Sermon categories -----
    @Query(
        """SELECT c.id AS id, c.name AS name, COUNT(nc.noteId) AS itemCount, c.pinned AS pinned
           FROM sermon_categories c LEFT JOIN sermon_note_categories nc ON nc.categoryId = c.id
           GROUP BY c.id ORDER BY c.pinned DESC, c.name COLLATE NOCASE"""
    )
    fun observeSermonCategories(): Flow<List<CategoryWithCount>>

    @Query("SELECT * FROM sermon_categories WHERE id = :id")
    fun observeSermonCategory(id: Long): Flow<SermonCategory?>

    @Query("SELECT * FROM sermon_categories WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findSermonCategoryByName(name: String): SermonCategory?

    @Insert suspend fun insertSermonCategory(category: SermonCategory): Long
    @Update suspend fun updateSermonCategory(category: SermonCategory)
    @Query("UPDATE sermon_categories SET name = :name WHERE id = :id") suspend fun renameSermonCategory(id: Long, name: String)
    @Query("UPDATE sermon_categories SET pinned = :pinned WHERE id = :id") suspend fun setSermonCategoryPinned(id: Long, pinned: Boolean)
    @Query("DELETE FROM sermon_categories WHERE id = :id") suspend fun deleteSermonCategory(id: Long)

    // ----- Sermon notes -----
    @Query(
        """SELECT n.id AS id, n.title AS title, n.body AS body, n.dateEpochDay AS dateEpochDay,
                  COALESCE((SELECT GROUP_CONCAT(c.name, ', ')
                            FROM sermon_note_categories nc JOIN sermon_categories c ON c.id = nc.categoryId
                            WHERE nc.noteId = n.id), '') AS categoryNames, n.pinned AS pinned
           FROM sermon_notes n
           ORDER BY n.pinned DESC, n.dateEpochDay DESC, n.createdAt DESC"""
    )
    fun observeSermonNotes(): Flow<List<SermonNoteItem>>

    @Query(
        """SELECT n.id AS id, n.title AS title, n.body AS body, n.dateEpochDay AS dateEpochDay,
                  COALESCE((SELECT GROUP_CONCAT(c.name, ', ')
                            FROM sermon_note_categories nc JOIN sermon_categories c ON c.id = nc.categoryId
                            WHERE nc.noteId = n.id), '') AS categoryNames, n.pinned AS pinned
           FROM sermon_notes n
           WHERE n.id IN (SELECT noteId FROM sermon_note_categories WHERE categoryId = :categoryId)
           ORDER BY n.pinned DESC, n.dateEpochDay DESC, n.createdAt DESC"""
    )
    fun observeSermonNotesIn(categoryId: Long): Flow<List<SermonNoteItem>>

    @Query("SELECT * FROM sermon_notes WHERE id = :id")
    suspend fun getSermonNote(id: Long): SermonNote?

    @Query("SELECT categoryId FROM sermon_note_categories WHERE noteId = :noteId")
    suspend fun getSermonNoteCategoryIds(noteId: Long): List<Long>

    /** Notes with no category: shown loose under the "Uncategorized" header. */
    @Query(
        """SELECT n.id AS id, n.title AS title, n.body AS body, n.dateEpochDay AS dateEpochDay, '' AS categoryNames, n.pinned AS pinned
           FROM sermon_notes n
           WHERE n.id NOT IN (SELECT noteId FROM sermon_note_categories)
           ORDER BY n.pinned DESC, n.dateEpochDay DESC, n.createdAt DESC"""
    )
    fun observeUncategorizedSermonNotes(): Flow<List<SermonNoteItem>>

    @Query("SELECT COUNT(*) FROM sermon_notes")
    fun observeSermonCount(): Flow<Int>

    @Insert suspend fun insertSermonNote(note: SermonNote): Long
    @Update suspend fun updateSermonNote(note: SermonNote)
    @Query("UPDATE sermon_notes SET pinned = :pinned WHERE id = :id") suspend fun setSermonNotePinned(id: Long, pinned: Boolean)
    @Query("DELETE FROM sermon_notes WHERE id = :id") suspend fun deleteSermonNote(id: Long)

    @Query("DELETE FROM sermon_note_categories WHERE noteId = :noteId")
    suspend fun clearSermonNoteCategories(noteId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSermonNoteCategories(links: List<SermonNoteCategory>)

    // ----- Prayer categories -----
    @Query(
        """SELECT c.id AS id, c.name AS name, COUNT(p.id) AS itemCount, c.pinned AS pinned
           FROM prayer_categories c LEFT JOIN prayers p ON p.categoryId = c.id
           GROUP BY c.id ORDER BY c.pinned DESC, c.name COLLATE NOCASE"""
    )
    fun observePrayerCategories(): Flow<List<CategoryWithCount>>

    @Query("SELECT * FROM prayer_categories WHERE id = :id")
    fun observePrayerCategory(id: Long): Flow<PrayerCategory?>

    @Insert suspend fun insertPrayerCategory(category: PrayerCategory): Long
    @Update suspend fun updatePrayerCategory(category: PrayerCategory)
    @Query("UPDATE prayer_categories SET name = :name WHERE id = :id") suspend fun renamePrayerCategory(id: Long, name: String)
    @Query("UPDATE prayer_categories SET pinned = :pinned WHERE id = :id") suspend fun setPrayerCategoryPinned(id: Long, pinned: Boolean)
    @Query("DELETE FROM prayer_categories WHERE id = :id") suspend fun deletePrayerCategory(id: Long)

    // ----- Prayers -----
    @Query(
        """SELECT p.id AS id, p.title AS title, p.body AS body, p.pinned AS pinned,
                  p.categoryId AS categoryId, c.name AS categoryName, p.answeredEpochDay AS answeredEpochDay,
                  p.answerNote AS answerNote, p.verseRef AS verseRef, p.createdAt AS createdAt
           FROM prayers p INNER JOIN prayer_categories c ON c.id = p.categoryId
           WHERE p.pinned = 1
           ORDER BY p.createdAt DESC"""
    )
    fun observePinnedPrayers(): Flow<List<PrayerItem>>

    @Query(
        """SELECT p.id AS id, p.title AS title, p.body AS body, p.pinned AS pinned,
                  p.categoryId AS categoryId, c.name AS categoryName, p.answeredEpochDay AS answeredEpochDay,
                  p.answerNote AS answerNote, p.verseRef AS verseRef, p.createdAt AS createdAt
           FROM prayers p INNER JOIN prayer_categories c ON c.id = p.categoryId
           WHERE p.categoryId = :categoryId
           ORDER BY p.pinned DESC, p.createdAt DESC"""
    )
    fun observePrayersIn(categoryId: Long): Flow<List<PrayerItem>>

    @Query("SELECT * FROM prayers WHERE id = :id")
    suspend fun getPrayer(id: Long): Prayer?

    @Query("SELECT COUNT(*) FROM prayers")
    fun observePrayerCount(): Flow<Int>

    @Insert suspend fun insertPrayer(prayer: Prayer): Long
    @Update suspend fun updatePrayer(prayer: Prayer)
    @Query("DELETE FROM prayers WHERE id = :id") suspend fun deletePrayer(id: Long)
    @Query("UPDATE prayers SET pinned = :pinned WHERE id = :id") suspend fun setPrayerPinned(id: Long, pinned: Boolean)
}
