package dev.imashk.sono.core.data.metadata

import android.content.Context
import androidx.core.net.toUri
import com.kyant.taglib.TagLib
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class ExtractedCoverArt(
    val bytes: ByteArray,
    val mimeType: String?,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExtractedCoverArt) return false
        if (!bytes.contentEquals(other.bytes)) return false
        return mimeType == other.mimeType
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + (mimeType?.hashCode() ?: 0)
        return result
    }
}

@Singleton
class CoverArtLoader @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    suspend fun loadCoverArt(
        documentUri: String,
        hasEmbeddedArt: Boolean,
        folderArtUri: String?,
    ): ExtractedCoverArt? = withContext(Dispatchers.IO) {
        if (hasEmbeddedArt) {
            extractEmbeddedArt(documentUri)?.let { return@withContext it }
        }
        if (!folderArtUri.isNullOrBlank()) {
            readUriBytes(folderArtUri)?.let { return@withContext it }
        }
        null
    }

    private fun extractEmbeddedArt(documentUri: String): ExtractedCoverArt? {
        return try {
            val uri = documentUri.toUri()
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val picture = pfd.dup().use { duped ->
                    TagLib.getFrontCover(duped.detachFd())
                }
                if (picture != null && picture.data.isNotEmpty()) {
                    ExtractedCoverArt(
                        bytes = picture.data,
                        mimeType = picture.mimeType.ifBlank { null },
                    )
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun readUriBytes(uriString: String): ExtractedCoverArt? {
        return try {
            val uri = uriString.toUri()
            val mimeType = context.contentResolver.getType(uri)
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes != null && bytes.isNotEmpty()) {
                ExtractedCoverArt(bytes = bytes, mimeType = mimeType)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }
}
