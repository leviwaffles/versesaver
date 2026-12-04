package com.versesaver.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    @Test fun scheduleAdvancesAcrossDays() {
        var day = 20_000L
        var p: MemoryProgress? = null
        val seen = mutableListOf<Int>()
        repeat(5) {
            p = Memory.schedule(p, 1, Rating.GOOD, day)
            seen += p!!.intervalDays
            assertEquals(day + p!!.intervalDays, p!!.dueEpochDay)
            day = p!!.dueEpochDay // review exactly when due
        }
        assertEquals(listOf(1, 3, 7, 16), seen.take(4))
        assertTrue(seen[4] >= 21)
        assertTrue(Memory.isMemorized(p))
        // A miss resets to tomorrow and counts a lapse.
        val missed = Memory.schedule(p, 1, Rating.MISSED, day)
        assertEquals(1, missed.intervalDays); assertEquals(day + 1, missed.dueEpochDay); assertEquals(1, missed.lapses)
        // Easy grows faster than Good, Hard slower.
        val easy = Memory.schedule(null, 1, Rating.EASY, 0); val hard = Memory.schedule(null, 1, Rating.HARD, 0)
        val e2 = Memory.schedule(easy, 1, Rating.EASY, 1); val h2 = Memory.schedule(hard, 1, Rating.HARD, 1)
        assertTrue(e2.intervalDays > 3); assertTrue(h2.intervalDays < 3)
    }

    @Test fun firstLettersKeepPunctuation() {
        val s = Memory.words("For God so loved the world, that he gave (his) Son.").joinToString(" ") { Memory.firstLetter(it) }
        assertEquals("F G s l t w, t h g (h) S.", s)
    }

    @Test fun recallCheckIgnoresCaseAndPunctuation() {
        val (words, score) = Memory.check("For God so loved the world,", "for god loved the big world")
        assertEquals(83, score)
        assertTrue(words.any { it.word == "so" && it.kind == Memory.Checked.Kind.MISSED })
        assertTrue(words.any { it.word == "big" && it.kind == Memory.Checked.Kind.EXTRA })
    }

    @Test fun markdownFromNoteHtml() {
        val html = "<h2>Main point</h2><div>Some <b>bold</b> and <i>italic</i> text</div>" +
            "<ul><li>one</li><li>two<ul><li>nested</li></ul></li></ul>" +
            "<div style=\"margin-left: 48px;\">indented</div>" +
            "<div>God is <span class=\"vs-blank\" data-answer=\"faithful\">faithful</span> and ________</div>" +
            "<ol><li>first</li><li>second</li></ol>line<br>break"
        val md = HtmlText.toMarkdown(HtmlText.underscoresToBlanks(html))
        println(md)
        assertTrue(md.contains("## Main point"))
        assertTrue(md.contains("Some **bold** and *italic* text"))
        assertTrue(md.contains("- one"))
        assertTrue(md.contains("  - nested"))
        assertTrue(md.contains("  indented"))
        assertTrue(md.contains("God is ____(faithful)____ and ____()____"))
        assertTrue(md.contains("1. first") && md.contains("2. second"))
        assertTrue(md.contains("line\nbreak"))
    }

    @Test fun blankCounting() {
        val html = "<div><span class=\"vs-blank\" data-answer=\"a\">a</span> x <span class=\"vs-blank\" data-answer=\"\"></span> ____</div>"
        assertEquals(1 to 3, HtmlText.blankCounts(html))
    }

    @Test fun lastSundayLines() {
        val lines = HtmlText.lines("<h2>Title</h2><div>Read John 3:16 today</div><ul><li>first bullet</li><li>second</li></ul><div>We are <span class=\"vs-blank\" data-answer=\"loved\">loved</span>.</div>")
        assertTrue(lines[0].isHeading)
        assertTrue(lines.first { it.text == "first bullet" }.isFirstBullet)
        assertEquals(listOf("loved"), lines.last().blanks)
        assertEquals("We are loved.", lines.last().text)
    }

    @Test fun backupParseRejectsOthers() {
        try { Backup.parse("{\"hello\":1}"); throw AssertionError("should fail") } catch (e: Backup.BackupError) {}
        try { Backup.parse("{\"app\":\"VerseSaver\",\"formatVersion\":99,\"appVersion\":\"9.0\"}"); throw AssertionError("should fail") } catch (e: Backup.BackupError) {
            assertTrue(e.message!!.contains("newer"))
        }
        val c = Backup.parse("{\"app\":\"VerseSaver\",\"formatVersion\":1,\"folders\":[{\"id\":3,\"name\":\"A\"}],\"verses\":[{\"id\":9,\"folderId\":3,\"reference\":\"John 3:16\",\"text\":\"t\"}]}")
        assertEquals(1, c.verses.size); assertEquals(3L, c.verses[0].folderId)
    }
}
