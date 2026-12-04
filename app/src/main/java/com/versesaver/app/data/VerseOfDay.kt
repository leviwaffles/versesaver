package com.versesaver.app.data

import com.versesaver.app.share.ShareVerse

/** The verse for today, the same on the start screen and on the home screen widget. */
object VerseOfDay {
    /** One of [all] (in order of id) for [day]: the same all day, a different one tomorrow. Null when none are saved. */
    fun pick(all: List<Verse>, day: Long): Verse? =
        if (all.isEmpty()) null else all[Math.floorMod(day * 7919L, all.size.toLong()).toInt()]

    /** Shown before any verse is saved. King James wording (public domain). */
    val WELCOME = ShareVerse("Psalm 119:105", "Thy word is a lamp unto my feet, and a light unto my path.", "KJV")
}
