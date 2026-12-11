package com.versesaver.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A user-created folder such as "Encouragement". */
@Entity(tableName = "folders")
data class Folder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false
)

/** A saved verse. Deleting its folder cascades and deletes the verse too. */
@Entity(
    tableName = "verses",
    foreignKeys = [
        ForeignKey(
            entity = Folder::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("folderId")]
)
data class Verse(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val folderId: Long,
    val reference: String,          // e.g. "Philippians 4:13"
    val text: String,               // the verse itself
    val note: String = "",          // optional personal note
    val translation: String = "",   // optional label, e.g. "NIV"
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false,
    /** Its place in the folder, set by dragging (lowest first). New verses go to the top. */
    @ColumnInfo(defaultValue = "0") val position: Int = 0
)

/** Query result used by the home screen: a folder plus how many verses it holds. */
data class FolderWithCount(
    val id: Long,
    val name: String,
    val verseCount: Int,
    val pinned: Boolean = false
)

// ---------------------------------------------------------------------------
// Sermon notes and prayers (added in database version 2)
// ---------------------------------------------------------------------------

/** User-made category for sermon notes, e.g. "Romans series". */
@Entity(tableName = "sermon_categories")
data class SermonCategory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false
)

/** A sermon note. [body] is rich text stored as HTML. Its categories live in [SermonNoteCategory]. */
@Entity(tableName = "sermon_notes")
data class SermonNote(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val body: String,
    val dateEpochDay: Long,            // the note's date (LocalDate.toEpochDay), editable
    val source: String = "typed",      // "typed", "pdf" or "scan"
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false
)

/** Links a sermon note to a category. A note can be linked to many categories. */
@Entity(
    tableName = "sermon_note_categories",
    primaryKeys = ["noteId", "categoryId"],
    foreignKeys = [
        ForeignKey(entity = SermonNote::class, parentColumns = ["id"], childColumns = ["noteId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = SermonCategory::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("categoryId")]
)
data class SermonNoteCategory(
    val noteId: Long,
    val categoryId: Long
)

/** User-made category for prayers. */
@Entity(tableName = "prayer_categories")
data class PrayerCategory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false
)

/** A prayer. [body] is rich text stored as HTML. Pinned prayers show above all categories. */
@Entity(
    tableName = "prayers",
    foreignKeys = [
        ForeignKey(
            entity = PrayerCategory::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("categoryId")]
)
data class Prayer(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryId: Long,
    val title: String,
    val body: String,
    val pinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    /** Day it was answered (LocalDate.toEpochDay), or null while still praying. */
    val answeredEpochDay: Long? = null,
    /** How it was answered. */
    @ColumnInfo(defaultValue = "''") val answerNote: String = "",
    /** Optional verse that goes with the answer, e.g. "Psalm 40:1". */
    @ColumnInfo(defaultValue = "''") val verseRef: String = ""
)

/** Category row with how many items it holds (used for both sermon and prayer categories). */
data class CategoryWithCount(
    val id: Long,
    val name: String,
    val itemCount: Int,
    val pinned: Boolean = false
)

/** Sermon note plus its category names (comma separated), for list screens. */
data class SermonNoteItem(
    val id: Long,
    val title: String,
    val body: String,
    val dateEpochDay: Long,
    val categoryNames: String,
    val pinned: Boolean = false
)

/** Prayer plus its category name, for list screens. */
data class PrayerItem(
    val id: Long,
    val title: String,
    val body: String,
    val pinned: Boolean,
    val categoryId: Long,
    val categoryName: String,
    val answeredEpochDay: Long? = null,
    val answerNote: String = "",
    val verseRef: String = "",
    val createdAt: Long = 0
)

// ---------------------------------------------------------------------------
// Memory mode and the prayer log (added in database version 6)
// ---------------------------------------------------------------------------

/**
 * How well a verse is memorized, scheduled SM-2 style. [stage] is the last practice stage used
 * (0 read, 1 first letters, 2 fade, 3 recall). Deleting the verse deletes its progress.
 */
@Entity(
    tableName = "memory_progress",
    foreignKeys = [
        ForeignKey(entity = Verse::class, parentColumns = ["id"], childColumns = ["verseId"], onDelete = ForeignKey.CASCADE)
    ]
)
data class MemoryProgress(
    @PrimaryKey val verseId: Long,
    @ColumnInfo(defaultValue = "0") val stage: Int = 0,
    @ColumnInfo(defaultValue = "2.5") val ease: Double = 2.5,
    @ColumnInfo(defaultValue = "0") val intervalDays: Int = 0,
    @ColumnInfo(defaultValue = "0") val dueEpochDay: Long = 0,
    @ColumnInfo(defaultValue = "0") val reps: Int = 0,
    @ColumnInfo(defaultValue = "0") val lapses: Int = 0,
    val lastReviewedEpochDay: Long? = null
)

/** One time a prayer was prayed (marked in the daily list). */
@Entity(
    tableName = "prayer_log",
    foreignKeys = [
        ForeignKey(entity = Prayer::class, parentColumns = ["id"], childColumns = ["prayerId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("prayerId")]
)
data class PrayerLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val prayerId: Long,
    val epochDay: Long,
    val prayedAt: Long = System.currentTimeMillis()
)

/** How often a prayer was prayed and when last. */
data class PrayerStats(
    val prayerId: Long,
    val times: Int,
    val lastDay: Long?
)

/** How many verses in a folder are memorized. */
data class FolderMemorized(val folderId: Long, val memorized: Int)
