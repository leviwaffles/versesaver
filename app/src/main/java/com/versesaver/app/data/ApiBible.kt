package com.versesaver.app.data

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** A Bible your API.Bible key can read: its API id, short name (e.g. "NIV") and full name. */
data class ApiBibleInfo(val id: String, val abbreviation: String, val name: String)

/**
 * API.Bible (rest.api.bible): licensed translations such as NIV, NLT or NKJV, with your own key.
 * The key is sent only to rest.api.bible. Their view tracking (FUMS) is only required for web
 * apps, so this phone-only app doesn't send it.
 */
object ApiBible {
    private const val BASE = "https://rest.api.bible/v1"

    /** What checking a key found. */
    sealed interface KeyCheck {
        data class Ok(val bibles: List<ApiBibleInfo>) : KeyCheck
        data object BadKey : KeyCheck
        data object Offline : KeyCheck
    }

    /** The English Bibles this key can read, sorted by short name. */
    suspend fun bibles(key: String): KeyCheck = withContext(Dispatchers.IO) {
        try {
            val conn = open("$BASE/bibles?language=eng", key)
            try {
                when (conn.responseCode) {
                    200 -> {
                        val data = JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).getJSONArray("data")
                        val list = (0 until data.length()).map { data.getJSONObject(it) }.filter { b ->
                            b.optJSONObject("language")?.optString("id")?.let { it == "eng" } ?: true
                        }.map { b ->
                            val abbr = b.optString("abbreviationLocal").ifBlank { b.optString("abbreviation") }
                            ApiBibleInfo(b.getString("id"), abbr.trim(), b.optString("nameLocal").ifBlank { b.optString("name") }.trim())
                        }
                        KeyCheck.Ok(list.distinctBy { it.id }.sortedBy { it.abbreviation.lowercase() })
                    }
                    401, 403 -> KeyCheck.BadKey
                    else -> KeyCheck.Offline
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            KeyCheck.Offline
        }
    }

    /** Verse text for a reference like "1 Samuel 17:10-11" in Bible [bibleId], or null. */
    suspend fun passage(key: String, bibleId: String, reference: String): Passage? {
        if (key.isBlank()) return null
        val passageId = passageId(reference) ?: return null
        return withContext(Dispatchers.IO) {
            try {
                val url = "$BASE/bibles/$bibleId/passages/$passageId?content-type=text" +
                    "&include-verse-numbers=false&include-titles=false&include-notes=false&include-chapter-numbers=false"
                val conn = open(url, key)
                try {
                    if (conn.responseCode != 200) return@withContext null
                    val data = JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).getJSONObject("data")
                    val text = data.optString("content").replace(Regex("\\s+"), " ").trim()
                    if (text.isEmpty()) null
                    else Passage(text, data.optString("copyright").replace(Regex("\\s+"), " ").trim().ifBlank { null })
                } finally {
                    conn.disconnect()
                }
            } catch (e: Exception) {
                null
            }
        }
    }

    private fun open(url: String, key: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        setRequestProperty("api-key", key.trim())
        connectTimeout = 10_000
        readTimeout = 10_000
    }

    /**
     * "John 3:16" -> "JHN.3.16", "Philippians 4:6-7" -> "PHP.4.6-PHP.4.7",
     * "Genesis 1:1-2:3" -> "GEN.1.1-GEN.2.3", "Psalm 23" -> "PSA.23". Null if it isn't a reference.
     */
    fun passageId(reference: String): String? {
        val r = parseRef(reference) ?: return null
        val start = if (r.verse == null) "${r.book}.${r.chapter}" else "${r.book}.${r.chapter}.${r.verse}"
        return when {
            r.verse == null || r.endVerse == null -> start
            r.endChapter == null -> "$start-${r.book}.${r.chapter}.${r.endVerse}"   // 4:6-7
            else -> "$start-${r.book}.${r.endChapter}.${r.endVerse}"                // 1:1-2:3
        }
    }

    /** A parsed reference: book code ("1SA"), chapter, and the optional verse / end of range. */
    data class Ref(val book: String, val chapter: Int, val verse: Int?, val endChapter: Int?, val endVerse: Int?)

    /** "1 Samuel 17:10-11" -> Ref("1SA", 17, 10, null, 11). Null if it isn't a reference. */
    fun parseRef(reference: String): Ref? {
        val m = Regex("""^\s*(.+?)\.?\s+(\d{1,3})(?::(\d{1,3})(?:\s*[-–]\s*(\d{1,3})(?::(\d{1,3}))?)?)?\s*$""")
            .find(reference) ?: return null
        val code = bookCode(m.groupValues[1]) ?: return null
        val a = m.groupValues[4].toIntOrNull()
        val b = m.groupValues[5].toIntOrNull()
        return Ref(
            book = code,
            chapter = m.groupValues[2].toInt(),
            verse = m.groupValues[3].toIntOrNull(),
            endChapter = if (b != null) a else null,   // "1:1-2:3": a is the end chapter
            endVerse = b ?: a                          // "4:6-7": a is the end verse
        )
    }

    /** Book name ("1 Samuel", "Phil", "Song of Songs") -> API.Bible's book code ("1SA", "PHP", "SNG"). */
    private fun bookCode(name: String): String? {
        val n = name.lowercase().replace(".", "").replace(Regex("\\s+"), " ").trim()
            .replace(Regex("^(i{1,3}) ")) { (it.groupValues[1].length).toString() + " " } // "II Kings" -> "2 kings"
        BOOKS.firstOrNull { (book, _) -> book == n }?.let { return it.second }
        ALIASES[n]?.let { return it }
        // a shortened name: the one book that starts with it ("phil" -> philippians, "1 sam" -> 1 samuel)
        val starts = BOOKS.filter { (book, _) -> book.startsWith(n) && book.first().isDigit() == n.first().isDigit() }
        return starts.singleOrNull()?.second
    }

    private val ALIASES = mapOf(
        "psalm" to "PSA", "ps" to "PSA", "song of songs" to "SNG", "song" to "SNG", "mt" to "MAT", "mk" to "MRK",
        "lk" to "LUK", "jn" to "JHN", "phil" to "PHP", "php" to "PHP", "jas" to "JAS", "rev" to "REV",
        "1 jn" to "1JN", "2 jn" to "2JN", "3 jn" to "3JN", "judg" to "JDG", "philem" to "PHM"
    )

    private val BOOKS = listOf(
        "genesis" to "GEN", "exodus" to "EXO", "leviticus" to "LEV", "numbers" to "NUM", "deuteronomy" to "DEU",
        "joshua" to "JOS", "judges" to "JDG", "ruth" to "RUT", "1 samuel" to "1SA", "2 samuel" to "2SA",
        "1 kings" to "1KI", "2 kings" to "2KI", "1 chronicles" to "1CH", "2 chronicles" to "2CH", "ezra" to "EZR",
        "nehemiah" to "NEH", "esther" to "EST", "job" to "JOB", "psalms" to "PSA", "proverbs" to "PRO",
        "ecclesiastes" to "ECC", "song of solomon" to "SNG", "isaiah" to "ISA", "jeremiah" to "JER",
        "lamentations" to "LAM", "ezekiel" to "EZK", "daniel" to "DAN", "hosea" to "HOS", "joel" to "JOL",
        "amos" to "AMO", "obadiah" to "OBA", "jonah" to "JON", "micah" to "MIC", "nahum" to "NAM",
        "habakkuk" to "HAB", "zephaniah" to "ZEP", "haggai" to "HAG", "zechariah" to "ZEC", "malachi" to "MAL",
        "matthew" to "MAT", "mark" to "MRK", "luke" to "LUK", "john" to "JHN", "acts" to "ACT", "romans" to "ROM",
        "1 corinthians" to "1CO", "2 corinthians" to "2CO", "galatians" to "GAL", "ephesians" to "EPH",
        "philippians" to "PHP", "colossians" to "COL", "1 thessalonians" to "1TH", "2 thessalonians" to "2TH",
        "1 timothy" to "1TI", "2 timothy" to "2TI", "titus" to "TIT", "philemon" to "PHM", "hebrews" to "HEB",
        "james" to "JAS", "1 peter" to "1PE", "2 peter" to "2PE", "1 john" to "1JN", "2 john" to "2JN",
        "3 john" to "3JN", "jude" to "JUD", "revelation" to "REV"
    )
}
