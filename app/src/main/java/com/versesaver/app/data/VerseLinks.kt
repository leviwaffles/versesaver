package com.versesaver.app.data

/** Finds where a verse is mentioned in other text, by comparing references rather than words. */
object VerseLinks {
    /** A mention: the reference as written, and where it starts in the text. */
    data class Mention(val written: String, val at: Int)

    private val pattern = Regex("""\b(Song of (?:Solomon|Songs)|(?:[1-3]\s?)?[A-Z][A-Za-z]+\.?)\s+(\d{1,3})(?::(\d{1,3})(?:\s?[-–]\s?(\d{1,3})(?::(\d{1,3}))?)?)?""")

    /** A reference as a stretch of verses in one book; a whole chapter runs to its end. */
    private class Span(val book: String, val from: Int, val to: Int) {
        fun meets(o: Span) = book == o.book && from <= o.to && o.from <= to
    }

    private fun span(reference: String): Span? {
        val r = ApiBible.parseRef(reference.trim().replace(Regex("""\s?[-–]\s?"""), "-")) ?: return null
        val start = r.chapter * 1000 + (r.verse ?: 0)
        val end = (r.endChapter ?: r.chapter) * 1000 + (if (r.verse == null) 999 else r.endVerse ?: r.verse)
        return if (end < start) null else Span(r.book, start, end)
    }

    /** Every place in [text] that mentions any of the verses in [reference] ("Psalm 23" mentions Psalm 23:4). */
    fun mentions(reference: String, text: String): List<Mention> {
        val want = span(reference) ?: return emptyList()
        return pattern.findAll(text).mapNotNull { m ->
            val s = span(m.value) ?: return@mapNotNull null
            if (s.meets(want)) Mention(m.value, m.range.first) else null
        }.toList()
    }

    /** Whether two references share a verse. */
    fun overlap(a: String, b: String): Boolean {
        val x = span(a) ?: return false
        val y = span(b) ?: return false
        return x.meets(y)
    }
}
