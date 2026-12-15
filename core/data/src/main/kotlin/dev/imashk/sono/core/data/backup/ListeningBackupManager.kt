package dev.imashk.sono.core.data.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.imashk.sono.core.data.playlist.PlaylistCoverCodec
import dev.imashk.sono.core.data.playlist.StoredPlaylistCover
import dev.imashk.sono.core.data.preferences.AppThemeMode
import dev.imashk.sono.core.data.preferences.SongSortOrder
import dev.imashk.sono.core.data.preferences.UserPreferencesRepository
import dev.imashk.sono.core.data.saf.SafFileWriter
import dev.imashk.sono.core.data.saf.SafPathUtils
import dev.imashk.sono.core.database.dao.LibraryDao
import dev.imashk.sono.core.database.dao.TrackBackupLookup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

data class BackupSummary(
    val eventCount: Int,
    val exportedAtMs: Long,
)

data class RestoreSummary(
    val importedEvents: Int,
    val skippedDuplicates: Int,
    val relinkedEvents: Int,
    val totalEventsAfter: Int,
    val preferencesRestored: Boolean,
)

private data class RootBackupDoc(
    val uri: Uri,
    val displayName: String,
    val lastModified: Long,
)

private data class RootBackupScan(
    val primaryDoc: RootBackupDoc? = null,
    val fallbackDoc: RootBackupDoc? = null,
    val conflictDocs: List<RootBackupDoc> = emptyList(),
)

@Singleton
class ListeningBackupManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val libraryDao: LibraryDao,
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    private val backupMutex = Mutex()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var debounceJob: Job? = null
    private val pendingAutoBackup = AtomicBoolean(false)
    private val observerRegistered = AtomicBoolean(false)

    private val lifecycleObserver = object : DefaultLifecycleObserver {
        override fun onStop(owner: LifecycleOwner) {
            if (pendingAutoBackup.compareAndSet(true, false)) {
                debounceJob?.cancel()
                debounceJob = null
                ioScope.launch {
                    val result = try {
                        syncWithMusicFolder(forceWriteIfLocalHasData = true)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        Result.failure(t)
                    }
                    if (result.isFailure) {
                        pendingAutoBackup.set(true)
                    }
                }
            }
        }
    }

    fun startLifecycleObservation() {
        if (!observerRegistered.compareAndSet(false, true)) return
        mainScope.launch {
            ProcessLifecycleOwner.get().lifecycle.addObserver(lifecycleObserver)
        }
    }

    fun scheduleAutoBackup() {
        pendingAutoBackup.set(true)
        debounceJob?.cancel()
        debounceJob = ioScope.launch {
            delay(AUTO_BACKUP_DEBOUNCE)
            try {
                syncWithMusicFolder(forceWriteIfLocalHasData = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    suspend fun syncWithMusicFolder(
        forceWriteIfLocalHasData: Boolean = false,
    ): Result<BackupSummary?> = backupMutex.withLock {
        runCatchingCancellable {
            withContext(Dispatchers.IO) {
                val backupPrefs = userPreferencesRepository.backupPreferences.first()
                if (!backupPrefs.autoBackupEnabled) {
                    pendingAutoBackup.set(false)
                    return@withContext null
                }

                val treeUriString = userPreferencesRepository.musicTreeUri.first()
                    ?.takeIf { it.isNotBlank() }
                    ?: return@withContext null
                val treeUri = treeUriString.toUri()

                val rootScan = scanRootBackupDocs(treeUri)
                val primaryDoc = rootScan.primaryDoc ?: rootScan.fallbackDoc

                val primaryPayload = primaryDoc?.let { doc ->
                    readBackupPayload(doc.uri)
                        ?: throw IOException("Unable to read or parse existing backup file ${doc.displayName}")
                }

                val extraPayloads = ArrayList<SonoBackupPayload>()
                val mergedConflictDocs = ArrayList<RootBackupDoc>()
                if (rootScan.primaryDoc != null && rootScan.fallbackDoc != null) {
                    readBackupPayload(rootScan.fallbackDoc.uri)?.let { extraPayloads.add(it) }
                }
                for (conflictDoc in rootScan.conflictDocs) {
                    val parsed = readBackupPayload(conflictDoc.uri)
                    if (parsed != null) {
                        extraPayloads.add(parsed)
                        mergedConflictDocs.add(conflictDoc)
                    }
                }

                var localEvents = libraryDao.getAllListeningEvents()
                val tracks = libraryDao.getAllTrackBackupLookups()
                val playlists = libraryDao.getAllPlaylistBackupLookups()

                val lastSyncedModified = userPreferencesRepository.lastSyncedBackupModifiedMs.first()
                val shouldImportFromDisk =
                    (primaryPayload != null && (localEvents.isEmpty() || primaryDoc.lastModified != lastSyncedModified)) ||
                        extraPayloads.isNotEmpty()

                var allDiskEvents = primaryPayload?.listeningEvents.orEmpty()
                for (extra in extraPayloads) {
                    allDiskEvents = SonoBackupCodec.mergeBackupEvents(allDiskEvents, extra.listeningEvents)
                }

                if (shouldImportFromDisk && allDiskEvents.isNotEmpty()) {
                    val plan = SonoBackupCodec.planRestore(
                        incomingEvents = allDiskEvents,
                        existingEvents = localEvents,
                        tracks = tracks,
                        playlists = playlists,
                    )
                    if (plan.eventsToInsert.isNotEmpty() || plan.trackRelinks.isNotEmpty() || plan.playlistRelinks.isNotEmpty()) {
                        libraryDao.applyListeningBackupImport(
                            newEvents = plan.eventsToInsert,
                            trackRelinks = plan.trackRelinks,
                            playlistRelinks = plan.playlistRelinks,
                        )
                        localEvents = libraryDao.getAllListeningEvents()
                    }
                }

                val currentRecentIds = userPreferencesRepository.recentTrackIds.first()
                val diskRecentPaths = primaryPayload?.recentTrackPaths.orEmpty()
                val diskRecentFingerprints = primaryPayload?.recentTrackFingerprints.orEmpty()
                if (currentRecentIds.isEmpty() && (diskRecentPaths.isNotEmpty() || diskRecentFingerprints.isNotEmpty())) {
                    val restoredRecentIds = SonoBackupCodec.resolveRecentTrackIds(
                        recentTrackPaths = diskRecentPaths,
                        tracks = tracks,
                        recentTrackFingerprints = diskRecentFingerprints,
                    )
                    if (restoredRecentIds.isNotEmpty()) {
                        userPreferencesRepository.saveRecentTrackIds(restoredRecentIds)
                    }
                }

                val tracksById = tracks.associateBy { it.id }
                val playlistsById = playlists.associateBy { it.id }
                val localBackupEvents = SonoBackupCodec.fromEntities(
                    events = localEvents,
                    tracksById = tracksById,
                    playlistsById = playlistsById,
                )
                val mergedEvents = SonoBackupCodec.mergeBackupEvents(localBackupEvents, allDiskEvents)

                if (mergedEvents.isEmpty()) {
                    pendingAutoBackup.set(false)
                    if (primaryDoc != null && primaryDoc.lastModified > 0L) {
                        userPreferencesRepository.setLastSyncedBackupModifiedMs(primaryDoc.lastModified)
                    }
                    return@withContext null
                }

                val diskCount = primaryPayload?.listeningEvents?.size ?: 0
                val needsWrite = primaryDoc == null ||
                    forceWriteIfLocalHasData ||
                    pendingAutoBackup.get() ||
                    mergedConflictDocs.isNotEmpty() ||
                    mergedEvents.size > diskCount

                if (needsWrite) {
                    val nowMs = System.currentTimeMillis()
                    val payload = buildPayload(
                        events = mergedEvents,
                        tracksById = tracksById,
                        exportedAtMs = nowMs,
                    )
                    val encoded = SonoBackupCodec.encode(payload)
                    val targetUri = primaryDoc?.uri ?: createRootBackupDocument(treeUri)
                        ?: throw IOException("Unable to create backup file in music folder")
                    writeDocumentBytes(targetUri, encoded)
                    val postModified = queryLastModified(targetUri) ?: nowMs

                    for (conflict in mergedConflictDocs) {
                        runCatching {
                            DocumentsContract.deleteDocument(context.contentResolver, conflict.uri)
                        }
                    }

                    pendingAutoBackup.set(false)
                    userPreferencesRepository.recordBackupMetadata(
                        timestampMs = nowMs,
                        eventCount = mergedEvents.size,
                        syncedDiskModifiedMs = postModified,
                    )
                    BackupSummary(
                        eventCount = mergedEvents.size,
                        exportedAtMs = nowMs,
                    )
                } else {
                    pendingAutoBackup.set(false)
                    val diskTimestamp = primaryPayload?.exportedAtMs
                        ?: primaryDoc.lastModified.takeIf { it > 0L }
                        ?: System.currentTimeMillis()
                    userPreferencesRepository.recordBackupMetadata(
                        timestampMs = diskTimestamp,
                        eventCount = mergedEvents.size,
                        syncedDiskModifiedMs = primaryDoc.lastModified,
                    )
                    BackupSummary(
                        eventCount = mergedEvents.size,
                        exportedAtMs = diskTimestamp,
                    )
                }
            }
        }
    }

    suspend fun exportBackupToUri(destinationUri: Uri): Result<BackupSummary> = backupMutex.withLock {
        runCatchingCancellable {
            withContext(Dispatchers.IO) {
                val localEvents = libraryDao.getAllListeningEvents()
                val tracksById = libraryDao.getAllTrackBackupLookups().associateBy { it.id }
                val playlistsById = libraryDao.getAllPlaylistBackupLookups().associateBy { it.id }
                val backupEvents = SonoBackupCodec.fromEntities(
                    events = localEvents,
                    tracksById = tracksById,
                    playlistsById = playlistsById,
                )
                val nowMs = System.currentTimeMillis()
                val payload = buildPayload(
                    events = backupEvents,
                    tracksById = tracksById,
                    exportedAtMs = nowMs,
                )
                writeDocumentBytes(destinationUri, SonoBackupCodec.encode(payload))
                userPreferencesRepository.recordBackupMetadata(
                    timestampMs = nowMs,
                    eventCount = backupEvents.size,
                )
                BackupSummary(
                    eventCount = backupEvents.size,
                    exportedAtMs = nowMs,
                )
            }
        }
    }

    suspend fun importBackupFromUri(
        sourceUri: Uri,
        restorePreferences: Boolean = true,
    ): Result<RestoreSummary> {
        val importResult = backupMutex.withLock {
            runCatchingCancellable {
                withContext(Dispatchers.IO) {
                    val bytes = readDocumentBytes(sourceUri)
                        ?: throw IOException("Unable to read selected backup file")
                    val payload = SonoBackupCodec.decode(bytes)

                    val existingEvents = libraryDao.getAllListeningEvents()
                    val tracks = libraryDao.getAllTrackBackupLookups()
                    val playlists = libraryDao.getAllPlaylistBackupLookups()

                    val plan = SonoBackupCodec.planRestore(
                        incomingEvents = payload.listeningEvents,
                        existingEvents = existingEvents,
                        tracks = tracks,
                        playlists = playlists,
                    )
                    if (plan.eventsToInsert.isNotEmpty() || plan.trackRelinks.isNotEmpty() || plan.playlistRelinks.isNotEmpty()) {
                        libraryDao.applyListeningBackupImport(
                            newEvents = plan.eventsToInsert,
                            trackRelinks = plan.trackRelinks,
                            playlistRelinks = plan.playlistRelinks,
                        )
                    }

                    val restoredRecentIds = SonoBackupCodec.resolveRecentTrackIds(
                        recentTrackPaths = payload.recentTrackPaths,
                        tracks = tracks,
                        recentTrackFingerprints = payload.recentTrackFingerprints,
                    )
                    if (restoredRecentIds.isNotEmpty()) {
                        userPreferencesRepository.saveRecentTrackIds(restoredRecentIds)
                    }

                    val prefsRestored = if (
                        restorePreferences &&
                        (payload.preferences != null || payload.playlistIconCovers.isNotEmpty())
                    ) {
                        payload.preferences?.let { applyUserPreferences(it) }
                        if (payload.playlistIconCovers.isNotEmpty()) {
                            restoreMissingPlaylistIconCovers(payload.playlistIconCovers)
                        }
                        true
                    } else {
                        false
                    }

                    val totalAfter = libraryDao.getListeningEventCount()
                    RestoreSummary(
                        importedEvents = plan.eventsToInsert.size,
                        skippedDuplicates = plan.skippedDuplicates,
                        relinkedEvents = plan.relinkedCount,
                        totalEventsAfter = totalAfter,
                        preferencesRestored = prefsRestored,
                    )
                }
            }
        }

        val summary = importResult.getOrNull()
        if (summary != null && summary.totalEventsAfter > 0) {
            val autoEnabled = userPreferencesRepository.backupPreferences.first().autoBackupEnabled
            if (autoEnabled) {
                runCatching { syncWithMusicFolder(forceWriteIfLocalHasData = true) }
            }
        }
        return importResult
    }

    private suspend fun buildPayload(
        events: List<BackupListeningEvent>,
        tracksById: Map<Long, TrackBackupLookup>,
        exportedAtMs: Long,
    ): SonoBackupPayload {
        val recentIds = userPreferencesRepository.recentTrackIds.first()
        val recentTracks = recentIds.mapNotNull { id -> tracksById[id] }
        val recentPaths = recentTracks.map { it.relativePath }
        val recentFingerprints = recentTracks.map { SonoBackupCodec.computeTrackFingerprint(it) }
        val themePrefs = userPreferencesRepository.themePreferences.first()
        val audioPrefs = userPreferencesRepository.audioPreferences.first()
        val lyricsPrefs = userPreferencesRepository.lyricsPreferences.first()
        val listeningPrefs = userPreferencesRepository.listeningPreferences.first()
        val sortOrder = userPreferencesRepository.songSortOrder.first()
        val iconCovers = PlaylistCoverCodec.decodeMap(
            userPreferencesRepository.playlistCoversJson.first(),
        ).mapNotNull { (key, stored) ->
            if (stored.type == StoredPlaylistCover.TYPE_ICON &&
                !stored.iconKey.isNullOrBlank() &&
                !stored.colorKey.isNullOrBlank()
            ) {
                key to BackupPlaylistIconCover(
                    iconKey = stored.iconKey,
                    colorKey = stored.colorKey,
                )
            } else {
                null
            }
        }.toMap()

        return SonoBackupPayload(
            schemaVersion = SonoBackupCodec.CURRENT_SCHEMA_VERSION,
            exportedAtMs = exportedAtMs,
            listeningEvents = events,
            recentTrackPaths = recentPaths,
            recentTrackFingerprints = recentFingerprints,
            preferences = BackupUserPreferences(
                themeMode = themePrefs.themeMode.name,
                dynamicColor = themePrefs.dynamicColor,
                albumDynamicColor = themePrefs.albumDynamicColor,
                amoledBlack = themePrefs.amoledBlack,
                bitPerfectUsbAudio = audioPrefs.bitPerfectUsbAudio,
                audioOffloadEnabled = audioPrefs.audioOffloadEnabled,
                autoFetchLyrics = lyricsPrefs.autoFetchLyrics,
                trackListeningStats = listeningPrefs.trackListeningStats,
                autoMixesEnabled = listeningPrefs.autoMixesEnabled,
                songSortOrder = sortOrder.name,
            ),
            playlistIconCovers = iconCovers,
        )
    }

    private suspend fun restoreMissingPlaylistIconCovers(
        incoming: Map<String, BackupPlaylistIconCover>,
    ) {
        userPreferencesRepository.updatePlaylistCoversJson { raw ->
            val current = LinkedHashMap(PlaylistCoverCodec.decodeMap(raw))
            for ((rawKey, cover) in incoming) {
                val normKey = PlaylistCoverCodec.normalizeKey(rawKey)
                val iconKey = cover.iconKey.trim()
                val colorKey = cover.colorKey.trim()
                if (normKey.isNotBlank() &&
                    iconKey.isNotBlank() &&
                    colorKey.isNotBlank() &&
                    !current.containsKey(normKey)
                ) {
                    current[normKey] = StoredPlaylistCover(
                        type = StoredPlaylistCover.TYPE_ICON,
                        iconKey = iconKey,
                        colorKey = colorKey,
                    )
                }
            }
            PlaylistCoverCodec.encodeMap(current)
        }
    }

    private suspend fun applyUserPreferences(prefs: BackupUserPreferences) {
        userPreferencesRepository.applyBackupPreferences(
            themeMode = prefs.themeMode?.let { raw -> AppThemeMode.entries.find { it.name == raw } },
            dynamicColor = prefs.dynamicColor,
            albumDynamicColor = prefs.albumDynamicColor,
            amoledBlack = prefs.amoledBlack,
            bitPerfectUsbAudio = prefs.bitPerfectUsbAudio,
            audioOffloadEnabled = prefs.audioOffloadEnabled,
            autoFetchLyrics = prefs.autoFetchLyrics,
            trackListeningStats = prefs.trackListeningStats,
            autoMixesEnabled = prefs.autoMixesEnabled,
            songSortOrder = prefs.songSortOrder?.let { raw -> SongSortOrder.entries.find { it.name == raw } },
        )
    }

    private fun scanRootBackupDocs(treeUri: Uri): RootBackupScan {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )

        var primaryDoc: RootBackupDoc? = null
        var fallbackDoc: RootBackupDoc? = null
        val conflictDocs = ArrayList<RootBackupDoc>()

        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val modifiedIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            if (idIdx < 0 || nameIdx < 0 || mimeIdx < 0) return@use

            while (cursor.moveToNext()) {
                val mime = cursor.getString(mimeIdx) ?: ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                val docId = cursor.getString(idIdx) ?: continue
                val rawName = cursor.getString(nameIdx) ?: continue
                val normalized = SafPathUtils.normalizeNfc(rawName)
                val lower = normalized.lowercase(Locale.ROOT)
                val lastModified = if (modifiedIdx >= 0 && !cursor.isNull(modifiedIdx)) {
                    cursor.getLong(modifiedIdx)
                } else {
                    0L
                }
                val doc = RootBackupDoc(
                    uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId),
                    displayName = normalized,
                    lastModified = lastModified,
                )

                when {
                    lower == BACKUP_FILE_NAME -> primaryDoc = doc
                    lower == FALLBACK_BACKUP_FILE_NAME -> fallbackDoc = doc
                    isBackupConflictFile(lower) -> conflictDocs.add(doc)
                }
            }
        }

        return RootBackupScan(
            primaryDoc = primaryDoc,
            fallbackDoc = fallbackDoc,
            conflictDocs = conflictDocs,
        )
    }

    private fun isBackupConflictFile(lowerName: String): Boolean =
        (lowerName.startsWith(".sono-backup.sync-conflict-") ||
            lowerName.startsWith("sono-backup.sync-conflict-")) &&
            lowerName.endsWith(".json")

    private fun createRootBackupDocument(treeUri: Uri): Uri? {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        val resolver = context.contentResolver
        return DocumentsContract.createDocument(
            resolver,
            rootDocUri,
            "application/octet-stream",
            BACKUP_FILE_NAME,
        ) ?: DocumentsContract.createDocument(
            resolver,
            rootDocUri,
            "application/octet-stream",
            FALLBACK_BACKUP_FILE_NAME,
        )
    }

    private fun readBackupPayload(uri: Uri): SonoBackupPayload? = runCatching {
        val bytes = readDocumentBytes(uri) ?: return@runCatching null
        SonoBackupCodec.decode(bytes)
    }.getOrNull()

    private fun readDocumentBytes(uri: Uri): ByteArray? = try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            val out = ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_BACKUP_BYTES) {
                    throw IOException("Backup file exceeds maximum allowed size")
                }
                out.write(buffer, 0, read)
            }
            out.toByteArray()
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

    private fun queryLastModified(uri: Uri): Long? {
        val projection = arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
        return try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val BACKUP_FILE_NAME = ".sono-backup.json"
        const val FALLBACK_BACKUP_FILE_NAME = "sono-backup.json"
        const val MAX_BACKUP_BYTES = 20 * 1024 * 1024
        val AUTO_BACKUP_DEBOUNCE = 8.seconds
    }
}
