package com.versesaver.app.data

import kotlin.math.max
import kotlin.math.roundToInt

/** A verse counts as memorized once its review interval reaches this many days. */
const val MEMORIZED_DAYS = 21

/** How a recall went. */
enum class Rating(val label: String) { MISSED("Missed"), HARD("Hard"), GOOD("Good"), EASY("Easy") }

/** Memory mode helpers: SM-2 style scheduling, first-letter hints and checking a typed recall. */
object Memory {
    /** First intervals in days for Good; after these, the interval grows by the verse's ease. */
    private val LADDER = intArrayOf(1, 3, 7, 16)

    /** The next schedule after rating a recall on [today]. */
    fun schedule(old: MemoryProgress?, verseId: Long, rating: Rating, today: Long): MemoryProgress {
        val p = old ?: MemoryProgress(verseId = verseId)
        if (rating == Rating.MISSED) {
            return p.copy(
                stage = 3, ease = max(1.3, p.ease - 0.2), intervalDays = 1, dueEpochDay = today + 1,
                reps = 0, lapses = p.lapses + 1, lastReviewedEpochDay = today
            )
        }
        val reps = p.reps + 1
        val ease = when (rating) {
            Rating.HARD -> max(1.3, p.ease - 0.15)
            Rating.EASY -> p.ease + 0.15
            else -> p.ease
        }
        val base = if (reps <= LADDER.size) LADDER[reps - 1].toDouble() else max(1, p.intervalDays) * ease
        val factor = when (rating) { Rating.HARD -> 0.8; Rating.EASY -> 1.3; else -> 1.0 }
        val interval = max(1, (base * factor).roundToInt()).let {
            // Hard never shrinks the gap below what it was; Good and Easy always move it forward.
            if (rating == Rating.HARD) max(it, p.intervalDays) else max(it, p.intervalDays + 1)
        }
        return p.copy(stage = 3, ease = ease, intervalDays = interval, dueEpochDay = today + interval, reps = reps, lastReviewedEpochDay = today)
    }

    fun isMemorized(p: MemoryProgress?) = p != null && p.intervalDays >= MEMORIZED_DAYS

    /** The verse split into words with their punctuation attached ("For", "God", "so", "loved", "the", "world,"). */
    fun words(text: String): List<String> = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

    /** A word as its first letter with punctuation kept: "world," becomes "w,", "(Jesus" becomes "(J". */
    fun firstLetter(word: String): String {
        val i = word.indexOfFirst { it.isLetterOrDigit() }
        if (i < 0) return word
        val lead = word.substring(0, i)
        val tail = word.substring(i + 1).filter { !it.isLetterOrDigit() && it != '\'' && it != '’' }
        return lead + word[i] + tail
    }

    /** A word without case or punctuation, for comparing. */
    fun bare(word: String) = word.lowercase().filter { it.isLetterOrDigit() }

    /** One word of a checked recall: in the verse and found, in the verse and missed, or typed extra. */
    data class Checked(val word: String, val kind: Kind) { enum class Kind { OK, MISSED, EXTRA } }

    /**
     * Compares a typed verse with the real one word by word (ignoring case and punctuation), lining
     * them up with the longest common subsequence so one skipped word doesn't fail the rest.
     */
    fun check(expected: String, typed: String): Pair<List<Checked>, Int> {
        val a = words(expected)
        val b = words(typed)
        val ab = a.map(::bare)
        val bb = b.map(::bare)
        val dp = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in a.indices.reversed()) for (j in b.indices.reversed()) {
            dp[i][j] = if (ab[i] == bb[j] && ab[i].isNotEmpty()) dp[i + 1][j + 1] + 1 else max(dp[i + 1][j], dp[i][j + 1])
        }
        val out = mutableListOf<Checked>()
        var i = 0
        var j = 0
        while (i < a.size || j < b.size) {
            when {
                i < a.size && j < b.size && ab[i] == bb[j] && ab[i].isNotEmpty() -> { out += Checked(a[i], Checked.Kind.OK); i++; j++ }
                j < b.size && (i >= a.size || dp[i][j + 1] >= dp[i + 1][j]) -> { out += Checked(b[j], Checked.Kind.EXTRA); j++ }
                else -> { out += Checked(a[i], Checked.Kind.MISSED); i++ }
            }
        }
        val score = if (a.isEmpty()) 100 else (100.0 * dp[0][0] / a.size).roundToInt()
        return out to score
    }

    /** Words to hide in fade round [round] (1-4: about 25%, 50%, 75%, all), the same each time. */
    fun hidden(wordCount: Int, round: Int, seed: Long): Set<Int> {
        if (round >= 4) return (0 until wordCount).toSet()
        val order = (0 until wordCount).shuffled(java.util.Random(seed))
        return order.take((wordCount * round / 4.0).roundToInt()).toSet()
    }
}
