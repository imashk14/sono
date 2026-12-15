package dev.imashk.sono.core.data.playlist

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.imashk.sono.core.data.preferences.UserPreferencesRepository
import dev.imashk.sono.core.data.saf.SafFileWriter
import dev.imashk.sono.core.data.saf.SafPathUtils
import dev.imashk.sono.core.data.saf.SafTreeScanner
import dev.imashk.sono.core.data.saf.ScannedPlaylistFile
import dev.imashk.sono.core.database.dao.LibraryDao
import dev.imashk.sono.core.database.dao.PlaylistMetadataUpdate
import dev.imashk.sono.core.database.dao.PlaylistUpsertPayload
import dev.imashk.sono.core.database.entity.PlaylistEntity
import dev.imashk.sono.core.database.entity.PlaylistEntryEntity
import dev.imashk.sono.core.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

private data class DocumentMeta(
    val displayName: String?,
    val lastModified: Long,
    val fileSize: Long,
)

@Singleton
class M3uSyncEngine @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val libraryDao: LibraryDao,
    private val safTreeScanner: SafTreeScanner,
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    private val syncMutex = Mutex()
    private val observerRegistered = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var foregroundSyncJob: Job? = null

    private val _conflictFiles = MutableStateFlow<List<String>>(emptyList())
    val conflictFiles: StateFlow<List<String>> = _conflictFiles.asStateFlow()

    private val lifecycleObserver = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) {
            foregroundSyncJob?.cancel()
            foregroundSyncJob = scope.launch {
                while (isActive) {
                    try {
                        syncPlaylistsFromRoot()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    }
                    delay(10.seconds)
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
        scope.launch {
            ProcessLifecycleOwner.get().lifecycle.addObserver(lifecycleObserver)
        }
    }

    suspend fun syncPlaylistsFromRoot(
        scannedPlaylists: List<ScannedPlaylistFile>? = null,
        conflictFiles: List<String>? = null,
        forceReparse: Boolean = false,
    ): List<String> = syncMutex.withLock {
        val (playlistsOnDisk, conflicts) = if (scannedPlaylists != null && conflictFiles != null) {
            scannedPlaylists to conflictFiles
        } else {
            val treeUriString = userPreferencesRepository.musicTreeUri.first()
            if (treeUriString.isNullOrBlank()) {
                _conflictFiles.value = emptyList()
                return@withLock emptyList()
            }
            val rootResult = withContext(Dispatchers.IO) {
                safTreeScanner.scanRootPlaylists(treeUriString.toUri())
            }
            rootResult.rootPlaylists to rootResult.conflictFiles
        }

        _conflictFiles.value = conflicts

        val dedupedPlaylists = playlistsOnDisk.distinctBy { SafPathUtils.normalizeNfc(it.relativePath) }

        val (existingKeys, trackLookups) = withContext(Dispatchers.IO) {
            libraryDao.getAllPlaylistCacheKeys().associateBy { SafPathUtils.normalizeNfc(it.relativePath) } to
                libraryDao.getAllTrackPathLookups()
        }
        val trackIndex = TrackPathIndex(trackLookups)

        val scannedByPath = dedupedPlaylists.associateBy { SafPathUtils.normalizeNfc(it.relativePath) }
        val deleteIds = existingKeys.values
            .filter { SafPathUtils.normalizeNfc(it.relativePath) !in scannedByPath }
            .map { it.id }

        val upserts = ArrayList<PlaylistUpsertPayload>()
        val metadataUpdates = ArrayList<PlaylistMetadataUpdate>()
        val seenDisplayNames = HashSet<String>(dedupedPlaylists.size)
        val nowMs = System.currentTimeMillis()

        for (scanned in dedupedPlaylists) {
            val normalizedRelPath = SafPathUtils.normalizeNfc(scanned.relativePath)
            val cached = existingKeys[normalizedRelPath]
            val basePlaylistName = M3uCodec.playlistNameFromFileName(scanned.displayName)
            val playlistName = if (seenDisplayNames.add(basePlaylistName.lowercase(Locale.ROOT))) {
                basePlaylistName
            } else {
                val ext = scanned.displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (ext.isNotEmpty()) "$basePlaylistName ($ext)" else basePlaylistName
            }
            val isUnchanged = !forceReparse &&
                cached != null &&
                cached.lastModified == scanned.lastModified &&
                cached.fileSize == scanned.fileSize

            if (isUnchanged) {
                if (cached.documentUri != scanned.documentUri || cached.name != playlistName) {
                    metadataUpdates.add(
                        PlaylistMetadataUpdate(
                            id = cached.id,
                            documentUri = scanned.documentUri,
                            name = playlistName,
                            lastModified = scanned.lastModified,
                            fileSize = scanned.fileSize,
                        ),
                    )
                }
                continue
            }

            // If Syncthing just created a 0-byte placeholder, wait until the next poll
            if (scanned.fileSize == 0L && (nowMs - scanned.lastModified) in 0L..3_000L) {
                continue
            }

            val bytes = withContext(Dispatchers.IO) {
                readDocumentBytes(scanned.documentUri.toUri())
            } ?: continue

            val parsed = M3uCodec.parse(bytes)

            if (cached != null && !forceReparse && cached.contentHash == parsed.contentHash) {
                metadataUpdates.add(
                    PlaylistMetadataUpdate(
                        id = cached.id,
                        documentUri = scanned.documentUri,
                        name = playlistName,
                        lastModified = scanned.lastModified,
                        fileSize = scanned.fileSize,
                    ),
                )
                continue
            }

            val playlistEntity = PlaylistEntity(
                id = cached?.id ?: 0L,
                relativePath = normalizedRelPath,
                documentUri = scanned.documentUri,
                name = playlistName,
                lastModified = scanned.lastModified,
                fileSize = scanned.fileSize,
                contentHash = parsed.contentHash,
            )

            val entryEntities = parsed.entries.map { entry ->
                PlaylistEntryEntity(
                    playlistId = cached?.id ?: 0L,
                    position = entry.position,
                    rawRelativePath = entry.rawRelativePath,
                    normalizedPath = entry.normalizedPath,
                    trackId = trackIndex.resolve(entry.normalizedPath),
                    extinfDurationSec = entry.extinfDurationSec,
                    extinfTitle = entry.extinfTitle,
                )
            }

            upserts.add(PlaylistUpsertPayload(entity = playlistEntity, entries = entryEntities))
        }

        if (upserts.isNotEmpty() || metadataUpdates.isNotEmpty() || deleteIds.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                libraryDao.applyPlaylistSync(
                    upserts = upserts,
                    metadataUpdates = metadataUpdates,
                    deleteIds = deleteIds,
                )
            }
        }

        conflicts
    }

    suspend fun relinkAllEntries() {
        syncMutex.withLock {
            withContext(Dispatchers.IO) {
                val trackIndex = TrackPathIndex(libraryDao.getAllTrackPathLookups())
                val entries = libraryDao.getAllPlaylistEntries()
                val relinks = HashMap<Long, Long?>()
                for (entry in entries) {
                    val resolvedId = trackIndex.resolve(entry.normalizedPath)
                    if (resolvedId != entry.trackId) {
                        relinks[entry.id] = resolvedId
                    }
                }
                if (relinks.isNotEmpty()) {
                    libraryDao.applyEntryTrackRelinks(relinks)
                }
            }
        }
    }

    suspend fun createPlaylist(
        name: String,
        initialTracks: List<Track> = emptyList(),
    ): Result<Long> = syncMutex.withLock {
        runCatchingCancellable {
            val treeUriString = userPreferencesRepository.musicTreeUri.first()
                ?.takeIf { it.isNotBlank() }
                ?: error("No music folder selected")
            val treeUri = treeUriString.toUri()
            val fileName = M3uCodec.sanitizePlaylistFileName(name)

            val existing = withContext(Dispatchers.IO) {
                safTreeScanner.scanRootPlaylists(treeUri).rootPlaylists
            }
            val targetDisplayName = M3uCodec.playlistNameFromFileName(fileName)
            if (existing.any {
                    it.relativePath.equals(fileName, ignoreCase = true) ||
                        M3uCodec.playlistNameFromFileName(it.relativePath).equals(targetDisplayName, ignoreCase = true)
                }
            ) {
                error("Playlist \"$targetDisplayName\" already exists")
            }

            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)

            val createdUri = withContext(Dispatchers.IO) {
                val resolver = context.contentResolver
                DocumentsContract.createDocument(resolver, rootDocUri, "audio/x-mpegurl", fileName)
                    ?: DocumentsContract.createDocument(resolver, rootDocUri, "application/octet-stream", fileName)
            } ?: error("Unable to create \"$fileName\" in Music folder")

            val writeEntries = initialTracks.map { M3uCodec.writeEntryForTrack(it) }
            val bytes = M3uCodec.encode(writeEntries)

            withContext(Dispatchers.IO) {
                writeDocumentBytes(createdUri, bytes)
            }

            val meta = withContext(Dispatchers.IO) {
                queryDocumentMeta(createdUri)
            }
            val actualRelativePath = SafPathUtils.normalizeNfc(meta?.displayName ?: fileName)
            val playlistName = M3uCodec.playlistNameFromFileName(actualRelativePath)
            val hash = M3uCodec.sha256Hex(bytes)

            val playlistEntity = PlaylistEntity(
                relativePath = actualRelativePath,
                documentUri = createdUri.toString(),
                name = playlistName,
                lastModified = meta?.lastModified ?: System.currentTimeMillis(),
                fileSize = meta?.fileSize?.takeIf { it >= 0L } ?: bytes.size.toLong(),
                contentHash = hash,
            )

            val trackIndex = withContext(Dispatchers.IO) {
                TrackPathIndex(libraryDao.getAllTrackPathLookups())
            }
            val entryEntities = initialTracks.mapIndexed { index, track ->
                val writeEntry = writeEntries[index]
                val normalizedPath = SafPathUtils.normalizeNfc(track.relativePath)
                PlaylistEntryEntity(
                    playlistId = 0L,
                    position = index,
                    rawRelativePath = writeEntry.rawRelativePath,
                    normalizedPath = normalizedPath,
                    trackId = trackIndex.resolve(normalizedPath) ?: track.id,
                    extinfDurationSec = writeEntry.extinfDurationSec,
                    extinfTitle = writeEntry.extinfTitle,
                )
            }

            withContext(Dispatchers.IO) {
                libraryDao.replacePlaylistState(playlistEntity, entryEntities)
            }
        }
    }

    suspend fun addTracksToPlaylist(
        playlistId: Long,
        tracks: List<Track>,
    ): Result<Unit> = mutatePlaylist(playlistId) { currentEntries, _, trackIndex ->
        if (tracks.isEmpty()) return@mutatePlaylist currentEntries
        val existingTrackIds = currentEntries.mapNotNull { it.trackId }.toHashSet()
        val existingPaths = currentEntries.map { it.normalizedPath }.toHashSet()

        val additions = tracks.mapNotNull { track ->
            val normalized = SafPathUtils.normalizeNfc(track.relativePath)
            if (track.id in existingTrackIds || normalized in existingPaths) {
                null
            } else {
                val writeEntry = M3uCodec.writeEntryForTrack(track)
                existingTrackIds.add(track.id)
                existingPaths.add(normalized)
                PlaylistEntryEntity(
                    playlistId = playlistId,
                    position = currentEntries.size,
                    rawRelativePath = writeEntry.rawRelativePath,
                    normalizedPath = normalized,
                    trackId = trackIndex.resolve(normalized) ?: track.id,
                    extinfDurationSec = writeEntry.extinfDurationSec,
                    extinfTitle = writeEntry.extinfTitle,
                )
            }
        }
        currentEntries + additions
    }

    suspend fun removeEntryFromPlaylist(
        playlistId: Long,
        entryId: Long,
        position: Int = -1,
    ): Result<Unit> = mutatePlaylist(playlistId) { currentEntries, cachedEntries, _ ->
        val filteredById = currentEntries.filterNot { it.id == entryId }
        if (filteredById.size != currentEntries.size) {
            filteredById
        } else {
            val targetNormalizedPath = cachedEntries.find { it.id == entryId }?.normalizedPath
                ?: cachedEntries.getOrNull(position)?.normalizedPath
            if (targetNormalizedPath != null) {
                if (position in currentEntries.indices &&
                    currentEntries[position].normalizedPath == targetNormalizedPath
                ) {
                    currentEntries.toMutableList().apply { removeAt(position) }
                } else {
                    val matchIndex = currentEntries.indexOfFirst { it.normalizedPath == targetNormalizedPath }
                    if (matchIndex >= 0) {
                        currentEntries.toMutableList().apply { removeAt(matchIndex) }
                    } else {
                        currentEntries
                    }
                }
            } else {
                currentEntries
            }
        }
    }

    suspend fun movePlaylistEntry(
        playlistId: Long,
        fromPosition: Int,
        toPosition: Int,
    ): Result<Unit> = mutatePlaylist(playlistId) { currentEntries, _, _ ->
        if (fromPosition !in currentEntries.indices ||
            toPosition !in currentEntries.indices ||
            fromPosition == toPosition
        ) {
            currentEntries
        } else {
            val mutable = currentEntries.toMutableList()
            val item = mutable.removeAt(fromPosition)
            mutable.add(toPosition, item)
            mutable
        }
    }

    suspend fun renamePlaylist(
        playlistId: Long,
        newName: String,
    ): Result<Unit> = syncMutex.withLock {
        runCatchingCancellable {
            val existing = withContext(Dispatchers.IO) {
                libraryDao.getPlaylistById(playlistId)
            } ?: error("Playlist not found")

            val targetFileName = M3uCodec.sanitizePlaylistFileName(newName)
            if (targetFileName == existing.relativePath) return@runCatchingCancellable

            val treeUriString = userPreferencesRepository.musicTreeUri.first()
            if (!treeUriString.isNullOrBlank()) {
                val rootPlaylists = withContext(Dispatchers.IO) {
                    safTreeScanner.scanRootPlaylists(treeUriString.toUri()).rootPlaylists
                }
                val conflict = rootPlaylists.any {
                    it.documentUri != existing.documentUri &&
                        (it.relativePath.equals(targetFileName, ignoreCase = true) ||
                            M3uCodec.playlistNameFromFileName(it.relativePath)
                                .equals(M3uCodec.playlistNameFromFileName(targetFileName), ignoreCase = true))
                }
                if (conflict) {
                    error("Playlist \"$targetFileName\" already exists")
                }
            }

            val renamedUri = withContext(Dispatchers.IO) {
                DocumentsContract.renameDocument(
                    context.contentResolver,
                    existing.documentUri.toUri(),
                    targetFileName,
                )
            } ?: error("Unable to rename playlist")

            val meta = withContext(Dispatchers.IO) {
                queryDocumentMeta(renamedUri)
            }
            val actualRelativePath = SafPathUtils.normalizeNfc(meta?.displayName ?: targetFileName)
            val updated = existing.copy(
                relativePath = actualRelativePath,
                documentUri = renamedUri.toString(),
                name = M3uCodec.playlistNameFromFileName(actualRelativePath),
                lastModified = meta?.lastModified ?: existing.lastModified,
                fileSize = meta?.fileSize?.takeIf { it >= 0L } ?: existing.fileSize,
            )
            withContext(Dispatchers.IO) {
                libraryDao.updatePlaylist(updated)
            }
        }
    }

    suspend fun deletePlaylist(playlistId: Long): Result<Unit> = syncMutex.withLock {
        runCatchingCancellable {
            val existing = withContext(Dispatchers.IO) {
                libraryDao.getPlaylistById(playlistId)
            } ?: return@runCatchingCancellable

            withContext(Dispatchers.IO) {
                val deleted = DocumentsContract.deleteDocument(
                    context.contentResolver,
                    existing.documentUri.toUri(),
                )
                if (!deleted) {
                    error("Unable to delete playlist file")
                }
                libraryDao.deletePlaylistById(playlistId)
            }
        }
    }

    suspend fun dismissConflictFile(conflictFileName: String): Result<Unit> {
        val result = syncMutex.withLock {
            runCatchingCancellable {
                val treeUriString = userPreferencesRepository.musicTreeUri.first()
                    ?.takeIf { it.isNotBlank() }
                    ?: error("No music folder selected")
                val rootScan = withContext(Dispatchers.IO) {
                    safTreeScanner.scanRootPlaylists(treeUriString.toUri())
                }
                val conflictDoc = rootScan.conflictDocuments.find {
                    it.relativePath == conflictFileName || it.displayName == conflictFileName
                } ?: error("Conflict file \"$conflictFileName\" not found")

                val deleted = withContext(Dispatchers.IO) {
                    DocumentsContract.deleteDocument(
                        context.contentResolver,
                        conflictDoc.documentUri.toUri(),
                    )
                }
                if (!deleted) {
                    error("Unable to delete conflict file \"$conflictFileName\"")
                }
                Unit
            }
        }
        if (result.isSuccess) {
            runCatching { syncPlaylistsFromRoot() }
        }
        return result
    }

    suspend fun keepConflictPlaylist(conflictFileName: String): Result<Unit> {
        val result = syncMutex.withLock {
            runCatchingCancellable {
                val treeUriString = userPreferencesRepository.musicTreeUri.first()
                    ?.takeIf { it.isNotBlank() }
                    ?: error("No music folder selected")
                val treeUri = treeUriString.toUri()
                val rootScan = withContext(Dispatchers.IO) {
                    safTreeScanner.scanRootPlaylists(treeUri)
                }
                val conflictDoc = rootScan.conflictDocuments.find {
                    it.relativePath == conflictFileName || it.displayName == conflictFileName
                } ?: error("Conflict file \"$conflictFileName\" not found")

                val conflictBytes = withContext(Dispatchers.IO) {
                    readDocumentBytes(conflictDoc.documentUri.toUri())
                } ?: error("Unable to read conflict playlist")

                val baseFileName = SafPathUtils.basePlaylistNameFromConflict(conflictFileName)
                val existingTarget = rootScan.rootPlaylists.find {
                    it.relativePath.equals(baseFileName, ignoreCase = true)
                }
                val targetUri = if (existingTarget != null) {
                    existingTarget.documentUri.toUri()
                } else {
                    val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
                    val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
                    withContext(Dispatchers.IO) {
                        val resolver = context.contentResolver
                        DocumentsContract.createDocument(resolver, rootDocUri, "audio/x-mpegurl", baseFileName)
                            ?: DocumentsContract.createDocument(
                                resolver,
                                rootDocUri,
                                "application/octet-stream",
                                baseFileName,
                            )
                    } ?: error("Unable to create \"$baseFileName\"")
                }

                withContext(Dispatchers.IO) {
                    writeDocumentBytes(targetUri, conflictBytes)
                    val deleted = DocumentsContract.deleteDocument(
                        context.contentResolver,
                        conflictDoc.documentUri.toUri(),
                    )
                    if (!deleted) {
                        error("Unable to delete conflict file \"$conflictFileName\"")
                    }
                }
                Unit
            }
        }
        if (result.isSuccess) {
            runCatching { syncPlaylistsFromRoot(forceReparse = true) }
        }
        return result
    }

    private suspend fun mutatePlaylist(
        playlistId: Long,
        transform: (List<PlaylistEntryEntity>, List<PlaylistEntryEntity>, TrackPathIndex) -> List<PlaylistEntryEntity>,
    ): Result<Unit> = syncMutex.withLock {
        runCatchingCancellable {
            val existing = withContext(Dispatchers.IO) {
                libraryDao.getPlaylistById(playlistId)
            } ?: error("Playlist not found")
            val docUri = existing.documentUri.toUri()

            val (diskMeta, trackLookups, cachedEntries) = withContext(Dispatchers.IO) {
                Triple(
                    queryDocumentMeta(docUri),
                    libraryDao.getAllTrackPathLookups(),
                    libraryDao.getPlaylistEntries(playlistId),
                )
            }
            val trackIndex = TrackPathIndex(trackLookups)

            // Optimistic concurrency check: if file changed externally on disk, parse disk state first
            val baseEntries = if (
                diskMeta != null &&
                (diskMeta.lastModified != existing.lastModified || diskMeta.fileSize != existing.fileSize)
            ) {
                val diskBytes = withContext(Dispatchers.IO) { readDocumentBytes(docUri) }
                if (diskBytes != null) {
                    val parsed = M3uCodec.parse(diskBytes)
                    if (parsed.contentHash != existing.contentHash) {
                        parsed.entries.map { entry ->
                            PlaylistEntryEntity(
                                playlistId = playlistId,
                                position = entry.position,
                                rawRelativePath = entry.rawRelativePath,
                                normalizedPath = entry.normalizedPath,
                                trackId = trackIndex.resolve(entry.normalizedPath),
                                extinfDurationSec = entry.extinfDurationSec,
                                extinfTitle = entry.extinfTitle,
                            )
                        }
                    } else {
                        cachedEntries
                    }
                } else {
                    cachedEntries
                }
            } else {
                cachedEntries
            }

            val updatedEntries = transform(baseEntries, cachedEntries, trackIndex)
                .mapIndexed { index, entry -> entry.copy(position = index) }

            val writeEntries = updatedEntries.map { entry ->
                M3uWriteEntry(
                    rawRelativePath = entry.rawRelativePath,
                    extinfDurationSec = entry.extinfDurationSec,
                    extinfTitle = entry.extinfTitle,
                )
            }
            val bytes = M3uCodec.encode(writeEntries)
            val hash = M3uCodec.sha256Hex(bytes)

            withContext(Dispatchers.IO) {
                writeDocumentBytes(docUri, bytes)
            }

            val postMeta = withContext(Dispatchers.IO) { queryDocumentMeta(docUri) }
            val updatedPlaylist = existing.copy(
                lastModified = postMeta?.lastModified ?: System.currentTimeMillis(),
                fileSize = postMeta?.fileSize?.takeIf { it >= 0L } ?: bytes.size.toLong(),
                contentHash = hash,
            )

            withContext(Dispatchers.IO) {
                libraryDao.replacePlaylistState(updatedPlaylist, updatedEntries)
            }
            Unit
        }
    }

    private fun readDocumentBytes(uri: Uri): ByteArray? = try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            stream.readBytes()
        }
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    private fun writeDocumentBytes(uri: Uri, bytes: ByteArray) {
        SafFileWriter.writeBytesTruncating(context.contentResolver, uri, bytes)
    }

    private inline fun <T> runCatchingCancellable(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (t: Throwable) {
        Result.failure(t)
    }

    private fun queryDocumentMeta(uri: Uri): DocumentMeta? {
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        return try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val modifiedIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                DocumentMeta(
                    displayName = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) cursor.getString(nameIdx) else null,
                    lastModified = if (modifiedIdx >= 0 && !cursor.isNull(modifiedIdx)) cursor.getLong(modifiedIdx) else 0L,
                    fileSize = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else -1L,
                )
            }
        } catch (_: Exception) {
            null
        }
    }
}
