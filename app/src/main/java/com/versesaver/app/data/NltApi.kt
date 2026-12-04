package com.versesaver.app.data

import android.text.Html
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * New Living Translation from Tyndale's NLT API (api.nlt.to). It uses the API's public "TEST" key,
 * which allows up to 50 verses per lookup and 500 lookups a day.
 */
object NltApi {
    private const val KEY = "TEST"

    const val COPYRIGHT = "Scripture quotations are taken from the Holy Bible, New Living Translation, " +
        "copyright © 1996, 2004, 2015 by Tyndale House Foundation. Used by permission of Tyndale House " +
        "Publishers, Carol Stream, Illinois 60188. All rights reserved."

    /** Verse text for a reference like "1 Samuel 17:10-11", or null when it couldn't be loaded. */
    suspend fun passage(reference: String): Passage? = withContext(Dispatchers.IO) {
        try {
            val ref = URLEncoder.encode(reference.trim(), "UTF-8").replace("+", "%20")
            val conn = URL("https://api.nlt.to/api/passages?ref=$ref&version=NLT&key=$KEY").openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            try {
                if (conn.responseCode != 200) return@withContext null
                val html = conn.inputStream.bufferedReader().use { it.readText() }
                passageOf(html)
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            null
        }
    }

    /** The passage as plain text and as numbered verses: no headings, psalm titles or footnotes. */
    private fun passageOf(html: String): Passage? {
        val start = html.indexOf("<section>")
        if (start < 0) return null
        val end = html.indexOf("</section>", start).let { if (it < 0) html.length else it }
        val section = html.substring(start, end)
        // Each verse is a <verse_export ch="4" vn="1"> element.
        val verses = Regex(
            "<verse_export[^>]*?\\bch=\"(\\d+)\"[^>]*?\\bvn=\"(\\d+)\"[^>]*>(.*?)</verse_export>",
            RegexOption.DOT_MATCHES_ALL
        ).findAll(section)
            .map { m -> VerseNum(m.groupValues[1].toInt(), m.groupValues[2].toInt(), clean(m.groupValues[3])) }
            .filter { it.text.isNotEmpty() }
            .toList()
        val text = if (verses.isNotEmpty()) verses.joinToString(" ") { it.text } else clean(section)
        return text.ifBlank { null }?.let { Passage(it, COPYRIGHT, verses) }
    }

    /** A piece of the passage as plain text, without headings, verse numbers or footnotes. */
    private fun clean(html: String): String {
        var s = removeSpans(html, "<span class=\"tn\">") // footnotes (they contain spans of their own)
        s = s.replace(Regex("<h([1-6])[^>]*>.*?</h\\1>", RegexOption.DOT_MATCHES_ALL), " ")
            .replace(Regex("<p class=\"psa-title\">.*?</p>", RegexOption.DOT_MATCHES_ALL), " ")
            .replace(Regex("<a class=\"a-tn\">.*?</a>", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("<span class=\"vn\">.*?</span>", RegexOption.DOT_MATCHES_ALL), " ")
            .replace(Regex("<[^>]+>"), " ")
        @Suppress("DEPRECATION")
        val text = Html.fromHtml(s, Html.FROM_HTML_MODE_COMPACT).toString()
        return text.replace(Regex("\\s+"), " ").replace(Regex(" ([,.;:!?’”])"), "$1").trim()
    }

    /** Removes every span that starts with [open], counting the spans nested inside it. */
    private fun removeSpans(html: String, open: String): String {
        val out = StringBuilder()
        var i = 0
        while (true) {
            val at = html.indexOf(open, i)
            if (at < 0) { out.append(html, i, html.length); break }
            out.append(html, i, at)
            var depth = 0
            var j = at
            while (j < html.length) {
                if (html.startsWith("<span", j)) depth++
                else if (html.startsWith("</span>", j)) { depth--; if (depth == 0) { j += 7; break } }
                j++
            }
            i = j
        }
        return out.toString()
    }
}
