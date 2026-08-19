package com.jpishimwe.yatta.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val TEST_DB = "migration-test"

/**
 * Covers `MIGRATION_1_2` (metadata-fetch `SeriesEntity` columns), `MIGRATION_2_3`
 * (`read_progress.reading_mode_pinned`, window-adaptivity Pillar A), `MIGRATION_3_4`
 * (`comics.locked_fields` / `series.fetched_json`, unified-modals D3/D4), `MIGRATION_4_5`
 * (`comics.number_kind` / `year` / `edition`, hero-marquee canonical naming), `MIGRATION_5_6`
 * (`read_progress.direction_pinned`, reader-direction-resolution), and `MIGRATION_6_7` (`comics`
 * columns for the manual-edit form's fields, #61) — plus a full `1 → 7` chain test so the *next*
 * schema hop can't rot silently the way `4 → 5` did.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper: MigrationTestHelper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            YattaDatabase::class.java,
        )

    @Test
    fun migrate1To2_addsSeriesMetadataColumns_preservesExistingRows() {
        var db = helper.createDatabase(TEST_DB, 1)
        db.execSQL(
            "INSERT INTO libraries (id, root_uri, display_name, added_at) VALUES (1, 'content://a', 'A', 0)",
        )
        db.execSQL(
            """
            INSERT INTO series (id, library_id, name, name_key, reading_direction, cover_comic_id)
            VALUES (1, 1, 'Batman', 'batman', NULL, NULL)
            """.trimIndent(),
        )
        db.close()

        db = helper.runMigrationsAndValidate(TEST_DB, 2, true, MIGRATION_1_2)

        db
            .query(
                "SELECT name, mangadex_id, metadata_source, summary, status FROM series WHERE id = 1",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Batman", cursor.getString(0))
                assertTrue(cursor.isNull(1))
                assertTrue(cursor.isNull(2))
                assertTrue(cursor.isNull(3))
                assertTrue(cursor.isNull(4))
            }
    }

    @Test
    fun migrate1To2_newColumnsAreWritable() {
        var db = helper.createDatabase(TEST_DB, 1)
        db.execSQL(
            "INSERT INTO libraries (id, root_uri, display_name, added_at) VALUES (1, 'content://a', 'A', 0)",
        )
        db.execSQL(
            """
            INSERT INTO series (id, library_id, name, name_key, reading_direction, cover_comic_id)
            VALUES (1, 1, 'Monster', 'monster', NULL, NULL)
            """.trimIndent(),
        )
        db.close()

        db = helper.runMigrationsAndValidate(TEST_DB, 2, true, MIGRATION_1_2)
        db.execSQL(
            """
            UPDATE series
               SET mangadex_id = 'manga-1', metadata_source = 'MangaDex',
                   summary = 'A thriller.', status = 'completed'
             WHERE id = 1
            """.trimIndent(),
        )

        db
            .query(
                "SELECT mangadex_id, metadata_source, summary, status FROM series WHERE id = 1",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("manga-1", cursor.getString(0))
                assertEquals("MangaDex", cursor.getString(1))
                assertEquals("A thriller.", cursor.getString(2))
                assertEquals("completed", cursor.getString(3))
            }
    }

    @Test
    fun migrate2To3_addsReadingModePinned_defaultsExistingRowsToUnpinned() {
        var db = helper.createDatabase(TEST_DB, 2)
        db.execSQL(
            """
            INSERT INTO read_progress
                (comic_hash, page, reading_mode, direction, fit_mode, completed, last_read_at)
            VALUES ('abc123', 5, 'Single', 'Ltr', 'Screen', 0, 42)
            """.trimIndent(),
        )
        db.close()

        db = helper.runMigrationsAndValidate(TEST_DB, 3, true, MIGRATION_2_3)

        db
            .query(
                "SELECT reading_mode, reading_mode_pinned FROM read_progress WHERE comic_hash = 'abc123'",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Single", cursor.getString(0))
                // Existing rows are unpinned so the window-width default starts applying to them.
                assertEquals(0, cursor.getInt(1))
            }
    }

    @Test
    fun migrate2To3_newColumnIsWritable() {
        var db = helper.createDatabase(TEST_DB, 2)
        db.execSQL(
            """
            INSERT INTO read_progress
                (comic_hash, page, reading_mode, direction, fit_mode, completed, last_read_at)
            VALUES ('def456', 0, 'Spread', 'Ltr', 'Screen', 0, 7)
            """.trimIndent(),
        )
        db.close()

        db = helper.runMigrationsAndValidate(TEST_DB, 3, true, MIGRATION_2_3)
        db.execSQL("UPDATE read_progress SET reading_mode_pinned = 1 WHERE comic_hash = 'def456'")

        db
            .query(
                "SELECT reading_mode_pinned FROM read_progress WHERE comic_hash = 'def456'",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
    }

    @Test
    fun migrate3To4_addsLockedFieldsAndFetchedJson_defaultsExistingRows() {
        var db = helper.createDatabase(TEST_DB, 3)
        db.execSQL(
            "INSERT INTO libraries (id, root_uri, display_name, added_at) VALUES (1, 'content://a', 'A', 0)",
        )
        db.execSQL(
            """
            INSERT INTO series (id, library_id, name, name_key, reading_direction, cover_comic_id)
            VALUES (1, 1, 'Claymore', 'claymore', NULL, NULL)
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO comics
                (id, series_id, file_uri, comic_hash, format, page_count, added_at, updated_at,
                 content_signature)
            VALUES (1, 1, 'content://a/1', 'hash1', 'CBZ', 182, 0, 0, 100)
            """.trimIndent(),
        )
        db.close()

        db = helper.runMigrationsAndValidate(TEST_DB, 4, true, MIGRATION_3_4)

        db.query("SELECT locked_fields FROM comics WHERE id = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            // NOT NULL DEFAULT '' — existing rows land on "nothing locked", not NULL.
            assertEquals("", cursor.getString(0))
        }
        db.query("SELECT fetched_json FROM series WHERE id = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue(cursor.isNull(0))
        }
    }

    @Test
    fun migrate3To4_newColumnsAreWritable() {
        var db = helper.createDatabase(TEST_DB, 3)
        db.execSQL(
            "INSERT INTO libraries (id, root_uri, display_name, added_at) VALUES (1, 'content://a', 'A', 0)",
        )
        db.execSQL(
            """
            INSERT INTO series (id, library_id, name, name_key, reading_direction, cover_comic_id)
            VALUES (1, 1, 'Monster', 'monster', NULL, NULL)
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO comics
                (id, series_id, file_uri, comic_hash, format, page_count, added_at, updated_at,
                 content_signature)
            VALUES (1, 1, 'content://a/1', 'hash1', 'CBZ', 20, 0, 0, 50)
            """.trimIndent(),
        )
        db.close()

        db = helper.runMigrationsAndValidate(TEST_DB, 4, true, MIGRATION_3_4)
        db.execSQL("UPDATE comics SET locked_fields = 'Writer,Genre' WHERE id = 1")
        db.execSQL("UPDATE series SET fetched_json = '{\"id\":\"manga-1\"}' WHERE id = 1")

        db.query("SELECT locked_fields FROM comics WHERE id = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Writer,Genre", cursor.getString(0))
        }
        db.query("SELECT fetched_json FROM series WHERE id = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("{\"id\":\"manga-1\"}", cursor.getString(0))
        }
    }

    @Test
    fun migrate4To5_addsNumberKindYearEdition_defaultsExistingRows() {
        var db = helper.createDatabase(TEST_DB, 4)
        db.execSQL(
            "INSERT INTO libraries (id, root_uri, display_name, added_at) VALUES (1, 'content://a', 'A', 0)",
        )
        db.execSQL(
            """
            INSERT INTO series (id, library_id, name, name_key, reading_direction, cover_comic_id)
            VALUES (1, 1, 'Claymore', 'claymore', NULL, NULL)
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO comics
                (id, series_id, file_uri, comic_hash, format, page_count, added_at, updated_at,
                 content_signature)
            VALUES (1, 1, 'content://a/1', 'hash1', 'CBZ', 182, 0, 0, 100)
            """.trimIndent(),
        )
        db.close()

        db = helper.runMigrationsAndValidate(TEST_DB, 5, true, MIGRATION_4_5)

        db
            .query(
                "SELECT title, number_kind, year, edition FROM comics WHERE id = 1",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                // The row survives the hop untouched...
                assertTrue(cursor.isNull(0))
                // ...and the three new columns default to NULL rather than any inferred value —
                // an existing comic must not silently gain a fabricated kind/year/edition.
                assertTrue(cursor.isNull(1))
                assertTrue(cursor.isNull(2))
                assertTrue(cursor.isNull(3))
            }
    }

    @Test
    fun migrate4To5_newColumnsAreWritable() {
        var db = helper.createDatabase(TEST_DB, 4)
        db.execSQL(
            "INSERT INTO libraries (id, root_uri, display_name, added_at) VALUES (1, 'content://a', 'A', 0)",
        )
        db.execSQL(
            """
            INSERT INTO series (id, library_id, name, name_key, reading_direction, cover_comic_id)
            VALUES (1, 1, 'Monster', 'monster', NULL, NULL)
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO comics
                (id, series_id, file_uri, comic_hash, format, page_count, added_at, updated_at,
                 content_signature)
            VALUES (1, 1, 'content://a/1', 'hash1', 'CBZ', 20, 0, 0, 50)
            """.trimIndent(),
        )
        db.close()

        db = helper.runMigrationsAndValidate(TEST_DB, 5, true, MIGRATION_4_5)
        db.execSQL(
            "UPDATE comics SET number_kind = 'Volume', year = 2019, edition = 'Deluxe' WHERE id = 1",
        )

        db.query("SELECT number_kind, year, edition FROM comics WHERE id = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Volume", cursor.getString(0))
            assertEquals(2019, cursor.getInt(1))
            assertEquals("Deluxe", cursor.getString(2))
        }
    }

    @Test
    fun migrate5To6_addsDirectionPinned_defaultsToUnpinned() {
        var db = helper.createDatabase(TEST_DB, 5)
        db.execSQL(
            """
            INSERT INTO read_progress
                (comic_hash, page, reading_mode, direction, fit_mode, completed, last_read_at,
                 reading_mode_pinned)
            VALUES ('abc123', 5, 'Single', 'Rtl', 'Screen', 0, 42, 1)
            """.trimIndent(),
        )
        db.close()

        db = helper.runMigrationsAndValidate(TEST_DB, 6, true, MIGRATION_5_6)

        db
            .query(
                "SELECT page, direction, direction_pinned FROM read_progress WHERE comic_hash = 'abc123'",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                // The seeded page/direction survive the hop untouched...
                assertEquals(5, cursor.getInt(0))
                assertEquals("Rtl", cursor.getString(1))
                // ...and existing rows are unpinned so the series/ComicInfo chain starts applying to
                // them — see MIGRATION_5_6's KDoc for why defaulting to 1 would preserve the bug.
                assertEquals(0, cursor.getInt(2))
            }
    }

    @Test
    fun migrate5To6_newColumnIsWritable() {
        var db = helper.createDatabase(TEST_DB, 5)
        db.execSQL(
            """
            INSERT INTO read_progress
                (comic_hash, page, reading_mode, direction, fit_mode, completed, last_read_at)
            VALUES ('def456', 0, 'Single', 'Ltr', 'Screen', 0, 7)
            """.trimIndent(),
        )
        db.close()

        db = helper.runMigrationsAndValidate(TEST_DB, 6, true, MIGRATION_5_6)
        db.execSQL("UPDATE read_progress SET direction_pinned = 1 WHERE comic_hash = 'def456'")

        db
            .query(
                "SELECT direction_pinned FROM read_progress WHERE comic_hash = 'def456'",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
    }

    @Test
    fun migrate6To7_addsMetadataColumns_defaultsExistingRows() {
        var db = helper.createDatabase(TEST_DB, 6)
        db.execSQL(
            "INSERT INTO libraries (id, root_uri, display_name, added_at) VALUES (1, 'content://a', 'A', 0)",
        )
        db.execSQL(
            """
            INSERT INTO series (id, library_id, name, name_key, reading_direction, cover_comic_id)
            VALUES (1, 1, 'Claymore', 'claymore', NULL, NULL)
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO comics
                (id, series_id, file_uri, comic_hash, format, page_count, added_at, updated_at,
                 content_signature)
            VALUES (1, 1, 'content://a/1', 'hash1', 'CBZ', 182, 0, 0, 100)
            """.trimIndent(),
        )
        db.close()

        db = helper.runMigrationsAndValidate(TEST_DB, 7, true, MIGRATION_6_7)

        db
            .query(
                """
                SELECT volume, summary, writer, penciller, genre, publisher,
                       metadata_year, metadata_reading_direction, metadata_pending_writeback
                  FROM comics WHERE id = 1
                """.trimIndent(),
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                // Every new column defaults to NULL rather than any fabricated value...
                for (i in 0..7) assertTrue(cursor.isNull(i))
                // ...except the pending flag, which is NOT NULL DEFAULT 0 — nothing is pending until
                // the new save path runs once.
                assertEquals(0, cursor.getInt(8))
            }
    }

    @Test
    fun migrate6To7_newColumnsAreWritable() {
        var db = helper.createDatabase(TEST_DB, 6)
        db.execSQL(
            "INSERT INTO libraries (id, root_uri, display_name, added_at) VALUES (1, 'content://a', 'A', 0)",
        )
        db.execSQL(
            """
            INSERT INTO series (id, library_id, name, name_key, reading_direction, cover_comic_id)
            VALUES (1, 1, 'Monster', 'monster', NULL, NULL)
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO comics
                (id, series_id, file_uri, comic_hash, format, page_count, added_at, updated_at,
                 content_signature)
            VALUES (1, 1, 'content://a/1', 'hash1', 'CBZ', 20, 0, 0, 50)
            """.trimIndent(),
        )
        db.close()

        db = helper.runMigrationsAndValidate(TEST_DB, 7, true, MIGRATION_6_7)
        db.execSQL(
            """
            UPDATE comics
               SET volume = 3, summary = 'A thriller.', writer = 'Urasawa', penciller = 'Urasawa',
                   genre = 'Seinen', publisher = 'Shogakukan', metadata_year = 1994,
                   metadata_reading_direction = 'Rtl', metadata_pending_writeback = 1
             WHERE id = 1
            """.trimIndent(),
        )

        db
            .query(
                """
                SELECT volume, summary, writer, penciller, genre, publisher,
                       metadata_year, metadata_reading_direction, metadata_pending_writeback
                  FROM comics WHERE id = 1
                """.trimIndent(),
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(3, cursor.getInt(0))
                assertEquals("A thriller.", cursor.getString(1))
                assertEquals("Urasawa", cursor.getString(2))
                assertEquals("Urasawa", cursor.getString(3))
                assertEquals("Seinen", cursor.getString(4))
                assertEquals("Shogakukan", cursor.getString(5))
                assertEquals(1994, cursor.getInt(6))
                assertEquals("Rtl", cursor.getString(7))
                assertEquals(1, cursor.getInt(8))
            }
    }

    /**
     * The point of the whole file: seeds a real `v1` database, walks every migration in sequence
     * — the same chain a real install upgrading from 1.0.0 takes — and asserts the seeded rows
     * are still there at `v7`. Individual hop tests can each pass while the chain itself is
     * broken (a column collision two hops later, an `onDelete` cascade nobody re-checked); this
     * is what stops that, and what stops the *next* schema hop from rotting silently the way
     * `4 → 5` did.
     */
    @Test
    fun migrateAll1To7_preservesData() {
        var db = helper.createDatabase(TEST_DB, 1)
        db.execSQL(
            "INSERT INTO libraries (id, root_uri, display_name, added_at) VALUES (1, 'content://a', 'A', 0)",
        )
        db.execSQL(
            """
            INSERT INTO series (id, library_id, name, name_key, reading_direction, cover_comic_id)
            VALUES (1, 1, 'Berserk', 'berserk', NULL, NULL)
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO comics
                (id, series_id, file_uri, comic_hash, format, page_count, title, series_name,
                 issue_number, added_at, updated_at, content_signature)
            VALUES (1, 1, 'content://a/1', 'hash1', 'CBZ', 192, 'Berserk Vol. 1', 'Berserk',
                    1.0, 10, 20, 12345)
            """.trimIndent(),
        )
        db.close()

        db =
            helper.runMigrationsAndValidate(
                TEST_DB,
                7,
                true,
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
            )

        db
            .query(
                "SELECT name, mangadex_id, fetched_json FROM series WHERE id = 1",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Berserk", cursor.getString(0))
                assertTrue(cursor.isNull(1))
                assertTrue(cursor.isNull(2))
            }
        db
            .query(
                """
                SELECT file_uri, comic_hash, title, issue_number, locked_fields,
                       number_kind, year, edition
                  FROM comics WHERE id = 1
                """.trimIndent(),
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("content://a/1", cursor.getString(0))
                assertEquals("hash1", cursor.getString(1))
                assertEquals("Berserk Vol. 1", cursor.getString(2))
                assertEquals(1.0f, cursor.getFloat(3), 0.0f)
                // NOT NULL DEFAULT '' survives the whole chain, not just its own hop.
                assertEquals("", cursor.getString(4))
                assertTrue(cursor.isNull(5))
                assertTrue(cursor.isNull(6))
                assertTrue(cursor.isNull(7))
            }
        db
            .query(
                """
                SELECT volume, writer, metadata_year, metadata_pending_writeback
                  FROM comics WHERE id = 1
                """.trimIndent(),
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.isNull(0))
                assertTrue(cursor.isNull(1))
                assertTrue(cursor.isNull(2))
                assertEquals(0, cursor.getInt(3))
            }
    }
}
