package dev.imashk.sono.core.data.playlist

import dev.imashk.sono.core.data.saf.SafPathUtils
import dev.imashk.sono.core.database.dao.TrackPathLookup
import dev.imashk.sono.core.model.Track
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Locale

data class ParsedM3uEntry(
    val position: Int,
    val rawRelativePath: String,
    val normalizedPath: String,
    val extinfDurationSec: Int,
    val extinfTitle: String?,
)

data class ParsedM3uPlaylist(
    val entries: List<ParsedM3uEntry>,
    val contentHash: String,
)

data class M3uWriteEntry(
    val rawRelativePath: String,
    val extinfDurationSec: Int,
    val extinfTitle: String?,
)

internal class TrackPathIndex(
    tracks: List<TrackPathLookup>,
) {
    private val exactByNfc = HashMap<String, Long>(tracks.size)
    private val lowerByNfc = HashMap<String, Long>(tracks.size)

    init {
        for (track in tracks) {
            val nfc = SafPathUtils.normalizeNfc(track.relativePath)
            exactByNfc[nfc] = track.id
            lowerByNfc.putIfAbsent(nfc.lowercase(Locale.ROOT), track.id)
        }
    }

    fun resolve(normalizedPath: String): Long? {
        exactByNfc[normalizedPath]?.let { return it }
        val decoded = M3uCodec.percentDecodeFallback(normalizedPath)
        if (decoded != null) {
            exactByNfc[decoded]?.let { return it }
        }
        lowerByNfc[normalizedPath.lowercase(Locale.ROOT)]?.let { return it }
        if (decoded != null) {
            lowerByNfc[decoded.lowercase(Locale.ROOT)]?.let { return it }
        }
        return null
    }
}

object M3uCodec {

    private val uriSchemeRegex = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*")
    private val invalidFileNameCharsRegex = Regex("[\\\\/:*?\"<>|]")
    private val multiWhitespaceRegex = Regex("\\s+")

    fun parse(bytes: ByteArray): ParsedM3uPlaylist {
        val contentHash = sha256Hex(bytes)
        val rawText = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        val lines = rawText.split('\n')

        val entries = ArrayList<ParsedM3uEntry>()
        var pendingDurationSec: Int? = null
        var pendingTitle: String? = null

        for (rawLine in lines) {
            val trimmed = rawLine.trimEnd('\r').trim().removePrefix("\uFEFF")
            if (trimmed.isEmpty()) {
                pendingDurationSec = null
                pendingTitle = null
                continue
            }

            if (trimmed.startsWith("#")) {
                when {
                    trimmed.equals("#EXTM3U", ignoreCase = true) -> {
                        // Header line; keep going
                    }

                    trimmed.startsWith("#EXTINF:", ignoreCase = true) -> {
                        val payload = trimmed.substring(8)
                        val commaIndex = payload.indexOf(',')
                        if (commaIndex >= 0) {
                            val durationToken = payload.substring(0, commaIndex)
                                .trim()
                                .substringBefore(' ')
                            pendingDurationSec = parseExtinfDurationSec(durationToken)
                            pendingTitle = payload.substring(commaIndex + 1)
                                .trim()
                                .takeIf { it.isNotEmpty() }
                        } else {
                            val durationToken = payload.trim().substringBefore(' ')
                            pendingDurationSec = parseExtinfDurationSec(durationToken)
                            pendingTitle = null
                        }
                    }

                    else -> {
                        pendingDurationSec = null
                        pendingTitle = null
                    }
                }
                continue
            }

            val fileNamePart = trimmed.substringAfterLast('/').substringAfterLast('\\')
            if (SafPathUtils.isIgnoredSyncthingOrHidden(fileNamePart)) {
                pendingDurationSec = null
                pendingTitle = null
                continue
            }

            val normalized = normalizeRelativePath(trimmed)
            if (normalized != null) {
                entries.add(
                    ParsedM3uEntry(
                        position = entries.size,
                        rawRelativePath = trimmed,
                        normalizedPath = normalized,
                        extinfDurationSec = pendingDurationSec ?: -1,
                        extinfTitle = pendingTitle,
                    ),
                )
            }
            pendingDurationSec = null
            pendingTitle = null
        }

        return ParsedM3uPlaylist(
            entries = entries,
            contentHash = contentHash,
        )
    }

    fun normalizeRelativePath(rawLine: String): String? {
        val trimmed = rawLine.removePrefix("\uFEFF").trim()
        if (trimmed.isEmpty() || uriSchemeRegex.matches(trimmed)) {
            return null
        }

        val slashPath = trimmed.replace('\\', '/')
        val segments = slashPath.split('/')
        val resolved = ArrayList<String>(segments.size)

        for (segment in segments) {
            when (segment) {
                "", "." -> Unit
                ".." -> {
                    if (resolved.isEmpty()) return null
                    resolved.removeAt(resolved.lastIndex)
                }
                else -> resolved.add(segment)
            }
        }

        if (resolved.isEmpty()) return null
        return SafPathUtils.normalizeNfc(resolved.joinToString("/"))
    }

    fun percentDecodeFallback(normalizedPath: String): String? {
        if ('%' !in normalizedPath) return null
        val out = ByteArrayOutputStream(normalizedPath.length)
        var i = 0
        var decodedAny = false
        while (i < normalizedPath.length) {
            val ch = normalizedPath[i]
            if (ch == '%' && i + 2 < normalizedPath.length) {
                val hi = normalizedPath[i + 1].digitToIntOrNull(16)
                val lo = normalizedPath[i + 2].digitToIntOrNull(16)
                if (hi != null && lo != null) {
                    out.write((hi shl 4) or lo)
                    i += 3
                    decodedAny = true
                    continue
                }
            }
            val utf8 = ch.toString().toByteArray(Charsets.UTF_8)
            out.write(utf8, 0, utf8.size)
            i++
        }
        if (!decodedAny) return null
        val decoded = SafPathUtils.normalizeNfc(out.toByteArray().toString(Charsets.UTF_8))
        return decoded.takeIf { it != normalizedPath }
    }

    fun encode(entries: List<M3uWriteEntry>): ByteArray {
        val builder = StringBuilder(entries.size * 96 + 16)
        builder.append("#EXTM3U\n")
        for (entry in entries) {
            val cleanPath = entry.rawRelativePath.replace("\r", "").replace("\n", "")
            if (cleanPath.isBlank()) continue
            val cleanTitle = entry.extinfTitle?.replace("\r", " ")?.replace("\n", " ")
            if (!cleanTitle.isNullOrBlank() || entry.extinfDurationSec >= 0) {
                builder.append("#EXTINF:")
                    .append(entry.extinfDurationSec)
                    .append(',')
                    .append(cleanTitle.orEmpty())
                    .append('\n')
            }
            builder.append(cleanPath).append('\n')
        }
        return builder.toString().toByteArray(Charsets.UTF_8)
    }

    fun writeEntryForTrack(track: Track): M3uWriteEntry {
        val durationSec = if (track.durationMs > 0L) (track.durationMs / 1000L).toInt() else -1
        val displayTitle = if (track.artistsDisplay.isNotBlank() && track.artistsDisplay != "Unknown Artist") {
            "${track.artistsDisplay} - ${track.title}"
        } else {
            track.title
        }
        return M3uWriteEntry(
            rawRelativePath = SafPathUtils.normalizeNfc(track.relativePath),
            extinfDurationSec = durationSec,
            extinfTitle = displayTitle,
        )
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return buildString(digest.size * 2) {
            for (b in digest) {
                val value = b.toInt() and 0xFF
                append("0123456789abcdef"[value ushr 4])
                append("0123456789abcdef"[value and 0x0F])
            }
        }
    }

    fun playlistNameFromFileName(fileName: String): String {
        val nfc = SafPathUtils.normalizeNfc(fileName.trim())
        val lower = nfc.lowercase(Locale.ROOT)
        return when {
            lower.endsWith(".m3u8") -> nfc.dropLast(5)
            lower.endsWith(".m3u") -> nfc.dropLast(4)
            else -> nfc
        }
    }

    fun sanitizePlaylistFileName(name: String): String {
        val cleaned = SafPathUtils.normalizeNfc(name)
            .filterNot { it.isISOControl() }
            .replace(invalidFileNameCharsRegex, "_")
            .replace(multiWhitespaceRegex, " ")
            .trim()
            .trimStart('.')
            .trimEnd('.', ' ')

        val lowerCleaned = cleaned.lowercase(Locale.ROOT)
        val (stemRaw, ext) = when {
            lowerCleaned.endsWith(".m3u8") -> cleaned.dropLast(5) to ".m3u8"
            lowerCleaned.endsWith(".m3u") -> cleaned.dropLast(4) to ".m3u"
            else -> cleaned to ".m3u"
        }

        var stem = stemRaw.trimEnd('.', ' ').ifEmpty { "Playlist" }
        if (stem.uppercase(Locale.ROOT) in WINDOWS_RESERVED_NAMES) {
            stem = "_$stem"
        }
        val maxStemLength = MAX_PLAYLIST_FILENAME_LENGTH - ext.length
        if (stem.length > maxStemLength) {
            stem = stem.take(maxStemLength).trimEnd('.', ' ').ifEmpty { "Playlist" }
        }
        return "$stem$ext"
    }

    private fun parseExtinfDurationSec(token: String): Int {
        token.toIntOrNull()?.let { return it }
        val asDouble = token.toDoubleOrNull() ?: return -1
        if (!asDouble.isFinite()) return -1
        return asDouble.toInt()
    }

    private const val MAX_PLAYLIST_FILENAME_LENGTH = 128

    private val WINDOWS_RESERVED_NAMES = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9",
    )
}
