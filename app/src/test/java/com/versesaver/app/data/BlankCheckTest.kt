package com.versesaver.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlankCheckTest {
    @Test fun exactAndCaseAndPunctuation() {
        assertTrue(BlankCheck.isRight("faith", "faith"))
        assertTrue(BlankCheck.isRight("Faith.", "faith"))
        assertTrue(BlankCheck.isRight("  faith ", "Faith"))
        assertTrue(BlankCheck.isRight("Romans 8:28", "Romans 8:28✦"))
        assertTrue(BlankCheck.isRight("god's grace", "God’s grace"))
    }

    @Test fun articlesAndSpacing() {
        assertTrue(BlankCheck.isRight("cross", "the cross"))
        assertTrue(BlankCheck.isRight("the cross", "cross"))
        assertTrue(BlankCheck.isRight("self control", "self-control"))
    }

    @Test fun smallTypos() {
        assertTrue(BlankCheck.isRight("faithfull", "faithful"))
        assertTrue(BlankCheck.isRight("rightoeusness", "righteousness"))
        assertTrue(BlankCheck.isRight("grcae", "grace"))
    }

    @Test fun wrongStaysWrong() {
        assertFalse(BlankCheck.isRight("hope", "faith"))
        assertFalse(BlankCheck.isRight("god", "son"))
        assertFalse(BlankCheck.isRight("Romans 8:29", "Romans 8:28"))
        assertFalse(BlankCheck.isRight("", "faith"))
        assertFalse(BlankCheck.isRight("love", "lose"))
    }
}
