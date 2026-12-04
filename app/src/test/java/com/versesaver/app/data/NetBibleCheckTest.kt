package com.versesaver.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetBibleCheckTest {
    private fun v(chapter: Int, verse: Int) = VerseNum(chapter, verse, "text")

    @Test fun rightPlaceCounts() {
        assertTrue(NetBibleApi.startsWhereAsked("Philippians 1:10", v(1, 10)))
        assertTrue(NetBibleApi.startsWhereAsked("Philippians 4:6-7", v(4, 6)))
        assertTrue(NetBibleApi.startsWhereAsked("1 John 4:8", v(4, 8)))
        assertTrue(NetBibleApi.startsWhereAsked("Psalm 23", v(23, 1)))
        assertTrue(NetBibleApi.startsWhereAsked("Jude", v(1, 1)))
    }

    @Test fun fallbackToChapterOneIsRejected() {
        assertFalse(NetBibleApi.startsWhereAsked("Philippians 8:10", v(1, 10)))
        assertFalse(NetBibleApi.startsWhereAsked("John 25:1", v(1, 1)))
        assertFalse(NetBibleApi.startsWhereAsked("Psalm 151", v(1, 1)))
        assertFalse(NetBibleApi.startsWhereAsked("John 3:99", v(3, 1)))
        assertFalse(NetBibleApi.startsWhereAsked("John 3:16", null))
    }
}
