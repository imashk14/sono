package dev.imashk.sono.core.media.cast

import java.util.Locale

object CastMimeTypes {

    const val DEFAULT_AUDIO_MIME_TYPE = "application/octet-stream"
    const val DEFAULT_IMAGE_MIME_TYPE = "image/jpeg"

    private val extensionToAudioMime: Map<String, String> = mapOf(
        "mp3" to "audio/mpeg",
        "flac" to "audio/flac",
        "m4a" to "audio/mp4",
        "mp4" to "audio/mp4",
        "alac" to "audio/mp4",
        "aac" to "audio/aac",
        "ogg" to "audio/ogg",
        "oga" to "audio/ogg",
        "opus" to "audio/opus",
        "wav" to "audio/wav",
        "wave" to "audio/wav",
        "webm" to "audio/webm",
        "weba" to "audio/webm",
        "aiff" to "audio/aiff",
        "aif" to "audio/aiff",
        "wv" to "audio/x-wavpack",
        "ape" to "audio/x-ape",
        "dsf" to "audio/x-dsf",
        "dff" to "audio/x-dff",
        "wma" to "audio/x-ms-wma",
    )

    private val audioMimeAliases: Map<String, String> = mapOf(
        "audio/x-flac" to "audio/flac",
        "audio/x-wav" to "audio/wav",
        "audio/wave" to "audio/wav",
        "audio/vnd.wave" to "audio/wav",
        "audio/x-m4a" to "audio/mp4",
        "audio/m4a" to "audio/mp4",
        "audio/x-mp4" to "audio/mp4",
        "audio/mp3" to "audio/mpeg",
        "audio/x-mp3" to "audio/mpeg",
        "audio/mpeg3" to "audio/mpeg",
        "audio/x-mpeg-3" to "audio/mpeg",
        "audio/x-mpeg" to "audio/mpeg",
        "audio/x-aac" to "audio/aac",
        "audio/aacp" to "audio/aac",
        "audio/vorbis" to "audio/ogg",
        "application/ogg" to "audio/ogg",
        "audio/x-ogg" to "audio/ogg",
        "audio/x-opus+ogg" to "audio/opus",
        "audio/x-aiff" to "audio/aiff",
        "audio/aif" to "audio/aiff",
        "audio/x-wavpack" to "audio/x-wavpack",
    )

    private val audioMimeToExtension: Map<String, String> = mapOf(
        "audio/mpeg" to "mp3",
        "audio/flac" to "flac",
        "audio/mp4" to "m4a",
        "audio/aac" to "aac",
        "audio/ogg" to "ogg",
        "audio/opus" to "opus",
        "audio/wav" to "wav",
        "audio/webm" to "webm",
        "audio/aiff" to "aiff",
        "audio/x-wavpack" to "wv",
        "audio/x-ape" to "ape",
        "audio/x-dsf" to "dsf",
        "audio/x-dff" to "dff",
        "audio/x-ms-wma" to "wma",
    )

    private val imageMimeAliases: Map<String, String> = mapOf(
        "image/jpg" to "image/jpeg",
        "image/pjpeg" to "image/jpeg",
        "image/x-png" to "image/png",
    )

    private val imageMimeToExtension: Map<String, String> = mapOf(
        "image/jpeg" to "jpg",
        "image/png" to "png",
        "image/webp" to "webp",
        "image/gif" to "gif",
    )

    private val safeExtensionRegex = Regex("^[a-z0-9]{1,8}$")

    fun audioMimeTypeForExtension(extension: String): String {
        val cleaned = sanitizeExtension(extension) ?: return DEFAULT_AUDIO_MIME_TYPE
        return extensionToAudioMime[cleaned] ?: DEFAULT_AUDIO_MIME_TYPE
    }

    fun normalizeAudioMimeType(rawMimeType: String?): String? {
        if (rawMimeType.isNullOrBlank()) return null
        val full = rawMimeType.trim().lowercase(Locale.ROOT)
        val base = full.substringBefore(';').trim()
        if (base.isEmpty() || base == DEFAULT_AUDIO_MIME_TYPE) return null

        // Preserve opus detection when reported as "audio/ogg; codecs=opus"
        if (base == "audio/ogg" && full.contains("opus")) {
            return "audio/opus"
        }

        audioMimeAliases[base]?.let { return it }
        return if (base.startsWith("audio/")) base else null
    }

    fun resolveAudioMimeType(
        fileExtension: String?,
        reportedMimeType: String? = null,
    ): String {
        val cleanedExt = fileExtension?.let(::sanitizeExtension)
        val normalizedReported = normalizeAudioMimeType(reportedMimeType)

        // Special case: .ogg container carrying Opus stream
        if (cleanedExt == "ogg" && normalizedReported == "audio/opus") {
            return "audio/opus"
        }

        if (cleanedExt != null) {
            extensionToAudioMime[cleanedExt]?.let { return it }
        }

        return normalizedReported ?: DEFAULT_AUDIO_MIME_TYPE
    }

    fun safeExtensionFor(
        fileExtension: String?,
        mimeType: String? = null,
    ): String? {
        val cleanedExt = fileExtension?.let(::sanitizeExtension)
        if (cleanedExt != null && safeExtensionRegex.matches(cleanedExt)) {
            return cleanedExt
        }
        val normalizedMime = normalizeAudioMimeType(mimeType) ?: return null
        return audioMimeToExtension[normalizedMime]
    }

    fun resolveImageMimeType(
        rawMimeType: String?,
        bytes: ByteArray? = null,
    ): String {
        if (bytes != null) {
            sniffImageMimeType(bytes)?.let { return it }
        }
        if (!rawMimeType.isNullOrBlank()) {
            val base = rawMimeType.trim().lowercase(Locale.ROOT).substringBefore(';').trim()
            imageMimeAliases[base]?.let { return it }
            if (base.startsWith("image/")) return base
        }
        return DEFAULT_IMAGE_MIME_TYPE
    }

    fun imageExtensionForMimeType(mimeType: String): String {
        val normalized = resolveImageMimeType(mimeType)
        return imageMimeToExtension[normalized] ?: "jpg"
    }

    private fun sanitizeExtension(raw: String): String? {
        val cleaned = raw.trim().trimStart('.').lowercase(Locale.ROOT)
        if (cleaned.isEmpty()) return null
        if (!safeExtensionRegex.matches(cleaned)) return null
        return cleaned
    }

    private fun sniffImageMimeType(bytes: ByteArray): String? {
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) {
            return "image/jpeg"
        }
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() &&
            bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() &&
            bytes[7] == 0x0A.toByte()
        ) {
            return "image/png"
        }
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() &&
            bytes[11] == 'P'.code.toByte()
        ) {
            return "image/webp"
        }
        if (bytes.size >= 4 &&
            bytes[0] == 'G'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == '8'.code.toByte()
        ) {
            return "image/gif"
        }
        return null
    }
}
