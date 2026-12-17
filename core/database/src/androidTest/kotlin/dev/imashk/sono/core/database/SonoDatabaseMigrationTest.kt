package dev.imashk.sono.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SonoDatabaseMigrationTest {

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        SonoDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun migrate1To2To3() {
        helper.createDatabase(TEST_DB, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO tracks (
                    relative_path, document_uri, folder_path, last_modified, file_size,
                    title, album_title, album_artist, album_key, artists_display,
                    track_number, disc_number, release_year, duration_ms, has_embedded_art
                ) VALUES (
                    'Artist/Track.flac', 'content://doc/1', 'Artist', 1000, 2000,
                    'Track', 'Album', 'Artist', 'album::artist', 'Artist',
                    1, 1, 2024, 180000, 0
                )
                """.trimIndent(),
            )
        }

        helper.runMigrationsAndValidate(
            TEST_DB,
            3,
            true,
            SonoDatabase.MIGRATION_1_2,
            SonoDatabase.MIGRATION_2_3,
        ).close()
    }

    @Test
    fun migrate3To4() {
        helper.createDatabase(TEST_DB, 3).close()

        val db = helper.runMigrationsAndValidate(
            TEST_DB,
            4,
            true,
            SonoDatabase.MIGRATION_3_4,
        )
        db.execSQL(
            """
            INSERT INTO artist_metadata (
                artist_name, mbid, image_file_path, bio, artist_type, origin,
                active_years, genres, wikipedia_url, status, fetched_at_ms
            ) VALUES (
                'radiohead', 'a74b1b7f-71a5-4011-9441-d0b5e4122711', NULL,
                'English rock band', 'Group', 'Abingdon, United Kingdom',
                '1985–present', 'Alternative Rock', 'https://en.wikipedia.org/wiki/Radiohead',
                'FOUND', 1700000000000
            )
            """.trimIndent(),
        )
        db.close()
    }

    private companion object {
        const val TEST_DB = "sono-migration-test"
    }
}
