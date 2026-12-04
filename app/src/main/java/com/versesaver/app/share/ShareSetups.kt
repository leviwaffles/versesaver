package com.versesaver.app.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.versesaver.app.data.SettingsRepository
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** A card design kept under a name: everything but the verse, ready to put another verse in. */
data class ShareSetup(val id: String, val name: String, val prefs: SettingsRepository.SharePrefs)

/**
 * The saved setups, kept on the phone in files/share_setups: a list (setups.json), and for each
 * setup a small picture of the card and, for art and photo backgrounds, its own copy of the picture.
 * These do file work, so call them off the main thread. They go into "Back up everything".
 */
object ShareSetups {
    private fun dir(c: Context) = File(c.filesDir, "share_setups").apply { mkdirs() }
    private fun listFile(c: Context) = File(dir(c), "setups.json")
    private fun picture(c: Context, id: String) = File(dir(c), "$id.jpg")
    private fun thumb(c: Context, id: String) = File(dir(c), "${id}_small.jpg")

    /** Newest first. A setup that can't be read is left out rather than losing the rest. */
    @Synchronized fun all(c: Context): List<ShareSetup> = try {
        val f = listFile(c)
        if (!f.exists()) emptyList() else fromJson(f.readText())
    } catch (e: Exception) { emptyList() }

    /** Read whole and closed before decoding, so the file is free to be replaced or deleted. */
    fun thumbnail(c: Context, id: String): Bitmap? = try {
        thumb(c, id).takeIf { it.exists() }?.readBytes()?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    } catch (e: Exception) { null }

    /** Keeps [prefs] as a new setup, or over the one with [replaceId]; null if it couldn't be written. */
    @Synchronized fun save(c: Context, name: String, prefs: SettingsRepository.SharePrefs, accent: Int, card: Bitmap?, replaceId: String? = null): ShareSetup? = try {
        val id = replaceId ?: java.util.UUID.randomUUID().toString()
        val setup = ShareSetup(id, name.trim().ifEmpty { "Setup" }, pinned(prefs, accent))
        val source = source(c, prefs.style)
        if (source != null && source.exists()) source.copyTo(picture(c, id), overwrite = true) else picture(c, id).delete()
        if (card != null) thumb(c, id).outputStream().use { card.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        val list = all(c)
        write(c, if (list.any { it.id == id }) list.map { if (it.id == id) setup else it } else listOf(setup) + list)
        setup
    } catch (e: Exception) { null }

    /** Puts [setup]'s picture back as the current art or photo. False if its picture is gone. */
    @Synchronized fun restorePicture(c: Context, setup: ShareSetup): Boolean {
        val target = source(c, setup.prefs.style) ?: return true
        val kept = picture(c, setup.id)
        return try { if (!kept.exists()) false else { kept.copyTo(target, overwrite = true); true } } catch (e: Exception) { false }
    }

    @Synchronized fun rename(c: Context, id: String, name: String): Boolean = try {
        write(c, all(c).map { if (it.id == id) it.copy(name = name.trim().ifEmpty { it.name }) else it }); true
    } catch (e: Exception) { false }

    @Synchronized fun delete(c: Context, id: String): Boolean = try {
        write(c, all(c).filter { it.id != id })
        picture(c, id).delete(); thumb(c, id).delete(); true
    } catch (e: Exception) { false }

    /** The file an art or photo background is drawn from; null for the others. */
    internal fun source(c: Context, style: String): File? = when (style) {
        CardStyle.ART.name -> VerseImage.artFile(c)
        CardStyle.PHOTO.name -> VerseImage.photoFile(c)
        else -> null
    }

    /** Colors that follow the app's accent are fixed at what they are now, so the setup keeps its look. */
    internal fun pinned(p: SettingsRepository.SharePrefs, accent: Int): SettingsRepository.SharePrefs {
        val look = CardLook.fromJson(p.look)
        return when (p.style) {
            CardStyle.ACCENT.name -> p.copy(style = CardStyle.COLOR.name, look = look.copy(color1 = accent).toJson())
            CardStyle.FAITH.name -> p.copy(look = (if (look.sceneColor == 0) look.copy(sceneColor = accent) else look).toJson())
            else -> p
        }
    }

    /** Written beside the list and then moved over it, so a failed write can't damage it. */
    private fun write(c: Context, list: List<ShareSetup>) {
        val tmp = File(dir(c), "setups.json.tmp")
        tmp.writeText(toJson(list))
        java.nio.file.Files.move(tmp.toPath(), listFile(c).toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
    }

    internal fun prefsJson(p: SettingsRepository.SharePrefs): JSONObject = JSONObject().put("style", p.style).put("size", p.size)
        .put("translation", p.showTranslation).put("mark", p.showMark).put("look", p.look)

    internal fun prefsFrom(o: JSONObject) = SettingsRepository.SharePrefs(
        o.optString("style", "PAPER"), o.optString("size", "SQUARE"),
        o.optBoolean("translation", true), o.optBoolean("mark", false), o.optString("look")
    )

    /** The setup's own copy of its art or photo, for drawing with it without making it the current one. */
    fun loadPicture(c: Context, id: String): Bitmap? = try {
        picture(c, id).takeIf { it.exists() }?.readBytes()?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    } catch (e: Exception) { null }

    // ----- Backups: every setup with its pictures as text -----

    @Synchronized fun export(c: Context): JSONArray = JSONArray().apply {
        all(c).forEach { s ->
            val o = prefsJson(s.prefs).put("id", s.id).put("name", s.name)
            fun add(key: String, f: File) { if (f.exists()) o.put(key, android.util.Base64.encodeToString(f.readBytes(), android.util.Base64.NO_WRAP)) }
            add("picture", picture(c, s.id)); add("small", thumb(c, s.id))
            put(o)
        }
    }

    /** Brings setups back from a backup: in place of the ones here, or added to them ([replace] false; ones already here are kept). */
    @Synchronized fun restore(c: Context, a: JSONArray, replace: Boolean) {
        val here = all(c)
        val list = fromJson(a.toString()).filter { it.id.matches(Regex("[A-Za-z0-9-]+")) }
        val keep = if (replace) emptyList() else here
        val fresh = list.filter { s -> keep.none { it.id == s.id } }
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val id = o.optString("id")
            if (fresh.none { it.id == id }) continue
            fun put(key: String, f: File) { if (o.has(key)) f.writeBytes(android.util.Base64.decode(o.getString(key), android.util.Base64.DEFAULT)) }
            put("picture", picture(c, id)); put("small", thumb(c, id))
        }
        write(c, keep + fresh)
        if (replace) here.filter { h -> list.none { it.id == h.id } }.forEach { picture(c, it.id).delete(); thumb(c, it.id).delete() }
    }

    internal fun toJson(list: List<ShareSetup>): String = JSONArray().apply {
        list.forEach { s ->
            put(prefsJson(s.prefs).put("id", s.id).put("name", s.name))
        }
    }.toString()

    internal fun fromJson(s: String): List<ShareSetup> {
        val a = JSONArray(s)
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id").ifEmpty { return@mapNotNull null }
            ShareSetup(id, o.optString("name", "Setup"), prefsFrom(o))
        }
    }
}
