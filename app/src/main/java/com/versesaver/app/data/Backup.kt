package com.versesaver.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import java.io.File
import java.io.OutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Whole-app backup (one JSON file), restore (replace or merge) and a readable export (a zip of
 * Markdown files). API keys are never written into a backup.
 */
object Backup {
    const val FORMAT_VERSION = 1
    private const val APP = "VerseSaver"

    fun fileName(day: LocalDate = LocalDate.now()) = "VerseSaver-backup-$day.json"
    fun exportFileName(day: LocalDate = LocalDate.now()) = "VerseSaver-export-$day.zip"

    // ------------------------------------------------------------------
    // Backup
    // ------------------------------------------------------------------

    suspend fun toJson(context: Context): String = withContext(Dispatchers.IO) {
        val db = AppDatabase.get(context)
        val x = db.extrasDao()
        val settings = SettingsRepository(context)
        val o = JSONObject()
        o.put("app", APP)
        o.put("formatVersion", FORMAT_VERSION)
        o.put("appVersion", appVersion(context))
        o.put("exportedAt", System.currentTimeMillis())
        o.put("folders", JSONArray(x.allFolders().map { JSONObject().put("id", it.id).put("name", it.name).put("pinned", it.pinned) }))
        o.put("verses", JSONArray(x.allVerses().map {
            JSONObject().put("id", it.id).put("folderId", it.folderId).put("reference", it.reference).put("text", it.text)
                .put("note", it.note).put("translation", it.translation).put("createdAt", it.createdAt).put("pinned", it.pinned).put("position", it.position)
        }))
        o.put("sermonCategories", JSONArray(x.allSermonCategories().map { JSONObject().put("id", it.id).put("name", it.name).put("pinned", it.pinned) }))
        o.put("sermonNotes", JSONArray(x.allSermonNotes().map {
            JSONObject().put("id", it.id).put("title", it.title).put("body", it.body).put("dateEpochDay", it.dateEpochDay)
                .put("source", it.source).put("createdAt", it.createdAt).put("pinned", it.pinned)
        }))
        o.put("sermonNoteCategories", JSONArray(x.allSermonLinks().map { JSONObject().put("noteId", it.noteId).put("categoryId", it.categoryId) }))
        o.put("prayerCategories", JSONArray(x.allPrayerCategories().map { JSONObject().put("id", it.id).put("name", it.name).put("pinned", it.pinned) }))
        o.put("prayers", JSONArray(x.allPrayers().map {
            JSONObject().put("id", it.id).put("categoryId", it.categoryId).put("title", it.title).put("body", it.body)
                .put("pinned", it.pinned).put("createdAt", it.createdAt).put("answeredEpochDay", it.answeredEpochDay ?: JSONObject.NULL)
                .put("answerNote", it.answerNote).put("verseRef", it.verseRef)
        }))
        o.put("memoryProgress", JSONArray(x.allMemory().map {
            JSONObject().put("verseId", it.verseId).put("stage", it.stage).put("ease", it.ease).put("intervalDays", it.intervalDays)
                .put("dueEpochDay", it.dueEpochDay).put("reps", it.reps).put("lapses", it.lapses)
                .put("lastReviewedEpochDay", it.lastReviewedEpochDay ?: JSONObject.NULL)
        }))
        o.put("prayerLog", JSONArray(x.allPrayerLog().map {
            JSONObject().put("id", it.id).put("prayerId", it.prayerId).put("epochDay", it.epochDay).put("prayedAt", it.prayedAt)
        }))
        o.put("landingHtml", settings.landingHtmlNow())
        o.put("settings", settings.exportSettings())
        o.put("shareSetups", com.versesaver.app.share.ShareSetups.export(context))
        o.put("artFavorites", ArtFavorites.export(context))
        o.toString(1)
    }

    /** Writes a backup to [uri] (from the system file picker) and remembers when. */
    suspend fun writeBackup(context: Context, uri: Uri) {
        val json = toJson(context)
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray()) }
                ?: error("Couldn't open the file to write.")
        }
        SettingsRepository(context).setLastBackup(System.currentTimeMillis())
    }

    // ------------------------------------------------------------------
    // Restore
    // ------------------------------------------------------------------

    class BackupError(message: String) : Exception(message)

    /** Everything in a backup file, read and checked before anything is changed. */
    class Contents(
        val folders: List<Folder>, val verses: List<Verse>,
        val sermonCategories: List<SermonCategory>, val notes: List<SermonNote>, val links: List<SermonNoteCategory>,
        val prayerCategories: List<PrayerCategory>, val prayers: List<Prayer>,
        val memory: List<MemoryProgress>, val log: List<PrayerLog>,
        val landingHtml: String?, val settings: JSONObject?,
        /** Saved share setups and favorite art; null in backups made before 2.26. */
        val shareSetups: JSONArray? = null, val artFavorites: JSONArray? = null
    )

    suspend fun read(context: Context, uri: Uri): Contents = withContext(Dispatchers.IO) {
        val text = try {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
        } catch (e: Exception) { null } ?: throw BackupError("Couldn't open that file.")
        parse(text)
    }

    fun parse(text: String): Contents {
        val o = try { JSONObject(text) } catch (e: Exception) { throw BackupError("That file isn't a Verse Saver backup.") }
        if (o.optString("app") != APP || !o.has("formatVersion")) throw BackupError("That file isn't a Verse Saver backup.")
        val version = o.optInt("formatVersion", -1)
        if (version > FORMAT_VERSION) {
            throw BackupError("This backup was made by a newer Verse Saver (${o.optString("appVersion")}). Update the app, then try again.")
        }
        if (version < 1) throw BackupError("That file isn't a Verse Saver backup.")
        fun arr(name: String) = o.optJSONArray(name) ?: JSONArray()
        fun <T> list(name: String, f: (JSONObject) -> T): List<T> = arr(name).let { a -> (0 until a.length()).map { f(a.getJSONObject(it)) } }
        fun JSONObject.longOrNull(k: String) = if (isNull(k) || !has(k)) null else getLong(k)
        return try {
            Contents(
                folders = list("folders") { Folder(it.getLong("id"), it.getString("name"), it.optBoolean("pinned")) },
                verses = list("verses") {
                    Verse(it.getLong("id"), it.getLong("folderId"), it.getString("reference"), it.getString("text"),
                        it.optString("note"), it.optString("translation"), it.optLong("createdAt", System.currentTimeMillis()), it.optBoolean("pinned"), it.optInt("position"))
                },
                sermonCategories = list("sermonCategories") { SermonCategory(it.getLong("id"), it.getString("name"), it.optBoolean("pinned")) },
                notes = list("sermonNotes") {
                    SermonNote(it.getLong("id"), it.getString("title"), it.getString("body"), it.getLong("dateEpochDay"),
                        it.optString("source", "typed"), it.optLong("createdAt", System.currentTimeMillis()), it.optBoolean("pinned"))
                },
                links = list("sermonNoteCategories") { SermonNoteCategory(it.getLong("noteId"), it.getLong("categoryId")) },
                prayerCategories = list("prayerCategories") { PrayerCategory(it.getLong("id"), it.getString("name"), it.optBoolean("pinned")) },
                prayers = list("prayers") {
                    Prayer(it.getLong("id"), it.getLong("categoryId"), it.getString("title"), it.getString("body"), it.optBoolean("pinned"),
                        it.optLong("createdAt", System.currentTimeMillis()), it.longOrNull("answeredEpochDay"),
                        it.optString("answerNote"), it.optString("verseRef"))
                },
                memory = list("memoryProgress") {
                    MemoryProgress(it.getLong("verseId"), it.optInt("stage"), it.optDouble("ease", 2.5), it.optInt("intervalDays"),
                        it.optLong("dueEpochDay"), it.optInt("reps"), it.optInt("lapses"), it.longOrNull("lastReviewedEpochDay"))
                },
                log = list("prayerLog") { PrayerLog(it.optLong("id"), it.getLong("prayerId"), it.getLong("epochDay"), it.optLong("prayedAt")) },
                landingHtml = if (o.has("landingHtml")) o.optString("landingHtml") else null,
                settings = o.optJSONObject("settings"),
                shareSetups = o.optJSONArray("shareSetups"), artFavorites = o.optJSONArray("artFavorites")
            )
        } catch (e: BackupError) {
            throw e
        } catch (e: Exception) {
            throw BackupError("That backup file is damaged and can't be read.")
        }
    }

    /** Replaces all data with [c]. A safety copy of the current data is saved first. */
    suspend fun replaceAll(context: Context, c: Contents): String {
        saveSafetyCopy(context)
        val db = AppDatabase.get(context)
        val x = db.extrasDao()
        // Links that point at rows the file doesn't have would break foreign keys: leave them out.
        val folderIds = c.folders.map { it.id }.toSet()
        val noteIds = c.notes.map { it.id }.toSet()
        val sermonCatIds = c.sermonCategories.map { it.id }.toSet()
        val prayerCatIds = c.prayerCategories.map { it.id }.toSet()
        val verses = c.verses.filter { it.folderId in folderIds }
        val verseIds = verses.map { it.id }.toSet()
        val prayers = c.prayers.filter { it.categoryId in prayerCatIds }
        val prayerIds = prayers.map { it.id }.toSet()
        db.withTransaction {
            // Deleting folders and categories also deletes their verses, prayers, progress and log (cascade).
            x.clearSermonLinks(); x.clearSermonNotes(); x.clearSermonCategories()
            x.clearFolders(); x.clearPrayerCategories()
            c.folders.forEach { x.insertFolder(it) }
            verses.forEach { x.insertVerse(it) }
            c.sermonCategories.forEach { x.insertSermonCategory(it) }
            c.notes.forEach { x.insertSermonNote(it) }
            c.links.filter { it.noteId in noteIds && it.categoryId in sermonCatIds }.forEach { x.insertSermonLink(it) }
            c.prayerCategories.forEach { x.insertPrayerCategory(it) }
            prayers.forEach { x.insertPrayer(it) }
            c.memory.filter { it.verseId in verseIds }.forEach { x.insertMemory(it) }
            c.log.filter { it.prayerId in prayerIds }.forEach { x.insertPrayerLog(it) }
        }
        val settings = SettingsRepository(context)
        c.landingHtml?.let { settings.setLandingHtml(it) }
        c.settings?.let { settings.importSettings(it) }
        restoreShare(context, c, replace = true)
        return "Restored ${count(verses.size, "verse")}, ${count(c.notes.size, "note")}, ${count(prayers.size, "prayer")}."
    }

    /**
     * Adds [c] to what's already here. Folders and categories with the same name are combined,
     * items get new ids, and exact duplicates are skipped, so merging the same file twice adds nothing.
     */
    suspend fun merge(context: Context, c: Contents): String {
        val db = AppDatabase.get(context)
        val x = db.extrasDao()
        var addedVerses = 0
        var addedNotes = 0
        var addedPrayers = 0
        db.withTransaction {
            fun key(s: String) = s.trim().lowercase()

            // Folders and verses
            val folderByName = x.allFolders().associateBy { key(it.name) }.toMutableMap()
            val folderMap = mutableMapOf<Long, Long>()
            c.folders.forEach { f ->
                folderMap[f.id] = folderByName[key(f.name)]?.id
                    ?: x.insertFolder(f.copy(id = 0)).also { folderByName[key(f.name)] = f.copy(id = it) }
            }
            val existingVerses = x.allVerses().map { Triple(it.folderId, it.reference.trim(), it.text.trim()) }.toMutableSet()
            val verseMap = mutableMapOf<Long, Long>()
            c.verses.forEach { v ->
                val folder = folderMap[v.folderId] ?: return@forEach
                val k = Triple(folder, v.reference.trim(), v.text.trim())
                if (k in existingVerses) return@forEach
                verseMap[v.id] = x.insertVerse(v.copy(id = 0, folderId = folder))
                existingVerses += k
                addedVerses++
            }
            c.memory.forEach { m -> verseMap[m.verseId]?.let { x.insertMemory(m.copy(verseId = it)) } }

            // Sermon categories, notes and their links
            val catByName = x.allSermonCategories().associateBy { key(it.name) }.toMutableMap()
            val catMap = mutableMapOf<Long, Long>()
            c.sermonCategories.forEach { s ->
                catMap[s.id] = catByName[key(s.name)]?.id
                    ?: x.insertSermonCategory(s.copy(id = 0)).also { catByName[key(s.name)] = s.copy(id = it) }
            }
            val existingNotes = x.allSermonNotes().map { key(it.title) to it.dateEpochDay }.toMutableSet()
            val noteMap = mutableMapOf<Long, Long>()
            c.notes.forEach { n ->
                val k = key(n.title) to n.dateEpochDay
                if (k in existingNotes) return@forEach
                noteMap[n.id] = x.insertSermonNote(n.copy(id = 0))
                existingNotes += k
                addedNotes++
            }
            c.links.forEach { l ->
                val note = noteMap[l.noteId] ?: return@forEach
                val cat = catMap[l.categoryId] ?: return@forEach
                x.insertSermonLink(SermonNoteCategory(note, cat))
            }

            // Prayer categories, prayers and the prayer log
            val pcatByName = x.allPrayerCategories().associateBy { key(it.name) }.toMutableMap()
            val pcatMap = mutableMapOf<Long, Long>()
            c.prayerCategories.forEach { s ->
                pcatMap[s.id] = pcatByName[key(s.name)]?.id
                    ?: x.insertPrayerCategory(s.copy(id = 0)).also { pcatByName[key(s.name)] = s.copy(id = it) }
            }
            val existingPrayers = x.allPrayers().map { key(it.title) to it.body.trim() }.toMutableSet()
            val prayerMap = mutableMapOf<Long, Long>()
            c.prayers.forEach { p ->
                val cat = pcatMap[p.categoryId] ?: return@forEach
                val k = key(p.title) to p.body.trim()
                if (k in existingPrayers) return@forEach
                prayerMap[p.id] = x.insertPrayer(p.copy(id = 0, categoryId = cat))
                existingPrayers += k
                addedPrayers++
            }
            c.log.forEach { l -> prayerMap[l.prayerId]?.let { x.insertPrayerLog(l.copy(id = 0, prayerId = it)) } }
        }
        // The start-screen box is only filled in when it's empty here.
        val settings = SettingsRepository(context)
        if (settings.landingHtmlNow().isBlank() && !c.landingHtml.isNullOrBlank()) settings.setLandingHtml(c.landingHtml)
        restoreShare(context, c, replace = false)
        return "Added ${count(addedVerses, "verse")}, ${count(addedNotes, "note")}, ${count(addedPrayers, "prayer")}."
    }

    /** Setups and favorite art, when the backup has them. A bad picture must not undo the rest of a restore. */
    private suspend fun restoreShare(context: Context, c: Contents, replace: Boolean): Unit = withContext(Dispatchers.IO) {
        try { c.shareSetups?.let { com.versesaver.app.share.ShareSetups.restore(context, it, replace) } } catch (e: Exception) { }
        try { c.artFavorites?.let { ArtFavorites.restore(context, it, replace) } } catch (e: Exception) { }
    }

    private fun appVersion(context: Context): String = try {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
    } catch (e: Exception) { "" }

    private fun count(n: Int, noun: String) = "$n $noun${if (n == 1) "" else "s"}"

    /** Quietly keeps a copy of the current data in the app's private files before a replace (last 3 kept). */
    private suspend fun saveSafetyCopy(context: Context) {
        val json = toJson(context)
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "safety-backups").apply { mkdirs() }
            File(dir, "before-restore-${System.currentTimeMillis()}.json").writeText(json)
            dir.listFiles()?.sortedByDescending { it.name }?.drop(3)?.forEach { it.delete() }
        }
    }

    // ------------------------------------------------------------------
    // Readable export (zip of Markdown)
    // ------------------------------------------------------------------

    suspend fun writeReadableExport(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Couldn't open the file to write.")
        out.use { writeZip(context, it) }
    }

    private suspend fun writeZip(context: Context, stream: OutputStream) {
        val x = AppDatabase.get(context).extrasDao()
        val day = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        fun fmt(epochDay: Long) = LocalDate.ofEpochDay(epochDay).format(day)
        ZipOutputStream(stream).use { zip ->
            fun put(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }

            // Saved Verses.md
            val folders = x.allFolders().sortedBy { it.name.lowercase() }
            val verses = x.allVerses().groupBy { it.folderId }
            put("Saved Verses.md", buildString {
                append("# Saved Verses\n\n")
                folders.forEach { f ->
                    append("## ").append(f.name).append("\n\n")
                    verses[f.id].orEmpty().sortedBy { it.createdAt }.forEach { v ->
                        append("### ").append(v.reference)
                        if (v.translation.isNotBlank()) append(" (").append(v.translation).append(')')
                        append("\n\n").append(v.text.trim()).append("\n\n")
                        if (v.note.isNotBlank()) append("> ").append(v.note.trim().replace("\n", "\n> ")).append("\n\n")
                    }
                }
            })

            // Sermon Notes/YYYY-MM-DD Title.md
            val cats = x.allSermonCategories().associateBy { it.id }
            val linksByNote = x.allSermonLinks().groupBy { it.noteId }
            val used = mutableSetOf<String>()
            x.allSermonNotes().sortedBy { it.dateEpochDay }.forEach { n ->
                val base = "${LocalDate.ofEpochDay(n.dateEpochDay)} ${safeName(n.title).ifBlank { "Untitled" }}"
                var name = base
                var i = 2
                while (!used.add(name.lowercase())) name = "$base (${i++})"
                val categories = linksByNote[n.id].orEmpty().mapNotNull { cats[it.categoryId]?.name }
                put("Sermon Notes/$name.md", buildString {
                    append("# ").append(n.title).append("\n\n")
                    append("Date: ").append(fmt(n.dateEpochDay)).append("  \n")
                    if (categories.isNotEmpty()) append("Categories: ").append(categories.joinToString(", ")).append("  \n")
                    append('\n').append(HtmlText.toMarkdown(HtmlText.underscoresToBlanks(n.body)))
                })
            }

            // Prayers.md
            val prayerCats = x.allPrayerCategories().sortedBy { it.name.lowercase() }
            val prayers = x.allPrayers()
            val stats = x.prayerStats().associateBy { it.prayerId }
            put("Prayers.md", buildString {
                append("# Prayers\n\n")
                prayerCats.forEach { c ->
                    val open = prayers.filter { it.categoryId == c.id && it.answeredEpochDay == null }
                    if (open.isEmpty()) return@forEach
                    append("## ").append(c.name).append("\n\n")
                    open.sortedBy { it.createdAt }.forEach { p ->
                        append("### ").append(p.title).append("\n\n")
                        HtmlText.toMarkdown(p.body).takeIf { it.isNotBlank() }?.let { append(it).append('\n') }
                    }
                }
                val answered = prayers.filter { it.answeredEpochDay != null }.sortedByDescending { it.answeredEpochDay }
                if (answered.isNotEmpty()) {
                    append("## Answered\n\n")
                    answered.forEach { p ->
                        append("### ").append(p.title).append("\n\n")
                        append("Answered ").append(fmt(p.answeredEpochDay!!))
                        stats[p.id]?.let { append(" · prayed ").append(it.times).append(if (it.times == 1) " time" else " times") }
                        append("  \n")
                        if (p.answerNote.isNotBlank()) append("How: ").append(p.answerNote.trim()).append("  \n")
                        if (p.verseRef.isNotBlank()) append("Verse: ").append(p.verseRef.trim()).append("  \n")
                        append('\n')
                        HtmlText.toMarkdown(p.body).takeIf { it.isNotBlank() }?.let { append(it).append('\n') }
                    }
                }
            })
        }
    }

    private fun safeName(s: String) = s.replace(Regex("""[\\/:*?"<>|\n\r\t]"""), " ").replace(Regex("\\s+"), " ").trim().take(80)
}
