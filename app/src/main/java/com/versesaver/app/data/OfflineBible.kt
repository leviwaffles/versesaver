package com.versesaver.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A book of the Bible: its code ("JHN"), name and number of chapters. */
data class BibleBook(val code: String, val name: String, val chapters: Int)

/**
 * The King James, World English and American Standard versions, kept inside the app (assets/bible:
 * one file per book, from ebible.org, public domain), so they read without internet. Verse 0 of a
 * psalm is its title ("A Psalm of David.").
 */
object OfflineBible {
    val IDS = listOf("KJV", "WEB", "ASV")
    fun has(id: String) = id.uppercase() in IDS

    val BOOKS: List<BibleBook> = (
        "GEN Genesis 50|EXO Exodus 40|LEV Leviticus 27|NUM Numbers 36|DEU Deuteronomy 34|JOS Joshua 24|JDG Judges 21|RUT Ruth 4|1SA 1 Samuel 31|2SA 2 Samuel 24|" +
            "1KI 1 Kings 22|2KI 2 Kings 25|1CH 1 Chronicles 29|2CH 2 Chronicles 36|EZR Ezra 10|NEH Nehemiah 13|EST Esther 10|JOB Job 42|PSA Psalms 150|PRO Proverbs 31|" +
            "ECC Ecclesiastes 12|SNG Song of Solomon 8|ISA Isaiah 66|JER Jeremiah 52|LAM Lamentations 5|EZK Ezekiel 48|DAN Daniel 12|HOS Hosea 14|JOL Joel 3|AMO Amos 9|" +
            "OBA Obadiah 1|JON Jonah 4|MIC Micah 7|NAM Nahum 3|HAB Habakkuk 3|ZEP Zephaniah 3|HAG Haggai 2|ZEC Zechariah 14|MAL Malachi 4|" +
            "MAT Matthew 28|MRK Mark 16|LUK Luke 24|JHN John 21|ACT Acts 28|ROM Romans 16|1CO 1 Corinthians 16|2CO 2 Corinthians 13|GAL Galatians 6|EPH Ephesians 6|" +
            "PHP Philippians 4|COL Colossians 4|1TH 1 Thessalonians 5|2TH 2 Thessalonians 3|1TI 1 Timothy 6|2TI 2 Timothy 4|TIT Titus 3|PHM Philemon 1|HEB Hebrews 13|" +
            "JAS James 5|1PE 1 Peter 5|2PE 2 Peter 3|1JN 1 John 5|2JN 2 John 1|3JN 3 John 1|JUD Jude 1|REV Revelation 22"
        ).split('|').map { row ->
        BibleBook(row.substringBefore(' '), row.substringAfter(' ').substringBeforeLast(' '), row.substringAfterLast(' ').toInt())
    }

    fun indexOf(code: String) = BOOKS.indexOfFirst { it.code == code }

    /** "Psalm 23" (one psalm), "John 3". */
    fun title(book: Int, chapter: Int): String = (if (BOOKS[book].code == "PSA") "Psalm" else BOOKS[book].name) + " " + chapter

    /** Set once when the app starts, so verse lookups anywhere can read the files. */
    @Volatile private var app: Context? = null
    fun init(context: Context) { app = context.applicationContext }

    private val cache = object : LinkedHashMap<String, Map<Int, List<VerseNum>>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Map<Int, List<VerseNum>>>?) = size > 6
    }

    /** A whole book by chapter, read once and kept while it's being read. */
    private fun book(id: String, index: Int): Map<Int, List<VerseNum>>? {
        val key = id.lowercase() + index
        synchronized(cache) { cache[key] }?.let { return it }
        val c = app ?: return null
        return try {
            val verses = c.assets.open("bible/%s/%02d.txt".format(id.lowercase(), index + 1)).bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.mapNotNull { l ->
                    val tab = l.indexOf('\t')
                    val colon = l.indexOf(':')
                    if (tab < 0 || colon !in 1 until tab) null
                    else VerseNum(l.substring(0, colon).toInt(), l.substring(colon + 1, tab).toInt(), l.substring(tab + 1))
                }.toList()
            }.groupBy { it.chapter }
            synchronized(cache) { cache[key] = verses }
            verses
        } catch (e: Exception) { null }
    }

    /** A chapter's verses (verse 0 = a psalm's title), or null when it isn't there. */
    suspend fun chapter(id: String, book: Int, chapter: Int): List<VerseNum>? = withContext(Dispatchers.IO) { book(id, book)?.get(chapter) }

    /** A reference like "John 3:16", "Philippians 4:6-7", "Genesis 1:1-2:3" or "Psalm 23"; null when it isn't one, or isn't there. */
    suspend fun passage(id: String, reference: String): Passage? {
        val r = ApiBible.parseRef(reference.trim()) ?: return null
        val b = indexOf(r.book)
        if (b < 0) return null
        return withContext(Dispatchers.IO) {
            val all = book(id, b) ?: return@withContext null
            val lastChapter = r.endChapter ?: r.chapter
            val verses = (r.chapter..lastChapter).flatMap { c -> all[c].orEmpty() }.filter { v ->
                v.verse > 0 && when {
                    r.verse == null -> true
                    r.endVerse == null -> v.verse == r.verse
                    else -> (v.chapter > r.chapter || v.verse >= r.verse) && (v.chapter < lastChapter || v.verse <= r.endVerse)
                }
            }
            if (verses.isEmpty()) null else Passage(verses.joinToString(" ") { it.text }, verses = verses)
        }
    }

    /** How many verses a chapter has (in the King James). */
    suspend fun verseCount(book: Int, chapter: Int): Int = chapter("KJV", book, chapter)?.maxOfOrNull { it.verse } ?: 0

    /** "16", "16-18" or "16-18, 21" for a set of verse numbers. */
    fun spans(verses: Collection<Int>): String {
        val out = mutableListOf<IntRange>()
        for (v in verses.sorted().distinct()) {
            val last = out.lastOrNull()
            if (last != null && v == last.last + 1) out[out.size - 1] = last.first..v else out += v..v
        }
        return out.joinToString(", ") { if (it.first == it.last) "${it.first}" else "${it.first}-${it.last}" }
    }
}
