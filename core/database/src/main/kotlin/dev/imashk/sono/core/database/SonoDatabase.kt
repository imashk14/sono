package dev.imashk.sono.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.imashk.sono.core.database.dao.LibraryDao
import dev.imashk.sono.core.database.entity.ArtistEntity
import dev.imashk.sono.core.database.entity.GenreEntity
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
    ],
    version = 2,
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
    }
}
