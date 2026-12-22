package dev.imashk.sono.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.navigation3.runtime.NavKey
import dev.imashk.sono.core.ui.components.SonoTopLevelTab
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
sealed interface SonoRoute : NavKey {
    @Serializable
    data object Home : SonoRoute

    @Serializable
    data object Songs : SonoRoute

    @Serializable
    data object Playlists : SonoRoute

    @Serializable
    data class PlaylistDetail(val playlistId: Long) : SonoRoute

    @Serializable
    data class AlbumDetail(val albumKey: String) : SonoRoute

    @Serializable
    data class ArtistDetail(val artistName: String) : SonoRoute

    @Serializable
    data class AutoPlaylistDetail(val slotKey: String) : SonoRoute

    @Serializable
    data object ListeningStats : SonoRoute

    @Serializable
    data object NowPlaying : SonoRoute
}

@Serializable
private data class SonoNavigationSnapshot(
    val currentTopLevelRoute: SonoRoute = SonoRoute.Home,
    val stacks: List<List<SonoRoute>> = emptyList(),
)

private fun SonoTopLevelTab.toRoute(): SonoRoute = when (this) {
    SonoTopLevelTab.Home -> SonoRoute.Home
    SonoTopLevelTab.Songs -> SonoRoute.Songs
    SonoTopLevelTab.Playlists -> SonoRoute.Playlists
}

private fun SonoRoute.toTopLevelTab(): SonoTopLevelTab? = when (this) {
    SonoRoute.Home -> SonoTopLevelTab.Home
    SonoRoute.Songs -> SonoTopLevelTab.Songs
    SonoRoute.Playlists -> SonoTopLevelTab.Playlists
    else -> null
}

internal class SonoNavigationState(
    startRoute: SonoRoute = SonoRoute.Home,
) {
    private val topLevelStacks: LinkedHashMap<SonoRoute, SnapshotStateList<SonoRoute>> =
        linkedMapOf(SonoRoute.Home to mutableStateListOf(SonoRoute.Home))

    var currentTopLevelRoute: SonoRoute by mutableStateOf(startRoute)
        private set

    val backStack: SnapshotStateList<SonoRoute> = mutableStateListOf(startRoute)

    init {
        if (startRoute != SonoRoute.Home && startRoute.toTopLevelTab() != null) {
            topLevelStacks[startRoute] = mutableStateListOf(startRoute)
        }
        updateBackStack()
    }

    val currentRoute: SonoRoute
        get() = backStack.lastOrNull() ?: currentTopLevelRoute

    val currentTab: SonoTopLevelTab
        get() = currentTopLevelRoute.toTopLevelTab() ?: SonoTopLevelTab.Home

    val showBottomBar: Boolean
        get() = currentRoute != SonoRoute.NowPlaying

    private fun updateBackStack() {
        val homeStack = topLevelStacks[SonoRoute.Home] ?: mutableStateListOf(SonoRoute.Home)
        val combined = buildList {
            if (currentTopLevelRoute == SonoRoute.Home) {
                addAll(homeStack)
            } else {
                add(SonoRoute.Home)
                val activeStack = topLevelStacks[currentTopLevelRoute]
                if (activeStack != null) {
                    addAll(activeStack)
                } else {
                    add(currentTopLevelRoute)
                }
            }
        }.distinct()
        backStack.apply {
            clear()
            addAll(combined)
        }
    }

    fun selectTab(
        tab: SonoTopLevelTab,
        popToRoot: Boolean = false,
    ) {
        val targetRoute = tab.toRoute()
        topLevelStacks.values.forEach { stack ->
            stack.removeAll { it == SonoRoute.NowPlaying }
        }
        val existing = topLevelStacks[targetRoute]
        if (existing != null) {
            if (popToRoot) {
                existing.clear()
                existing.add(targetRoute)
            }
        } else {
            topLevelStacks[targetRoute] = mutableStateListOf(targetRoute)
        }
        currentTopLevelRoute = targetRoute
        updateBackStack()
    }

    fun openSongsForSearch() {
        selectTab(SonoTopLevelTab.Songs, popToRoot = true)
    }

    fun navigate(route: SonoRoute) {
        val activeStack = topLevelStacks.getOrPut(currentTopLevelRoute) {
            mutableStateListOf(currentTopLevelRoute)
        }
        if (activeStack.lastOrNull() == route) return
        if (activeStack.size >= 2 &&
            activeStack.last() == SonoRoute.NowPlaying &&
            activeStack[activeStack.lastIndex - 1] == route
        ) {
            activeStack.removeLastOrNull()
            updateBackStack()
            return
        }
        // Prevent duplicate NavKeys across all stacks
        topLevelStacks.values.forEach { stack ->
            stack.removeAll { it == route }
        }
        activeStack.add(route)
        updateBackStack()
    }

    fun navigateBack() {
        val activeStack = topLevelStacks[currentTopLevelRoute] ?: return
        if (currentTopLevelRoute == SonoRoute.Home) {
            if (activeStack.size > 1) {
                activeStack.removeLastOrNull()
            }
            updateBackStack()
            return
        }
        val removed = activeStack.removeLastOrNull()
        if (removed == currentTopLevelRoute || activeStack.isEmpty()) {
            topLevelStacks.remove(currentTopLevelRoute)
            currentTopLevelRoute = SonoRoute.Home
        }
        updateBackStack()
    }

    internal fun toSnapshot(): String {
        val snapshot = SonoNavigationSnapshot(
            currentTopLevelRoute = currentTopLevelRoute,
            stacks = topLevelStacks.values.map { it.toList() },
        )
        return navJson.encodeToString(snapshot)
    }

    internal fun restoreFromSnapshot(encoded: String) {
        val snapshot = runCatching {
            navJson.decodeFromString<SonoNavigationSnapshot>(encoded)
        }.getOrNull() ?: return

        topLevelStacks.clear()
        val seenKeys = HashSet<SonoRoute>()
        snapshot.stacks.forEach { rawStack ->
            val root = rawStack.firstOrNull() ?: return@forEach
            if (root.toTopLevelTab() == null) return@forEach
            val deduped = rawStack.filter { seenKeys.add(it) }
            if (deduped.isNotEmpty()) {
                topLevelStacks[root] = mutableStateListOf<SonoRoute>().apply { addAll(deduped) }
            }
        }
        if (SonoRoute.Home !in topLevelStacks) {
            topLevelStacks[SonoRoute.Home] = mutableStateListOf(SonoRoute.Home)
        }
        currentTopLevelRoute = if (snapshot.currentTopLevelRoute in topLevelStacks) {
            snapshot.currentTopLevelRoute
        } else {
            SonoRoute.Home
        }
        updateBackStack()
    }

    companion object {
        private val navJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        val Saver: Saver<SonoNavigationState, String> = Saver(
            save = { it.toSnapshot() },
            restore = { encoded ->
                SonoNavigationState(SonoRoute.Home).apply {
                    restoreFromSnapshot(encoded)
                }
            },
        )
    }
}

@Composable
internal fun rememberSonoNavigationState(
    startRoute: SonoRoute = SonoRoute.Home,
): SonoNavigationState = rememberSaveable(saver = SonoNavigationState.Saver) {
    SonoNavigationState(startRoute)
}
