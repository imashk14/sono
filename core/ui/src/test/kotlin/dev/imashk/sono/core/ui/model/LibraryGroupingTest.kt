package dev.imashk.sono.core.ui.model

import dev.imashk.sono.core.data.preferences.SongSortOrder
import dev.imashk.sono.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryGroupingTest {

    private fun track(
        id: Long,
        title: String,
        artist: String = "Artist",
        artists: List<String> = listOf(artist),
        album: String = "Album",
        albumKey: String = "${album.lowercase()}::${artist.lowercase()}",
        albumArtist: String? = artist,
        folderPath: String = "",
        trackNumber: Int = 1,
        discNumber: Int = 1,
        releaseYear: Int = 2024,
        lastModified: Long = 1_000L,
    ): Track = Track(
        id = id,
        relativePath = if (folderPath.isEmpty()) "$title.flac" else "$folderPath/$title.flac",
        documentUri = "content://music/$id",
        folderPath = folderPath,
        title = title,
        albumTitle = album,
        albumArtist = albumArtist,
        albumKey = albumKey,
        artistsDisplay = artist,
        artists = artists,
        trackNumber = trackNumber,
        discNumber = discNumber,
        releaseYear = releaseYear,
        durationMs = 180_000L,
        hasEmbeddedArt = false,
        lastModified = lastModified,
        fileSize = 1_024L,
    )

    private fun toUiMap(tracks: List<Track>): Map<Long, UiTrack> = tracks.associate { t ->
        t.id to UiTrack(
            id = t.id,
            title = t.title,
            artist = t.artistsDisplay,
            album = t.albumTitle,
            durationMs = t.durationMs,
            artworkPalette = SonoArtworkPalettes.MidnightSignal,
            folderPath = t.folderPath,
            trackNumber = t.trackNumber,
            discNumber = t.discNumber,
            releaseYear = t.releaseYear,
        )
    }

    @Test
    fun sortTracks_supportsAllSortOrders() {
        val t1 = track(id = 1L, title = "Zebra", artist = "Beta", album = "Middle", releaseYear = 2020, lastModified = 300L)
        val t2 = track(id = 2L, title = "Alpha", artist = "Gamma", album = "First", releaseYear = 2025, lastModified = 100L)
        val t3 = track(id = 3L, title = "Mango", artist = "Alpha", album = "Last", releaseYear = 2022, lastModified = 200L)
        val list = listOf(t1, t2, t3)

        assertEquals(listOf(2L, 3L, 1L), LibraryGrouping.sortTracks(list, SongSortOrder.TITLE_ASC).map { it.id })
        assertEquals(listOf(3L, 1L, 2L), LibraryGrouping.sortTracks(list, SongSortOrder.ARTIST_ASC).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), LibraryGrouping.sortTracks(list, SongSortOrder.ALBUM_ASC).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), LibraryGrouping.sortTracks(list, SongSortOrder.YEAR_DESC).map { it.id })
        assertEquals(listOf(1L, 3L, 2L), LibraryGrouping.sortTracks(list, SongSortOrder.RECENTLY_MODIFIED).map { it.id })
    }

    @Test
    fun groupAlbums_ordersTracksByDiscAndTrackNumber() {
        val disc2 = track(id = 1L, title = "Finale", album = "Cosmos", artist = "Nova", discNumber = 2, trackNumber = 1, releaseYear = 2023)
        val disc1b = track(id = 2L, title = "Second", album = "Cosmos", artist = "Nova", discNumber = 1, trackNumber = 2, releaseYear = 2023)
        val disc1a = track(id = 3L, title = "Intro", album = "Cosmos", artist = "Nova", discNumber = 1, trackNumber = 1, releaseYear = 2023)
        val other = track(id = 4L, title = "Aurora", album = "Aurora", artist = "Vale", discNumber = 1, trackNumber = 1, releaseYear = 2024)

        val tracks = listOf(disc2, disc1b, disc1a, other)
        val albums = LibraryGrouping.groupAlbums(tracks, toUiMap(tracks))

        assertEquals(listOf("Aurora", "Cosmos"), albums.map { it.title })
        assertEquals(listOf(3L, 2L, 1L), albums[1].trackIds)
        assertEquals(2023, albums[1].releaseYear)
    }

    @Test
    fun groupArtists_splitsMultiArtistTracksAndCountsAlbums() {
        val t1 = track(id = 1L, title = "Collab", artist = "Nova, Vale", artists = listOf("Nova", "Vale"), album = "Orbital", albumKey = "orbital::nova")
        val t2 = track(id = 2L, title = "Solo", artist = "Vale", artists = listOf("Vale"), album = "Harbor", albumKey = "harbor::vale")
        val tracks = listOf(t1, t2)

        val artists = LibraryGrouping.groupArtists(tracks, toUiMap(tracks))

        assertEquals(listOf("Nova", "Vale"), artists.map { it.name })
        assertEquals(1, artists[0].albumCount)
        assertEquals(listOf(1L), artists[0].trackIds)
        assertEquals(2, artists[1].albumCount)
        assertEquals(listOf(2L, 1L), artists[1].trackIds)
    }

    @Test
    fun listFolderContents_navigatesRootAndNestedSubdirectories() {
        val rootTrack = track(id = 1L, title = "RootSong", folderPath = "")
        val elec1 = track(id = 2L, title = "Track1", folderPath = "Electronic", trackNumber = 1)
        val elecDeep = track(id = 3L, title = "DeepTrack", folderPath = "Electronic/Ambient/2025", trackNumber = 1)
        val rock = track(id = 4L, title = "RockTrack", folderPath = "Rock", trackNumber = 1)
        val uiTracks = toUiMap(listOf(rootTrack, elec1, elecDeep, rock)).values.toList()

        val rootListing = LibraryGrouping.listFolderContents(uiTracks, "")
        assertEquals(listOf("Electronic", "Rock"), rootListing.subfolders.map { it.name })
        assertEquals(2, rootListing.subfolders[0].trackCount)
        assertEquals(1, rootListing.subfolders[0].subfolderCount)
        assertEquals(listOf(1L), rootListing.tracks.map { it.id })

        val elecListing = LibraryGrouping.listFolderContents(uiTracks, "Electronic")
        assertEquals(listOf("Electronic/Ambient"), elecListing.subfolders.map { it.path })
        assertEquals(listOf(2L), elecListing.tracks.map { it.id })

        val deepListing = LibraryGrouping.listFolderContents(uiTracks, "Electronic/Ambient/2025")
        assertEquals(emptyList<UiFolder>(), deepListing.subfolders)
        assertEquals(listOf(3L), deepListing.tracks.map { it.id })
    }

    @Test
    fun sectionLetter_normalizesCharacters() {
        assertEquals("A", LibraryGrouping.sectionLetter("aurora"))
        assertEquals("M", LibraryGrouping.sectionLetter("  Midnight"))
        assertEquals("#", LibraryGrouping.sectionLetter("404 Error"))
        assertEquals("#", LibraryGrouping.sectionLetter(""))
    }
}
