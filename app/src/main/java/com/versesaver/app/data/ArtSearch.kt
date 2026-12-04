package com.versesaver.app.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.max

/** A public-domain artwork found in a museum's collection, usable as a card background. */
data class Artwork(
    val source: String,     // the museum, as it should be credited
    val id: String,
    val title: String,
    val artist: String,
    val date: String,
    val thumbUrl: String,
    val fullUrl: String
) {
    /** "Crucifix, Alessandro Algardi, c. 1646 · Art Institute of Chicago" */
    val credit: String
        get() = listOf(title, artist, date).filter { it.isNotBlank() }.joinToString(", ") + " · " + source
}

/** A subject to browse: its name, what to ask the museums for, and what a work must be about to count. */
class ArtSubject(val name: String, val query: String, val about: Regex? = null, val glass: Boolean = false)

/**
 * Searches three museums' open collections for public-domain Christian art: the Art Institute of
 * Chicago, the Cleveland Museum of Art and the Metropolitan Museum of Art. All are free and need no
 * key. Only pictures and sculpture from Christian traditions are kept (see [ArtRules]).
 */
object ArtSearch {
    private const val AIC = "Art Institute of Chicago"
    private const val CMA = "Cleveland Museum of Art"
    private const val MET = "The Met"
    private const val PAGE = 30
    // The Art Institute asks apps to say who they are.
    private const val AGENT = "VerseSaver (Android app)"

    /** The subjects offered in Find art, each with its own gallery. */
    val SUBJECTS = listOf(
        ArtSubject("Stained glass", "stained glass", glass = true),
        ArtSubject("Last Supper", "Last Supper", Regex("last supper|lord.s supper|eucharist", RegexOption.IGNORE_CASE)),
        ArtSubject("Crucifixion", "Crucifixion", Regex("crucif|calvary|golgotha|christ on the cross|corpus of christ", RegexOption.IGNORE_CASE)),
        ArtSubject("Resurrection", "Resurrection of Christ", Regex("resurrection|risen christ|noli me tangere|emmaus|empty tomb|ascension", RegexOption.IGNORE_CASE)),
        ArtSubject("Madonna and Child", "Madonna and Child", Regex("madonna|virgin|holy family", RegexOption.IGNORE_CASE)),
        ArtSubject("Nativity", "Nativity", Regex("nativity|adoration|magi|bethlehem|holy night", RegexOption.IGNORE_CASE)),
        ArtSubject("Annunciation", "Annunciation", Regex("annunciat", RegexOption.IGNORE_CASE)),
        ArtSubject("Good Shepherd", "Good Shepherd", Regex("shepherd", RegexOption.IGNORE_CASE)),
        ArtSubject("Angels", "angel", Regex("\\bangel|archangel|seraph|cherub", RegexOption.IGNORE_CASE)),
        ArtSubject("Life of Jesus", "Christ", Regex("christ|jesus|baptism|transfigur|lazarus|cana|samaria|galilee", RegexOption.IGNORE_CASE)),
        ArtSubject("Saints", "Saint", Regex("\\bsaints?\\b|\\bst\\. ", RegexOption.IGNORE_CASE)),
        ArtSubject("Old Testament", "Old Testament Moses David Abraham", Regex("moses|david|abraham|isaac|jacob|noah|adam|\\beve\\b|solomon|elijah|daniel|jonah|joseph|samson|esther|ruth|creation|exodus|prophet", RegexOption.IGNORE_CASE)),
        ArtSubject("Prodigal Son", "Prodigal Son", Regex("prodigal", RegexOption.IGNORE_CASE)),
        ArtSubject("Good Samaritan", "Good Samaritan", Regex("samaritan", RegexOption.IGNORE_CASE)),
        ArtSubject("Holy Spirit", "Pentecost dove Holy Spirit Trinity", Regex("pentecost|holy (?:spirit|ghost)|trinity|\\bdove", RegexOption.IGNORE_CASE)),
        ArtSubject("Churches", "church interior cathedral", Regex("church|cathedral|chapel|cloister|abbey|interior of s", RegexOption.IGNORE_CASE)),
        ArtSubject("Illuminated Bibles", "illuminated manuscript Bible leaf", Regex("leaf|bible|psalter|missal|gradual|book of hours|antiphon|gospel|initial", RegexOption.IGNORE_CASE))
    )

    // Subjects the opening selection draws from; three a day, so it changes from day to day.
    private val RECOMMENDED = listOf(
        "Madonna and Child", "Crucifixion", "Angels", "Annunciation", "Nativity", "Resurrection", "Last Supper", "Saints", "Good Shepherd", "Life of Jesus"
    )

    /**
     * One page of results. [more] is whether the museums had anything on this page at all: a page
     * can come back empty after the filters and still have more after it.
     */
    data class Page(val items: List<Artwork>, val more: Boolean)
    private class Raw(val items: List<Artwork>, val more: Boolean)

    /** Page [page] of a mix of well-loved Christian subjects, three of them chosen by the day. */
    suspend fun recommended(page: Int): Page {
        val day = (System.currentTimeMillis() / 86_400_000L).toInt()
        val picks = (0 until 3).map { RECOMMENDED[(day * 3 + it) % RECOMMENDED.size] }.distinct()
        return mixed(picks.mapNotNull { n -> SUBJECTS.firstOrNull { it.name == n } }, page, true)
    }

    /** Page [page] of art for a verse: the subjects [ArtSuggest] found in it, taken in turn. */
    suspend fun suggested(subjects: List<String>, page: Int, faithOnly: Boolean): Page =
        mixed(subjects.take(3).map { q -> SUBJECTS.firstOrNull { it.name.equals(q, true) || it.query.equals(q, true) } ?: ArtSubject(q, q) }, page, faithOnly)

    private suspend fun mixed(subjects: List<ArtSubject>, page: Int, faithOnly: Boolean): Page = coroutineScope {
        val pages = subjects.map { s -> async { subject(s, page, faithOnly) } }.awaitAll()
        val seen = HashSet<String>()
        Page(
            (0 until (pages.maxOfOrNull { it.items.size } ?: 0)).flatMap { i -> pages.mapNotNull { it.items.getOrNull(i) } }.filter { seen.add(it.id) },
            pages.any { it.more }
        )
    }

    /** Page [page] (from 0) of results for words someone typed. "Stained glass" means church windows. */
    suspend fun search(query: String, page: Int, faithOnly: Boolean = true): Page {
        val q = query.trim()
        if (q.isEmpty()) return Page(emptyList(), false)
        val named = SUBJECTS.firstOrNull { it.name.equals(q, true) }
        return subject(named ?: ArtSubject(q, q, glass = Regex("stained.?glass|church window", RegexOption.IGNORE_CASE).containsMatchIn(q)), page, faithOnly)
    }

    /** Page [page] of a subject, the museums' results taken in turn, paintings before prints within each. */
    suspend fun subject(s: ArtSubject, page: Int, faithOnly: Boolean): Page = coroutineScope {
        val none = Raw(emptyList(), false)
        val all = listOf(
            async { runCatching { aic(s, page, faithOnly) }.getOrDefault(none) },
            async { runCatching { cma(s, page, faithOnly) }.getOrDefault(none) },
            async { runCatching { met(s, page, faithOnly) }.getOrDefault(none) }
        ).awaitAll()
        Page(
            (0 until all.maxOf { it.items.size }).flatMap { i -> all.mapNotNull { it.items.getOrNull(i) } },
            all.any { it.more }
        )
    }

    /** A work's kind ranked for use behind words: color first. */
    private fun rank(type: String) = when {
        type.contains("Painting", true) || type.contains("Glass", true) || type.contains("Manuscript", true) || type.contains("Mosaic", true) -> 0
        type.contains("Sculpture", true) || type.contains("Textile", true) || type.contains("Tapestry", true) -> 1
        else -> 2
    }

    private suspend fun aic(s: ArtSubject, page: Int, faithOnly: Boolean): Raw = withContext(Dispatchers.IO) {
        fun terms(field: String, values: List<String>) = JSONObject().put("terms", JSONObject().put("$field.keyword", org.json.JSONArray(values)))
        val filter = org.json.JSONArray().put(JSONObject().put("term", JSONObject().put("is_public_domain", true)))
        if (s.glass) filter.put(terms("classification_title", listOf("stained glass/leaded glass"))).put(terms("department_title", ArtRules.AIC_DEPARTMENTS))
        else filter.put(terms("artwork_type_title", ArtRules.AIC_TYPES)).put(terms("department_title", ArtRules.AIC_DEPARTMENTS))
        val params = JSONObject().put("q", if (s.glass) "saint Christ Virgin angel window" else s.query)
            .put("query", JSONObject().put("bool", JSONObject().put("filter", filter)))
            .put("fields", org.json.JSONArray(listOf("id", "title", "artist_title", "date_display", "image_id", "artwork_type_title", "place_of_origin", "medium_display", "term_titles", "subject_titles")))
            .put("limit", PAGE).put("page", page + 1)
        val data = JSONObject(get("https://api.artic.edu/api/v1/artworks/search?params=" + enc(params.toString())) ?: return@withContext Raw(emptyList(), false))
            .optJSONArray("data") ?: return@withContext Raw(emptyList(), false)
        Raw((0 until data.length()).mapNotNull { i ->
            val o = data.getJSONObject(i)
            val image = o.optString("image_id").takeIf { it.isNotBlank() && it != "null" } ?: return@mapNotNull null
            val type = clean(o.optString("artwork_type_title"))
            val title = clean(o.optString("title"))
            val subjects = o.optJSONArray("subject_titles")?.toString().orEmpty()
            if (!ArtRules.keep(s, faithOnly, title, subjects, subjects + " " + o.optJSONArray("term_titles") + " " + clean(o.optString("place_of_origin")), clean(o.optString("medium_display")))) return@mapNotNull null
            rank(type) to Artwork(
                AIC, "aic-" + o.optInt("id"), title, clean(o.optString("artist_title")), clean(o.optString("date_display")),
                "https://www.artic.edu/iiif/2/$image/full/400,/0/default.jpg",
                "https://www.artic.edu/iiif/2/$image/full/1686,/0/default.jpg"
            )
        }.sortedBy { it.first }.map { it.second }, data.length() >= PAGE)
    }

    private suspend fun cma(s: ArtSubject, page: Int, faithOnly: Boolean): Raw = withContext(Dispatchers.IO) {
        val url = "https://openaccess-api.clevelandart.org/api/artworks/?cc0=1&has_image=1&limit=$PAGE&skip=${page * PAGE}&q=" + enc(s.query) +
            (if (s.glass) "&type=Glass" else "") + "&fields=id,title,type,technique,department,culture,creators,creation_date,images"
        val data = JSONObject(get(url) ?: return@withContext Raw(emptyList(), false)).optJSONArray("data") ?: return@withContext Raw(emptyList(), false)
        Raw((0 until data.length()).mapNotNull { i ->
            val o = data.getJSONObject(i)
            val images = o.optJSONObject("images") ?: return@mapNotNull null
            val small = images.optJSONObject("web")?.optString("url").orEmpty()
            val large = images.optJSONObject("print")?.optString("url").orEmpty()
            if (small.isBlank()) return@mapNotNull null
            val type = clean(o.optString("type"))
            val department = clean(o.optString("department"))
            if (department !in ArtRules.CMA_DEPARTMENTS || (!s.glass && type !in ArtRules.CMA_TYPES)) return@mapNotNull null
            val title = clean(o.optString("title"))
            val culture = o.optJSONArray("culture")?.toString().orEmpty()
            if (!ArtRules.keep(s, faithOnly, title, "", culture, clean(o.optString("technique")) + if (s.glass && department == "Medieval Art") " church" else "")) return@mapNotNull null
            val artist = o.optJSONArray("creators")?.optJSONObject(0)?.optString("description").orEmpty().substringBefore(" (")
            rank(type) to Artwork(CMA, "cma-" + o.optInt("id"), title, clean(artist), clean(o.optString("creation_date")), small, large.ifBlank { small })
        }.sortedBy { it.first }.map { it.second }, data.length() >= PAGE)
    }

    /** The Met turns away apps that ask too much, so each page asks for fewer works, and a refusal is left alone for a while. */
    private const val MET_PAGE = 14
    @Volatile private var metRestUntil = 0L

    private suspend fun met(s: ArtSubject, page: Int, faithOnly: Boolean): Raw = withContext(Dispatchers.IO) {
        if (System.currentTimeMillis() < metRestUntil) return@withContext Raw(emptyList(), false)
        // The search gives object numbers only; each object is then read for its picture and rights.
        val url = "https://collectionapi.metmuseum.org/public/collection/v1.1/search?hasImages=true&q=" + enc(if (s.glass) "stained glass saint" else s.query) +
            (if (s.glass) "&medium=Glass" else "") + "&limit=$MET_PAGE&offset=${page * MET_PAGE}"
        val answer = runCatching { get(url)?.let { JSONObject(it) } }.getOrNull()
        if (answer == null) { metRestUntil = System.currentTimeMillis() + 5 * 60_000; return@withContext Raw(emptyList(), false) }
        val ids = answer.optJSONArray("objectIDs") ?: return@withContext Raw(emptyList(), false)
        val gate = Semaphore(4)
        Raw((0 until minOf(ids.length(), MET_PAGE)).map { i ->
            async {
                gate.withPermit {
                    runCatching {
                        val o = JSONObject(get("https://collectionapi.metmuseum.org/public/collection/v1/objects/" + ids.getLong(i)) ?: return@runCatching null)
                        val small = o.optString("primaryImageSmall")
                        if (!o.optBoolean("isPublicDomain") || small.isBlank()) return@runCatching null
                        if (o.optString("department") !in ArtRules.MET_DEPARTMENTS) return@runCatching null
                        val kind = o.optString("classification") + " " + o.optString("objectName")
                        if (ArtRules.isObject(kind)) return@runCatching null
                        val title = clean(o.optString("title"))
                        val tags = o.optJSONArray("tags")?.toString().orEmpty()
                        if (!ArtRules.keep(s, faithOnly, title, tags, tags + " " + o.optString("culture") + " " + o.optString("country"), o.optString("medium") + " " + kind)) return@runCatching null
                        rank(kind) to Artwork(
                            MET, "met-" + o.optLong("objectID"), title, clean(o.optString("artistDisplayName")),
                            clean(o.optString("objectDate")), small, o.optString("primaryImage").ifBlank { small }
                        )
                    }.getOrNull()
                }
            }
        }.awaitAll().filterNotNull().sortedBy { it.first }.map { it.second }, ids.length() >= MET_PAGE)
    }

    /** A small picture to stand for a subject: found once, then remembered. */
    suspend fun cover(c: android.content.Context, s: ArtSubject): String? = withContext(Dispatchers.IO) {
        val prefs = c.getSharedPreferences("art_covers", android.content.Context.MODE_PRIVATE)
        prefs.getString(s.name, null) ?: run {
            val found = runCatching { aic(s, 0, true).items.firstOrNull() }.getOrNull() ?: runCatching { cma(s, 0, true).items.firstOrNull() }.getOrNull()
            found?.thumbUrl?.also { prefs.edit().putString(s.name, it).apply() }
        }
    }

    private fun clean(s: String) = if (s == "null") "" else s.trim()
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun get(url: String): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 15_000
        c.setRequestProperty("AIC-User-Agent", AGENT)
        c.setRequestProperty("User-Agent", AGENT)
        return try { if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText() } else null } finally { c.disconnect() }
    }

    private val thumbs = LruCache<String, Bitmap>(60)

    /** A small picture for the results grid (kept in memory while the app runs). */
    suspend fun thumbnail(url: String): Bitmap? = thumbs.get(url) ?: withContext(Dispatchers.IO) {
        download(url, 480)?.also { thumbs.put(url, it) }
    }

    /** Downloads a picture, scaled down so its long side is at most [maxSide] px. */
    suspend fun download(url: String, maxSide: Int): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 30_000
            c.setRequestProperty("AIC-User-Agent", AGENT)
            c.setRequestProperty("User-Agent", AGENT)
            val bytes = try { if (c.responseCode == 200) c.inputStream.use { it.readBytes() } else null } finally { c.disconnect() }
            bytes ?: return@runCatching null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull()
    }
}

/** Artworks kept with the heart in Find art, newest first, stored on the phone. */
object ArtFavorites {
    private fun prefs(c: android.content.Context) = c.getSharedPreferences("art_favorites", android.content.Context.MODE_PRIVATE)

    fun all(c: android.content.Context): List<Artwork> = read(export(c))

    /** For backups. */
    fun export(c: android.content.Context): org.json.JSONArray =
        try { org.json.JSONArray(prefs(c).getString("list", "[]")) } catch (e: Exception) { org.json.JSONArray() }
    fun restore(c: android.content.Context, a: org.json.JSONArray, replace: Boolean) {
        val keep = if (replace) emptyList() else all(c)
        save(c, keep + read(a).filter { f -> f.id.isNotEmpty() && keep.none { it.id == f.id } })
    }

    private fun read(a: org.json.JSONArray): List<Artwork> = try {
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Artwork(o.optString("source"), o.optString("id"), o.optString("title"), o.optString("artist"), o.optString("date"), o.optString("thumb"), o.optString("full"))
        }
    } catch (e: Exception) { emptyList() }

    /** Adds [a] if it isn't kept yet, else takes it out; returns whether it's kept now. */
    fun toggle(c: android.content.Context, a: Artwork): Boolean {
        val list = all(c).toMutableList()
        val kept = list.none { it.id == a.id }
        if (kept) list.add(0, a) else list.removeAll { it.id == a.id }
        save(c, list)
        return kept
    }

    private fun save(c: android.content.Context, list: List<Artwork>) {
        val arr = org.json.JSONArray()
        list.forEach { w ->
            arr.put(JSONObject().put("source", w.source).put("id", w.id).put("title", w.title).put("artist", w.artist)
                .put("date", w.date).put("thumb", w.thumbUrl).put("full", w.fullUrl))
        }
        prefs(c).edit().putString("list", arr.toString()).apply()
    }
}

/**
 * What may appear in Find art. Works come only from departments of Christian cultures and are
 * pictures or sculpture, never tableware or other objects; anything about other religions' gods,
 * worship or stories is left out, as are nudes. These hold whether or not "Christian art only" is on;
 * with it on, a work must also be about something Christian.
 */
object ArtRules {
    val AIC_DEPARTMENTS = listOf("Painting and Sculpture of Europe", "Prints and Drawings", "Applied Arts of Europe", "Arts of the Americas", "Textiles")
    val AIC_TYPES = listOf("Painting", "Print", "Drawing and Watercolor", "Sculpture", "Miniature Painting", "Icon", "Mosaic")
    val CMA_DEPARTMENTS = setOf("European Painting and Sculpture", "Medieval Art", "Prints", "Drawings", "American Painting and Sculpture", "Modern European Painting and Sculpture", "Decorative Art and Design")
    val CMA_TYPES = setOf("Painting", "Sculpture", "Print", "Drawing", "Manuscript", "Miniature", "Mosaic", "Tapestry", "Icon", "Bound Volume")
    val MET_DEPARTMENTS = setOf(
        "European Paintings", "European Sculpture and Decorative Arts", "Medieval Art", "The Cloisters", "Drawings and Prints", "Robert Lehman Collection", "The American Wing"
    )

    private val ignore = RegexOption.IGNORE_CASE
    /** Subject words that mark a work as Christian. */
    private val FAITH = Regex(
        "christ|biblical|\\bbible|jesus|\\bvirgin\\b|madonna|\\bsaints?\\b|\\bst\\. |\\bangels?\\b|archangel|apostle|crucif|nativity|devotion|\\bcross\\b|church|cathedral|chapel|" +
            "\\bholy\\b|annunciation|resurrection|gospel|prophet|\\bpope\\b|\\bmonks?\\b|\\bnun\\b|psalter|missal|book of hours|gradual|antiphon|trinity|baptism|last supper|magi\\b|" +
            "\\bmoses\\b|king david|\\babraham\\b|\\bnoah\\b|adam and eve|\\bsamson\\b|solomon|\\besther\\b|\\bjonah\\b|\\bjob\\b|prodigal|samaritan|pietà|pieta|lamentation|apocalypse|judas|evangelist|martyr",
        ignore
    )
    /** Other religions and mythologies, and nudes. */
    private val SKIP = Regex(
        "\\b(?:nude|nudes|naked|bathers?|erotic|odalisque)\\b|" +
            "hindu|\\bkrishna|vishnu|\\bshiva\\b|\\bsiva\\b|ganesh|\\bdurga|\\bkali\\b|lakshmi|parvati|\\brama\\b|ramayana|mahabharata|\\bdevi\\b|\\bjain\\b|jina\\b|buddh|bodhisattva|guanyin|kannon|avalokit|" +
            "\\btara\\b|mandala|tantr|daois|taois|shinto|confuci|islam|muslim|muhammad|mohammed|qur.?an|koran|mosque|mughal|sufi|zoroast|" +
            "\\bzeus\\b|jupiter|\\bjuno\\b|\\bhera\\b|\\bvenus\\b|aphrodite|\\bapollo\\b|\\bdiana\\b|artemis|minerva|athena|\\bmercury\\b|hermes|neptune|poseidon|\\bmars\\b|\\bares\\b|vulcan\\b|bacch|dionys|silenus|" +
            "\\bceres\\b|\\bpluto\\b|proserpin|persephone|\\bcupid|\\beros\\b|psyche|hercules|herakles|perseus|medusa|gorgon|theseus|minotaur|orpheus|eurydice|\\bleda\\b|europa\\b|danae|danaë|ganymede|narcissus|daphne|" +
            "nymph|satyr|\\bfaun|centaur|muses\\b|three graces|judgment of paris|\\bparis\\b.*\\bhelen|trojan|aeneas|odysse|ulysses|polycrates|mytholog|goddess|\\bgods\\b|pagan|\\bidols?\\b|sibyl|sphinx|" +
            "\\bisis\\b|osiris|\\bhorus|anubis|\\bamun\\b|pharaoh.s tomb|\\bthoth\\b|aztec|\\bmaya\\b|quetzal|\\binca\\b|\\byoruba|fetish|shaman|totem|kachina|witch|sorcer|demonic|occult|zodiac|astrolog",
        ignore
    )
    private val PLACES = Regex("\\b(?:india|china|japan|tibet|nepal|thailand|cambodia|korea|iran|persia|turkey|pakistan|indonesia|burma|sri lanka|mexico, (?:aztec|maya))", ignore)
    /** Things rather than pictures. */
    private val OBJECT = Regex(
        "\\b(?:vase|jars?|cups?|bowls?|bottles?|beakers?|goblets?|tankards?|ewers?|pitchers?|jugs?|plates?|dish|dishes|platters?|trays?|box|boxes|caskets?|chalices?|ciborium|paten|censers?|candlesticks?|lamps?|lampshades?|" +
            "inkwells?|flasks?|urns?|tureens?|teapots?|coffee|spoons?|knives|knife|forks?|coins?|medals?|rings?|brooch|pendants?|necklaces?|buttons?|buckles?|chairs?|tables?|cabinets?|chests?|clocks?|watch|fans?|" +
            "armor|helmets?|swords?|daggers?|pistols?|shoes?|dress|coat|lace|buttons|keys?|locks?|door knocker|mirror|frames?|snuff|vessels?|cover for)\\b",
        ignore
    )
    /** A window rather than glassware: how stained glass is made. */
    private val WINDOW = Regex("stained|pot.?metal|silver.?stain|vitreous paint|white glass|leaded|grisaille|roundel|window", ignore)
    private val SECULAR_GLASS = Regex("heraldic|arms of|coat of arms|welcome panel|lovers|minstrel|hunt\\b|casino|tiffany|favrile|aconite|landscape|memorial window\\) lilies|unicorn|labou?rs? of|playing", ignore)
    private val CHURCH_GLASS = Regex(
        FAITH.pattern + "|donor|worship|bishop|abbot|king\\b|queen|tobias|tobit|susanna|judith|daniel|joseph|jacob|isaac|david|adam|\\beve\\b|gethsemane|passion|judgment of solomon|ahasuerus|mordecha|elder|peter|paul|john|mary\\b|catherine|nicholas|michael|stephen|margaret",
        ignore
    )

    fun isObject(kind: String) = OBJECT.containsMatchIn(kind)

    /** [subjects] = the museum's subject tags, [words] = everything else said about the work, [medium] = what it's made of. */
    fun keep(s: ArtSubject, faithOnly: Boolean, title: String, subjects: String, words: String, medium: String): Boolean {
        val about = "$title $subjects"
        if (SKIP.containsMatchIn("$about $words") || PLACES.containsMatchIn(words) || OBJECT.containsMatchIn(title)) return false
        if (s.glass) return WINDOW.containsMatchIn("$medium $title") && !SECULAR_GLASS.containsMatchIn("$title $medium") && CHURCH_GLASS.containsMatchIn(about)
        if (s.about != null && !s.about.containsMatchIn(about)) return false
        return !faithOnly || FAITH.containsMatchIn(about)
    }
}
