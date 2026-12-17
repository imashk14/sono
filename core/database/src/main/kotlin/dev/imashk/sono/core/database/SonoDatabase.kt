package dev.imashk.sono.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.imashk.sono.core.database.dao.LibraryDao
import dev.imashk.sono.core.database.entity.ArtistEntity
import dev.imashk.sono.core.database.entity.ArtistMetadataEntity
import dev.imashk.sono.core.database.entity.GenreEntity
import dev.imashk.sono.core.database.entity.ListeningEventEntity
import dev.imashk.sono.core.database.entity.PlaylistEntity
import dev.imashk.sono.core.database.entity.PlaylistEntryEntity
import dev.imashk.sono.core.database.entity.TrackArtistCrossRef
import dev.imashk.sono.core.database.entity.TrackEntity
import dev.imashk.sono.core.database.entity.TrackGenreCrossRef

@Database(
    entities = [
        TrackEntity::class,
        ArtistEntity::class,
        TrackArtistCrossRef::class,
        GenreEntity::class,
        TrackGenreCrossRef::class,
        PlaylistEntity::class,
        PlaylistEntryEntity::class,
        ListeningEventEntity::class,
        ArtistMetadataEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
abstract class SonoDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN bitrate_kbps INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tracks ADD COLUMN sample_rate_hz INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `listening_events` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `track_id` INTEGER,
                        `track_title` TEXT NOT NULL,
                        `artist_name` TEXT NOT NULL,
                        `album_key` TEXT NOT NULL,
                        `album_title` TEXT NOT NULL,
                        `played_at_ms` INTEGER NOT NULL,
                        `duration_listened_ms` INTEGER NOT NULL,
                        `completed` INTEGER NOT NULL,
                        `genre_names` TEXT NOT NULL,
                        `playlist_id` INTEGER,
                        `playlist_name` TEXT,
                        FOREIGN KEY(`track_id`) REFERENCES `tracks`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(`playlist_id`) REFERENCES `playlists`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_events_played_at_ms` ON `listening_events` (`played_at_ms`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_events_track_id` ON `listening_events` (`track_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_events_playlist_id` ON `listening_events` (`playlist_id`)")
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `artist_metadata` (
                        `artist_name` TEXT NOT NULL,
                        `mbid` TEXT,
                        `image_file_path` TEXT,
                        `bio` TEXT,
                        `artist_type` TEXT,
                        `origin` TEXT,
                        `active_years` TEXT,
                        `genres` TEXT NOT NULL,
                        `wikipedia_url` TEXT,
                        `status` TEXT NOT NULL,
                        `fetched_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`artist_name`)
                    )
                    """.trimIndent(),
                )
            }
        }
    }
}

