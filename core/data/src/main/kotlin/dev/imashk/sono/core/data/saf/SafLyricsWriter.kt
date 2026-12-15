package dev.imashk.sono.core.data.saf

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SafLyricsWriter @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val writeMutexes = ConcurrentHashMap<String, Mutex>()
    /**
     * Resolves an existing `.lrc` sidecar file URI in [folderPath] if one already exists on disk
     * (useful before a full scan has populated the in-memory lyrics index).
     */
    fun findExistingSidecarUri(
        treeUri: Uri,
        folderPath: String,
        cachedFolderDocId: String?,
        lrcFileName: String,
    ): String? {
        val parentDocId = cachedFolderDocId ?: resolveFolderDocumentId(treeUri, folderPath) ?: return null
        return findChildDocumentUri(treeUri, parentDocId, lrcFileName)?.toString()
    }

    /**
     * Writes UTF-8 `.lrc` content alongside the audio track in the SAF tree and returns the
     * resulting document URI string, or null if the folder cannot be resolved or written.
     */
    suspend fun writeSidecar(
        treeUri: Uri,
        folderPath: String,
        cachedFolderDocId: String?,
        lrcFileName: String,
        content: String,
    ): String? {
        val lockKey = SafPathUtils.normalizeNfc("$folderPath/$lrcFileName").lowercase(Locale.ROOT)
        val mutex = writeMutexes.getOrPut(lockKey) { Mutex() }
        return mutex.withLock {
            val parentDocId = cachedFolderDocId ?: resolveFolderDocumentId(treeUri, folderPath) ?: return@withLock null
            val existingUri = findChildDocumentUri(treeUri, parentDocId, lrcFileName)
            val createdNew = existingUri == null
            val targetUri = existingUri ?: createLrcDocument(treeUri, parentDocId, lrcFileName) ?: return@withLock null

            val bytes = content.toByteArray(Charsets.UTF_8)
            try {
                SafFileWriter.writeBytesTruncating(context.contentResolver, targetUri, bytes)
            } catch (t: Throwable) {
                if (createdNew) {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, targetUri) }
                }
                throw t
            }
            targetUri.toString()
        }
    }

    private fun resolveFolderDocumentId(treeUri: Uri, folderPath: String): String? {
        var currentDocId = DocumentsContract.getTreeDocumentId(treeUri)
        if (folderPath.isBlank()) return currentDocId

        val segments = folderPath.split('/').filter { it.isNotBlank() }
        val resolver = context.contentResolver
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )

        for (segment in segments) {
            val normalizedTarget = SafPathUtils.normalizeNfc(segment)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, currentDocId)
            var matchedDocId: String? = null
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                if (idIdx < 0 || nameIdx < 0 || mimeIdx < 0) return@use

                while (cursor.moveToNext()) {
                    val mime = cursor.getString(mimeIdx) ?: continue
                    if (mime != DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val rawName = cursor.getString(nameIdx) ?: continue
                    val normalizedName = SafPathUtils.normalizeNfc(rawName)
                    if (normalizedName == normalizedTarget || normalizedName.equals(normalizedTarget, ignoreCase = true)) {
                        matchedDocId = cursor.getString(idIdx)
                        break
                    }
                }
            }
            currentDocId = matchedDocId ?: return null
        }

        return currentDocId
    }

    private fun findChildDocumentUri(
        treeUri: Uri,
        parentDocId: String,
        displayName: String,
    ): Uri? {
        val normalizedTarget = SafPathUtils.normalizeNfc(displayName)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )

        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            if (idIdx < 0 || nameIdx < 0 || mimeIdx < 0) return@use

            while (cursor.moveToNext()) {
                val mime = cursor.getString(mimeIdx) ?: ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                val rawName = cursor.getString(nameIdx) ?: continue
                val normalizedName = SafPathUtils.normalizeNfc(rawName)
                if (normalizedName.equals(normalizedTarget, ignoreCase = true)) {
                    val docId = cursor.getString(idIdx) ?: continue
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                }
            }
        }
        return null
    }

    private fun createLrcDocument(
        treeUri: Uri,
        parentDocId: String,
        lrcFileName: String,
    ): Uri? {
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        // Use application/octet-stream so Android's ExternalStorageProvider preserves the exact ".lrc" extension
        // instead of appending ".txt".
        return DocumentsContract.createDocument(
            context.contentResolver,
            parentDocUri,
            "application/octet-stream",
            lrcFileName,
        )
    }
}
