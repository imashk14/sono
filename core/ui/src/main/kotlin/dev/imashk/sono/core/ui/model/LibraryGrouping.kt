package dev.imashk.sono.core.ui.model

import dev.imashk.sono.core.data.preferences.SongSortOrder
import dev.imashk.sono.core.model.Track

data class FolderListing(
    val currentPath: String,
    val subfolders: List<UiFolder>,
    val tracks: List<UiTrack>,
)

object LibraryGrouping {

    fun sortTracks(
        tracks: List<Track>,
        order: SongSortOrder,
    ): List<Track> = when (order) {
        SongSortOrder.TITLE_ASC -> tracks.sortedWith(
            compareBy(String.CASE_INSENSITIVE_ORDER) { it.title },
        )

        SongSortOrder.ARTIST_ASC -> tracks.sortedWith(
            compareBy<Track, String>(String.CASE_INSENSITIVE_ORDER) { it.artistsDisplay }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.albumTitle }
                .thenBy { it.discNumber }
                .thenBy { it.trackNumber }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
        )

        SongSortOrder.ALBUM_ASC -> tracks.sortedWith(
            compareBy<Track, String>(String.CASE_INSENSITIVE_ORDER) { it.albumTitle }
                .thenBy { it.discNumber }
                .thenBy { it.trackNumber }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
        )

        SongSortOrder.YEAR_DESC -> tracks.sortedWith(
            compareByDescending<Track> { it.releaseYear }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.albumTitle }
                .thenBy { it.discNumber }
                .thenBy { it.trackNumber },
        )

        SongSortOrder.RECENTLY_MODIFIED -> tracks.sortedWith(
            compareByDescending<Track> { it.lastModified }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
        )
    }

    fun groupAlbums(
        domainTracks: List<Track>,
        uiTracksById: Map<Long, UiTrack>,
    ): List<UiAlbum> {
        if (domainTracks.isEmpty()) return emptyList()
        return domainTracks
            .groupBy { it.albumKey }
            .map { (albumKey, group) ->
                val ordered = group.sortedWith(
                    compareBy<Track> { it.discNumber }
                        .thenBy { it.trackNumber }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
                )
                val first = ordered.first()
                val uiTracks = ordered.mapNotNull { uiTracksById[it.id] }
                val artistLabel = first.albumArtist?.takeIf { it.isNotBlank() }
                    ?: ordered.map { it.artistsDisplay }.distinct().singleOrNull()
                    ?: first.artistsDisplay
                val year = ordered.maxOfOrNull { it.releaseYear } ?: 0

                UiAlbum(
                    albumKey = albumKey,
                    title = first.albumTitle,
                    artist = artistLabel,
                    releaseYear = year,
                    trackIds = ordered.map { it.id },
                    artworkPalette = uiTracks.firstOrNull()?.artworkPalette
                        ?: SonoArtworkPalettes.forKey(albumKey),
                    artworkModel = uiTracks.firstNotNullOfOrNull { it.artworkModel },
                )
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    }

    fun groupArtists(
        domainTracks: List<Track>,
        uiTracksById: Map<Long, UiTrack>,
    ): List<UiArtist> {
        if (domainTracks.isEmpty()) return emptyList()
        val tracksByArtist = LinkedHashMap<String, MutableList<Track>>()

        for (track in domainTracks) {
            val names = track.artists
                .ifEmpty { listOf(track.artistsDisplay) }
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            for (name in names) {
                tracksByArtist.getOrPut(name) { ArrayList() }.add(track)
            }
        }

        return tracksByArtist.map { (artistName, group) ->
            val ordered = group.sortedWith(
                compareBy<Track, String>(String.CASE_INSENSITIVE_ORDER) { it.albumTitle }
                    .thenBy { it.discNumber }
                    .thenBy { it.trackNumber }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
            )
            val uiTracks = ordered.mapNotNull { uiTracksById[it.id] }
            UiArtist(
                name = artistName,
                albumCount = ordered.map { it.albumKey }.distinct().size,
                trackIds = ordered.map { it.id },
                artworkPalette = uiTracks.firstOrNull()?.artworkPalette
                    ?: SonoArtworkPalettes.forKey(artistName),
                artworkModel = uiTracks.firstNotNullOfOrNull { it.artworkModel },
            )
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    fun listFolderContents(
        uiTracks: List<UiTrack>,
        currentPath: String,
    ): FolderListing {
        val normalizedCurrent = currentPath.trim('/')
        val prefix = if (normalizedCurrent.isEmpty()) "" else "$normalizedCurrent/"

        val childTracks = ArrayList<UiTrack>()
        val childFolderTotals = HashMap<String, Int>()
        val childSubfolders = HashMap<String, MutableSet<String>>()

        for (track in uiTracks) {
            val folder = track.folderPath.trim('/')
            if (folder == normalizedCurrent) {
                childTracks.add(track)
            } else if (prefix.isEmpty() || folder.startsWith(prefix)) {
                val remainder = if (prefix.isEmpty()) folder else folder.removePrefix(prefix)
                if (remainder.isEmpty()) continue
                val slashIdx = remainder.indexOf('/')
                val immediateChildName = if (slashIdx >= 0) remainder.substring(0, slashIdx) else remainder
                val immediateChildPath = if (prefix.isEmpty()) immediateChildName else "$prefix$immediateChildName"

                childFolderTotals[immediateChildPath] = (childFolderTotals[immediateChildPath] ?: 0) + 1
                if (slashIdx >= 0) {
                    val deeperSegment = remainder.substring(slashIdx + 1).substringBefore('/')
                    if (deeperSegment.isNotEmpty()) {
                        childSubfolders.getOrPut(immediateChildPath) { HashSet() }.add(deeperSegment)
                    }
                }
            }
        }

        val folders = childFolderTotals.entries
            .map { (path, count) ->
                UiFolder(
                    path = path,
                    name = path.substringAfterLast('/'),
                    trackCount = count,
                    subfolderCount = childSubfolders[path]?.size ?: 0,
                )
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })

        val orderedTracks = childTracks.sortedWith(
            compareBy<UiTrack> { it.discNumber }
                .thenBy { it.trackNumber }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
        )

        return FolderListing(
            currentPath = normalizedCurrent,
            subfolders = folders,
            tracks = orderedTracks,
        )
    }

    fun sectionLetter(label: String): String {
        val ch = label.trim().firstOrNull() ?: return "#"
        return if (ch.isLetter()) ch.uppercaseChar().toString() else "#"
    }
}
