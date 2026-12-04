package com.versesaver.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VerseSaverDao {

    // ----- Folders -----
    @Query(
        """SELECT f.id AS id, f.name AS name, COUNT(v.id) AS verseCount, f.pinned AS pinned
           FROM folders f LEFT JOIN verses v ON v.folderId = f.id
           GROUP BY f.id ORDER BY f.pinned DESC, f.name COLLATE NOCASE"""
    )
    fun observeFolders(): Flow<List<FolderWithCount>>

    @Query("SELECT * FROM folders WHERE id = :id")
    fun observeFolder(id: Long): Flow<Folder?>

    @Insert suspend fun insertFolder(folder: Folder): Long
    @Update suspend fun updateFolder(folder: Folder)
    @Query("UPDATE folders SET name = :name WHERE id = :id") suspend fun renameFolder(id: Long, name: String)
    @Query("UPDATE folders SET pinned = :pinned WHERE id = :id") suspend fun setFolderPinned(id: Long, pinned: Boolean)
    @Query("DELETE FROM folders WHERE id = :id") suspend fun deleteFolder(id: Long)

    @Query("SELECT COUNT(*) FROM verses")
    fun observeVerseCount(): Flow<Int>

    // ----- Verses -----
    @Query("SELECT * FROM verses WHERE folderId = :folderId ORDER BY pinned DESC, createdAt DESC")
    fun observeVerses(folderId: Long): Flow<List<Verse>>

    @Query("SELECT * FROM verses ORDER BY id")
    fun observeAllVerses(): Flow<List<Verse>>

    @Query("SELECT * FROM verses WHERE id = :id")
    fun observeVerse(id: Long): Flow<Verse?>

    @Query(
        """SELECT * FROM verses
           WHERE reference LIKE '%' || :query || '%' OR text LIKE '%' || :query || '%'
              OR note LIKE '%' || :query || '%'
           ORDER BY reference COLLATE NOCASE"""
    )
    fun search(query: String): Flow<List<Verse>>

    @Insert suspend fun insertVerse(verse: Verse): Long
    @Update suspend fun updateVerse(verse: Verse)
    @Query("DELETE FROM verses WHERE id = :id") suspend fun deleteVerse(id: Long)
    @Query("UPDATE verses SET pinned = :pinned WHERE id = :id") suspend fun setVersePinned(id: Long, pinned: Boolean)
    @Query("UPDATE verses SET folderId = :folderId WHERE id = :id") suspend fun moveVerse(id: Long, folderId: Long)
}
