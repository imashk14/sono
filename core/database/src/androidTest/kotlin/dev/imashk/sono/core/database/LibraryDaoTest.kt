package dev.imashk.sono.core.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.imashk.sono.core.database.dao.LibraryDao
import dev.imashk.sono.core.database.dao.TrackUpsertPayload
import dev.imashk.sono.core.database.entity.ArtistEntity
import dev.imashk.sono.core.database.entity.ArtistRole
import dev.imashk.sono.core.database.entity.TrackArtistCrossRef
import dev.imashk.sono.core.database.entity.TrackEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryDaoTest {

    private lateinit var database: SonoDatabase
    private lateinit var dao: LibraryDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            SonoDatabase::class.java,
        ).allowMainThreadQueries().build()
        dao = database.libraryDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `observeAllTracksWithRelations and getTrackById filter TRACK_ARTIST, preserve position order, and deduplicate`() = runBlocking {
        val trackId = dao.insertTrack(
            TrackEntity(
                relativePath = "Comp/Track.flac",
                documentUri = "content://doc/1",
                folderPath = "Comp",
                lastModified = 100L,
                fileSize = 200L,
                title = "Track",
                albumTitle = "Compilation",
                albumArtist = "Various Artists",
                albumKey = "compilation::various artists",
                artistsDisplay = "Zed, Alpha",
                trackNumber = 1,
                discNumber = 1,
                releaseYear = 2025,
                durationMs = 120_000L,
                hasEmbeddedArt = false,
            ),
        )

        val alphaId = dao.insertArtistIgnore(ArtistEntity(name = "Alpha"))
        val zedId = dao.insertArtistIgnore(ArtistEntity(name = "Zed"))
        val variousId = dao.insertArtistIgnore(ArtistEntity(name = "Various Artists"))

        dao.insertTrackArtistCrossRefs(
            listOf(
                TrackArtistCrossRef(trackId = trackId, artistId = zedId, role = ArtistRole.TRACK_ARTIST, position = 0),
                TrackArtistCrossRef(trackId = trackId, artistId = alphaId, role = ArtistRole.TRACK_ARTIST, position = 1),
                TrackArtistCrossRef(trackId = trackId, artistId = variousId, role = ArtistRole.ALBUM_ARTIST, position = 0),
                TrackArtistCrossRef(trackId = trackId, artistId = zedId, role = ArtistRole.ALBUM_ARTIST, position = 1),
            ),
        )

        val observed = dao.observeAllTracksWithRelations().first()
        assertEquals(1, observed.size)
        assertEquals(listOf("Zed", "Alpha"), observed.first().artists.map { it.name })

        val byId = dao.getTrackById(trackId)
        assertNotNull(byId)
        assertEquals(listOf("Zed", "Alpha"), byId!!.artists.map { it.name })
    }
}
