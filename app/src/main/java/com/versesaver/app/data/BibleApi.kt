package com.versesaver.app.data

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * A Bible translation the app can look verses up in. [id] is what's stored and shown (e.g. "KJV").
 * [apiBibleId] is set for translations that come through your API.Bible key, [youVersionId] for
 * ones through your YouVersion key (e.g. NIV = 111).
 */
data class Translation(
    val id: String,
    val name: String,
    val apiBibleId: String? = null,
    val youVersionId: Int? = null
)

/** Built in, no key needed: NET (the original source) plus the free public-domain ones. */
val BuiltInTranslations = listOf(
    Translation("NET", "New English Translation"),
    Translation("NLT", "New Living Translation"),
    Translation("BSB", "Berean Standard Bible"),
    Translation("KJV", "King James Version"),
    Translation("WEB", "World English Bible"),
    Translation("ASV", "American Standard Version")
)

const val DEFAULT_TRANSLATION = "NET"

/**
 * Verse text, plus the copyright line licensed translations (NIV etc.) must show with it.
 * [verses] is the same text split into numbered verses (empty when the source doesn't say).
 */
data class Passage(val text: String, val copyright: String? = null, val verses: List<VerseNum> = emptyList())

/** One verse of a passage. */
data class VerseNum(val chapter: Int, val verse: Int, val text: String)

/**
 * The verse numbers to show: "16", or "4:1" where a passage runs into another chapter (and for
 * its first verse), so a range like John 3:36-4:2 reads right.
 */
fun verseLabels(verses: List<VerseNum>): List<String> {
    val spans = verses.map { it.chapter }.distinct().size > 1
    return verses.mapIndexed { i, v ->
        if (spans && (i == 0 || verses[i - 1].chapter != v.chapter)) "${v.chapter}:${v.verse}" else v.verse.toString()
    }
}

/** Everything a screen needs to look verses up: the chosen translation, all of them, and the key. */
data class BibleChoice(
    val selected: String = DEFAULT_TRANSLATION,
    val all: List<Translation> = BuiltInTranslations,
    val apiKey: String = "",
    val youVersionKey: String = "",
    val installId: String = ""
)

/** The Bible settings, for any screen that looks verses up. */
val LocalBible = androidx.compose.runtime.compositionLocalOf { BibleChoice() }

/**
 * Looks up verse text in any translation. NET comes from labs.bible.org, KJV, WEB and
 * ASV from inside the app (see OfflineBible), BSB from bible-api.com (free, public domain, no key), and the ones you added with your key from
 * API.Bible. Needs internet. Returns null when it couldn't.
 */
object BibleApi {

    suspend fun fetchPassage(reference: String, translationId: String, bible: BibleChoice): Passage? {
        val t = bible.all.firstOrNull { it.id.equals(translationId, ignoreCase = true) }
        return when {
            t?.youVersionId != null -> YouVersion.passage(bible.youVersionKey, bible.installId, t.youVersionId, reference)
            t?.apiBibleId != null -> ApiBible.passage(bible.apiKey, t.apiBibleId, reference)
            translationId.equals("NLT", ignoreCase = true) -> NltApi.passage(reference)
            translationId.equals("NET", ignoreCase = true) -> NetBibleApi.passage(reference)
            // Kept in the app, so these work without internet; anything they can't place is asked for online.
            OfflineBible.has(translationId) -> OfflineBible.passage(translationId, reference) ?: fetchPublicDomain(reference, translationId.lowercase())
            else -> fetchPublicDomain(reference, translationId.lowercase())
        }
    }

    private suspend fun fetchPublicDomain(reference: String, id: String): Passage? {
        // bible-api.com answers "Retry later" (429) when asked too quickly; wait and try once more.
        repeat(2) { attempt ->
            when (val result = request(reference, id)) {
                is Result.Text -> return Passage(result.text, verses = result.verses)
                is Result.Busy -> if (attempt == 0) delay(2500)
                is Result.Failed -> return null
            }
        }
        return null
    }

    private sealed interface Result {
        data class Text(val text: String, val verses: List<VerseNum> = emptyList()) : Result
        data object Busy : Result
        data object Failed : Result
    }

    private suspend fun request(reference: String, id: String): Result = withContext(Dispatchers.IO) {
        try {
            val passage = URLEncoder.encode(reference.trim(), "UTF-8").replace("+", "%20")
            val conn = URL("https://bible-api.com/$passage?translation=$id").openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            try {
                when (conn.responseCode) {
                    429 -> Result.Busy
                    200 -> {
                        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                        val verses = json.optJSONArray("verses")
                        val text = if (verses != null && verses.length() > 0) {
                            (0 until verses.length()).joinToString(" ") { verses.getJSONObject(it).optString("text") }
                        } else json.optString("text")
                        // one line, single spaces (the source has line breaks and double spaces)
                        fun clean(s: String) = s.replace(Regex("\\s+"), " ").trim()
                        val numbered = if (verses == null) emptyList() else (0 until verses.length()).map {
                            val v = verses.getJSONObject(it)
                            VerseNum(v.optInt("chapter"), v.optInt("verse"), clean(v.optString("text")))
                        }.filter { it.verse > 0 && it.text.isNotEmpty() }
                        clean(text).ifBlank { null }?.let { Result.Text(it, numbered) } ?: Result.Failed
                    }
                    else -> Result.Failed
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Result.Failed // bad reference, no internet, timeout, etc.
        }
    }
}
