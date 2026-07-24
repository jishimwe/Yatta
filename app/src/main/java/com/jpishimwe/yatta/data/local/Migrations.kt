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

/**
 * Adds `read_progress.reading_mode_pinned` (window-adaptivity Pillar A). Existing rows default to
 * `0` (unpinned) so the window-width spread⇄single default starts applying to comics that were read
 * before this build — their persisted mode was never an explicit choice, only progress riding along.
 */
val MIGRATION_2_3 =
    object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE read_progress ADD COLUMN reading_mode_pinned INTEGER NOT NULL DEFAULT 0",
            )
        }
    }

/**
 * Adds the two columns the combined comic sheet's locks (D3) and reset-to-fetched (D4) need —
 * see [[unified-modals-plan]] §5. `comics.locked_fields` is additive and non-null (empty = nothing
 * locked, so every existing row is unaffected); `series.fetched_json` is nullable (null = never
 * fetched, so the reset affordance simply doesn't show for a series never matched).
 */
val MIGRATION_3_4 =
    object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE comics ADD COLUMN locked_fields TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE series ADD COLUMN fetched_json TEXT")
        }
    }

/**
 * Adds `number_kind`, `year`, and `edition` columns to `comics` for canonical medium-aware local naming.
 */
val MIGRATION_4_5 =
    object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE comics ADD COLUMN number_kind TEXT")
            db.execSQL("ALTER TABLE comics ADD COLUMN year INTEGER")
            db.execSQL("ALTER TABLE comics ADD COLUMN edition TEXT")
        }
    }
