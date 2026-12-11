package com.versesaver.app.data

import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Verses keep the order they're put in, and phones on the old database keep theirs after the update. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class VerseOrderTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()

    private fun db(name: String) = Room.databaseBuilder(c, AppDatabase::class.java, name)
        .addMigrations(AppDatabase.MIGRATION_6_7).allowMainThreadQueries().build()

    @Test fun theUpdateKeepsEachFolderInTheOrderItShowed() = runBlocking {
        val name = "order-test.db"
        c.deleteDatabase(name)
        // A database as it was before 2.29: made now, then the new column taken off and marked version 6.
        db(name).apply {
            val d = dao()
            val a = d.insertFolder(Folder(name = "A"))
            val b = d.insertFolder(Folder(name = "B"))
            listOf(100L to "A1", 300L to "A3", 200L to "A2").forEach { (t, r) -> d.insertVerse(Verse(folderId = a, reference = r, text = r, createdAt = t)) }
            d.insertVerse(Verse(folderId = a, reference = "Apinned", text = "p", createdAt = 50, pinned = true))
            listOf(10L to "B1", 20L to "B2").forEach { (t, r) -> d.insertVerse(Verse(folderId = b, reference = r, text = r, createdAt = t)) }
            openHelper.writableDatabase.apply {
                execSQL("ALTER TABLE verses DROP COLUMN position")
                version = 6
            }
            close()
        }
        // Opening it runs the update, and Room checks the result matches what the app expects.
        val after = db(name)
        val d = after.dao()
        val folders = d.observeFolders().first().associate { it.name to it.id }
        assertEquals(listOf("Apinned", "A3", "A2", "A1"), d.observeVerses(folders["A"]!!).first().map { it.reference })
        assertEquals(listOf("B2", "B1"), d.observeVerses(folders["B"]!!).first().map { it.reference })
        after.close()
    }

    @Test fun movingAddingAndMovingBetweenFolders() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(c, AppDatabase::class.java).allowMainThreadQueries().build()
        val repo = VerseRepository(db.dao())
        val a = repo.addFolder("A")
        val b = repo.addFolder("B")
        for (r in listOf("1", "2", "3")) repo.addVerse(Verse(folderId = a, reference = r, text = r))
        fun order(f: Long) = runBlocking { repo.verses(f).first().map { it.reference } }
        assertEquals(listOf("3", "2", "1"), order(a)) // newest first, as before
        val ids = repo.verses(a).first().associate { it.reference to it.id }
        repo.reorder(listOf(ids["1"]!!, ids["3"]!!, ids["2"]!!))
        assertEquals(listOf("1", "3", "2"), order(a))
        repo.addVerse(Verse(folderId = a, reference = "4", text = "4"))
        assertEquals(listOf("4", "1", "3", "2"), order(a)) // a new one goes on top
        repo.moveVerse(ids["3"]!!, b)
        repo.addVerse(Verse(folderId = b, reference = "5", text = "5"))
        assertEquals(listOf("5", "3"), order(b))
        assertEquals(listOf("4", "1", "2"), order(a))
        db.close()
    }

    @Test fun backupsKeepTheOrder() {
        val v = Verse(id = 1, folderId = 2, reference = "John 3:16", text = "x", position = 7)
        val text = """{"app":"VerseSaver","formatVersion":1,"folders":[{"id":2,"name":"A"}],"verses":[{"id":1,"folderId":2,"reference":"John 3:16","text":"x","position":7}]}"""
        assertEquals(7, Backup.parse(text).verses.single().position)
        assertEquals(0, Backup.parse(text.replace(",\"position\":7", "")).verses.single().position)
        assertEquals(7, v.position)
    }
}
