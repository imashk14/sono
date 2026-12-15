package dev.imashk.sono.core.data.saf

import android.content.ContentResolver
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import java.io.FileOutputStream
import java.io.IOException

internal object SafFileWriter {

    fun writeBytesTruncating(
        resolver: ContentResolver,
        uri: Uri,
        bytes: ByteArray,
    ) {
        val wtStream = try {
            resolver.openOutputStream(uri, "wt")
        } catch (_: Exception) {
            null
        }
        if (wtStream != null) {
            wtStream.use { output ->
                output.write(bytes)
                output.flush()
            }
            return
        }

        val pfd: ParcelFileDescriptor = try {
            resolver.openFileDescriptor(uri, "rw")
        } catch (e: SecurityException) {
            throw IOException("Unable to open SAF document for writing: $uri", e)
        } catch (e: Exception) {
            throw IOException("Unable to open SAF document for writing: $uri", e)
        } ?: throw IOException("Unable to open SAF document for writing: $uri")

        pfd.use { descriptor ->
            try {
                Os.ftruncate(descriptor.fileDescriptor, 0L)
                Os.lseek(descriptor.fileDescriptor, 0L, OsConstants.SEEK_SET)
            } catch (e: Exception) {
                throw IOException("Unable to truncate SAF document before writing: $uri", e)
            }
            FileOutputStream(descriptor.fileDescriptor).use { output ->
                output.write(bytes)
                output.flush()
            }
        }
    }
}
