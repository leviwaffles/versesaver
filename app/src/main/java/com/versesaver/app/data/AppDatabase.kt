package com.versesaver.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Local on-device database. No account or internet needed. */
@Database(
    entities = [
        Folder::class, Verse::class, SermonCategory::class, SermonNote::class,
        SermonNoteCategory::class, PrayerCategory::class, Prayer::class,
        MemoryProgress::class, PrayerLog::class
    ],
    version = 7,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): VerseSaverDao
    abstract fun notesDao(): NotesDao
    abstract fun extrasDao(): ExtrasDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        /**
         * Version 1 -> 2: ONLY adds the sermon/prayer tables. The folders and verses tables are
         * not touched, so every verse you already saved is kept.
         */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `sermon_categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `sermon_notes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`categoryId` INTEGER NOT NULL, `title` TEXT NOT NULL, `body` TEXT NOT NULL, " +
                        "`dateEpochDay` INTEGER NOT NULL, `source` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`categoryId`) REFERENCES `sermon_categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sermon_notes_categoryId` ON `sermon_notes` (`categoryId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `prayer_categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `prayers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`categoryId` INTEGER NOT NULL, `title` TEXT NOT NULL, `body` TEXT NOT NULL, " +
                        "`pinned` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`categoryId`) REFERENCES `prayer_categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_prayers_categoryId` ON `prayers` (`categoryId`)")
            }
        }

        /**
         * Version 2 -> 3: a sermon note can now belong to several categories.
         * Existing notes keep their category (copied into the new link table) and no note is lost.
         * The old notes table is rebuilt without its single-category column and delete-cascade.
         */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Remember which category each note was in (plain table, no foreign keys)
                db.execSQL("CREATE TABLE `tmp_note_cats` AS SELECT `id` AS `noteId`, `categoryId` AS `categoryId` FROM `sermon_notes`")
                // 2. Rebuild sermon_notes without categoryId
                db.execSQL(
                    "CREATE TABLE `sermon_notes_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, `body` TEXT NOT NULL, `dateEpochDay` INTEGER NOT NULL, " +
                        "`source` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "INSERT INTO `sermon_notes_new` (`id`, `title`, `body`, `dateEpochDay`, `source`, `createdAt`) " +
                        "SELECT `id`, `title`, `body`, `dateEpochDay`, `source`, `createdAt` FROM `sermon_notes`"
                )
                db.execSQL("DROP TABLE `sermon_notes`")
                db.execSQL("ALTER TABLE `sermon_notes_new` RENAME TO `sermon_notes`")
                // 3. Link table, filled from the remembered categories
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `sermon_note_categories` (`noteId` INTEGER NOT NULL, `categoryId` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`noteId`, `categoryId`), " +
                        "FOREIGN KEY(`noteId`) REFERENCES `sermon_notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                        "FOREIGN KEY(`categoryId`) REFERENCES `sermon_categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sermon_note_categories_categoryId` ON `sermon_note_categories` (`categoryId`)")
                db.execSQL("INSERT INTO `sermon_note_categories` (`noteId`, `categoryId`) SELECT `noteId`, `categoryId` FROM `tmp_note_cats`")
                db.execSQL("DROP TABLE `tmp_note_cats`")
            }
        }

        /**
         * Version 3 -> 4: "Uncategorized" is no longer a real category. Notes that were only in it
         * simply have no category now (they're listed loose under an Uncategorized header).
         * No tables change and no note is touched, only that one category and its links.
         */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val old = "(SELECT `id` FROM `sermon_categories` WHERE `name` = 'Uncategorized' COLLATE NOCASE)"
                db.execSQL("DELETE FROM `sermon_note_categories` WHERE `categoryId` IN $old")
                db.execSQL("DELETE FROM `sermon_categories` WHERE `name` = 'Uncategorized' COLLATE NOCASE")
            }
        }

        /**
         * Version 4 -> 5: folders, verses, sermon notes and both kinds of category can be pinned.
         * Only adds a `pinned` column (0 = not pinned) to each table; nothing else is touched.
         */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (table in listOf("folders", "verses", "sermon_categories", "sermon_notes", "prayer_categories")) {
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `pinned` INTEGER NOT NULL DEFAULT 0")
                }
            }
        }

        /**
         * Version 5 -> 6: memory mode, the prayer log and answered prayers. Only adds two tables and
         * three columns on prayers; no existing row is changed.
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `memory_progress` (`verseId` INTEGER NOT NULL, " +
                        "`stage` INTEGER NOT NULL DEFAULT 0, `ease` REAL NOT NULL DEFAULT 2.5, " +
                        "`intervalDays` INTEGER NOT NULL DEFAULT 0, `dueEpochDay` INTEGER NOT NULL DEFAULT 0, " +
                        "`reps` INTEGER NOT NULL DEFAULT 0, `lapses` INTEGER NOT NULL DEFAULT 0, " +
                        "`lastReviewedEpochDay` INTEGER, PRIMARY KEY(`verseId`), " +
                        "FOREIGN KEY(`verseId`) REFERENCES `verses`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `prayer_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`prayerId` INTEGER NOT NULL, `epochDay` INTEGER NOT NULL, `prayedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`prayerId`) REFERENCES `prayers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_prayer_log_prayerId` ON `prayer_log` (`prayerId`)")
                db.execSQL("ALTER TABLE `prayers` ADD COLUMN `answeredEpochDay` INTEGER")
                db.execSQL("ALTER TABLE `prayers` ADD COLUMN `answerNote` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `prayers` ADD COLUMN `verseRef` TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * Version 6 -> 7: verses can be put in any order. Only adds a `position` column, filled so each
         * folder keeps the order it showed before (newest first); no verse is changed otherwise.
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `verses` ADD COLUMN `position` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "UPDATE `verses` SET `position` = (SELECT COUNT(*) FROM `verses` AS o WHERE o.`folderId` = `verses`.`folderId` " +
                        "AND (o.`createdAt` > `verses`.`createdAt` OR (o.`createdAt` = `verses`.`createdAt` AND o.`id` > `verses`.`id`)))"
                )
            }
        }

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, AppDatabase::class.java, "verse_saver.db"
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7).build().also { instance = it }
        }
    }
}
