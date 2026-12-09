package dev.imashk.sono.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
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
    version = 1,
    exportSchema = true,
)
abstract class SonoDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
}
