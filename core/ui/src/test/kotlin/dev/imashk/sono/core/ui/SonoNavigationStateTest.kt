package dev.imashk.sono.core.ui

import dev.imashk.sono.core.ui.components.SonoTopLevelTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SonoNavigationStateTest {

    @Test
    fun openSongsForSearch_fromHome_selectsSongsTabAndRoute() {
        val navState = SonoNavigationState(SonoRoute.Home)

        navState.openSongsForSearch()

        assertEquals(SonoTopLevelTab.Songs, navState.currentTab)
        assertEquals(SonoRoute.Songs, navState.currentRoute)
        assertEquals(listOf(SonoRoute.Home, SonoRoute.Songs), navState.backStack.toList())
    }

    @Test
    fun openSongsForSearch_popsExistingSongsDetailRouteToRoot() {
        val navState = SonoNavigationState(SonoRoute.Home)
        navState.selectTab(SonoTopLevelTab.Songs)
        navState.navigate(SonoRoute.AlbumDetail("orbital::nova lines"))
        navState.selectTab(SonoTopLevelTab.Home)

        navState.openSongsForSearch()

        assertEquals(SonoTopLevelTab.Songs, navState.currentTab)
        assertEquals(SonoRoute.Songs, navState.currentRoute)
        assertEquals(listOf(SonoRoute.Home, SonoRoute.Songs), navState.backStack.toList())
    }

    @Test
    fun navigateBack_afterOpenSongsForSearch_returnsToHome() {
        val navState = SonoNavigationState(SonoRoute.Home)
        navState.openSongsForSearch()

        navState.navigateBack()

        assertEquals(SonoTopLevelTab.Home, navState.currentTab)
        assertEquals(SonoRoute.Home, navState.currentRoute)
        assertEquals(listOf(SonoRoute.Home), navState.backStack.toList())
    }

    @Test
    fun openSongsForSearch_removesNowPlayingAndLandsOnSongsRoot() {
        val navState = SonoNavigationState(SonoRoute.Home)
        navState.navigate(SonoRoute.NowPlaying)

        navState.openSongsForSearch()

        assertEquals(SonoTopLevelTab.Songs, navState.currentTab)
        assertEquals(SonoRoute.Songs, navState.currentRoute)
        assertFalse(SonoRoute.NowPlaying in navState.backStack)
    }

    @Test
    fun selectTab_withoutPopToRoot_preservesSongsDetailRoute() {
        val navState = SonoNavigationState(SonoRoute.Home)
        val artistRoute = SonoRoute.ArtistDetail("Nova Lines")
        navState.selectTab(SonoTopLevelTab.Songs)
        navState.navigate(artistRoute)
        navState.selectTab(SonoTopLevelTab.Home)

        navState.selectTab(SonoTopLevelTab.Songs)

        assertEquals(SonoTopLevelTab.Songs, navState.currentTab)
        assertEquals(artistRoute, navState.currentRoute)
    }

    @Test
    fun navigate_listeningStatsAndAutoPlaylistDetail_popsBackCleanly() {
        val navState = SonoNavigationState(SonoRoute.Home)
        val mixRoute = SonoRoute.AutoPlaylistDetail("FRIDAY_EVENING")

        navState.navigate(SonoRoute.ListeningStats)
        assertEquals(SonoRoute.ListeningStats, navState.currentRoute)

        navState.navigate(mixRoute)
        assertEquals(mixRoute, navState.currentRoute)

        navState.navigateBack()
        assertEquals(SonoRoute.ListeningStats, navState.currentRoute)

        navState.navigateBack()
        assertEquals(SonoRoute.Home, navState.currentRoute)
    }

    @Test
    fun toSnapshotAndRestore_preservesTabStacksAndCurrentRoute() {
        val original = SonoNavigationState(SonoRoute.Home)
        original.selectTab(SonoTopLevelTab.Songs)
        original.navigate(SonoRoute.AlbumDetail("orbital::nova lines"))

        val encoded = original.toSnapshot()
        val restored = SonoNavigationState(SonoRoute.Home).apply {
            restoreFromSnapshot(encoded)
        }

        assertEquals(SonoTopLevelTab.Songs, restored.currentTab)
        assertEquals(SonoRoute.AlbumDetail("orbital::nova lines"), restored.currentRoute)
        assertEquals(
            listOf(SonoRoute.Home, SonoRoute.Songs, SonoRoute.AlbumDetail("orbital::nova lines")),
            restored.backStack.toList(),
        )
    }

    @Test
    fun navigate_preventsDuplicateNavKeysAcrossTabs() {
        val navState = SonoNavigationState(SonoRoute.Home)
        val sharedAlbum = SonoRoute.AlbumDetail("orbital::nova lines")
        navState.navigate(sharedAlbum)
        navState.selectTab(SonoTopLevelTab.Songs)
        navState.navigate(sharedAlbum)

        val backStack = navState.backStack.toList()
        assertEquals(backStack.distinct().size, backStack.size)
        assertEquals(sharedAlbum, navState.currentRoute)
    }

    @Test
    fun selectTabHome_keepsHomeAsRootExitDestination() {
        val navState = SonoNavigationState(SonoRoute.Home)
        navState.selectTab(SonoTopLevelTab.Songs)
        navState.selectTab(SonoTopLevelTab.Home)

        assertEquals(SonoTopLevelTab.Home, navState.currentTab)
        assertEquals(listOf(SonoRoute.Home), navState.backStack.toList())
    }

    @Test
    fun navigateFromNowPlaying_toNewArtist_pushesOnTopAndReturnsToNowPlaying() {
        val navState = SonoNavigationState(SonoRoute.Home)
        val artistRoute = SonoRoute.ArtistDetail("Nova Lines")

        navState.navigate(SonoRoute.NowPlaying)
        navState.navigate(artistRoute)

        assertEquals(artistRoute, navState.currentRoute)
        assertEquals(listOf(SonoRoute.Home, SonoRoute.NowPlaying, artistRoute), navState.backStack.toList())

        navState.navigateBack()
        assertEquals(SonoRoute.NowPlaying, navState.currentRoute)
    }

    @Test
    fun navigateFromNowPlaying_toRouteUnderneath_popsNowPlayingCleanly() {
        val navState = SonoNavigationState(SonoRoute.Home)
        val artistRoute = SonoRoute.ArtistDetail("Nova Lines")

        navState.navigate(artistRoute)
        navState.navigate(SonoRoute.NowPlaying)
        navState.navigate(artistRoute)

        assertEquals(artistRoute, navState.currentRoute)
        assertEquals(listOf(SonoRoute.Home, artistRoute), navState.backStack.toList())
    }
}
