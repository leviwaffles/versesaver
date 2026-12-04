package com.versesaver.app.share

import kotlin.math.abs

/** Splits a long passage into parts of about the same length, for a set of cards to swipe through. */
object SplitVerse {
    /** The most cards [text] can be split into: at least four words on each, and no more than ten. */
    fun most(text: String): Int = (VerseImage.wordRanges(VerseImage.tidy(text)).size / 4).coerceIn(1, 10)

    /**
     * [text] in [parts] parts. Each break is near where an even split would fall, at the end of a
     * sentence if one is close, else at other punctuation, else between words.
     */
    fun split(text: String, parts: Int): List<String> {
        val words = VerseImage.tidy(text).split(' ').filter { it.isNotEmpty() }
        val n = parts.coerceIn(1, words.size.coerceAtLeast(1))
        if (n <= 1) return listOf(words.joinToString(" "))
        // Characters up to and including each word.
        val upTo = IntArray(words.size)
        var sum = 0
        words.forEachIndexed { i, w -> sum += w.length + 1; upTo[i] = sum }
        val ideal = sum.toFloat() / n
        val closers = charArrayOf('"', '’', '”', ')', ']')
        fun penalty(word: String): Float = when (word.trimEnd(*closers).lastOrNull()) {
            '.', '!', '?' -> 0f
            ';', ':' -> 0.12f
            ',', '—', '–' -> 0.28f
            else -> 0.7f
        }
        val out = mutableListOf<String>()
        var from = 0
        for (k in 1 until n) {
            // Leaves at least one word for each part still to come.
            val last = words.size - 1 - (n - k)
            val target = ideal * k
            val at = (from..last).minByOrNull { i -> abs(upTo[i] - target) / ideal + penalty(words[i]) } ?: last
            out += words.subList(from, at + 1).joinToString(" ")
            from = at + 1
        }
        out += words.subList(from, words.size).joinToString(" ")
        return out
    }
}
