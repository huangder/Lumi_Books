package com.huangder.lumibooks.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.huangder.lumibooks.domain.model.AnnotationTags

object DatabaseMigrations {
    val MIGRATION_32_33 = object : Migration(32, 33) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE notes ADD COLUMN photoIds TEXT NOT NULL DEFAULT ''")
        }
    }

    /** LUMI Space: everything pinned to the handbook wall. */
    val MIGRATION_31_32 = object : Migration(31, 32) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS space_wall_items (" +
                    "id TEXT NOT NULL PRIMARY KEY, type TEXT NOT NULL, refId TEXT, text TEXT, " +
                    "x REAL NOT NULL, y REAL NOT NULL, rotation REAL NOT NULL, scale REAL NOT NULL, " +
                    "z INTEGER NOT NULL, clip TEXT, clipOffset REAL NOT NULL, styleJson TEXT NOT NULL, " +
                    "locked INTEGER NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, " +
                    "deleted INTEGER NOT NULL)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_space_wall_items_refId ON space_wall_items (refId)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_space_wall_items_updatedAt ON space_wall_items (updatedAt)")
        }
    }

    /** LUMI Space: sentences written beside daily reunions and finished books. */
    val MIGRATION_30_31 = object : Migration(30, 31) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS space_reflections (" +
                    "id TEXT NOT NULL PRIMARY KEY, kind TEXT NOT NULL, text TEXT NOT NULL, " +
                    "noteSyncId TEXT, bookId TEXT, createdAt INTEGER NOT NULL, " +
                    "updatedAt INTEGER NOT NULL, deleted INTEGER NOT NULL)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_space_reflections_createdAt ON space_reflections (createdAt)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_space_reflections_noteSyncId ON space_reflections (noteSyncId)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_space_reflections_bookId ON space_reflections (bookId)")
        }
    }

    val MIGRATION_29_30 = object : Migration(29, 30) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS personal_dictionary_entries (" +
                    "normalized TEXT NOT NULL PRIMARY KEY, headword TEXT NOT NULL, definition TEXT NOT NULL, " +
                    "updatedAt INTEGER NOT NULL, deleted INTEGER NOT NULL)"
            )
        }
    }

    /** Foreign-language mode: the global vocabulary book. */
    val MIGRATION_28_29 = object : Migration(28, 29) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS vocabulary_words (" +
                    "id TEXT NOT NULL PRIMARY KEY, normalized TEXT NOT NULL, displayWord TEXT NOT NULL, " +
                    "headword TEXT NOT NULL, pronunciation TEXT NOT NULL, language TEXT NOT NULL, " +
                    "gloss TEXT NOT NULL, glossSource TEXT NOT NULL, customGloss TEXT, entryJson TEXT, " +
                    "firstBookId TEXT, lastBookId TEXT, contextSentence TEXT, chapterIndex INTEGER NOT NULL, " +
                    "charOffset INTEGER NOT NULL, locatorJson TEXT, lookupCount INTEGER NOT NULL, " +
                    "mastered INTEGER NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, " +
                    "deleted INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_vocabulary_words_normalized " +
                    "ON vocabulary_words (normalized)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_vocabulary_words_updatedAt " +
                    "ON vocabulary_words (updatedAt)"
            )
        }
    }

    /** Reading journal: to-read marks, book-wide highlight positions and journal events. */
    val MIGRATION_27_28 = object : Migration(27, 28) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE books ADD COLUMN wantToReadAt INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE notes ADD COLUMN bookProgress REAL")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS reading_journal_events (" +
                    "id TEXT NOT NULL PRIMARY KEY, type TEXT NOT NULL, bookId TEXT NOT NULL, " +
                    "startedAt INTEGER NOT NULL, endedAt INTEGER NOT NULL, durationMs INTEGER NOT NULL, " +
                    "listening INTEGER NOT NULL DEFAULT 0, sourceDeviceId TEXT NOT NULL DEFAULT '', " +
                    "updatedAt INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_reading_journal_events_startedAt " +
                    "ON reading_journal_events (startedAt)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_reading_journal_events_bookId " +
                    "ON reading_journal_events (bookId)"
            )
        }
    }

    val MIGRATION_26_27 = object : Migration(26, 27) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE books ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
        }
    }

    val MIGRATION_25_26 = object : Migration(25, 26) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS tag_groups (id TEXT NOT NULL PRIMARY KEY, type TEXT NOT NULL, name TEXT NOT NULL, normalizedName TEXT NOT NULL, updatedAt INTEGER NOT NULL, isDeleted INTEGER NOT NULL DEFAULT 0)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_tag_groups_type_normalizedName ON tag_groups (type, normalizedName)")
            db.execSQL("ALTER TABLE tags ADD COLUMN groupId TEXT")
            db.execSQL("ALTER TABLE annotation_tags ADD COLUMN groupId TEXT")
            // A secondary label previously implied its parent; make that membership explicit before flattening.
            db.execSQL("INSERT OR IGNORE INTO book_tag_cross_refs (bookId, tagId, updatedAt) SELECT links.bookId, parents.id, links.updatedAt FROM book_tag_cross_refs AS links INNER JOIN tags AS children ON children.id = links.tagId INNER JOIN tags AS parents ON parents.id = children.parentId WHERE children.parentId IS NOT NULL")
            db.execSQL("UPDATE tags SET parentId = NULL")
        }
    }

    val MIGRATION_24_25 = object : Migration(24, 25) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE reading_records ADD COLUMN listeningDuration INTEGER NOT NULL DEFAULT 0")
        }
    }

    val MIGRATION_23_24 = object : Migration(23, 24) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE highlight_rules ADD COLUMN highlightColor INTEGER")
        }
    }

    val MIGRATION_22_23 = object : Migration(22, 23) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE highlight_rules ADD COLUMN highlightMode INTEGER NOT NULL DEFAULT 0")
        }
    }

    val MIGRATION_20_21 = object : Migration(20, 21) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE books ADD COLUMN isHidden INTEGER NOT NULL DEFAULT 0")
        }
    }

    val MIGRATION_21_22 = object : Migration(21, 22) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE books ADD COLUMN isManuallyMarkedRead INTEGER NOT NULL DEFAULT 0")
            db.execSQL("UPDATE books SET isManuallyMarkedRead = 1 WHERE readingProgress >= 1")
        }
    }

    val MIGRATION_19_20 = object : Migration(19, 20) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS annotation_tags (name TEXT NOT NULL PRIMARY KEY, updatedAt INTEGER NOT NULL, isDeleted INTEGER NOT NULL DEFAULT 0)")
            // Android SQLite versions do not all provide json_each; decode in Kotlin.
            db.query("SELECT tagsJson, updatedAt FROM notes UNION ALL SELECT tagsJson, updatedAt FROM bookmarks").use { cursor ->
                while (cursor.moveToNext()) {
                    AnnotationTags.decode(cursor.getString(0)).forEach { name ->
                        db.execSQL("INSERT OR IGNORE INTO annotation_tags (name, updatedAt, isDeleted) VALUES (?, ?, 0)",
                            arrayOf<Any>(name, cursor.getLong(1)))
                    }
                }
            }
        }
    }

    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE books ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
        }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `tags` (" +
                    "`id` TEXT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`normalizedName` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`))"
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_normalizedName` " +
                    "ON `tags` (`normalizedName`)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `book_tag_cross_refs` (" +
                    "`bookId` TEXT NOT NULL, " +
                    "`tagId` TEXT NOT NULL, " +
                    "PRIMARY KEY(`bookId`, `tagId`), " +
                    "FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                    "FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_book_tag_cross_refs_tagId` " +
                    "ON `book_tag_cross_refs` (`tagId`)"
            )
        }
    }

    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE books ADD COLUMN locatorJson TEXT")
            db.execSQL("ALTER TABLE bookmarks ADD COLUMN locatorJson TEXT")
            db.execSQL("ALTER TABLE notes ADD COLUMN startLocatorJson TEXT")
            db.execSQL("ALTER TABLE notes ADD COLUMN endLocatorJson TEXT")
        }
    }

    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE notes ADD COLUMN type TEXT NOT NULL DEFAULT 'highlight'")
        }
    }
    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE tags ADD COLUMN parentId TEXT DEFAULT NULL")
        }
    }

    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `folders` (" +
                    "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `normalizedName` TEXT NOT NULL, " +
                    "`parentId` TEXT, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`parentId`) REFERENCES `folders`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_folders_parentId` ON `folders` (`parentId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `book_folder_cross_refs` (" +
                    "`bookId` TEXT NOT NULL, `folderId` TEXT NOT NULL, PRIMARY KEY(`bookId`), " +
                    "FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE, " +
                    "FOREIGN KEY(`folderId`) REFERENCES `folders`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_book_folder_cross_refs_folderId` " +
                    "ON `book_folder_cross_refs` (`folderId`)"
            )
        }
    }

    val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE folders ADD COLUMN coverPath TEXT DEFAULT NULL")
        }
    }

    val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE books ADD COLUMN isCloudOnly INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE books ADD COLUMN remoteLibraryKey TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE books ADD COLUMN remoteFileName TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE books ADD COLUMN remoteFileSize INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE books ADD COLUMN remoteFileSha256 TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE books ADD COLUMN metadataUpdatedAt INTEGER NOT NULL DEFAULT 0")
            db.execSQL("UPDATE books SET metadataUpdatedAt = createdAt WHERE metadataUpdatedAt = 0")
        }
    }

    val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE folders ADD COLUMN previewBookIds TEXT DEFAULT NULL")
        }
    }

    val MIGRATION_10_11 = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS sync_state (`key` TEXT NOT NULL, value TEXT NOT NULL, PRIMARY KEY(`key`))"
            )
            db.execSQL(
                "INSERT OR IGNORE INTO sync_state (`key`, value) VALUES " +
                    "('device_id', lower(hex(randomblob(16))))"
            )
            db.execSQL(
                "CREATE TABLE reading_records_new (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, bookId TEXT NOT NULL, " +
                    "date TEXT NOT NULL, duration INTEGER NOT NULL, startTime INTEGER NOT NULL, " +
                    "endTime INTEGER NOT NULL, sourceDeviceId TEXT NOT NULL, updatedAt INTEGER NOT NULL)"
            )
            db.execSQL(
                "INSERT INTO reading_records_new " +
                    "(id,bookId,date,duration,startTime,endTime,sourceDeviceId,updatedAt) " +
                    "SELECT id,bookId,date,duration,startTime,endTime," +
                    "(SELECT value FROM sync_state WHERE `key`='device_id'),endTime FROM reading_records"
            )
            db.execSQL("DROP TABLE reading_records")
            db.execSQL("ALTER TABLE reading_records_new RENAME TO reading_records")
            db.execSQL(
                "CREATE UNIQUE INDEX index_reading_records_bookId_date_sourceDeviceId " +
                    "ON reading_records (bookId, date, sourceDeviceId)"
            )

            addStableSyncColumns(db, "bookmarks")
            addStableSyncColumns(db, "notes")
            db.execSQL("CREATE UNIQUE INDEX index_bookmarks_syncId ON bookmarks (syncId)")
            db.execSQL("CREATE UNIQUE INDEX index_notes_syncId ON notes (syncId)")

            db.execSQL("ALTER TABLE folders ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
            db.execSQL("UPDATE folders SET updatedAt = createdAt WHERE updatedAt = 0")
            db.execSQL("ALTER TABLE tags ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
            db.execSQL("UPDATE tags SET updatedAt = createdAt WHERE updatedAt = 0")
            db.execSQL("ALTER TABLE book_folder_cross_refs ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                "UPDATE book_folder_cross_refs SET updatedAt = " +
                    "CAST(strftime('%s','now') AS INTEGER) * 1000 WHERE updatedAt = 0"
            )
            db.execSQL("ALTER TABLE book_tag_cross_refs ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                "UPDATE book_tag_cross_refs SET updatedAt = " +
                    "CAST(strftime('%s','now') AS INTEGER) * 1000 WHERE updatedAt = 0"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS sync_tombstones (" +
                    "namespace TEXT NOT NULL, itemId TEXT NOT NULL, deletedAt INTEGER NOT NULL, " +
                    "deviceId TEXT NOT NULL, PRIMARY KEY(namespace, itemId))"
            )
        }

        private fun addStableSyncColumns(db: SupportSQLiteDatabase, table: String) {
            db.execSQL("ALTER TABLE $table ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE $table ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                "UPDATE $table SET syncId = lower(hex(randomblob(16))), " +
                    "updatedAt = createdAt WHERE syncId = ''"
            )
        }
    }

    val MIGRATION_11_12 = object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE books ADD COLUMN sourceUri TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE books ADD COLUMN sourceDocumentKey TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE books ADD COLUMN sourceParentUri TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE books ADD COLUMN sourceSha256 TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE books ADD COLUMN sourceDisplayName TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE books ADD COLUMN sourceLastModified INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE books ADD COLUMN isMissing INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE folders ADD COLUMN storageTreeUri TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE folders ADD COLUMN storageDocumentUri TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE folders ADD COLUMN storageParentUri TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE folders ADD COLUMN storageMissing INTEGER NOT NULL DEFAULT 0")
        }
    }
    val MIGRATION_12_13 = object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE notes ADD COLUMN isNote INTEGER NOT NULL DEFAULT 0")
            // Old empty notes and highlights are indistinguishable. Preserve their stored style.
            db.execSQL("UPDATE notes SET isNote = 1 WHERE length(trim(note)) > 0 OR type = 'note'")
        }
    }

    val MIGRATION_13_14 = object : Migration(13, 14) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE notes ADD COLUMN origin TEXT NOT NULL DEFAULT 'manual'")
            db.execSQL("ALTER TABLE notes ADD COLUMN sourceRuleId TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE notes ADD COLUMN sourceMatchKey TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE notes ADD COLUMN styleSnapshotJson TEXT DEFAULT NULL")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_notes_bookId_sourceRuleId_sourceMatchKey " +
                    "ON notes (bookId, sourceRuleId, sourceMatchKey)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS highlight_rules (" +
                    "id TEXT NOT NULL, name TEXT NOT NULL, pattern TEXT NOT NULL, enabled INTEGER NOT NULL, " +
                    "position INTEGER NOT NULL, targetScope INTEGER NOT NULL, textColor INTEGER, " +
                    "underlineMode INTEGER NOT NULL, underlineOffset REAL NOT NULL, underlineWidth REAL NOT NULL, " +
                    "fontWeight INTEGER NOT NULL, isItalic INTEGER NOT NULL, sampleText TEXT NOT NULL, " +
                    "rawJson TEXT NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(id))"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS book_highlight_rule_states (" +
                    "bookId TEXT NOT NULL, ruleId TEXT NOT NULL, enabled INTEGER NOT NULL, " +
                    "position INTEGER NOT NULL, PRIMARY KEY(bookId, ruleId))"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_book_highlight_rule_states_ruleId " +
                    "ON book_highlight_rule_states (ruleId)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS book_highlight_settings (" +
                    "bookId TEXT NOT NULL, materializeNotes INTEGER NOT NULL, revision INTEGER NOT NULL, " +
                    "PRIMARY KEY(bookId))"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS highlight_rule_exclusions (" +
                    "bookId TEXT NOT NULL, ruleId TEXT NOT NULL, matchKey TEXT NOT NULL, createdAt INTEGER NOT NULL, " +
                    "PRIMARY KEY(bookId, ruleId, matchKey))"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_highlight_rule_exclusions_ruleId " +
                    "ON highlight_rule_exclusions (ruleId)"
            )
        }
    }

    val MIGRATION_14_15 = object : Migration(14, 15) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE books ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
        }
    }

    val MIGRATION_15_16 = object : Migration(15, 16) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE highlight_rules ADD COLUMN fontType TEXT NOT NULL DEFAULT ''")
        }
    }

    val MIGRATION_16_17 = object : Migration(16, 17) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE bookmarks ADD COLUMN remark TEXT NOT NULL DEFAULT ''")
        }
    }

    val MIGRATION_17_18 = object : Migration(17, 18) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE notes ADD COLUMN tagsJson TEXT NOT NULL DEFAULT '[]'")
            db.execSQL("ALTER TABLE bookmarks ADD COLUMN tagsJson TEXT NOT NULL DEFAULT '[]'")
        }
    }
    val MIGRATION_18_19 = object : Migration(18, 19) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE notes ADD COLUMN isStale INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE bookmarks ADD COLUMN isStale INTEGER NOT NULL DEFAULT 0")
        }
    }
}
