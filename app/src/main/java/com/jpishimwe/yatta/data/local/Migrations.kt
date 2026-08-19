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

/**
 * Adds `read_progress.direction_pinned` (reader-direction-resolution, mirroring `reading_mode_pinned`
 * exactly). Existing rows default to `0` (unpinned) on purpose: there is no way to tell a genuine
 * user pick apart from the `Ltr` that rides along with ordinary page-progress saves, or the `Ltr`
 * `markComicRead` fabricates for a comic with no prior progress — defaulting to `1` would preserve
 * the reported bug (manga opening LTR) for every comic already in the library. This is a deliberate
 * one-time reset of per-comic direction overrides so the series / `ComicInfo.xml` chain can start
 * applying to comics that were read before this build.
 */
val MIGRATION_5_6 =
    object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE read_progress ADD COLUMN direction_pinned INTEGER NOT NULL DEFAULT 0",
            )
        }
    }

/**
 * Adds the `comics` columns the combined comic sheet's manual edit form needs to actually persist
 * (#61) — `volume`, `summary`, `writer`, `penciller`, `genre`, `publisher`, plus `metadata_year` and
 * `metadata_reading_direction` (deliberately **not** named `year`/`reading_direction`: the existing
 * `year` column is `ComicNameParser`-derived from the filename for local naming, and
 * `read_progress.direction`/`direction_pinned` resolve the reader's page-turn direction — both are
 * different values with different meanings from `ComicInfo.xml`'s `Year`/`Manga` fields). All nullable
 * — an existing comic gains no fabricated value.
 *
 * `metadata_pending_writeback` (`NOT NULL DEFAULT 0`) records whether this comic's Room row is
 * currently ahead of its file — set when a save's archive write is withheld by the write-consent
 * toggle, cleared when a write actually lands — so `ComicSheetViewModel.buildForm()` knows to trust
 * Room over a stale file re-parse for exactly that comic. Existing rows default to "not pending" —
 * there is nothing to be pending about until the new save path runs once.
 *
 * These three column names double as 5c-A Search's planned `writer`/`penciller`/`genre` — see
 * [[phase5-remainder-plan]] §5.1 — claimed here since this fix landed first; 5c-A Search's own
 * migration renumbers to `7 → 8`.
 */
val MIGRATION_6_7 =
    object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE comics ADD COLUMN volume INTEGER")
            db.execSQL("ALTER TABLE comics ADD COLUMN summary TEXT")
            db.execSQL("ALTER TABLE comics ADD COLUMN writer TEXT")
            db.execSQL("ALTER TABLE comics ADD COLUMN penciller TEXT")
            db.execSQL("ALTER TABLE comics ADD COLUMN genre TEXT")
            db.execSQL("ALTER TABLE comics ADD COLUMN publisher TEXT")
            db.execSQL("ALTER TABLE comics ADD COLUMN metadata_year INTEGER")
            db.execSQL("ALTER TABLE comics ADD COLUMN metadata_reading_direction TEXT")
            db.execSQL(
                "ALTER TABLE comics ADD COLUMN metadata_pending_writeback INTEGER NOT NULL DEFAULT 0",
            )
        }
    }
