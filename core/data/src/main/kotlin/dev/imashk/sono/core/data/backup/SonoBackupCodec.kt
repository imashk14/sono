package dev.imashk.sono.core.data.backup

import dev.imashk.sono.core.data.saf.SafPathUtils
import dev.imashk.sono.core.database.dao.PlaylistBackupLookup
import dev.imashk.sono.core.database.dao.TrackBackupLookup
import dev.imashk.sono.core.database.entity.ListeningEventEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.util.Locale

@Serializable
data class BackupPlaylistIconCover(
    val iconKey: String,
    val colorKey: String,
)

@Serializable
data class SonoBackupPayload(
    val schemaVersion: Int = SonoBackupCodec.CURRENT_SCHEMA_VERSION,
    val exportedAtMs: Long,
    val listeningEvents: List<BackupListeningEvent> = emptyList(),
    val recentTrackPaths: List<String> = emptyList(),
    val recentTrackFingerprints: List<String> = emptyList(),
    val preferences: BackupUserPreferences? = null,
    val playlistIconCovers: Map<String, BackupPlaylistIconCover> = emptyMap(),
)

@Serializable
data class BackupListeningEvent(
    val trackRelativePath: String? = null,
    val trackFingerprint: String? = null,
    val fileSize: Long = 0L,
    val durationMs: Long = 0L,
    val trackTitle: String,
    val artistName: String,
    val albumKey: String,
    val albumTitle: String,
    val playedAtMs: Long,
    val durationListenedMs: Long,
    val completed: Boolean,
    val genres: List<String> = emptyList(),
    val playlistRelativePath: String? = null,
    val playlistName: String? = null,
)

@Serializable
data class BackupUserPreferences(
    val themeMode: String? = null,
    val dynamicColor: Boolean? = null,
    val albumDynamicColor: Boolean? = null,
    val amoledBlack: Boolean? = null,
    val bitPerfectUsbAudio: Boolean? = null,
    val audioOffloadEnabled: Boolean? = null,
    val autoFetchLyrics: Boolean? = null,
    val trackListeningStats: Boolean? = null,
    val autoMixesEnabled: Boolean? = null,
    val songSortOrder: String? = null,
)

data class BackupRestorePlan(
    val eventsToInsert: List<ListeningEventEntity>,
    val trackRelinks: Map<Long, Long>,
    val playlistRelinks: Map<Long, Long>,
    val skippedDuplicates: Int,
    val relinkedCount: Int,
)

object SonoBackupCodec {

    const val CURRENT_SCHEMA_VERSION = 1

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
        isLenient = true
    }

    fun encode(payload: SonoBackupPayload): ByteArray =
        json.encodeToString(payload).toByteArray(Charsets.UTF_8)

    fun decode(bytes: ByteArray): SonoBackupPayload {
        val raw = bytes.toString(Charsets.UTF_8)
        if (raw.isBlank()) {
            throw IllegalArgumentException("Backup file is empty")
        }
        val parsed = json.decodeFromString<SonoBackupPayload>(raw)
        if (parsed.schemaVersion <= 0 || parsed.schemaVersion > CURRENT_SCHEMA_VERSION) {
            throw IllegalArgumentException("Unsupported backup schema version: ${parsed.schemaVersion}")
        }
        return parsed
    }

    fun eventKey(
        playedAtMs: Long,
        durationListenedMs: Long,
        trackTitle: String,
        artistName: String,
        albumKey: String,
    ): String {
        val normTitle = normalizeToken(trackTitle)
        val normArtist = normalizeToken(artistName)
        val normAlbumKey = normalizeToken(albumKey)
        return "$playedAtMs\u0000$durationListenedMs\u0000$normTitle\u0000$normArtist\u0000$normAlbumKey"
    }

    fun computeTrackFingerprint(
        title: String,
        artistName: String,
        albumTitle: String,
        durationMs: Long,
        trackNumber: Int,
        discNumber: Int,
    ): String {
        val canonical = listOf(
            normalizeToken(title),
            normalizeToken(artistName),
            normalizeToken(albumTitle),
            durationMs.coerceAtLeast(0L).toString(),
            trackNumber.coerceAtLeast(0).toString(),
            discNumber.coerceAtLeast(0).toString(),
        ).joinToString("\u0000")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }

    fun computeTrackFingerprint(track: TrackBackupLookup): String {
        val primaryArtist = track.artistsDisplay.substringBefore(',').trim()
        return computeTrackFingerprint(
            title = track.title,
            artistName = primaryArtist,
            albumTitle = track.albumTitle,
            durationMs = track.durationMs,
            trackNumber = track.trackNumber,
            discNumber = track.discNumber,
        )
    }

    fun fromEntities(
        events: List<ListeningEventEntity>,
        tracksById: Map<Long, TrackBackupLookup>,
        playlistsById: Map<Long, PlaylistBackupLookup>,
    ): List<BackupListeningEvent> = events
        .sortedWith(
            compareByDescending<ListeningEventEntity> { it.playedAtMs }
                .thenByDescending { it.durationListenedMs },
        )
        .map { entity ->
            val track = entity.trackId?.let { tracksById[it] }
            val playlist = entity.playlistId?.let { playlistsById[it] }
            val genres = entity.genreNames
                .split('\n')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            BackupListeningEvent(
                trackRelativePath = track?.relativePath,
                trackFingerprint = track?.let(::computeTrackFingerprint),
                fileSize = track?.fileSize ?: 0L,
                durationMs = track?.durationMs ?: 0L,
                trackTitle = entity.trackTitle,
                artistName = entity.artistName,
                albumKey = entity.albumKey,
                albumTitle = entity.albumTitle,
                playedAtMs = entity.playedAtMs,
                durationListenedMs = entity.durationListenedMs,
                completed = entity.completed,
                genres = genres,
                playlistRelativePath = playlist?.relativePath,
                playlistName = playlist?.name ?: entity.playlistName,
            )
        }

    fun mergeBackupEvents(
        primary: List<BackupListeningEvent>,
        secondary: List<BackupListeningEvent>,
    ): List<BackupListeningEvent> {
        val merged = LinkedHashMap<String, BackupListeningEvent>(primary.size + secondary.size)
        for (event in primary) {
            val key = event.dedupKey()
            val existing = merged[key]
            if (existing == null || event.richnessScore() > existing.richnessScore()) {
                merged[key] = event
            }
        }
        for (event in secondary) {
            val key = event.dedupKey()
            val existing = merged[key]
            if (existing == null || event.richnessScore() > existing.richnessScore()) {
                merged[key] = event
            }
        }
        return merged.values.sortedWith(
            compareByDescending<BackupListeningEvent> { it.playedAtMs }
                .thenByDescending { it.durationListenedMs },
        )
    }

    fun planRestore(
        incomingEvents: List<BackupListeningEvent>,
        existingEvents: List<ListeningEventEntity>,
        tracks: List<TrackBackupLookup>,
        playlists: List<PlaylistBackupLookup>,
    ): BackupRestorePlan {
        val trackIndex = TrackRestoreIndex(tracks)
        val playlistIndex = PlaylistRestoreIndex(playlists)

        val existingByKey = HashMap<String, ListeningEventEntity>(existingEvents.size)
        for (entity in existingEvents) {
            val key = eventKey(
                playedAtMs = entity.playedAtMs,
                durationListenedMs = entity.durationListenedMs,
                trackTitle = entity.trackTitle,
                artistName = entity.artistName,
                albumKey = entity.albumKey,
            )
            existingByKey.putIfAbsent(key, entity)
        }

        val uniqueIncoming = mergeBackupEvents(incomingEvents, emptyList())
        val eventsToInsert = ArrayList<ListeningEventEntity>()
        val trackRelinks = LinkedHashMap<Long, Long>()
        val playlistRelinks = LinkedHashMap<Long, Long>()
        var skippedDuplicates = 0

        for (incoming in uniqueIncoming) {
            val matchedTrackId = trackIndex.resolve(
                relativePath = incoming.trackRelativePath,
                trackFingerprint = incoming.trackFingerprint,
                fileSize = incoming.fileSize,
                durationMs = incoming.durationMs,
                albumKey = incoming.albumKey,
                trackTitle = incoming.trackTitle,
                artistName = incoming.artistName,
            )
            val matchedPlaylistId = playlistIndex.resolve(
                relativePath = incoming.playlistRelativePath,
                playlistName = incoming.playlistName,
            )

            val existing = existingByKey[incoming.dedupKey()]
            if (existing != null) {
                skippedDuplicates += 1
                if (existing.trackId == null && matchedTrackId != null) {
                    trackRelinks[existing.id] = matchedTrackId
                }
                if (existing.playlistId == null && matchedPlaylistId != null) {
                    playlistRelinks[existing.id] = matchedPlaylistId
                }
            } else {
                val serializedGenres = incoming.genres
                    .map { it.trim().replace('\n', ' ') }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .joinToString("\n")
                val cleanPlaylistName = incoming.playlistName?.trim()?.takeIf { it.isNotEmpty() }
                eventsToInsert.add(
                    ListeningEventEntity(
                        id = 0L,
                        trackId = matchedTrackId,
                        trackTitle = incoming.trackTitle,
                        artistName = incoming.artistName,
                        albumKey = incoming.albumKey,
                        albumTitle = incoming.albumTitle,
                        playedAtMs = incoming.playedAtMs,
                        durationListenedMs = incoming.durationListenedMs.coerceAtLeast(0L),
                        completed = incoming.completed,
                        genreNames = serializedGenres,
                        playlistId = matchedPlaylistId,
                        playlistName = cleanPlaylistName,
                    ),
                )
            }
        }

        for (existing in existingEvents) {
            if (existing.trackId == null && existing.id !in trackRelinks) {
                val matched = trackIndex.resolve(
                    relativePath = null,
                    trackFingerprint = null,
                    fileSize = 0L,
                    durationMs = 0L,
                    albumKey = existing.albumKey,
                    trackTitle = existing.trackTitle,
                    artistName = existing.artistName,
                )
                if (matched != null) {
                    trackRelinks[existing.id] = matched
                }
            }
            if (existing.playlistId == null && !existing.playlistName.isNullOrBlank() && existing.id !in playlistRelinks) {
                val matched = playlistIndex.resolve(
                    relativePath = null,
                    playlistName = existing.playlistName,
                )
                if (matched != null) {
                    playlistRelinks[existing.id] = matched
                }
            }
        }

        val relinkedCount = (trackRelinks.keys + playlistRelinks.keys).size
        return BackupRestorePlan(
            eventsToInsert = eventsToInsert,
            trackRelinks = trackRelinks,
            playlistRelinks = playlistRelinks,
            skippedDuplicates = skippedDuplicates,
            relinkedCount = relinkedCount,
        )
    }

    fun resolveRecentTrackIds(
        recentTrackPaths: List<String>,
        tracks: List<TrackBackupLookup>,
        recentTrackFingerprints: List<String> = emptyList(),
    ): List<Long> {
        if ((recentTrackPaths.isEmpty() && recentTrackFingerprints.isEmpty()) || tracks.isEmpty()) {
            return emptyList()
        }
        val exactByPath = HashMap<String, Long>(tracks.size)
        val lowerByPath = HashMap<String, Long>(tracks.size)
        val byFingerprint = HashMap<String, Long>(tracks.size)
        for (track in tracks) {
            val norm = SafPathUtils.normalizeNfc(track.relativePath)
            exactByPath.putIfAbsent(norm, track.id)
            lowerByPath.putIfAbsent(norm.lowercase(Locale.ROOT), track.id)
            byFingerprint.putIfAbsent(computeTrackFingerprint(track), track.id)
        }
        val maxSize = maxOf(recentTrackPaths.size, recentTrackFingerprints.size)
        val resolved = ArrayList<Long>(maxSize)
        for (i in 0 until maxSize) {
            val rawPath = recentTrackPaths.getOrNull(i)?.trim().orEmpty()
            val normPath = if (rawPath.isNotEmpty()) SafPathUtils.normalizeNfc(rawPath) else ""
            val fp = recentTrackFingerprints.getOrNull(i)?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val matchedId = (if (normPath.isNotEmpty()) exactByPath[normPath] ?: lowerByPath[normPath.lowercase(Locale.ROOT)] else null)
                ?: fp.takeIf { it.isNotEmpty() }?.let { byFingerprint[it] }
            if (matchedId != null) {
                resolved.add(matchedId)
            }
        }
        return resolved.distinct()
    }

    private fun BackupListeningEvent.dedupKey(): String = eventKey(
        playedAtMs = playedAtMs,
        durationListenedMs = durationListenedMs,
        trackTitle = trackTitle,
        artistName = artistName,
        albumKey = albumKey,
    )

    private fun BackupListeningEvent.richnessScore(): Int {
        var score = 0
        if (!trackFingerprint.isNullOrBlank()) score += 4
        if (!trackRelativePath.isNullOrBlank()) score += 4
        if (fileSize > 0L && durationMs > 0L) score += 2
        if (!playlistRelativePath.isNullOrBlank()) score += 2
        if (genres.isNotEmpty()) score += 1
        if (!playlistName.isNullOrBlank()) score += 1
        return score
    }

    private fun normalizeToken(value: String): String =
        SafPathUtils.normalizeNfc(value.trim()).lowercase(Locale.ROOT)

    private class TrackRestoreIndex(tracks: List<TrackBackupLookup>) {
        private val byExactPath = HashMap<String, Long>(tracks.size)
        private val byLowerPath = HashMap<String, Long>(tracks.size)
        private val byFingerprint = HashMap<String, Long>(tracks.size)
        private val byUniqueFileSignature = HashMap<Pair<Long, Long>, Long?>(tracks.size)
        private val byAlbumAndTitle = HashMap<Pair<String, String>, Long>(tracks.size)
        private val byUniqueArtistAndTitle = HashMap<Pair<String, String>, Long?>(tracks.size)

        init {
            for (track in tracks) {
                val normPath = SafPathUtils.normalizeNfc(track.relativePath)
                byExactPath.putIfAbsent(normPath, track.id)
                byLowerPath.putIfAbsent(normPath.lowercase(Locale.ROOT), track.id)

                byFingerprint.putIfAbsent(computeTrackFingerprint(track), track.id)

                if (track.fileSize > 0L && track.durationMs > 0L) {
                    val fileSig = track.fileSize to track.durationMs
                    if (!byUniqueFileSignature.containsKey(fileSig)) {
                        byUniqueFileSignature[fileSig] = track.id
                    } else if (byUniqueFileSignature[fileSig] != track.id) {
                        byUniqueFileSignature[fileSig] = null
                    }
                }

                val normTitle = normalizeToken(track.title)
                val normAlbum = normalizeToken(track.albumKey)
                if (normAlbum.isNotEmpty() && normTitle.isNotEmpty()) {
                    byAlbumAndTitle.putIfAbsent(normAlbum to normTitle, track.id)
                }

                val primaryArtist = normalizeToken(track.artistsDisplay.substringBefore(','))
                if (primaryArtist.isNotEmpty() && normTitle.isNotEmpty()) {
                    val key = primaryArtist to normTitle
                    if (!byUniqueArtistAndTitle.containsKey(key)) {
                        byUniqueArtistAndTitle[key] = track.id
                    } else if (byUniqueArtistAndTitle[key] != track.id) {
                        // Multiple tracks share the same primary artist & title; avoid mislinking.
                        byUniqueArtistAndTitle[key] = null
                    }
                }
            }
        }

        fun resolve(
            relativePath: String?,
            trackFingerprint: String?,
            fileSize: Long,
            durationMs: Long,
            albumKey: String,
            trackTitle: String,
            artistName: String,
        ): Long? {
            if (!relativePath.isNullOrBlank()) {
                val norm = SafPathUtils.normalizeNfc(relativePath.trim())
                byExactPath[norm]?.let { return it }
                byLowerPath[norm.lowercase(Locale.ROOT)]?.let { return it }
            }
            if (!trackFingerprint.isNullOrBlank()) {
                byFingerprint[trackFingerprint.trim().lowercase(Locale.ROOT)]?.let { return it }
            }
            if (fileSize > 0L && durationMs > 0L) {
                byUniqueFileSignature[fileSize to durationMs]?.let { return it }
            }
            val normTitle = normalizeToken(trackTitle)
            if (normTitle.isEmpty()) return null

            val normAlbum = normalizeToken(albumKey)
            if (normAlbum.isNotEmpty()) {
                byAlbumAndTitle[normAlbum to normTitle]?.let { return it }
            }

            val normArtist = normalizeToken(artistName)
            if (normArtist.isNotEmpty()) {
                byUniqueArtistAndTitle[normArtist to normTitle]?.let { return it }
            }
            return null
        }
    }

    private class PlaylistRestoreIndex(playlists: List<PlaylistBackupLookup>) {
        private val byLowerPath = HashMap<String, Long>(playlists.size)
        private val byLowerName = HashMap<String, Long>(playlists.size)

        init {
            for (playlist in playlists) {
                val normPath = normalizeToken(playlist.relativePath)
                if (normPath.isNotEmpty()) {
                    byLowerPath.putIfAbsent(normPath, playlist.id)
                }
                val normName = normalizeToken(playlist.name)
                if (normName.isNotEmpty()) {
                    byLowerName.putIfAbsent(normName, playlist.id)
                }
            }
        }

        fun resolve(
            relativePath: String?,
            playlistName: String?,
        ): Long? {
            if (!relativePath.isNullOrBlank()) {
                byLowerPath[normalizeToken(relativePath)]?.let { return it }
            }
            if (!playlistName.isNullOrBlank()) {
                byLowerName[normalizeToken(playlistName)]?.let { return it }
            }
            return null
        }
    }
}
