package com.versesaver.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Memory progress, the prayer log, answered prayers, and whole-table reads for backups. */
@Dao
interface ExtrasDao {

    // ----- Memory progress -----
    @Query("SELECT * FROM memory_progress")
    fun observeMemory(): Flow<List<MemoryProgress>>

    @Query("SELECT * FROM memory_progress WHERE verseId = :verseId")
    suspend fun memory(verseId: Long): MemoryProgress?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveMemory(progress: MemoryProgress)

    @Query("DELETE FROM memory_progress WHERE verseId = :verseId")
    suspend fun resetMemory(verseId: Long)

    /** Verses with progress that are due today or earlier. */
    @Query("SELECT COUNT(*) FROM memory_progress WHERE dueEpochDay <= :today")
    fun observeDueCount(today: Long): Flow<Int>

    @Query("SELECT * FROM verses")
    suspend fun allVerses(): List<Verse>

    @Query("SELECT * FROM verses WHERE folderId = :folderId ORDER BY createdAt")
    suspend fun versesIn(folderId: Long): List<Verse>

    @Query("SELECT * FROM verses WHERE id = :id")
    suspend fun verse(id: Long): Verse?

    /** Verses that are due for review (progress due on or before [today]). */
    @Query("SELECT v.* FROM verses v JOIN memory_progress m ON m.verseId = v.id WHERE m.dueEpochDay <= :today ORDER BY m.dueEpochDay")
    suspend fun dueVerses(today: Long): List<Verse>

    /** Memorized verses per folder (interval of 21 days or more). */
    @Query("SELECT v.folderId AS folderId, COUNT(*) AS memorized FROM memory_progress m JOIN verses v ON v.id = m.verseId WHERE m.intervalDays >= 21 GROUP BY v.folderId")
    fun observeMemorizedByFolder(): Flow<List<FolderMemorized>>

    // ----- Prayer log -----
    @Insert suspend fun logPrayer(log: PrayerLog): Long

    @Query("DELETE FROM prayer_log WHERE prayerId = :prayerId AND epochDay = :day")
    suspend fun unlogPrayer(prayerId: Long, day: Long)

    @Query("SELECT prayerId FROM prayer_log WHERE epochDay = :day")
    fun observePrayedOn(day: Long): Flow<List<Long>>

    @Query("SELECT prayerId AS prayerId, COUNT(*) AS times, MAX(epochDay) AS lastDay FROM prayer_log GROUP BY prayerId")
    fun observePrayerStats(): Flow<List<PrayerStats>>

    @Query("SELECT prayerId AS prayerId, COUNT(*) AS times, MAX(epochDay) AS lastDay FROM prayer_log GROUP BY prayerId")
    suspend fun prayerStats(): List<PrayerStats>

    @Query("SELECT :prayerId AS prayerId, COUNT(*) AS times, MAX(epochDay) AS lastDay FROM prayer_log WHERE prayerId = :prayerId")
    fun observeStatsFor(prayerId: Long): Flow<PrayerStats>

    // ----- Answered prayers -----
    @Query("UPDATE prayers SET answeredEpochDay = :day, answerNote = :note, verseRef = :verseRef WHERE id = :id")
    suspend fun setAnswered(id: Long, day: Long?, note: String, verseRef: String)

    @Query(
        """SELECT p.id AS id, p.title AS title, p.body AS body, p.pinned AS pinned,
                  p.categoryId AS categoryId, c.name AS categoryName, p.answeredEpochDay AS answeredEpochDay,
                  p.answerNote AS answerNote, p.verseRef AS verseRef, p.createdAt AS createdAt
           FROM prayers p INNER JOIN prayer_categories c ON c.id = p.categoryId
           WHERE p.answeredEpochDay IS NOT NULL
           ORDER BY p.answeredEpochDay DESC, p.id DESC"""
    )
    fun observeAnswered(): Flow<List<PrayerItem>>

    @Query("SELECT COUNT(*) FROM prayers WHERE answeredEpochDay IS NOT NULL")
    fun observeAnsweredCount(): Flow<Int>

    /** Every prayer still being prayed for, with its category, for the daily list. */
    @Query(
        """SELECT p.id AS id, p.title AS title, p.body AS body, p.pinned AS pinned,
                  p.categoryId AS categoryId, c.name AS categoryName, p.answeredEpochDay AS answeredEpochDay,
                  p.answerNote AS answerNote, p.verseRef AS verseRef, p.createdAt AS createdAt
           FROM prayers p INNER JOIN prayer_categories c ON c.id = p.categoryId
           WHERE p.answeredEpochDay IS NULL"""
    )
    suspend fun openPrayers(): List<PrayerItem>

    @Query(
        """SELECT p.id AS id, p.title AS title, p.body AS body, p.pinned AS pinned,
                  p.categoryId AS categoryId, c.name AS categoryName, p.answeredEpochDay AS answeredEpochDay,
                  p.answerNote AS answerNote, p.verseRef AS verseRef, p.createdAt AS createdAt
           FROM prayers p INNER JOIN prayer_categories c ON c.id = p.categoryId"""
    )
    fun observeAllPrayers(): Flow<List<PrayerItem>>

    // ----- Last Sunday: the newest note dated on or after a day -----
    @Query("SELECT * FROM sermon_notes WHERE dateEpochDay >= :fromDay AND dateEpochDay <= :toDay ORDER BY dateEpochDay DESC, createdAt DESC LIMIT 1")
    fun observeRecentNote(fromDay: Long, toDay: Long): Flow<SermonNote?>

    // ----- Whole tables, for backup / restore -----
    @Query("SELECT * FROM folders") suspend fun allFolders(): List<Folder>
    @Query("SELECT * FROM sermon_categories") suspend fun allSermonCategories(): List<SermonCategory>
    @Query("SELECT * FROM sermon_notes") suspend fun allSermonNotes(): List<SermonNote>
    @Query("SELECT * FROM sermon_note_categories") suspend fun allSermonLinks(): List<SermonNoteCategory>
    @Query("SELECT * FROM prayer_categories") suspend fun allPrayerCategories(): List<PrayerCategory>
    @Query("SELECT * FROM prayers") suspend fun allPrayers(): List<Prayer>
    @Query("SELECT * FROM memory_progress") suspend fun allMemory(): List<MemoryProgress>
    @Query("SELECT * FROM prayer_log") suspend fun allPrayerLog(): List<PrayerLog>

    // ----- Copies kept for Undo after a delete -----
    @Query("SELECT * FROM prayer_log WHERE prayerId = :prayerId") suspend fun prayerLogFor(prayerId: Long): List<PrayerLog>
    @Query("SELECT * FROM sermon_note_categories WHERE noteId = :noteId") suspend fun sermonLinksFor(noteId: Long): List<SermonNoteCategory>
    @Query("SELECT * FROM verses WHERE id = :id") suspend fun verseById(id: Long): Verse?

    @Insert suspend fun insertFolder(f: Folder): Long
    @Insert suspend fun insertVerse(v: Verse): Long
    @Insert suspend fun insertSermonCategory(c: SermonCategory): Long
    @Insert suspend fun insertSermonNote(n: SermonNote): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertSermonLink(l: SermonNoteCategory)
    @Insert suspend fun insertPrayerCategory(c: PrayerCategory): Long
    @Insert suspend fun insertPrayer(p: Prayer): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertMemory(m: MemoryProgress)
    @Insert suspend fun insertPrayerLog(l: PrayerLog): Long

    @Query("DELETE FROM folders") suspend fun clearFolders()
    @Query("DELETE FROM sermon_note_categories") suspend fun clearSermonLinks()
    @Query("DELETE FROM sermon_notes") suspend fun clearSermonNotes()
    @Query("DELETE FROM sermon_categories") suspend fun clearSermonCategories()
    @Query("DELETE FROM prayer_categories") suspend fun clearPrayerCategories()
}
