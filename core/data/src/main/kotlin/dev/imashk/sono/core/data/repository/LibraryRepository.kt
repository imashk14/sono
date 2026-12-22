package dev.imashk.sono.core.data.repository

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.imashk.sono.core.data.backup.ListeningBackupManager
import dev.imashk.sono.core.data.metadata.ArtistImageStore
import dev.imashk.sono.core.data.metadata.ArtistInfoClient
import dev.imashk.sono.core.data.metadata.ArtistInfoFetchResult
import dev.imashk.sono.core.data.metadata.ArtistLookupContext
import dev.imashk.sono.core.data.metadata.LrcParser
import dev.imashk.sono.core.data.metadata.LrclibClient
import dev.imashk.sono.core.data.metadata.LrclibFetchResult
import dev.imashk.sono.core.data.metadata.ParsedLyrics
import dev.imashk.sono.core.data.metadata.TagLibMetadataReader
import dev.imashk.sono.core.data.playlist.M3uSyncEngine
import dev.imashk.sono.core.data.playlist.PlaylistCover
import dev.imashk.sono.core.data.playlist.PlaylistCoverStore
import dev.imashk.sono.core.data.preferences.UserPreferencesRepository
import dev.imashk.sono.core.data.saf.SafAccessException
import dev.imashk.sono.core.data.saf.SafLyricsWriter
import dev.imashk.sono.core.data.saf.SafPathUtils
import dev.imashk.sono.core.data.saf.SafTreeScanner
import dev.imashk.sono.core.data.saf.ScannedAudioFile
import dev.imashk.sono.core.database.dao.LibraryDao
import dev.imashk.sono.core.database.dao.TrackUpsertPayload
import dev.imashk.sono.core.database.dao.TrackWithRelations
import dev.imashk.sono.core.database.entity.ArtistMetadataEntity
import dev.imashk.sono.core.database.entity.ListeningEventEntity
import dev.imashk.sono.core.model.ArtistInfo
import dev.imashk.sono.core.model.ArtistInfoStatus
import dev.imashk.sono.core.model.LibraryScanState
import dev.imashk.sono.core.model.ListeningEvent
import dev.imashk.sono.core.model.Playlist
import dev.imashk.sono.core.model.PlaylistEntry
import dev.imashk.sono.core.model.Track
import dev.imashk.sono.core.model.TrackFileDetails
import dev.imashk.sono.core.model.TrackMetadataEdit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

data class LyricsLoadResult(
    val parsed: ParsedLyrics? = null,
    val savedToSidecar: Boolean = false,
    val errorMessage: String? = null,
)

@Singleton
class LibraryRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val libraryDao: LibraryDao,
    private val safTreeScanner: SafTreeScanner,
    private val safLyricsWriter: SafLyricsWriter,
    private val lrclibClient: LrclibClient,
    private val tagLibMetadataReader: TagLibMetadataReader,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val m3uSyncEngine: M3uSyncEngine,
    private val listeningBackupManager: ListeningBackupManager,
    private val playlistCoverStore: PlaylistCoverStore,
    private val artistInfoClient: ArtistInfoClient,
    private val artistImageStore: ArtistImageStore,
) {
    private val syncMutex = Mutex()
    private val observerRegistered = AtomicBoolean(false)
    private val autoSyncScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var foregroundSyncJob: Job? = null
    @Volatile
    private var lastSyncedTreeUri: String? = null

    private val _scanState = MutableStateFlow(LibraryScanState())
    val scanState: StateFlow<LibraryScanState> = _scanState.asStateFlow()

    private val _folderArtUris = MutableStateFlow<Map<String, String>>(emptyMap())
    val folderArtUris: StateFlow<Map<String, String>> = _folderArtUris.asStateFlow()

    private val _lyricsUris = MutableStateFlow<Map<String, String>>(emptyMap())
    private val _folderDocIds = MutableStateFlow<Map<String, String>>(emptyMap())
    private val notFoundLyricsTrackIds: MutableSet<Long> = ConcurrentHashMap.newKeySet()
    private val artistFetchMutexes = ConcurrentHashMap<String, Mutex>()

    val conflictFiles: StateFlow<List<String>> = m3uSyncEngine.conflictFiles

    private val lifecycleObserver = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) {
            foregroundSyncJob?.cancel()
            foregroundSyncJob = autoSyncScope.launch {
                val lastScan = _scanState.value.lastScanTimestampMs
                val now = System.currentTimeMillis()
                if (lastScan == null || now - lastScan >= RESUME_SYNC_MIN_INTERVAL_MS) {
                    runCatching { syncLibrary(isAutomatic = true) }
                }
                while (isActive) {
                    delay(AUTO_REFRESH_INTERVAL)
                    runCatching { syncLibrary(isAutomatic = true) }
                }
            }
        }

        override fun onStop(owner: LifecycleOwner) {
            foregroundSyncJob?.cancel()
            foregroundSyncJob = null
        }
    }

    fun startForegroundObservation() {
        if (!observerRegistered.compareAndSet(false, true)) return
        autoSyncScope.launch {
            ProcessLifecycleOwner.get().lifecycle.addObserver(lifecycleObserver)
        }
    }

    val tracks: Flow<List<Track>> = libraryDao.observeAllTracksWithRelations().map { rows ->
        rows.map { it.toDomainTrack() }
    }

    suspend fun getTrackById(trackId: Long): Track? = withContext(Dispatchers.IO) {
        libraryDao.getTrackById(trackId)?.toDomainTrack()
    }

    suspend fun clearListeningHistory() {
        withContext(Dispatchers.IO) {
            libraryDao.clearListeningEvents()
        }
    }

    fun clearTransientCaches() {
        _folderArtUris.value = emptyMap()
        _lyricsUris.value = emptyMap()
        _folderDocIds.value = emptyMap()
        notFoundLyricsTrackIds.clear()
    }

    val playlistCovers: Flow<Map<String, PlaylistCover>> = playlistCoverStore.coversByKey

    val artistMetadataByName: Flow<Map<String, ArtistInfo>> =
        libraryDao.observeAllArtistMetadata().map { rows ->
            rows.associate { entity ->
                normalizeArtistKey(entity.artistName) to entity.toDomainArtistInfo()
            }
        }

    fun isArtistInfoCacheValid(
        info: ArtistInfo,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val ageMs = (nowMs - info.fetchedAtMs).coerceAtLeast(0L)
        val ttlMs = when (info.status) {
            ArtistInfoStatus.FOUND -> ARTIST_FOUND_TTL_MS
            ArtistInfoStatus.NOT_FOUND -> ARTIST_NOT_FOUND_TTL_MS
            else -> return false
        }
        if (ageMs >= ttlMs) return false
        if (info.status == ArtistInfoStatus.FOUND &&
            ArtistInfoClient.isLikelyInvalidCachedBio(
                artistName = info.artistName,
                bio = info.bio,
                wikipediaUrl = info.wikipediaUrl,
            )
        ) {
            return false
        }
        return true
    }

    suspend fun fetchArtistInfo(
        artistName: String,
        forceRefresh: Boolean = false,
    ): ArtistInfo = withContext(Dispatchers.IO) {
        val cleanName = artistName.trim()
        val key = normalizeArtistKey(cleanName)
        if (key.isEmpty() || key == "unknown artist") {
            return@withContext ArtistInfo(
                artistName = cleanName,
                status = ArtistInfoStatus.NOT_FOUND,
            )
        }

        val mutex = artistFetchMutexes.getOrPut(key) { Mutex() }
        mutex.withLock {
            val existing = libraryDao.getArtistMetadata(key)
            val now = System.currentTimeMillis()
            val existingInvalidated = existing != null && !isArtistInfoCacheValid(
                info = existing.toDomainArtistInfo(),
                nowMs = now,
            )
            if (!forceRefresh && existing != null && !existingInvalidated) {
                return@withLock existing.toDomainArtistInfo()
            }

            val lookupContext = ArtistLookupContext(
                localGenres = libraryDao.getGenresForArtist(cleanName),
                localReleaseYears = libraryDao.getReleaseYearsForArtist(cleanName),
                localAlbums = libraryDao.getAlbumTitlesForArtist(cleanName),
                localTrackTitles = libraryDao.getTrackTitlesForArtist(cleanName),
            )

            when (val result = artistInfoClient.fetchArtistInfo(cleanName, lookupContext)) {
                is ArtistInfoFetchResult.Found -> {
                    val imagePath = if (result.imageUrl != null) {
                        artistImageStore.downloadAndStore(
                            normalizedArtistKey = key,
                            imageUrl = result.imageUrl,
                        ) ?: if (!forceRefresh && !existingInvalidated) {
                            artistImageStore.existingImagePath(existing?.imageFilePath)
                        } else {
                            null
                        }
                    } else if (forceRefresh || existingInvalidated) {
                        artistImageStore.deleteForKey(key)
                        null
                    } else {
                        artistImageStore.existingImagePath(existing?.imageFilePath)
                    }

                    val entity = ArtistMetadataEntity(
                        artistName = key,
                        mbid = result.mbid,
                        imageFilePath = imagePath,
                        bio = result.bio,
                        artistType = result.artistType,
                        origin = result.origin,
                        activeYears = result.activeYears,
                        genres = result.genres.joinToString("\n"),
                        wikipediaUrl = result.wikipediaUrl,
                        status = ArtistInfoStatus.FOUND.name,
                        fetchedAtMs = System.currentTimeMillis(),
                    )
                    libraryDao.upsertArtistMetadata(entity)
                    entity.toDomainArtistInfo()
                }

                is ArtistInfoFetchResult.NotFound -> {
                    artistImageStore.deleteForKey(key)
                    val entity = ArtistMetadataEntity(
                        artistName = key,
                        status = ArtistInfoStatus.NOT_FOUND.name,
                        fetchedAtMs = System.currentTimeMillis(),
                    )
                    libraryDao.upsertArtistMetadata(entity)
                    entity.toDomainArtistInfo()
                }

                is ArtistInfoFetchResult.Error -> {
                    if (existing != null &&
                        existing.status == ArtistInfoStatus.FOUND.name &&
                        !existingInvalidated
                    ) {
                        existing.toDomainArtistInfo()
                    } else {
                        ArtistInfo(
                            artistName = cleanName,
                            status = ArtistInfoStatus.ERROR,
                        )
                    }
                }
            }
        }
    }

    suspend fun clearArtistMetadataCache() {
        withContext(Dispatchers.IO) {
            artistImageStore.clearAll()
            libraryDao.clearArtistMetadata()
        }
    }

    val listeningEvents: Flow<List<ListeningEvent>> = libraryDao.observeAllListeningEvents().map { rows ->
        rows.map { entity ->
            ListeningEvent(
                id = entity.id,
                trackId = entity.trackId,
                trackTitle = entity.trackTitle,
                artistName = entity.artistName,
                albumKey = entity.albumKey,
                albumTitle = entity.albumTitle,
                playedAtMs = entity.playedAtMs,
                durationListenedMs = entity.durationListenedMs,
                completed = entity.completed,
                genres = entity.genreNames
                    .split('\n')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() },
                playlistId = entity.playlistId,
                playlistName = entity.playlistName,
            )
        }
    }

    suspend fun recordListeningEvent(
        track: Track,
        durationListenedMs: Long,
        playedAtMs: Long = System.currentTimeMillis(),
        completed: Boolean = true,
        playlistId: Long? = null,
        playlistName: String? = null,
    ) {
        if (durationListenedMs <= 0L) return
        if (!userPreferencesRepository.listeningPreferences.first().trackListeningStats) return
        val primaryArtist = track.artists.firstOrNull()?.takeIf { it.isNotBlank() }
            ?: track.artistsDisplay.substringBefore(',').trim().ifBlank { "Unknown artist" }
        val serializedGenres = track.genres
            .map { it.trim().replace('\n', ' ') }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString("\n")
        val cleanPlaylistName = playlistName?.trim()?.takeIf { it.isNotEmpty() }
        withContext(Dispatchers.IO) {
            val event = ListeningEventEntity(
                trackId = track.id,
                trackTitle = track.title,
                artistName = primaryArtist,
                albumKey = track.albumKey,
                albumTitle = track.albumTitle,
                playedAtMs = playedAtMs,
                durationListenedMs = durationListenedMs,
                completed = completed,
                genreNames = serializedGenres,
                playlistId = playlistId,
                playlistName = cleanPlaylistName,
            )
            try {
                libraryDao.insertListeningEvent(event)
            } catch (_: SQLiteConstraintException) {
                libraryDao.insertListeningEvent(
                    event.copy(
                        trackId = null,
                        playlistId = null,
                    ),
                )
            }
        }
        listeningBackupManager.scheduleAutoBackup()
    }

    val playlists: Flow<List<Playlist>> = combine(
        libraryDao.observeAllPlaylistsWithEntries(),
        tracks,
    ) { playlistRows, domainTracks ->
        val tracksById = domainTracks.associateBy { it.id }
        playlistRows.map { row ->
            val orderedEntries = row.entries
                .sortedBy { it.position }
                .map { entry ->
                    PlaylistEntry(
                        id = entry.id,
                        playlistId = entry.playlistId,
                        position = entry.position,
                        rawRelativePath = entry.rawRelativePath,
                        normalizedPath = entry.normalizedPath,
                        track = entry.trackId?.let { tracksById[it] },
                        extinfDurationSec = entry.extinfDurationSec,
                        extinfTitle = entry.extinfTitle,
                    )
                }
            val resolvedTrackIds = orderedEntries.mapNotNull { it.track?.id }
            val unresolvedCount = orderedEntries.count { it.track == null }

            Playlist(
                id = row.playlist.id,
                relativePath = row.playlist.relativePath,
                documentUri = row.playlist.documentUri,
                name = row.playlist.name,
                trackIds = resolvedTrackIds,
                entries = orderedEntries,
                trackCount = resolvedTrackIds.size,
                unresolvedCount = unresolvedCount,
                lastModified = row.playlist.lastModified,
            )
        }
    }

    suspend fun syncPlaylistsNow() {
        val conflicts = try {
            m3uSyncEngine.syncPlaylistsFromRoot()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return
        }
        val validPaths = withContext(Dispatchers.IO) {
            libraryDao.getAllPlaylistCacheKeys().mapTo(HashSet()) { it.relativePath }
        }
        runCatching { playlistCoverStore.pruneOrphanedCovers(validPaths) }
        _scanState.update { it.copy(conflictFiles = conflicts) }
    }

    suspend fun createPlaylist(
        name: String,
        initialTracks: List<Track> = emptyList(),
    ): Result<Long> = m3uSyncEngine.createPlaylist(name = name, initialTracks = initialTracks)

    suspend fun addTracksToPlaylist(
        playlistId: Long,
        tracks: List<Track>,
    ): Result<Unit> = m3uSyncEngine.addTracksToPlaylist(playlistId = playlistId, tracks = tracks)

    suspend fun removePlaylistEntry(
        playlistId: Long,
        entryId: Long,
        position: Int = -1,
    ): Result<Unit> = m3uSyncEngine.removeEntryFromPlaylist(
        playlistId = playlistId,
        entryId = entryId,
        position = position,
    )

    suspend fun movePlaylistEntry(
        playlistId: Long,
        fromPosition: Int,
        toPosition: Int,
    ): Result<Unit> = m3uSyncEngine.movePlaylistEntry(
        playlistId = playlistId,
        fromPosition = fromPosition,
        toPosition = toPosition,
    )

    suspend fun renamePlaylist(
        playlistId: Long,
        newName: String,
    ): Result<Unit> {
        val oldPath = withContext(Dispatchers.IO) {
            libraryDao.getPlaylistById(playlistId)?.relativePath
        }
        val result = m3uSyncEngine.renamePlaylist(playlistId = playlistId, newName = newName)
        if (result.isSuccess && oldPath != null) {
            val newPath = withContext(Dispatchers.IO) {
                libraryDao.getPlaylistById(playlistId)?.relativePath
            }
            if (newPath != null && newPath != oldPath) {
                playlistCoverStore.onPlaylistRenamed(
                    oldRelativePath = oldPath,
                    newRelativePath = newPath,
                )
                listeningBackupManager.scheduleAutoBackup()
            }
        }
        return result
    }

    suspend fun deletePlaylist(playlistId: Long): Result<Unit> {
        val oldPath = withContext(Dispatchers.IO) {
            libraryDao.getPlaylistById(playlistId)?.relativePath
        }
        val result = m3uSyncEngine.deletePlaylist(playlistId = playlistId)
        if (result.isSuccess && oldPath != null) {
            playlistCoverStore.onPlaylistDeleted(oldPath)
            listeningBackupManager.scheduleAutoBackup()
        }
        return result
    }

    suspend fun setPlaylistImageCover(
        playlistId: Long,
        imageUri: Uri,
    ): Result<Unit> {
        val playlist = withContext(Dispatchers.IO) {
            libraryDao.getPlaylistById(playlistId)
        } ?: return Result.failure(IllegalStateException("Playlist not found"))
        return playlistCoverStore.setImageCoverFromUri(
            playlistRelativePath = playlist.relativePath,
            sourceUri = imageUri,
        )
    }

    suspend fun setPlaylistIconCover(
        playlistId: Long,
        iconKey: String,
        colorKey: String,
    ): Result<Unit> {
        val playlist = withContext(Dispatchers.IO) {
            libraryDao.getPlaylistById(playlistId)
        } ?: return Result.failure(IllegalStateException("Playlist not found"))
        val result = playlistCoverStore.setIconCover(
            playlistRelativePath = playlist.relativePath,
            iconKey = iconKey,
            colorKey = colorKey,
        )
        if (result.isSuccess) {
            listeningBackupManager.scheduleAutoBackup()
        }
        return result
    }

    suspend fun clearPlaylistCover(playlistId: Long): Result<Unit> {
        val playlist = withContext(Dispatchers.IO) {
            libraryDao.getPlaylistById(playlistId)
        } ?: return Result.failure(IllegalStateException("Playlist not found"))
        val result = playlistCoverStore.clearCover(playlist.relativePath)
        if (result.isSuccess) {
            listeningBackupManager.scheduleAutoBackup()
        }
        return result
    }

    suspend fun dismissConflictFile(conflictFileName: String): Result<Unit> {
        val result = m3uSyncEngine.dismissConflictFile(conflictFileName)
        _scanState.update { it.copy(conflictFiles = m3uSyncEngine.conflictFiles.value) }
        return result
    }

    suspend fun keepConflictPlaylist(conflictFileName: String): Result<Unit> {
        val result = m3uSyncEngine.keepConflictPlaylist(conflictFileName)
        _scanState.update { it.copy(conflictFiles = m3uSyncEngine.conflictFiles.value) }
        return result
    }

    suspend fun loadLyricsForTrack(
        track: Track,
        forceFetchOnline: Boolean = false,
    ): LyricsLoadResult = withContext(Dispatchers.IO) {
        val key = SafPathUtils.basePathWithoutExtension(track.relativePath)
        val treeUriString = userPreferencesRepository.musicTreeUri.first()
        val treeUri = treeUriString?.takeIf { it.isNotBlank() }?.toUri()
        val lrcFileName = SafPathUtils.sidecarLrcFileName(track.relativePath)

        // 1. Local .lrc sidecar (cached from scan, or discovered on-demand before scan finishes)
        var lrcUri = _lyricsUris.value[key]
        if (lrcUri.isNullOrBlank() && treeUri != null) {
            lrcUri = runCatching {
                safLyricsWriter.findExistingSidecarUri(
                    treeUri = treeUri,
                    folderPath = track.folderPath,
                    cachedFolderDocId = _folderDocIds.value[track.folderPath],
                    lrcFileName = lrcFileName,
                )
            }.getOrNull()
            if (!lrcUri.isNullOrBlank()) {
                _lyricsUris.update { it + (key to lrcUri) }
            }
        }
        if (!lrcUri.isNullOrBlank()) {
            val sidecarText = runCatching {
                context.contentResolver.openInputStream(lrcUri.toUri())?.use { stream ->
                    stream.readBytes().toString(Charsets.UTF_8)
                }
            }.getOrNull()
            if (!sidecarText.isNullOrBlank()) {
                LrcParser.parse(sidecarText)?.let {
                    return@withContext LyricsLoadResult(parsed = it)
                }
            }
        }

        // 2. Embedded lyrics (Vorbis / ID3 tags via TagLib)
        val embeddedText = tagLibMetadataReader.readEmbeddedLyrics(track.documentUri)
        if (!embeddedText.isNullOrBlank()) {
            LrcParser.parse(embeddedText)?.let {
                return@withContext LyricsLoadResult(parsed = it)
            }
        }

        // 3. Online automatic lookup via LRCLIB + persist as .lrc sidecar
        val autoFetchEnabled = userPreferencesRepository.lyricsPreferences.first().autoFetchLyrics
        val shouldFetch = forceFetchOnline || (autoFetchEnabled && track.id !in notFoundLyricsTrackIds)
        if (!shouldFetch) {
            return@withContext LyricsLoadResult()
        }

        when (val fetchResult = lrclibClient.fetchLyrics(track)) {
            is LrclibFetchResult.Found -> {
                val parsed = LrcParser.parse(fetchResult.rawLyrics)
                if (parsed == null) {
                    notFoundLyricsTrackIds.add(track.id)
                    return@withContext LyricsLoadResult(
                        errorMessage = if (forceFetchOnline) "No usable lyrics found for this song." else null,
                    )
                }
                notFoundLyricsTrackIds.remove(track.id)

                var savedUri: String? = null
                if (treeUri != null) {
                    savedUri = runCatching {
                        safLyricsWriter.writeSidecar(
                            treeUri = treeUri,
                            folderPath = track.folderPath,
                            cachedFolderDocId = _folderDocIds.value[track.folderPath],
                            lrcFileName = lrcFileName,
                            content = fetchResult.rawLyrics,
                        )
                    }.getOrNull()
                    if (!savedUri.isNullOrBlank()) {
                        _lyricsUris.update { it + (key to savedUri) }
                    }
                }

                LyricsLoadResult(
                    parsed = parsed,
                    savedToSidecar = savedUri != null,
                )
            }

            LrclibFetchResult.NotFound -> {
                notFoundLyricsTrackIds.add(track.id)
                LyricsLoadResult(
                    errorMessage = if (forceFetchOnline) "No lyrics found on LRCLIB for this song." else null,
                )
            }

            is LrclibFetchResult.Error -> {
                LyricsLoadResult(
                    errorMessage = if (forceFetchOnline) fetchResult.message else null,
                )
            }
        }
    }

    suspend fun ensureTrackAudioProperties(track: Track) {
        if (track.bitrateKbps > 0 && track.sampleRateHz > 0) return
        withContext(Dispatchers.IO) {
            val props = tagLibMetadataReader.readAudioProperties(track.documentUri) ?: return@withContext
            val bitrate = props.bitrate.coerceAtLeast(0)
            val sampleRate = props.sampleRate.coerceAtLeast(0)
            if (bitrate > 0 || sampleRate > 0) {
                libraryDao.updateTrackAudioProperties(
                    id = track.id,
                    bitrateKbps = bitrate,
                    sampleRateHz = sampleRate,
                )
            }
        }
    }

    suspend fun loadTrackFileDetails(track: Track): TrackFileDetails = withContext(Dispatchers.IO) {
        tagLibMetadataReader.readTrackFileDetails(track)
    }

    suspend fun updateTrackMetadata(
        track: Track,
        edit: TrackMetadataEdit,
    ): Result<Track> = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            val diskModifiedAndSize = queryDocumentModifiedAndSize(track.documentUri.toUri())
            if (diskModifiedAndSize != null) {
                val (diskModified, diskSize) = diskModifiedAndSize
                val modifiedChanged = track.lastModified > 0L && diskModified > 0L && diskModified != track.lastModified
                val sizeChanged = track.fileSize > 0L && diskSize >= 0L && diskSize != track.fileSize
                if (modifiedChanged || sizeChanged) {
                    return@withContext Result.failure(
                        IOException("Audio file changed externally. Rescan the library before editing."),
                    )
                }
            }
            tagLibMetadataReader.writeTrackMetadata(track = track, edit = edit).map { payload ->
                libraryDao.applyTrackSync(
                    upserts = listOf(payload),
                    uriUpdates = emptyMap(),
                    deleteIds = emptyList(),
                )
                notFoundLyricsTrackIds.remove(track.id)
                payload.toDomainTrack()
            }
        }
    }

    private fun queryDocumentModifiedAndSize(uri: Uri): Pair<Long, Long>? {
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        return try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val mod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else -1L
                mod to size
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun syncLibrary(
        forceFullRescan: Boolean = false,
        isAutomatic: Boolean = false,
    ) {
        syncMutex.withLock {
            val treeUriString = userPreferencesRepository.musicTreeUri.first()
            if (treeUriString.isNullOrBlank()) {
                lastSyncedTreeUri = null
                clearTransientCaches()
                withContext(Dispatchers.IO) {
                    libraryDao.clearLibraryTables()
                }
                _scanState.value = LibraryScanState()
                return@withLock
            }

            if (lastSyncedTreeUri != null && lastSyncedTreeUri != treeUriString) {
                clearTransientCaches()
                withContext(Dispatchers.IO) {
                    libraryDao.clearLibraryTables()
                }
            }
            lastSyncedTreeUri = treeUriString

            _scanState.update {
                it.copy(
                    isScanning = true,
                    isAutomatic = isAutomatic,
                    scannedCount = 0,
                    totalCount = 0,
                    errorMessage = null,
                    requiresPermissionRegrant = false,
                )
            }

            try {
                val scanResult = withContext(Dispatchers.IO) {
                    safTreeScanner.scan(treeUriString.toUri())
                }

                _folderArtUris.value = scanResult.folderArtUris
                _lyricsUris.value = scanResult.lyricsUris
                _folderDocIds.value = scanResult.folderDocIds

                val deduplicatedAudioFiles = scanResult.audioFiles
                    .distinctBy { SafPathUtils.normalizeNfc(it.relativePath) }

                val existingKeys = withContext(Dispatchers.IO) {
                    libraryDao.getAllTrackCacheKeys().associateBy { SafPathUtils.normalizeNfc(it.relativePath) }
                }

                val scannedByPath = deduplicatedAudioFiles.associateBy { SafPathUtils.normalizeNfc(it.relativePath) }
                val deleteIds = existingKeys.values
                    .filter { SafPathUtils.normalizeNfc(it.relativePath) !in scannedByPath }
                    .map { it.id }

                val filesToParse = ArrayList<Pair<ScannedAudioFile, Long>>()
                val uriUpdates = HashMap<Long, String>()

                for (scanned in deduplicatedAudioFiles) {
                    val normalizedPath = SafPathUtils.normalizeNfc(scanned.relativePath)
                    val cached = existingKeys[normalizedPath]
                    val isUnchanged = !forceFullRescan &&
                        cached != null &&
                        cached.lastModified == scanned.lastModified &&
                        cached.fileSize == scanned.fileSize

                    if (isUnchanged) {
                        if (cached.documentUri != scanned.documentUri) {
                            uriUpdates[cached.id] = scanned.documentUri
                        }
                    } else {
                        filesToParse.add(scanned to (cached?.id ?: 0L))
                    }
                }

                val totalToParse = filesToParse.size
                _scanState.update {
                    it.copy(
                        totalCount = totalToParse,
                        conflictFiles = scanResult.conflictFiles,
                    )
                }

                val upserts: List<TrackUpsertPayload> = if (filesToParse.isEmpty()) {
                    emptyList()
                } else {
                    val completed = AtomicInteger(0)
                    val semaphore = Semaphore(4)
                    withContext(Dispatchers.IO) {
                        coroutineScope {
                            filesToParse.map { (scanned, existingId) ->
                                async {
                                    semaphore.withPermit {
                                        val parsed = tagLibMetadataReader.read(
                                            file = scanned,
                                            existingTrackId = existingId,
                                        )
                                        val count = completed.incrementAndGet()
                                        if (count == totalToParse || count % 10 == 0) {
                                            _scanState.update { state ->
                                                state.copy(scannedCount = count)
                                            }
                                        }
                                        parsed
                                    }
                                }
                            }.awaitAll().filterNotNull()
                        }
                    }
                }

                val tracksChanged = upserts.isNotEmpty() || uriUpdates.isNotEmpty() || deleteIds.isNotEmpty()
                if (tracksChanged) {
                    withContext(Dispatchers.IO) {
                        libraryDao.applyTrackSync(
                            upserts = upserts,
                            uriUpdates = uriUpdates,
                            deleteIds = deleteIds,
                        )
                    }
                    m3uSyncEngine.relinkAllEntries()
                }

                val syncedConflicts = m3uSyncEngine.syncPlaylistsFromRoot(
                    scannedPlaylists = scanResult.rootPlaylists,
                    conflictFiles = scanResult.conflictFiles,
                    forceReparse = forceFullRescan,
                )

                val validPlaylistPaths = scanResult.rootPlaylists.mapTo(HashSet()) { it.relativePath }
                runCatching { playlistCoverStore.pruneOrphanedCovers(validPlaylistPaths) }

                runCatching { listeningBackupManager.syncWithMusicFolder() }

                val completedAt = System.currentTimeMillis()
                userPreferencesRepository.setLastScanTimestampMs(completedAt)

                _scanState.update {
                    it.copy(
                        isScanning = false,
                        isAutomatic = false,
                        scannedCount = totalToParse,
                        totalCount = totalToParse,
                        lastScanTimestampMs = completedAt,
                        conflictFiles = syncedConflicts,
                        errorMessage = null,
                        requiresPermissionRegrant = false,
                    )
                }
            } catch (e: CancellationException) {
                _scanState.update {
                    it.copy(
                        isScanning = false,
                        isAutomatic = false,
                    )
                }
                throw e
            } catch (e: SafAccessException) {
                _scanState.update {
                    it.copy(
                        isScanning = false,
                        isAutomatic = false,
                        errorMessage = e.message ?: "Unable to access Music folder",
                        requiresPermissionRegrant = e.isPermissionRevoked,
                    )
                }
            } catch (e: Exception) {
                _scanState.update {
                    it.copy(
                        isScanning = false,
                        isAutomatic = false,
                        errorMessage = e.message ?: "Failed to scan music library",
                        requiresPermissionRegrant = false,
                    )
                }
            }
        }
    }

    private fun TrackWithRelations.toDomainTrack(): Track {
        val trackArtistNames = artists.map { it.name }.ifEmpty {
            track.artistsDisplay
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        }
        return Track(
            id = track.id,
            relativePath = track.relativePath,
            documentUri = track.documentUri,
            folderPath = track.folderPath,
            title = track.title,
            albumTitle = track.albumTitle,
            albumArtist = track.albumArtist,
            albumKey = track.albumKey,
            artistsDisplay = track.artistsDisplay,
            artists = trackArtistNames,
            genres = genres.map { it.name },
            trackNumber = track.trackNumber,
            discNumber = track.discNumber,
            releaseYear = track.releaseYear,
            durationMs = track.durationMs,
            bitrateKbps = track.bitrateKbps,
            sampleRateHz = track.sampleRateHz,
            hasEmbeddedArt = track.hasEmbeddedArt,
            lastModified = track.lastModified,
            fileSize = track.fileSize,
        )
    }

    private fun TrackUpsertPayload.toDomainTrack(): Track {
        val trackArtistNames = trackArtists.ifEmpty {
            entity.artistsDisplay
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        }
        return Track(
            id = entity.id,
            relativePath = entity.relativePath,
            documentUri = entity.documentUri,
            folderPath = entity.folderPath,
            title = entity.title,
            albumTitle = entity.albumTitle,
            albumArtist = entity.albumArtist,
            albumKey = entity.albumKey,
            artistsDisplay = entity.artistsDisplay,
            artists = trackArtistNames,
            genres = genres,
            trackNumber = entity.trackNumber,
            discNumber = entity.discNumber,
            releaseYear = entity.releaseYear,
            durationMs = entity.durationMs,
            bitrateKbps = entity.bitrateKbps,
            sampleRateHz = entity.sampleRateHz,
            hasEmbeddedArt = entity.hasEmbeddedArt,
            lastModified = entity.lastModified,
            fileSize = entity.fileSize,
        )
    }

    private fun ArtistMetadataEntity.toDomainArtistInfo(): ArtistInfo {
        val parsedStatus = runCatching { ArtistInfoStatus.valueOf(status) }
            .getOrDefault(ArtistInfoStatus.NOT_FOUND)
        return ArtistInfo(
            artistName = artistName,
            mbid = mbid,
            imageFilePath = artistImageStore.existingImagePath(imageFilePath),
            bio = bio,
            artistType = artistType,
            origin = origin,
            activeYears = activeYears,
            genres = genres
                .split('\n')
                .map { it.trim() }
                .filter { it.isNotEmpty() },
            wikipediaUrl = wikipediaUrl,
            status = parsedStatus,
            fetchedAtMs = fetchedAtMs,
        )
    }

    companion object {
        fun normalizeArtistKey(name: String): String = name.trim().lowercase(Locale.ROOT)

        private const val RESUME_SYNC_MIN_INTERVAL_MS = 30_000L
        private val AUTO_REFRESH_INTERVAL = 3.minutes
        private const val ARTIST_FOUND_TTL_MS = 30L * 24L * 60L * 60L * 1000L
        private const val ARTIST_NOT_FOUND_TTL_MS = 7L * 24L * 60L * 60L * 1000L
    }
}
