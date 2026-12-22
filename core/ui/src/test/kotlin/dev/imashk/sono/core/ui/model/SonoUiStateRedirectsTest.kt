package dev.imashk.sono.core.ui.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SonoUiStateRedirectsTest {

    private val nova = UiArtist(
        name = "Nova Lines",
        albumCount = 1,
        trackIds = listOf(1L, 2L),
        artworkPalette = SonoArtworkPalettes.MidnightSignal,
    )
    private val marin = UiArtist(
        name = "Marin Vale",
        albumCount = 1,
        trackIds = listOf(2L),
        artworkPalette = SonoArtworkPalettes.SoftStatic,
    )
    private val orbital = UiAlbum(
        albumKey = "orbital::nova lines",
        title = "Orbital",
        artist = "Nova Lines",
        releaseYear = 2025,
        trackIds = listOf(1L),
        artworkPalette = SonoArtworkPalettes.MidnightSignal,
    )
    private val collab = UiAlbum(
        albumKey = "echo::various",
        title = "Echo",
        artist = "Various Artists",
        releaseYear = 2025,
        trackIds = listOf(2L),
        artworkPalette = SonoArtworkPalettes.LowTide,
    )
    private val singleTrack = UiTrack(
        id = 1L,
        title = "Midnight Signal",
        artist = "Nova Lines",
        album = "Orbital",
        durationMs = 200_000L,
        artworkPalette = SonoArtworkPalettes.MidnightSignal,
        artists = listOf("nova lines"),
        albumKey = "orbital::nova lines",
    )
    private val multiTrack = UiTrack(
        id = 2L,
        title = "Duet",
        artist = "Marin Vale, Nova Lines",
        album = "Echo",
        durationMs = 180_000L,
        artworkPalette = SonoArtworkPalettes.LowTide,
        artists = listOf("Marin Vale", "Nova Lines"),
        albumKey = "",
    )
    private val externalTrack = UiTrack(
        id = 99L,
        title = "External",
        artist = "Unknown Outside",
        album = "Outside",
        durationMs = 120_000L,
        artworkPalette = SonoArtworkPalettes.NightBloom,
    )

    private val state = SonoUiState(
        tracks = listOf(singleTrack, multiTrack),
        tracksById = mapOf(1L to singleTrack, 2L to multiTrack),
        albums = listOf(orbital, collab),
        artists = listOf(nova, marin),
    )

    @Test
    fun resolveArtistNamesForTrack_handlesSingleMultiAndExternal() {
        assertEquals(listOf("Nova Lines"), state.resolveArtistNamesForTrack(singleTrack))
        assertEquals(listOf("Marin Vale", "Nova Lines"), state.resolveArtistNamesForTrack(multiTrack))
        assertTrue(state.resolveArtistNamesForTrack(externalTrack).isEmpty())
    }

    @Test
    fun resolveArtistNamesForTrack_fallsBackToTrackIdsWhenArtistsListEmpty() {
        val noArtistList = multiTrack.copy(artists = emptyList(), artist = "Unparseable Display")
        assertEquals(listOf("Nova Lines", "Marin Vale"), state.resolveArtistNamesForTrack(noArtistList))
    }

    @Test
    fun resolveArtistNamesForAlbum_handlesSingleAndCompilation() {
        assertEquals(listOf("Nova Lines"), state.resolveArtistNamesForAlbum(orbital))
        assertEquals(listOf("Marin Vale", "Nova Lines"), state.resolveArtistNamesForAlbum(collab))
    }

    @Test
    fun resolveAlbumKeyForTrack_usesDirectKeyAndTrackIdFallback() {
        assertEquals("orbital::nova lines", state.resolveAlbumKeyForTrack(singleTrack))
        assertEquals("echo::various", state.resolveAlbumKeyForTrack(multiTrack))
        assertNull(state.resolveAlbumKeyForTrack(externalTrack))
    }
}
