package dev.imashk.sono.core.data.saf

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.Normalizer
import java.util.ArrayDeque
import javax.inject.Inject
import javax.inject.Singleton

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
    fun scanRootPlaylists(treeUri: Uri): RootPlaylistScanResult {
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
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val modifiedIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

            if (idIdx < 0 || nameIdx < 0 || mimeIdx < 0) return@use

            while (cursor.moveToNext()) {
                val docId = cursor.getString(idIdx) ?: continue
                val rawName = cursor.getString(nameIdx) ?: continue
                val mimeType = cursor.getString(mimeIdx) ?: ""

                if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR ||
                    SafPathUtils.isIgnoredSyncthingOrHidden(rawName)
                ) {
                    continue
                }

                val normalizedName = SafPathUtils.normalizeNfc(rawName)
                val lastModified = if (modifiedIdx >= 0 && !cursor.isNull(modifiedIdx)) {
                    cursor.getLong(modifiedIdx)
                } else {
                    0L
                }
                val fileSize = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    cursor.getLong(sizeIdx)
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

    fun scan(treeUri: Uri): SafScanResult {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val audioFiles = ArrayList<ScannedAudioFile>(512)
        val rootPlaylists = ArrayList<ScannedPlaylistFile>()
        val folderArtUris = HashMap<String, String>()
        val conflictFiles = ArrayList<String>()
        val lyricsUris = HashMap<String, String>()
        val folderDocIds = HashMap<String, String>()
        folderDocIds[""] = rootDocId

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
            val (parentDocId, parentRelPath) = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)

            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val modifiedIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

                if (idIdx < 0 || nameIdx < 0 || mimeIdx < 0) return@use

                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idIdx) ?: continue
                    val rawName = cursor.getString(nameIdx) ?: continue
                    val mimeType = cursor.getString(mimeIdx) ?: ""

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
                        folderDocIds[relativePath] = docId
                        queue.add(docId to relativePath)
                        continue
                    }

                    val lastModified = if (modifiedIdx >= 0 && !cursor.isNull(modifiedIdx)) {
                        cursor.getLong(modifiedIdx)
                    } else {
                        0L
                    }
                    val fileSize = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        cursor.getLong(sizeIdx)
                    } else {
                        0L
                    }
                    val documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId).toString()

                    when {
                        SafPathUtils.isSyncConflictPlaylist(normalizedName) -> {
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

    private val audioExtensions = setOf("flac", "mp3")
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
        val lower = name.lowercase()
        return name.startsWith(".") ||
            lower.startsWith("~syncthing~") ||
            lower.endsWith(".tmp")
    }

    fun isSyncConflictPlaylist(name: String): Boolean {
        val lower = name.lowercase()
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
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in playlistExtensions
    }

    fun isSupportedAudioFile(name: String, mimeType: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext in audioExtensions) return true
        val lowerMime = mimeType.lowercase()
        return lowerMime == "audio/flac" ||
            lowerMime == "audio/x-flac" ||
            lowerMime == "audio/mpeg"
    }

    fun isLyricsFile(name: String): Boolean =
        name.substringAfterLast('.', "").equals("lrc", ignoreCase = true)

    fun basePathWithoutExtension(relativePath: String): String =
        normalizeNfc(relativePath.substringBeforeLast('.', relativePath)).lowercase()

    fun sidecarLrcFileName(relativePath: String): String {
        val fileName = normalizeNfc(relativePath.substringAfterLast('/'))
        val baseName = fileName.substringBeforeLast('.', fileName)
        return "$baseName.lrc"
    }

    fun isFolderCoverArt(name: String): Boolean = name.lowercase() in folderArtNames
}
