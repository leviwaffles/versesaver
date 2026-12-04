package com.versesaver.app.data

/**
 * Subjects to look for in the museums for a verse: first from what is known about the passage
 * (Psalm 23 is the shepherd, Mark 4 the storm), then from words in the verse itself. Subjects that
 * are landscapes rather than Bible scenes are used only when the search isn't limited to Christian art.
 */
object ArtSuggest {
    private class Subject(val query: String, val scenery: Boolean = false)

    /** Passages with subjects of their own: book, chapters, verses (0..0 = any). */
    private class Place(val book: String, val chapters: IntRange, val verses: IntRange, vararg val queries: String) {
        val wholeBook get() = chapters.last - chapters.first >= 20
    }
    private val PLACES = listOf(
        Place("GEN", 1..2, 0..0, "Creation", "Garden of Eden"), Place("GEN", 3..3, 0..0, "Adam and Eve"), Place("GEN", 6..9, 0..0, "Noah's Ark"),
        Place("GEN", 11..11, 1..9, "Tower of Babel"), Place("GEN", 22..22, 0..0, "Sacrifice of Isaac"), Place("GEN", 28..28, 10..22, "Jacob's Ladder"),
        Place("GEN", 32..32, 22..32, "Jacob wrestling with the Angel"), Place("GEN", 37..50, 0..0, "Joseph and his brothers"),
        Place("EXO", 3..3, 0..0, "Moses burning bush"), Place("EXO", 14..15, 0..0, "Crossing of the Red Sea"), Place("EXO", 19..34, 0..0, "Moses tablets of the law"),
        Place("JOS", 6..6, 0..0, "Joshua Jericho"), Place("RUT", 1..4, 0..0, "Ruth and Boaz"), Place("1SA", 17..17, 0..0, "David and Goliath"),
        Place("1KI", 17..19, 0..0, "Prophet Elijah"), Place("JOB", 1..42, 0..0, "Job"), Place("PSA", 23..23, 0..0, "Good Shepherd", "shepherd"),
        Place("PSA", 51..51, 0..0, "King David penitent"), Place("PSA", 1..150, 0..0, "King David harp"), Place("ISA", 6..6, 0..0, "seraphim"),
        Place("ISA", 9..9, 1..7, "Nativity"), Place("ISA", 11..11, 0..0, "Peaceable Kingdom"), Place("ISA", 53..53, 0..0, "Man of Sorrows"),
        Place("DAN", 3..3, 0..0, "Fiery Furnace"), Place("DAN", 6..6, 0..0, "Daniel in the Lions' Den"), Place("JON", 1..4, 0..0, "Jonah and the whale"),
        Place("MAT", 1..2, 0..0, "Nativity", "Adoration of the Magi"), Place("LUK", 1..1, 26..38, "Annunciation"), Place("LUK", 1..1, 39..56, "Visitation"),
        Place("LUK", 2..2, 1..21, "Adoration of the Shepherds", "Nativity"), Place("MAT", 3..3, 0..0, "Baptism of Christ"), Place("MRK", 1..1, 1..11, "Baptism of Christ"),
        Place("MAT", 4..4, 1..11, "Temptation of Christ"), Place("MAT", 5..7, 0..0, "Sermon on the Mount", "Christ preaching"),
        Place("MAT", 14..14, 13..21, "Miracle of the Loaves and Fishes"), Place("JHN", 6..6, 1..15, "Miracle of the Loaves and Fishes"),
        Place("MAT", 14..14, 22..36, "Christ walking on the water"), Place("MRK", 4..4, 35..41, "Christ storm Sea of Galilee"), Place("MAT", 8..8, 23..27, "Christ storm Sea of Galilee"),
        Place("MAT", 17..17, 1..13, "Transfiguration"), Place("LUK", 10..10, 25..37, "Good Samaritan"), Place("LUK", 10..10, 38..42, "Christ in the House of Martha and Mary"),
        Place("LUK", 15..15, 1..7, "Good Shepherd"), Place("LUK", 15..15, 11..32, "Prodigal Son"), Place("JHN", 2..2, 1..11, "Marriage at Cana"),
        Place("JHN", 3..3, 0..0, "Nicodemus", "Crucifixion"), Place("JHN", 4..4, 0..0, "Woman of Samaria"), Place("JHN", 10..10, 0..0, "Good Shepherd"),
        Place("JHN", 11..11, 0..0, "Raising of Lazarus"), Place("JHN", 13..13, 1..17, "Christ washing the feet"), Place("MAT", 21..21, 1..11, "Entry into Jerusalem"),
        Place("MAT", 26..26, 17..35, "Last Supper"), Place("LUK", 22..22, 7..38, "Last Supper"), Place("JHN", 13..17, 0..0, "Last Supper"),
        Place("MAT", 26..26, 36..46, "Agony in the Garden"), Place("LUK", 22..22, 39..46, "Agony in the Garden"), Place("MAT", 27..27, 0..0, "Crucifixion"),
        Place("MRK", 15..15, 0..0, "Crucifixion"), Place("LUK", 23..23, 0..0, "Crucifixion"), Place("JHN", 18..19, 0..0, "Crucifixion"),
        Place("MAT", 28..28, 0..0, "Resurrection"), Place("MRK", 16..16, 0..0, "Resurrection"), Place("LUK", 24..24, 13..35, "Supper at Emmaus"),
        Place("LUK", 24..24, 0..0, "Resurrection"), Place("JHN", 20..20, 11..18, "Noli me tangere"), Place("JHN", 20..20, 24..29, "Doubting Thomas"),
        Place("JHN", 20..20, 0..0, "Resurrection"), Place("ACT", 1..1, 0..0, "Ascension of Christ"), Place("ACT", 2..2, 0..0, "Pentecost"),
        Place("ACT", 9..9, 0..0, "Conversion of Saint Paul"), Place("1CO", 15..15, 0..0, "Resurrection"), Place("REV", 1..22, 0..0, "Apocalypse", "Saint Michael")
    )

    private val WORDS = listOf(
        "shepherd|sheep|flock|pasture" to Subject("Good Shepherd"), "\\blambs?\\b" to Subject("Lamb of God"), "\\bcross\\b|crucif" to Subject("Crucifixion"),
        "risen|raised|resurrection|the dead" to Subject("Resurrection"), "\\bangels?\\b" to Subject("angel"), "\\bbread\\b" to Subject("Last Supper"), "\\bcup\\b|\\bwine\\b|\\bvine\\b" to Subject("Eucharist"),
        "\\bdove\\b|\\bspirit\\b" to Subject("Pentecost"), "\\bpray" to Subject("saint praying"), "\\bchild\\b|\\bchildren\\b" to Subject("Christ blessing the children"),
        "\\bmother\\b|\\bmary\\b" to Subject("Madonna and Child"), "\\bborn\\b|\\bbirth\\b" to Subject("Nativity"), "\\bkings?\\b|throne|\\breign" to Subject("Christ in Majesty"),
        "\\bstorm|\\bwaves?\\b|\\bsea\\b" to Subject("Christ storm Sea of Galilee"), "\\bfishers?|\\bfish\\b|\\bnets?\\b" to Subject("Miraculous Draught of Fishes"),
        "baptiz|baptis" to Subject("Baptism of Christ"), "\\bheal(?:s|ed|ing)?\\b|\\bsick\\b|\\blame\\b|\\bblind\\b" to Subject("Christ healing"), "\\bsword\\b|\\barmou?r\\b|\\bbattle\\b|\\bfight\\b" to Subject("Saint Michael"),
        "\\bsing\\b|\\bsong|\\bpraise|\\bharp\\b|\\bmusic" to Subject("angels making music"), "\\blight\\b|\\blamp\\b|\\bshine" to Subject("Light of the World"), "\\bwise\\b|\\bwisdom\\b" to Subject("King Solomon"),
        "\\blove[ds]?\\b|\\bcharity\\b" to Subject("Charity"), "\\bmercy\\b|\\bcompassion\\b" to Subject("Good Samaritan"), "\\bforgiv|\\bsins?\\b|\\brepent" to Subject("Prodigal Son"),
        "\\bgrace\\b|\\bfaith\\b|\\bhope\\b" to Subject("Faith Hope and Charity"), "\\bchurch\\b|\\btemple\\b" to Subject("church interior"),
        "\\bmountains?\\b|\\bhills?\\b" to Subject("mountain landscape", true), "\\brivers?\\b|\\bwaters?\\b|\\bstreams?\\b" to Subject("river landscape", true), "\\btrees?\\b|\\bleaf\\b|\\bfruit" to Subject("trees landscape", true),
        "\\bharvest\\b|\\bsow|\\bwheat\\b|\\bfields?\\b" to Subject("harvest", true), "\\bheavens?\\b|\\bsky\\b|\\bclouds?\\b" to Subject("clouds sky", true), "\\bmorning\\b|\\bsun\\b|\\bdawn\\b" to Subject("sunrise", true),
        "\\bnight\\b|\\bstars?\\b|\\bmoon\\b" to Subject("moonlight", true), "\\bflowers?\\b|\\blil(?:y|ies)\\b|\\bgrass\\b" to Subject("flowers", true), "\\beagles?\\b|\\bwings?\\b" to Subject("eagle", true),
        "\\bdesert\\b|\\bwilderness\\b" to Subject("desert landscape", true), "\\bships?\\b|\\bboats?\\b" to Subject("ships at sea", true), "\\bsnow\\b" to Subject("snow landscape", true)
    ).map { Regex(it.first, RegexOption.IGNORE_CASE) to it.second }

    /** Up to [max] subjects for the verse, best first. Empty when nothing about it suggests one. */
    fun subjects(reference: String, text: String, faithOnly: Boolean, max: Int = 5): List<String> {
        val out = LinkedHashSet<String>()
        val places = ApiBible.parseRef(reference.trim())?.let { r ->
            PLACES.filter { p ->
                p.book == r.book && r.chapter in p.chapters && (p.verses == 0..0 || r.verse == null || r.verse in p.verses)
            }.sortedBy { if (it.verses != 0..0) 0 else it.chapters.last - it.chapters.first + 1 }
        }.orEmpty()
        places.filter { !it.wholeBook }.forEach { out += it.queries }
        WORDS.filter { (re, s) -> (!faithOnly || !s.scenery) && re.containsMatchIn(text) }
            .sortedBy { (re, _) -> re.find(text)!!.range.first }.forEach { out += it.second.query }
        // A subject for a whole book says less than the verse's own words, so it comes last.
        places.filter { it.wholeBook }.forEach { out += it.queries }
        return out.take(max)
    }
}
