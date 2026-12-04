package com.versesaver.app.data

import android.content.Context
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The Bible kept in the app, finding mentions of verses, and which artworks may appear. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class BibleAndArtTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()

    @Before fun start() = OfflineBible.init(c)

    @Test fun everyChapterIsThere() = runBlocking {
        assertEquals(66, OfflineBible.BOOKS.size)
        for (id in OfflineBible.IDS) {
            var verses = 0
            OfflineBible.BOOKS.forEachIndexed { b, book ->
                for (ch in 1..book.chapters) {
                    val v = OfflineBible.chapter(id, b, ch)
                    assertTrue("$id ${book.name} $ch", !v.isNullOrEmpty())
                    verses += v!!.count { it.verse > 0 }
                    assertEquals("$id ${book.name} $ch in order", v.map { it.verse }.sorted(), v.map { it.verse })
                    assertTrue("$id ${book.name} $ch marks", v.none { it.text.contains('[') || it.text.contains('¶') || it.text.isBlank() })
                }
                assertNull(OfflineBible.chapter(id, b, book.chapters + 1))
            }
            assertTrue("$id $verses", verses in 31080..31102)
        }
    }

    @Test fun lookupsFindTheRightWords() = runBlocking {
        fun get(ref: String, id: String = "KJV") = runBlocking { OfflineBible.passage(id, ref) }
        assertTrue(get("John 3:16")!!.text.startsWith("For God so loved the world, that he gave his only begotten Son"))
        assertEquals("The LORD is my shepherd; I shall not want.", get("Psalm 23:1")!!.text)
        assertEquals(2, get("Phil 4:6-7")!!.verses.size)
        assertEquals(6, get("Psalm 23")!!.verses.size)
        assertEquals(31 + 3, get("Genesis 1:1-2:3")!!.verses.size)
        assertTrue(get("Jude 1:24")!!.text.contains("keep you from falling"))
        assertTrue(get("1 John 4:8", "WEB")!!.text.contains("God is love"))
        assertTrue(get("Song of Solomon 2:4", "ASV")!!.text.contains("banqueting-house"))
        assertNull(get("Philippians 8:10")); assertNull(get("John 3:99")); assertNull(get("Hello there"))
        assertEquals("A Psalm of David.", OfflineBible.chapter("KJV", OfflineBible.indexOf("PSA"), 23)!!.first().text)
        // Verse lookups elsewhere use it too, without internet.
        assertTrue(BibleApi.fetchPassage("John 11:35", "KJV", BibleChoice())!!.text == "Jesus wept.")
    }

    @Test fun selectionsReadWell() {
        assertEquals("16", OfflineBible.spans(listOf(16)))
        assertEquals("16-18, 21", OfflineBible.spans(listOf(18, 21, 16, 17)))
        assertEquals("Psalm 23", OfflineBible.title(OfflineBible.indexOf("PSA"), 23))
        assertEquals("1 John 4", OfflineBible.title(OfflineBible.indexOf("1JN"), 4))
    }

    @Test fun mentionsAreFoundHoweverWritten() {
        fun n(ref: String, text: String) = VerseLinks.mentions(ref, text).size
        assertEquals(1, n("Philippians 4:6", "Read Phil. 4:4-7 again."))
        assertEquals(1, n("Philippians 4:6-7", "see Philippians 4:7"))
        assertEquals(0, n("Philippians 4:6", "Philippians 4:8 and Ephesians 4:6"))
        assertEquals(1, n("Psalm 23:4", "All of Psalm 23 today"))
        assertEquals(1, n("1 John 4:8", "1 John 4:7-12"))
        assertEquals(0, n("John 4:8", "1 John 4:8"))
        assertEquals(2, n("Romans 8:28", "Romans 8:28 ... then Rom 8:26-30"))
        assertEquals(1, n("Genesis 2:1", "Genesis 1:26-2:3"))
        val m = VerseLinks.mentions("John 3:16", "Start at Jn 3:16 here").single()
        assertEquals("Jn 3:16", m.written); assertEquals(9, m.at)
        assertTrue(VerseLinks.overlap("Psalm 40:1", "Psalm 40:1-3")); assertFalse(VerseLinks.overlap("Psalm 40:1", "Psalm 41:1")); assertFalse(VerseLinks.overlap("x", "Psalm 1"))
    }

    @Test fun onlyChristianPicturesGetThrough() {
        fun ok(title: String, subjects: String = "", words: String = "", medium: String = "oil on canvas", faith: Boolean = true, s: ArtSubject = ArtSubject("x", "x")) =
            ArtRules.keep(s, faith, title, subjects, words, medium)
        assertTrue(ok("The Last Supper")); assertTrue(ok("Saint Francis in Prayer")); assertTrue(ok("Job", "biblical"))
        for (faith in listOf(true, false)) {
            for (bad in listOf("Krishna and the Gopis", "Seated Buddha", "Shiva as Lord of Dance", "Ganesha", "Venus and Adonis", "Apollo and Daphne", "The Judgment of Paris", "Bacchanal", "Head of Horus",
                "Hercules and the Hydra", "Diana Bathing", "A Page from the Qur'an", "Guanyin", "Zeus", "Nymph and Satyr", "Christ and the Pagan Gods")) assertFalse(bad, ok(bad, faith = faith))
            for (thing in listOf("Chalice", "Jar with Saints", "Vase", "Communion Cup", "Plate with the Last Supper", "Bowl")) assertFalse(thing, ok(thing, faith = faith))
            assertFalse(ok("Madonna and Child", words = "Mughal India", faith = faith))
        }
        assertFalse(ok("View of Cotopaxi")); assertTrue(ok("View of Cotopaxi", faith = false))
        val glass = ArtSearch.SUBJECTS.first { it.glass }
        assertTrue(ok("Saint Catherine with a Kneeling Male Donor", medium = "pot metal, white glass with silver stain", s = glass))
        assertTrue(ok("Two Windows Depicting the Annunciation", medium = "glass church", s = glass))
        assertFalse(ok("Vase", medium = "favrile glass", s = glass)); assertFalse(ok("Poppy Inkwell", medium = "favrile glass mosaic", s = glass))
        assertFalse(ok("Heraldic Panel of Franz Buder", medium = "Glass, silver stain", s = glass)); assertFalse(ok("Goblet with Saints", medium = "stained glass", s = glass))
        assertFalse(ok("Saint Peter", medium = "oil on canvas", s = glass))
    }

    /** With -Pcards=… and internet: prints what each subject really returns, to read through. */
    @Test fun showLiveResults() = runBlocking {
        assumeTrue(System.getProperty("art.live") != null)
        for (s in ArtSearch.SUBJECTS) {
            val p = ArtSearch.subject(s, 0, true)
            println("ART ${s.name}: ${p.items.size} more=${p.more}")
            p.items.forEach { println("ART    ${it.source.take(4)} | ${it.title.take(70)} | ${it.date}") }
        }
        assertNotNull(ArtSearch.SUBJECTS)
    }
}
