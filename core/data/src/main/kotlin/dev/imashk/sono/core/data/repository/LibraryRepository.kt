package dev.imashk.sono.core.data.repository

import androidx.core.net.toUri
import dev.imashk.sono.core.data.metadata.TagLibMetadataReader
import dev.imashk.sono.core.data.preferences.UserPreferencesRepository
import dev.imashk.sono.core.data.saf.SafTreeScanner
import dev.imashk.sono.core.data.saf.ScannedAudioFile
import dev.imashk.sono.core.database.dao.LibraryDao
import dev.imashk.sono.core.database.dao.TrackUpsertPayload
import dev.imashk.sono.core.database.dao.TrackWithRelations
import dev.imashk.sono.core.model.LibraryScanState
import dev.imashk.sono.core.model.Playlist
import dev.imashk.sono.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryRepository @Inject constructor(
    private val libraryDao: LibraryDao,
    private val safTreeScanner: SafTreeScanner,
    private val tagLibMetadataReader: TagLibMetadataReader,
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    private val syncMutex = Mutex()

    private val _scanState = MutableStateFlow(LibraryScanState())
    val scanState: StateFlow<LibraryScanState> = _scanState.asStateFlow()

    private val _folderArtUris = MutableStateFlow<Map<String, String>>(emptyMap())
    val folderArtUris: StateFlow<Map<String, String>> = _folderArtUris.asStateFlow()

    val tracks: Flow<List<Track>> = libraryDao.observeAllTracksWithRelations().map { rows ->
        rows.map { it.toDomainTrack() }
    }

    val playlists: Flow<List<Playlist>> = libraryDao.observeAllPlaylists().map { rows ->
        rows.map { entity ->
            Playlist(
                id = entity.id,
                relativePath = entity.relativePath,
                documentUri = entity.documentUri,
                name = entity.name,
                trackCount = 0,
                unresolvedCount = 0,
                lastModified = entity.lastModified,
            )
        }
    }

    suspend fun syncLibrary(forceFullRescan: Boolean = false) {
        syncMutex.withLock {
            val treeUriString = userPreferencesRepository.musicTreeUri.first()
            if (treeUriString.isNullOrBlank()) {
                _scanState.value = LibraryScanState()
                return@withLock
            }

            _scanState.update {
                it.copy(
                    isScanning = true,
                    scannedCount = 0,
                    totalCount = 0,
                    errorMessage = null,
                )
            }

            try {
                val scanResult = withContext(Dispatchers.IO) {
                    safTreeScanner.scan(treeUriString.toUri())
                }

                _folderArtUris.value = scanResult.folderArtUris

                val existingKeys = withContext(Dispatchers.IO) {
                    libraryDao.getAllTrackCacheKeys().associateBy { it.relativePath }
                }

                val scannedByPath = scanResult.audioFiles.associateBy { it.relativePath }
                val deleteIds = existingKeys.values
                    .filter { it.relativePath !in scannedByPath }
                    .map { it.id }

                val filesToParse = ArrayList<Pair<ScannedAudioFile, Long>>()
                val uriUpdates = HashMap<Long, String>()

                for (scanned in scanResult.audioFiles) {
                    val cached = existingKeys[scanned.relativePath]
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

                if (upserts.isNotEmpty() || uriUpdates.isNotEmpty() || deleteIds.isNotEmpty()) {
                    withContext(Dispatchers.IO) {
                        libraryDao.applyTrackSync(
                            upserts = upserts,
                            uriUpdates = uriUpdates,
                            deleteIds = deleteIds,
                        )
                    }
                }

                val completedAt = System.currentTimeMillis()
                userPreferencesRepository.setLastScanTimestampMs(completedAt)

                _scanState.update {
                    it.copy(
                        isScanning = false,
                        scannedCount = totalToParse,
                        totalCount = totalToParse,
                        lastScanTimestampMs = completedAt,
                        conflictFiles = scanResult.conflictFiles,
                        errorMessage = null,
                    )
                }
            } catch (e: Exception) {
                _scanState.update {
                    it.copy(
                        isScanning = false,
                        errorMessage = e.message ?: "Failed to scan music library",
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
            hasEmbeddedArt = track.hasEmbeddedArt,
            lastModified = track.lastModified,
            fileSize = track.fileSize,
        )
    }
}
