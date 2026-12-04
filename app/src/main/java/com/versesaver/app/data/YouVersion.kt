package com.versesaver.app.data

import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * YouVersion Platform (api.youversion.com): licensed translations such as the NIV, with your own
 * app key from platform.youversion.com. The key is sent only to api.youversion.com.
 */
object YouVersion {
    private const val BASE = "https://api.youversion.com/v1"

    /** YouVersion's id for the New International Version. */
    const val NIV_ID = 111

    /** What checking a key found. */
    sealed interface KeyCheck {
        /** The key works and can read this version: its short name, title and copyright line. */
        data class Ok(val abbreviation: String, val title: String) : KeyCheck
        data object BadKey : KeyCheck
        /** The key works but the version's license hasn't been accepted for it yet. */
        data object NoLicense : KeyCheck
        data object Offline : KeyCheck
    }

    /** Checks the key by reading John 3:16 in [versionId], then fetches the version's name. */
    suspend fun check(key: String, installId: String, versionId: Int = NIV_ID): KeyCheck = withContext(Dispatchers.IO) {
        try {
            val test = open("$BASE/bibles/$versionId/passages/JHN.3.16?format=text", key, installId)
            val code = try { test.responseCode } finally { test.disconnect() }
            when (code) {
                200 -> {
                    val info = version(key, installId, versionId)
                    KeyCheck.Ok(info?.first ?: "NIV", info?.second ?: "New International Version")
                }
                401 -> KeyCheck.BadKey
                403, 404 -> KeyCheck.NoLicense
                else -> KeyCheck.Offline
            }
        } catch (e: Exception) {
            KeyCheck.Offline
        }
    }

    /** Verse text for a reference like "1 Samuel 17:10-11" in [versionId], with its copyright line. */
    suspend fun passage(key: String, installId: String, versionId: Int, reference: String): Passage? {
        if (key.isBlank()) return null
        val r = ApiBible.parseRef(reference) ?: return null
        // YouVersion takes ranges inside one chapter only ("JHN.6.9-11"). A range across chapters
        // ("Genesis 1:1-2:3") is read chapter by chapter: the first from its start verse, the
        // middle ones whole, and the last up to its end verse.
        val parts = when {
            r.verse == null -> listOf("${r.book}.${r.chapter}")
            r.endVerse == null -> listOf("${r.book}.${r.chapter}.${r.verse}")
            r.endChapter == null || r.endChapter == r.chapter -> listOf("${r.book}.${r.chapter}.${r.verse}-${r.endVerse}")
            else -> buildList {
                add("${r.book}.${r.chapter}.${r.verse}-176")  // to the end of the chapter (176 = the longest, Psalm 119)
                for (c in r.chapter + 1 until r.endChapter) add("${r.book}.$c")
                add("${r.book}.${r.endChapter}.1-${r.endVerse}")
            }
        }
        val texts = parts.map { part ->
            fetchText(key, installId, versionId, part)
                // if "to verse 176" isn't accepted for a shorter chapter, read that chapter whole
                ?: (if (part.endsWith("-176")) fetchText(key, installId, versionId, part.substringBeforeLast('.')) else null)
                ?: return null
        }
        val copyright = version(key, installId, versionId)?.third
        return Passage(texts.joinToString(" ").replace(Regex("\\s+"), " ").trim(), copyright)
    }

    private suspend fun fetchText(key: String, installId: String, versionId: Int, usfm: String): String? =
        withContext(Dispatchers.IO) {
            try {
                val conn = open("$BASE/bibles/$versionId/passages/$usfm?format=text&include_headings=false&include_notes=false", key, installId)
                try {
                    if (conn.responseCode != 200) return@withContext null
                    JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).optString("content").ifBlank { null }
                } finally {
                    conn.disconnect()
                }
            } catch (e: Exception) {
                null
            }
        }

    /** (abbreviation, title, copyright) for a version, fetched once per run of the app. */
    private val versions = ConcurrentHashMap<Int, Triple<String, String, String?>>()

    private suspend fun version(key: String, installId: String, versionId: Int): Triple<String, String, String?>? {
        versions[versionId]?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                val conn = open("$BASE/bibles/$versionId", key, installId)
                try {
                    if (conn.responseCode != 200) return@withContext null
                    val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val info = Triple(
                        o.optString("localized_abbreviation").ifBlank { o.optString("abbreviation") }.ifBlank { "NIV" },
                        o.optString("localized_title").ifBlank { o.optString("title") }.ifBlank { "New International Version" },
                        o.optString("copyright").takeIf { !o.isNull("copyright") }?.replace(Regex("\\s+"), " ")?.trim()?.ifBlank { null }
                    )
                    versions[versionId] = info
                    info
                } finally {
                    conn.disconnect()
                }
            } catch (e: Exception) {
                null
            }
        }
    }

    private fun open(url: String, key: String, installId: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        setRequestProperty("X-YVP-App-Key", key.trim())
        setRequestProperty("X-YVP-Installation-Id", installId)
        setRequestProperty("Accept", "application/json")
        connectTimeout = 10_000
        readTimeout = 10_000
    }
}
