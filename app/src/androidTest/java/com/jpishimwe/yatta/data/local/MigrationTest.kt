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

/** Covers `MIGRATION_1_2` — the metadata-fetch plan's `SeriesEntity` column additions. */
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
}
