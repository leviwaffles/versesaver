package com.versesaver.app.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.versesaver.app.data.SettingsRepository
import java.io.File
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

/** A card that was shared, saved or set as wallpaper: the verse and everything about how it looked. */
data class SharedCard(
    val id: String, val time: Long, val verse: ShareVerse, val prefs: SettingsRepository.SharePrefs,
    val marks: Set<Int>, val parts: Int, val picture: String
)

/**
 * The cards sent before, newest first, kept on the phone in files/share_history: a list
 * (history.json), a small picture of each card, and one copy of each background picture however many
 * cards use it. The latest [KEEP] are kept. Does file work, so call it off the main thread.
 */
object ShareHistory {
    const val KEEP = 60
    private fun dir(c: Context) = File(c.filesDir, "share_history").apply { mkdirs() }
    private fun listFile(c: Context) = File(dir(c), "history.json")
    private fun thumb(c: Context, id: String) = File(dir(c), "${id}_small.jpg")

    @Synchronized fun all(c: Context): List<SharedCard> = try {
        val f = listFile(c)
        if (!f.exists()) emptyList() else fromJson(f.readText())
    } catch (e: Exception) { emptyList() }

    fun thumbnail(c: Context, id: String): Bitmap? = try {
        thumb(c, id).takeIf { it.exists() }?.readBytes()?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    } catch (e: Exception) { null }

    /** Remembers a card. The same card sent again moves to the top instead of being listed twice. */
    @Synchronized fun add(c: Context, verse: ShareVerse, prefs: SettingsRepository.SharePrefs, accent: Int, marks: Set<Int>, parts: Int, card: Bitmap?) {
        try {
            val look = ShareSetups.pinned(prefs, accent)
            val source = ShareSetups.source(c, look.style)?.takeIf { it.exists() }
            var picture = ""
            if (source != null) {
                val bytes = source.readBytes()
                picture = "pic_" + MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) } + ".jpg"
                File(dir(c), picture).let { if (!it.exists()) it.writeBytes(bytes) }
            }
            val list = all(c)
            val same = list.firstOrNull { it.verse == verse && it.prefs == look && it.marks == marks && it.parts == parts && it.picture == picture }
            val item = SharedCard(same?.id ?: java.util.UUID.randomUUID().toString(), System.currentTimeMillis(), verse, look, marks, parts, picture)
            if (card != null) thumb(c, item.id).outputStream().use { card.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            write(c, (listOf(item) + list.filter { it.id != item.id }).take(KEEP))
        } catch (e: Exception) { /* sending the card matters more than remembering it */ }
    }

    /** Puts the card's background picture back as the current art or photo. False if it is gone. */
    @Synchronized fun restorePicture(c: Context, item: SharedCard): Boolean {
        val target = ShareSetups.source(c, item.prefs.style) ?: return true
        if (item.picture.isEmpty()) return true // sent before a picture was chosen
        val kept = File(dir(c), item.picture)
        return try { if (!kept.exists()) false else { kept.copyTo(target, overwrite = true); true } } catch (e: Exception) { false }
    }

    @Synchronized fun delete(c: Context, id: String): Boolean = try { write(c, all(c).filter { it.id != id }); true } catch (e: Exception) { false }
    @Synchronized fun clear(c: Context): Boolean = try { write(c, emptyList()); true } catch (e: Exception) { false }

    /** Writes the list, then removes pictures no card in it uses. */
    private fun write(c: Context, list: List<SharedCard>) {
        val tmp = File(dir(c), "history.json.tmp")
        tmp.writeText(toJson(list))
        java.nio.file.Files.move(tmp.toPath(), listFile(c).toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        val used = list.flatMap { listOf(it.picture, it.id + "_small.jpg") }.toSet() + "history.json"
        dir(c).listFiles()?.forEach { if (it.name !in used) it.delete() }
    }

    internal fun toJson(list: List<SharedCard>): String = JSONArray().apply {
        list.forEach { s ->
            put(ShareSetups.prefsJson(s.prefs).put("id", s.id).put("time", s.time).put("reference", s.verse.reference).put("text", s.verse.text)
                .put("version", s.verse.translation).put("marks", JSONArray(s.marks.sorted())).put("parts", s.parts).put("picture", s.picture))
        }
    }.toString()

    internal fun fromJson(s: String): List<SharedCard> {
        val a = JSONArray(s)
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id").ifEmpty { return@mapNotNull null }
            val m = o.optJSONArray("marks") ?: JSONArray()
            SharedCard(
                id, o.optLong("time"), ShareVerse(o.optString("reference"), o.optString("text"), o.optString("version")),
                ShareSetups.prefsFrom(o), (0 until m.length()).map { m.optInt(it) }.toSet(), o.optInt("parts", 1).coerceAtLeast(1), o.optString("picture")
            )
        }
    }
}
