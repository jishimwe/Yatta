package com.jpishimwe.yatta.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Adds the `SeriesEntity` columns metadata-fetch needs to remember a MangaDex match and cache its
 * display fields (Decision 2 of the metadata-fetch plan). This is the first Phase-5 schema change,
 * so it takes `v1 → v2`; sibling Phase-5 features renumber around it (see the migration-ordering
 * notes in [[library-power-plan]] / [[reader-power-plan]] / [[spen-annotation-plan]]).
 */
val MIGRATION_1_2 =
    object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE series ADD COLUMN mangadex_id TEXT")
            db.execSQL("ALTER TABLE series ADD COLUMN metadata_source TEXT")
            db.execSQL("ALTER TABLE series ADD COLUMN summary TEXT")
            db.execSQL("ALTER TABLE series ADD COLUMN status TEXT")
        }
    }
