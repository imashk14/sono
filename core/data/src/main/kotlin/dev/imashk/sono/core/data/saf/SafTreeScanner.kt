package dev.imashk.sono.core.data.saf

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.text.Normalizer
import java.util.ArrayDeque
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

class SafAccessException(
    message: String,
    val isPermissionRevoked: Boolean,
    cause: Throwable? = null,
) : IOException(message, cause)

data class ScannedAudioFile(
    val relativePath: String,
    val folderPath: String,
    val documentUri: String,
    val displayName: String,
    val lastModified: Long,
    val fileSize: Long,
)

data class ScannedPlaylistFile(
    val relativePath: String,
    val documentUri: String,
    val displayName: String,
    val lastModified: Long,
    val fileSize: Long,
)

data class RootPlaylistScanResult(
    val rootPlaylists: List<ScannedPlaylistFile>,
    val conflictFiles: List<String>,
    val conflictDocuments: List<ScannedPlaylistFile> = emptyList(),
)

data class SafScanResult(
    val audioFiles: List<ScannedAudioFile>,
    val rootPlaylists: List<ScannedPlaylistFile>,
    val folderArtUris: Map<String, String>,
    val conflictFiles: List<String>,
    val lyricsUris: Map<String, String> = emptyMap(),
    val folderDocIds: Map<String, String> = emptyMap(),
)

@Singleton
class SafTreeScanner @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private fun ensureTreePermission(treeUri: Uri) {
        val hasPersistedPermission = try {
            context.contentResolver.persistedUriPermissions.any { perm ->
                perm.uri == treeUri && perm.isReadPermission
            }
        } catch (e: SecurityException) {
            throw SafAccessException(
                message = "Music folder permission was revoked. Please re-select your Music folder.",
                isPermissionRevoked = true,
                cause = e,
            )
        }
        if (!hasPersistedPermission) {
            throw SafAccessException(
                message = "Music folder permission was revoked. Please re-select your Music folder.",
                isPermissionRevoked = true,
            )
        }
    }

    suspend fun scanRootPlaylists(treeUri: Uri): RootPlaylistScanResult {
        ensureTreePermission(treeUri)
        currentCoroutineContext().ensureActive()

        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootPlaylists = ArrayList<ScannedPlaylistFile>()
        val conflictFiles = ArrayList<String>()
        val conflictDocuments = ArrayList<ScannedPlaylistFile>()

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
        )

        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
        val cursor = try {
            context.contentResolver.query(childrenUri, projection, null, null, null)
        } catch (e: SecurityException) {
            throw SafAccessException(
                message = "Music folder permission was revoked. Please re-select your Music folder.",
                isPermissionRevoked = true,
                cause = e,
            )
        } ?: throw SafAccessException(
            message = "Unable to query Music folder.",
            isPermissionRevoked = false,
        )

        cursor.use { c ->
            val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val modifiedIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            val sizeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

            if (idIdx < 0 || nameIdx < 0 || mimeIdx < 0) return@use

            while (c.moveToNext()) {
                currentCoroutineContext().ensureActive()
                val docId = c.getString(idIdx) ?: continue
                val rawName = c.getString(nameIdx) ?: continue
                val mimeType = c.getString(mimeIdx) ?: ""

                if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR ||
                    SafPathUtils.isIgnoredSyncthingOrHidden(rawName)
                ) {
                    continue
                }

                val normalizedName = SafPathUtils.normalizeNfc(rawName)
                val lastModified = if (modifiedIdx >= 0 && !c.isNull(modifiedIdx)) {
                    c.getLong(modifiedIdx)
                } else {
                    0L
                }
                val fileSize = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) {
                    c.getLong(sizeIdx)
                } else {
                    0L
                }
                val documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId).toString()

                when {
                    SafPathUtils.isSyncConflictPlaylist(normalizedName) -> {
                        conflictFiles.add(normalizedName)
                        conflictDocuments.add(
                            ScannedPlaylistFile(
                                relativePath = normalizedName,
                                documentUri = documentUri,
                                displayName = normalizedName,
                                lastModified = lastModified,
                                fileSize = fileSize,
                            ),
                        )
                    }

                    SafPathUtils.isPlaylistFile(normalizedName) -> {
                        rootPlaylists.add(
                            ScannedPlaylistFile(
                                relativePath = normalizedName,
                                documentUri = documentUri,
                                displayName = normalizedName,
                                lastModified = lastModified,
                                fileSize = fileSize,
                            ),
                        )
                    }
                }
            }
        }

        return RootPlaylistScanResult(
            rootPlaylists = rootPlaylists,
            conflictFiles = conflictFiles,
            conflictDocuments = conflictDocuments,
        )
    }

    suspend fun scan(treeUri: Uri): SafScanResult {
        ensureTreePermission(treeUri)
        currentCoroutineContext().ensureActive()

        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val audioFiles = ArrayList<ScannedAudioFile>(512)
        val rootPlaylists = ArrayList<ScannedPlaylistFile>()
        val folderArtUris = HashMap<String, String>()
        val conflictFiles = ArrayList<String>()
        val lyricsUris = HashMap<String, String>()
        val folderDocIds = HashMap<String, String>()
        folderDocIds[""] = rootDocId

        val visitedDocIds = HashSet<String>()
        visitedDocIds.add(rootDocId)

        val queue = ArrayDeque<Pair<String, String>>()
        queue.add(rootDocId to "")

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
        )

        val resolver = context.contentResolver

        while (queue.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val (parentDocId, parentRelPath) = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)

            val cursor = try {
                resolver.query(childrenUri, projection, null, null, null)
            } catch (e: SecurityException) {
                throw SafAccessException(
                    message = "Music folder permission was revoked. Please re-select your Music folder.",
                    isPermissionRevoked = true,
                    cause = e,
                )
            } ?: throw SafAccessException(
                message = if (parentRelPath.isEmpty()) {
                    "Unable to query Music folder."
                } else {
                    "Unable to query subfolder: $parentRelPath"
                },
                isPermissionRevoked = false,
            )

            cursor.use { c ->
                val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val modifiedIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val sizeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

                if (idIdx < 0 || nameIdx < 0 || mimeIdx < 0) return@use

                while (c.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    val docId = c.getString(idIdx) ?: continue
                    val rawName = c.getString(nameIdx) ?: continue
                    val mimeType = c.getString(mimeIdx) ?: ""

                    if (SafPathUtils.isIgnoredSyncthingOrHidden(rawName)) {
                        continue
                    }

                    val normalizedName = SafPathUtils.normalizeNfc(rawName)
                    val relativePath = if (parentRelPath.isEmpty()) {
                        normalizedName
                    } else {
                        "$parentRelPath/$normalizedName"
                    }

                    if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (visitedDocIds.add(docId)) {
                            folderDocIds[relativePath] = docId
                            queue.add(docId to relativePath)
                        }
                        continue
                    }

                    val lastModified = if (modifiedIdx >= 0 && !c.isNull(modifiedIdx)) {
                        c.getLong(modifiedIdx)
                    } else {
                        0L
                    }
                    val fileSize = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) {
                        c.getLong(sizeIdx)
                    } else {
                        0L
                    }
                    val documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId).toString()

                    when {
                        parentRelPath.isEmpty() && SafPathUtils.isSyncConflictPlaylist(normalizedName) -> {
                            conflictFiles.add(relativePath)
                        }

                        parentRelPath.isEmpty() && SafPathUtils.isPlaylistFile(normalizedName) -> {
                            rootPlaylists.add(
                                ScannedPlaylistFile(
                                    relativePath = relativePath,
                                    documentUri = documentUri,
                                    displayName = normalizedName,
                                    lastModified = lastModified,
                                    fileSize = fileSize,
                                ),
                            )
                        }

                        SafPathUtils.isSupportedAudioFile(normalizedName, mimeType) -> {
                            audioFiles.add(
                                ScannedAudioFile(
                                    relativePath = relativePath,
                                    folderPath = parentRelPath,
                                    documentUri = documentUri,
                                    displayName = normalizedName,
                                    lastModified = lastModified,
                                    fileSize = fileSize,
                                ),
                            )
                        }

                        SafPathUtils.isLyricsFile(normalizedName) -> {
                            lyricsUris.putIfAbsent(
                                SafPathUtils.basePathWithoutExtension(relativePath),
                                documentUri,
                            )
                        }

                        SafPathUtils.isFolderCoverArt(normalizedName) -> {
                            folderArtUris.putIfAbsent(parentRelPath, documentUri)
                        }
                    }
                }
            }
        }

        return SafScanResult(
            audioFiles = audioFiles,
            rootPlaylists = rootPlaylists,
            folderArtUris = folderArtUris,
            conflictFiles = conflictFiles,
            lyricsUris = lyricsUris,
            folderDocIds = folderDocIds,
        )
    }
}

internal object SafPathUtils {

    private val audioExtensions = setOf(
        "flac",
        "mp3",
        "m4a",
        "aac",
        "ogg",
        "opus",
        "wav",
        "aiff",
        "wv",
    )
    private val playlistExtensions = setOf("m3u", "m3u8")
    private val folderArtNames = setOf(
        "cover.jpg",
        "cover.jpeg",
        "cover.png",
        "cover.webp",
        "folder.jpg",
        "folder.jpeg",
        "folder.png",
        "album.jpg",
        "album.jpeg",
        "album.png",
        "front.jpg",
        "front.jpeg",
        "front.png",
    )

    fun normalizeNfc(value: String): String =
        if (Normalizer.isNormalized(value, Normalizer.Form.NFC)) {
            value
        } else {
            Normalizer.normalize(value, Normalizer.Form.NFC)
        }

    fun isIgnoredSyncthingOrHidden(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return name.startsWith(".") ||
            lower.startsWith("~syncthing~") ||
            lower.endsWith(".tmp")
    }

    fun isSyncConflictPlaylist(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return lower.contains(".sync-conflict-") &&
            (lower.endsWith(".m3u") || lower.endsWith(".m3u8"))
    }

    fun basePlaylistNameFromConflict(conflictFileName: String): String {
        val idx = conflictFileName.indexOf(".sync-conflict-", ignoreCase = true)
        if (idx < 0) return conflictFileName
        val prefix = conflictFileName.substring(0, idx)
        val ext = conflictFileName.substringAfterLast('.', "m3u")
        return "$prefix.$ext"
    }

    fun isPlaylistFile(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in playlistExtensions
    }

    fun isSupportedAudioFile(name: String, mimeType: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext in audioExtensions) return true
        val lowerMime = mimeType.lowercase(Locale.ROOT)
        return lowerMime == "audio/flac" ||
            lowerMime == "audio/x-flac" ||
            lowerMime == "audio/mpeg" ||
            lowerMime == "audio/mp4" ||
            lowerMime == "audio/aac" ||
            lowerMime == "audio/ogg" ||
            lowerMime == "audio/opus" ||
            lowerMime == "audio/wav" ||
            lowerMime == "audio/x-wav" ||
            lowerMime == "audio/aiff" ||
            lowerMime == "audio/x-aiff" ||
            lowerMime == "audio/x-wavpack"
    }

    fun isLyricsFile(name: String): Boolean =
        name.substringAfterLast('.', "").equals("lrc", ignoreCase = true)

    fun basePathWithoutExtension(relativePath: String): String {
        val nfc = normalizeNfc(relativePath)
        val lastSlash = nfc.lastIndexOf('/')
        val dir = if (lastSlash >= 0) nfc.substring(0, lastSlash + 1) else ""
        val fileName = if (lastSlash >= 0) nfc.substring(lastSlash + 1) else nfc
        val dotIdx = fileName.lastIndexOf('.')
        val baseFileName = if (dotIdx > 0) fileName.substring(0, dotIdx) else fileName
        return (dir + baseFileName).lowercase(Locale.ROOT)
    }

    fun sidecarLrcFileName(relativePath: String): String {
        val fileName = normalizeNfc(relativePath.substringAfterLast('/'))
        val baseName = fileName.substringBeforeLast('.', fileName)
        return "$baseName.lrc"
    }

    fun isFolderCoverArt(name: String): Boolean = name.lowercase(Locale.ROOT) in folderArtNames
}
