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

    private companion object {
        const val TEST_DB = "sono-migration-test"
    }
}
