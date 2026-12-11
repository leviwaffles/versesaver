package com.versesaver.app.data

/** Single place the UI layer talks to for folder and verse data. */
class VerseRepository(private val dao: VerseSaverDao) {
    val folders = dao.observeFolders()
    val verseCount = dao.observeVerseCount()
    fun folder(id: Long) = dao.observeFolder(id)
    fun verses(folderId: Long) = dao.observeVerses(folderId)
    fun verse(id: Long) = dao.observeVerse(id)
    val allVerses = dao.observeAllVerses()
    fun search(query: String) = dao.search(query)

    suspend fun addFolder(name: String) = dao.insertFolder(Folder(name = name))
    suspend fun renameFolder(id: Long, name: String) = dao.renameFolder(id, name)
    suspend fun setFolderPinned(id: Long, pinned: Boolean) = dao.setFolderPinned(id, pinned)
    suspend fun deleteFolder(id: Long) = dao.deleteFolder(id)

    suspend fun addVerse(verse: Verse) = dao.insertVerse(verse.copy(position = dao.topPosition(verse.folderId)))
    suspend fun updateVerse(verse: Verse) = dao.updateVerse(verse)
    suspend fun deleteVerse(id: Long) = dao.deleteVerse(id)
    suspend fun setVersePinned(id: Long, pinned: Boolean) = dao.setVersePinned(id, pinned)
    suspend fun moveVerse(id: Long, folderId: Long) = dao.moveVerse(id, folderId)
    suspend fun reorder(ids: List<Long>) = dao.reorder(ids)
}
