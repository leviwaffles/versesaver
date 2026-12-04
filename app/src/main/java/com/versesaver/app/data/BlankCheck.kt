package com.versesaver.app.data

import java.text.Normalizer
import kotlin.math.min

/**
 * Whether a guess at a fill-in blank counts as right. Forgiving the way a person grading by hand
 * would be: case, punctuation, spacing, accents and a leading "the", "a" or "an" don't matter, and
 * a small typo (one letter off in a word of five letters or more, two from nine) still counts.
 */
object BlankCheck {
    private val ARTICLES = setOf("the", "a", "an")

    /** Words of [s] in lower case with only letters and digits ("Romans 8:28✦" -> ["romans", "828"]). */
    fun words(s: String): List<String> {
        val plain = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        return plain.lowercase().split(Regex("[\\s\\-–—/]+"))
            .map { w -> w.filter { it.isLetterOrDigit() } }
            .filter { it.isNotEmpty() }
    }

    private fun key(s: String): String {
        val w = words(s)
        val trimmed = if (w.size > 1 && w.first() in ARTICLES) w.drop(1) else w
        return trimmed.joinToString("")
    }

    fun isRight(guess: String, answer: String): Boolean {
        val g = key(guess)
        val a = key(answer)
        if (g.isEmpty() || a.isEmpty()) return false
        if (g == a) return true
        // Digits must match exactly ("8:28" is not "8:29"); only letters get typo room.
        if (a.any { it.isDigit() } || g.any { it.isDigit() }) return false
        val allowed = when {
            a.length >= 9 -> 2
            a.length >= 5 -> 1
            else -> 0
        }
        return allowed > 0 && distance(g, a, allowed) <= allowed
    }

    /** Edit distance (insert, delete, change, or swap two neighbours), stopping early past [limit]. */
    private fun distance(x: String, y: String, limit: Int): Int {
        if (kotlin.math.abs(x.length - y.length) > limit) return limit + 1
        val d = Array(x.length + 1) { IntArray(y.length + 1) }
        for (i in 0..x.length) d[i][0] = i
        for (j in 0..y.length) d[0][j] = j
        for (i in 1..x.length) {
            var rowMin = Int.MAX_VALUE
            for (j in 1..y.length) {
                val cost = if (x[i - 1] == y[j - 1]) 0 else 1
                var v = min(min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost)
                if (i > 1 && j > 1 && x[i - 1] == y[j - 2] && x[i - 2] == y[j - 1]) v = min(v, d[i - 2][j - 2] + 1)
                d[i][j] = v
                rowMin = min(rowMin, v)
            }
            if (rowMin > limit) return limit + 1
        }
        return d[x.length][y.length]
    }
}
