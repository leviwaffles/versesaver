package com.versesaver.app.data

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * "A look at last Sunday": the newest sermon note from the past week and one line from it to
 * remember. The line changes each day, cycling through the note's lines in order of preference:
 * filled-in blanks, then lines with a verse reference, then headings and list starts, then the rest.
 */
object LastSunday {

    data class Highlight(
        val noteId: Long,
        val noteTitle: String,
        val noteDay: Long,
        val text: String,            // the line, blanks shown as their answers
        val answers: List<String>,   // filled-in answers on the line (marked in the accent color)
        val verseRef: String?,       // a verse reference on the line, if any
        val find: String,            // text to find when opening the note at this line...
        val hit: Int                 // ...and which match it is
    ) {
        val isSunday get() = LocalDate.ofEpochDay(noteDay).dayOfWeek == DayOfWeek.SUNDAY
    }

    private val refPattern = Regex("""\b((?:[1-3]\s?)?[A-Z][A-Za-z]+\.?)\s+(\d{1,3}):(\d{1,3})(?:\s?[-–]\s?(\d{1,3}))?""")

    /** The first real verse reference in [text] ("John 3:16", "1 Cor 13:4-7"), or null. */
    fun verseRefIn(text: String): String? =
        refPattern.findAll(text).map { it.value.trim() }.firstOrNull { ApiBible.parseRef(it) != null }

    /** The note's line to show on [today], or null when the note has no text. */
    fun highlight(note: SermonNote, today: Long): Highlight? {
        val lines = HtmlText.lines(HtmlText.underscoresToBlanks(note.body))
        if (lines.isEmpty()) return null
        val withRef = lines.map { it to verseRefIn(it.text) }
        val tiers = listOf(
            withRef.filter { it.first.blanks.isNotEmpty() },
            withRef.filter { it.first.blanks.isEmpty() && it.second != null },
            withRef.filter { it.first.blanks.isEmpty() && it.second == null && (it.first.isHeading || it.first.isFirstBullet) },
            withRef.filter { it.first.blanks.isEmpty() && it.second == null && !it.first.isHeading && !it.first.isFirstBullet }
        )
        // Cycle through the most preferred kind of line there is, one per day.
        val pool = tiers.firstOrNull { it.isNotEmpty() } ?: return null
        val (line, ref) = pool[Math.floorMod(today, pool.size.toLong()).toInt()]
        val find = line.text.substringBefore("____").trim().take(48).trim().ifEmpty { line.text.take(48) }
        val index = lines.indexOf(line)
        val before = lines.take(index).joinToString("\n") { it.text }.lowercase()
        val hit = Regex(Regex.escape(find.lowercase())).findAll(before).count()
        return Highlight(note.id, note.title, note.dateEpochDay, line.text, line.blanks, ref, find, hit)
    }

    /** The note for the card: dated within the last 7 days (including today). */
    fun window(today: Long) = (today - 7) to today
}
