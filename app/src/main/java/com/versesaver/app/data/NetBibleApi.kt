package com.versesaver.app.data

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** Looks up verse text from the free NET Bible web service (labs.bible.org). Needs internet. */
object NetBibleApi {

    /** The verse text for a reference like "John 3:16" or "Philippians 4:6-7", or null if it failed. */
    suspend fun fetchPassage(reference: String): String? = passage(reference)?.text

    /** The passage, with its numbered verses, or null if it failed. */
    suspend fun passage(reference: String): Passage? = withContext(Dispatchers.IO) {
        try {
            val query = URLEncoder.encode(reference.trim(), "UTF-8")
            val url = URL("https://labs.bible.org/api/?passage=$query&type=json&formatting=plain")
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            try {
                if (conn.responseCode != 200) return@withContext null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val list = JSONArray(body)
                val verses = (0 until list.length()).map { i ->
                    val v = list.getJSONObject(i)
                    VerseNum(
                        v.optString("chapter").toIntOrNull() ?: 0,
                        v.optString("verse").toIntOrNull() ?: 0,
                        v.getString("text")
                            .replace(Regex("<[^>]*>"), "") // safety: strip any stray tags
                            .trim()
                    )
                }
                // Asked for a chapter or verse that doesn't exist ("Philippians 8:10"), the service
                // quietly answers with the book's first chapter instead. Only the place asked for counts.
                if (!startsWhereAsked(reference, verses.firstOrNull())) return@withContext null
                val text = verses.joinToString(" ") { it.text }.ifBlank { null } ?: return@withContext null
                Passage(text, verses = verses.filter { it.verse > 0 && it.text.isNotEmpty() })
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            null // bad reference, no internet, timeout, etc.
        }
    }

    /**
     * Whether the first verse returned is the one the reference starts at: "Philippians 4:6-7" must
     * come back starting at 4:6. A reference without "chapter:verse" (a whole chapter) needs only
     * its chapter to match, and one with no numbers isn't checked.
     */
    internal fun startsWhereAsked(reference: String, first: VerseNum?): Boolean {
        if (first == null) return false
        val cv = Regex("(\\d+)\\s*:\\s*(\\d+)").find(reference)
        if (cv != null) {
            return first.chapter == cv.groupValues[1].toInt() && first.verse == cv.groupValues[2].toInt()
        }
        // "Psalm 23" or "1 John 4": the last number is the chapter (a leading 1-3 is the book's).
        val chapter = Regex("(\\d+)\\s*$").find(reference.trim())?.groupValues?.get(1)?.toIntOrNull() ?: return true
        val bookOnly = Regex("^[1-3]\\s*[A-Za-z]").containsMatchIn(reference.trim()) && Regex("\\d+").findAll(reference).count() == 1
        return bookOnly || first.chapter == chapter
    }
}
