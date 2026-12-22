package dev.imashk.sono.core.media.cast

import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.imashk.sono.core.data.metadata.CoverArtLoader
import dev.imashk.sono.core.data.repository.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.FileInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore
import javax.inject.Inject
import javax.inject.Singleton

data class CastServerEndpoint(
    val host: String,
    val port: Int,
    val token: String,
) {
    val baseUrl: String
        get() = "http://$host:$port"

    fun mediaUrl(
        trackId: Long,
        fileExtension: String? = null,
        mimeType: String? = null,
    ): String {
        val ext = CastMimeTypes.safeExtensionFor(fileExtension = fileExtension, mimeType = mimeType)
        val suffix = if (ext != null) ".$ext" else ""
        return "$baseUrl/media/$token/$trackId$suffix"
    }

    fun artworkUrl(
        trackId: Long,
        revision: Long? = null,
        extension: String = "jpg",
    ): String {
        val safeExt = CastMimeTypes.safeExtensionFor(fileExtension = extension) ?: "jpg"
        val base = "$baseUrl/art/$token/$trackId.$safeExt"
        return if (revision != null && revision > 0L) "$base?rev=$revision" else base
    }
}

data class CastArtPayload(
    val bytes: ByteArray,
    val mimeType: String,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CastArtPayload) return false
        if (!bytes.contentEquals(other.bytes)) return false
        return mimeType == other.mimeType
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        return result
    }
}

interface CastMediaStream : Closeable {
    val mimeType: String

    /** Total byte length when known (`>= 0L`), or `-1L` if unknown. */
    val contentLength: Long

    /**
     * Writes [length] bytes starting at [startOffset] (or until EOF when [length] < 0L)
     * to [output] using bounded buffering.
     */
    fun transferTo(output: OutputStream, startOffset: Long, length: Long)
}

class FileChannelCastMediaStream(
    private val channel: FileChannel,
    override val mimeType: String,
    override val contentLength: Long,
    private val onClose: () -> Unit = {},
) : CastMediaStream {

    override fun transferTo(output: OutputStream, startOffset: Long, length: Long) {
        if (length == 0L) {
            output.flush()
            return
        }
        val buffer = ByteArray(STREAM_BUFFER_SIZE)
        val byteBuffer = ByteBuffer.wrap(buffer)
        channel.position(startOffset)
        var remaining = length
        while (remaining != 0L) {
            byteBuffer.clear()
            if (remaining > 0L && remaining < buffer.size.toLong()) {
                byteBuffer.limit(remaining.toInt())
            }
            val read = channel.read(byteBuffer)
            if (read <= 0) break
            output.write(buffer, 0, read)
            if (remaining > 0L) {
                remaining -= read.toLong()
            }
        }
        output.flush()
    }

    override fun close() {
        var channelError: Throwable? = null
        try {
            channel.close()
        } catch (t: Throwable) {
            channelError = t
        } finally {
            try {
                onClose()
            } catch (t: Throwable) {
                if (channelError != null) {
                    channelError.addSuppressed(t)
                } else {
                    channelError = t
                }
            }
        }
        if (channelError != null) throw channelError
    }

    companion object {
        const val STREAM_BUFFER_SIZE = 64 * 1024
    }
}

fun interface CastMediaSourceProvider {
    suspend fun openMedia(trackId: Long): CastMediaStream?
}

fun interface CastArtProvider {
    suspend fun loadArt(trackId: Long): CastArtPayload?
}

@Singleton
class AndroidCastMediaSourceProvider @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val libraryRepository: LibraryRepository,
) : CastMediaSourceProvider {

    override suspend fun openMedia(trackId: Long): CastMediaStream? {
        val track = libraryRepository.getTrackById(trackId) ?: return null
        val uri = track.documentUri.toUri()
        val pfd: ParcelFileDescriptor = try {
            context.contentResolver.openFileDescriptor(uri, "r")
        } catch (_: Exception) {
            null
        } ?: return null

        var fis: FileInputStream? = null
        try {
            val reportedMime = try {
                context.contentResolver.getType(uri)
            } catch (_: Exception) {
                null
            }
            val mimeType = CastMimeTypes.resolveAudioMimeType(
                fileExtension = track.fileExtension,
                reportedMimeType = reportedMime,
            )
            fis = FileInputStream(pfd.fileDescriptor)
            val channel = fis.channel
            val contentLength = resolveLength(pfd, channel, track.fileSize)
            val streamRef = fis
            return FileChannelCastMediaStream(
                channel = channel,
                mimeType = mimeType,
                contentLength = contentLength,
                onClose = {
                    runCatching { streamRef.close() }
                    runCatching { pfd.close() }
                },
            )
        } catch (_: Exception) {
            runCatching { fis?.close() }
            runCatching { pfd.close() }
            return null
        }
    }

    private fun resolveLength(
        pfd: ParcelFileDescriptor,
        channel: FileChannel,
        fallbackTrackFileSize: Long,
    ): Long {
        val statSize = runCatching { pfd.statSize }.getOrDefault(-1L)
        if (statSize > 0L) return statSize
        val channelSize = runCatching { channel.size() }.getOrDefault(-1L)
        if (channelSize > 0L) return channelSize
        if (fallbackTrackFileSize > 0L) return fallbackTrackFileSize
        return -1L
    }
}

@Singleton
class AndroidCastArtProvider @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val coverArtLoader: CoverArtLoader,
) : CastArtProvider {

    override suspend fun loadArt(trackId: Long): CastArtPayload? {
        val track = libraryRepository.getTrackById(trackId) ?: return null
        val folderArtUri = libraryRepository.folderArtUris.value[track.folderPath]
        val art = coverArtLoader.loadCoverArt(
            documentUri = track.documentUri,
            hasEmbeddedArt = track.hasEmbeddedArt,
            folderArtUri = folderArtUri,
        ) ?: return null
        if (art.bytes.isEmpty()) return null
        val mimeType = CastMimeTypes.resolveImageMimeType(
            rawMimeType = art.mimeType,
            bytes = art.bytes,
        )
        return CastArtPayload(bytes = art.bytes, mimeType = mimeType)
    }
}

@Singleton
class LocalCastMediaServer(
    private val mediaSourceProvider: CastMediaSourceProvider,
    private val artProvider: CastArtProvider,
    private val lanHostProvider: LanHostProvider,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val maxConcurrentConnections: Int = DEFAULT_MAX_CONCURRENT_CONNECTIONS,
) {
    @Inject
    constructor(
        mediaSourceProvider: AndroidCastMediaSourceProvider,
        artProvider: AndroidCastArtProvider,
        lanHostProvider: LanAddressResolver,
    ) : this(
        mediaSourceProvider = mediaSourceProvider,
        artProvider = artProvider,
        lanHostProvider = lanHostProvider,
        ioDispatcher = Dispatchers.IO,
    )

    private val lifecycleLock = Any()
    private val secureRandom = SecureRandom()
    private val activeSockets: MutableSet<Socket> = ConcurrentHashMap.newKeySet()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var serverScope: CoroutineScope? = null

    @Volatile
    private var activeTokenBytes: ByteArray? = null

    private val _endpointFlow = MutableStateFlow<CastServerEndpoint?>(null)
    val endpointFlow: StateFlow<CastServerEndpoint?> = _endpointFlow.asStateFlow()

    val endpoint: CastServerEndpoint?
        get() = _endpointFlow.value

    val isRunning: Boolean
        get() = _endpointFlow.value != null && serverSocket?.isClosed == false

    fun start(): CastServerEndpoint? = synchronized(lifecycleLock) {
        val currentEndpoint = _endpointFlow.value
        val currentSocket = serverSocket
        if (currentEndpoint != null && currentSocket != null && !currentSocket.isClosed) {
            return currentEndpoint
        }

        val host = lanHostProvider.resolveLanIpv4()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val token = generateSessionToken()
        val tokenBytes = token.toByteArray(StandardCharsets.US_ASCII)

        val socket = try {
            ServerSocket(0, SERVER_BACKLOG, InetAddress.getByName(BIND_ADDRESS)).apply {
                reuseAddress = true
            }
        } catch (_: IOException) {
            return null
        }

        val newEndpoint = CastServerEndpoint(
            host = host,
            port = socket.localPort,
            token = token,
        )
        val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
        val sessionSemaphore = Semaphore(maxConcurrentConnections)

        serverSocket = socket
        serverScope = scope
        activeTokenBytes = tokenBytes
        _endpointFlow.value = newEndpoint

        scope.launch {
            acceptLoop(socket, scope, tokenBytes, sessionSemaphore)
        }

        return newEndpoint
    }

    fun stop(): Unit = synchronized(lifecycleLock) {
        val socketToClose = serverSocket
        val scopeToCancel = serverScope
        val tokenBytes = activeTokenBytes

        serverSocket = null
        serverScope = null
        activeTokenBytes = null
        _endpointFlow.value = null

        // Overwrite in-memory session token bytes.
        tokenBytes?.fill(0)

        runCatching { socketToClose?.close() }

        val socketsSnapshot = activeSockets.toList()
        activeSockets.clear()
        for (client in socketsSnapshot) {
            runCatching { client.close() }
        }

        scopeToCancel?.cancel()
    }

    private fun acceptLoop(
        listenSocket: ServerSocket,
        scope: CoroutineScope,
        expectedTokenBytes: ByteArray,
        connectionSemaphore: Semaphore,
    ) {
        while (!listenSocket.isClosed) {
            val clientSocket = try {
                listenSocket.accept()
            } catch (_: SocketException) {
                break
            } catch (_: IOException) {
                if (listenSocket.isClosed) break
                continue
            }

            if (!connectionSemaphore.tryAcquire()) {
                runCatching {
                    clientSocket.soTimeout = 2_000
                    val output = BufferedOutputStream(clientSocket.getOutputStream())
                    writeSimpleResponse(output, 503, "Service Unavailable")
                    clientSocket.close()
                }
                continue
            }

            val launched = if (serverSocket !== listenSocket) {
                false
            } else {
                activeSockets.add(clientSocket)
                if (serverSocket !== listenSocket) {
                    activeSockets.remove(clientSocket)
                    false
                } else {
                    true
                }
            }
            if (!launched) {
                runCatching { clientSocket.close() }
                connectionSemaphore.release()
                break
            }

            val job = scope.launch {
                try {
                    handleClient(clientSocket, expectedTokenBytes)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: SocketException) {
                    // Client disconnected / aborted stream (common during seek/stop).
                } catch (_: IOException) {
                    // Broken pipe or malformed client connection.
                }
            }
            job.invokeOnCompletion {
                activeSockets.remove(clientSocket)
                runCatching { clientSocket.close() }
                connectionSemaphore.release()
            }
        }
    }

    private suspend fun handleClient(
        socket: Socket,
        expectedTokenBytes: ByteArray,
    ) {
        socket.soTimeout = SOCKET_READ_TIMEOUT_MS
        socket.tcpNoDelay = true

        val input = BufferedInputStream(socket.getInputStream())
        val output = BufferedOutputStream(socket.getOutputStream())

        val request = try {
            readHttpRequest(input)
        } catch (_: HttpLineTooLongException) {
            writeSimpleResponse(output, 400, "Bad Request")
            return
        } ?: return

        if (request.method.isEmpty() || request.target.isEmpty()) {
            writeSimpleResponse(output, 400, "Bad Request")
            return
        }

        when (request.method) {
            "OPTIONS" -> {
                writeOptionsResponse(output)
                return
            }
            "GET", "HEAD" -> Unit
            else -> {
                writeMethodNotAllowedResponse(output)
                return
            }
        }

        val isHead = request.method == "HEAD"
        val route = parseRoute(request.target, expectedTokenBytes)
        if (route == null) {
            writeSimpleResponse(output, 404, "Not Found", includeBody = !isHead)
            return
        }

        when (route) {
            is ParsedRoute.Media -> serveMedia(
                output = output,
                trackId = route.trackId,
                rangeHeader = request.rangeHeader,
                isHead = isHead,
            )
            is ParsedRoute.Artwork -> serveArtwork(
                output = output,
                trackId = route.trackId,
                rangeHeader = request.rangeHeader,
                isHead = isHead,
            )
        }
    }

    private suspend fun serveMedia(
        output: OutputStream,
        trackId: Long,
        rangeHeader: String?,
        isHead: Boolean,
    ) {
        val stream = mediaSourceProvider.openMedia(trackId)
        if (stream == null) {
            writeSimpleResponse(output, 404, "Not Found", includeBody = !isHead)
            return
        }

        stream.use { media ->
            val totalLength = media.contentLength
            val supportsRanges = totalLength >= 0L

            if (rangeHeader != null) {
                when (val range = parseByteRange(rangeHeader, totalLength)) {
                    is ByteRangeResult.Satisfiable -> {
                        val contentLength = (range.endInclusive - range.start) + 1L
                        writeHeaders(
                            output = output,
                            statusCode = 206,
                            reason = "Partial Content",
                            contentType = media.mimeType,
                            contentLength = contentLength,
                            acceptRanges = "bytes",
                            contentRange = "bytes ${range.start}-${range.endInclusive}/$totalLength",
                            cacheControl = MEDIA_CACHE_CONTROL,
                        )
                        if (!isHead) {
                            media.transferTo(output, range.start, contentLength)
                        } else {
                            output.flush()
                        }
                        return
                    }
                    ByteRangeResult.Unsatisfiable -> {
                        val rangeTotal = if (totalLength >= 0L) totalLength.toString() else "*"
                        writeRangeNotSatisfiable(output, "bytes */$rangeTotal")
                        return
                    }
                    ByteRangeResult.Ignore -> {
                        // Fall through and send full 200 OK response.
                    }
                }
            }

            writeHeaders(
                output = output,
                statusCode = 200,
                reason = "OK",
                contentType = media.mimeType,
                contentLength = totalLength.takeIf { it >= 0L },
                acceptRanges = if (supportsRanges) "bytes" else "none",
                cacheControl = MEDIA_CACHE_CONTROL,
            )
            if (!isHead) {
                media.transferTo(output, startOffset = 0L, length = totalLength)
            } else {
                output.flush()
            }
        }
    }

    private suspend fun serveArtwork(
        output: OutputStream,
        trackId: Long,
        rangeHeader: String?,
        isHead: Boolean,
    ) {
        val art = artProvider.loadArt(trackId)
        if (art == null || art.bytes.isEmpty()) {
            writeSimpleResponse(output, 404, "Not Found", includeBody = !isHead)
            return
        }

        val totalLength = art.bytes.size.toLong()
        if (rangeHeader != null) {
            when (val range = parseByteRange(rangeHeader, totalLength)) {
                is ByteRangeResult.Satisfiable -> {
                    val start = range.start.toInt()
                    val length = ((range.endInclusive - range.start) + 1L).toInt()
                    writeHeaders(
                        output = output,
                        statusCode = 206,
                        reason = "Partial Content",
                        contentType = art.mimeType,
                        contentLength = length.toLong(),
                        acceptRanges = "bytes",
                        contentRange = "bytes ${range.start}-${range.endInclusive}/$totalLength",
                        cacheControl = ART_CACHE_CONTROL,
                    )
                    if (!isHead) {
                        output.write(art.bytes, start, length)
                    }
                    output.flush()
                    return
                }
                ByteRangeResult.Unsatisfiable -> {
                    writeRangeNotSatisfiable(output, "bytes */$totalLength")
                    return
                }
                ByteRangeResult.Ignore -> Unit
            }
        }

        writeHeaders(
            output = output,
            statusCode = 200,
            reason = "OK",
            contentType = art.mimeType,
            contentLength = totalLength,
            acceptRanges = "bytes",
            cacheControl = ART_CACHE_CONTROL,
        )
        if (!isHead) {
            output.write(art.bytes)
        }
        output.flush()
    }

    private fun readHttpRequest(input: BufferedInputStream): ParsedHttpRequest? {
        val requestLine = readHttpLine(input) ?: return null
        if (requestLine.isEmpty()) return null

        val parts = requestLine.split(' ')
        if (parts.size < 2) {
            return ParsedHttpRequest(method = "", target = "", rangeHeader = null)
        }

        val method = parts[0].uppercase(Locale.ROOT)
        val target = parts[1]
        var rangeHeader: String? = null
        var headerCount = 0

        while (true) {
            val line = readHttpLine(input) ?: break
            if (line.isEmpty()) break
            headerCount++
            if (headerCount > MAX_HEADER_COUNT) {
                throw HttpLineTooLongException()
            }
            val colonIdx = line.indexOf(':')
            if (colonIdx <= 0) continue
            val name = line.substring(0, colonIdx).trim()
            if (name.equals("Range", ignoreCase = true)) {
                rangeHeader = line.substring(colonIdx + 1).trim()
            }
        }

        return ParsedHttpRequest(
            method = method,
            target = target,
            rangeHeader = rangeHeader,
        )
    }

    private fun readHttpLine(input: BufferedInputStream): String? {
        val out = ByteArrayOutputStream(128)
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (out.size() == 0) null else out.toString(StandardCharsets.ISO_8859_1.name())
            }
            if (b == '\n'.code) {
                break
            }
            if (b == '\r'.code) {
                input.mark(1)
                val next = input.read()
                if (next != '\n'.code && next != -1) {
                    input.reset()
                }
                break
            }
            if (out.size() >= MAX_HEADER_LINE_LENGTH) {
                throw HttpLineTooLongException()
            }
            out.write(b)
        }
        return out.toString(StandardCharsets.ISO_8859_1.name())
    }

    private fun writeOptionsResponse(output: OutputStream) {
        val sb = StringBuilder(256)
        sb.append("HTTP/1.1 204 No Content\r\n")
        appendCorsHeaders(sb)
        sb.append("Content-Length: 0\r\n")
        sb.append("Connection: close\r\n\r\n")
        output.write(sb.toString().toByteArray(StandardCharsets.ISO_8859_1))
        output.flush()
    }

    private fun writeMethodNotAllowedResponse(output: OutputStream) {
        val body = "Method Not Allowed\n".toByteArray(StandardCharsets.UTF_8)
        val sb = StringBuilder(256)
        sb.append("HTTP/1.1 405 Method Not Allowed\r\n")
        sb.append("Allow: GET, HEAD, OPTIONS\r\n")
        sb.append("Content-Type: text/plain; charset=utf-8\r\n")
        sb.append("Content-Length: ").append(body.size).append("\r\n")
        appendCorsHeaders(sb)
        sb.append("Connection: close\r\n\r\n")
        output.write(sb.toString().toByteArray(StandardCharsets.ISO_8859_1))
        output.write(body)
        output.flush()
    }

    private fun writeRangeNotSatisfiable(output: OutputStream, contentRange: String) {
        val sb = StringBuilder(256)
        sb.append("HTTP/1.1 416 Range Not Satisfiable\r\n")
        sb.append("Content-Range: ").append(contentRange).append("\r\n")
        sb.append("Content-Length: 0\r\n")
        appendCorsHeaders(sb)
        sb.append("Connection: close\r\n\r\n")
        output.write(sb.toString().toByteArray(StandardCharsets.ISO_8859_1))
        output.flush()
    }

    private fun writeSimpleResponse(
        output: OutputStream,
        statusCode: Int,
        reason: String,
        includeBody: Boolean = true,
    ) {
        val body = "$reason\n".toByteArray(StandardCharsets.UTF_8)
        val sb = StringBuilder(256)
        sb.append("HTTP/1.1 ").append(statusCode).append(' ').append(reason).append("\r\n")
        sb.append("Content-Type: text/plain; charset=utf-8\r\n")
        sb.append("Content-Length: ").append(body.size).append("\r\n")
        appendCorsHeaders(sb)
        sb.append("Connection: close\r\n\r\n")
        output.write(sb.toString().toByteArray(StandardCharsets.ISO_8859_1))
        if (includeBody) {
            output.write(body)
        }
        output.flush()
    }

    private fun writeHeaders(
        output: OutputStream,
        statusCode: Int,
        reason: String,
        contentType: String,
        contentLength: Long?,
        acceptRanges: String,
        contentRange: String? = null,
        cacheControl: String? = null,
    ) {
        val sb = StringBuilder(384)
        sb.append("HTTP/1.1 ").append(statusCode).append(' ').append(reason).append("\r\n")
        sb.append("Content-Type: ").append(contentType).append("\r\n")
        sb.append("Accept-Ranges: ").append(acceptRanges).append("\r\n")
        if (contentLength != null) {
            sb.append("Content-Length: ").append(contentLength).append("\r\n")
        }
        if (contentRange != null) {
            sb.append("Content-Range: ").append(contentRange).append("\r\n")
        }
        if (cacheControl != null) {
            sb.append("Cache-Control: ").append(cacheControl).append("\r\n")
        }
        appendCorsHeaders(sb)
        sb.append("Connection: close\r\n\r\n")
        output.write(sb.toString().toByteArray(StandardCharsets.ISO_8859_1))
    }

    private fun appendCorsHeaders(sb: StringBuilder) {
        sb.append("Access-Control-Allow-Origin: *\r\n")
        sb.append("Access-Control-Allow-Methods: GET, HEAD, OPTIONS\r\n")
        sb.append("Access-Control-Allow-Headers: Range, Content-Type\r\n")
        sb.append("Access-Control-Expose-Headers: Content-Length, Content-Range, Accept-Ranges\r\n")
    }

    private fun generateSessionToken(): String {
        val bytes = ByteArray(TOKEN_BYTE_LENGTH)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString(separator = "") { b ->
            val v = b.toInt() and 0xFF
            HEX_CHARS[v ushr 4].toString() + HEX_CHARS[v and 0x0F]
        }
    }

    private class HttpLineTooLongException : IOException()

    private data class ParsedHttpRequest(
        val method: String,
        val target: String,
        val rangeHeader: String?,
    )

    internal sealed interface ParsedRoute {
        data class Media(val trackId: Long) : ParsedRoute
        data class Artwork(val trackId: Long) : ParsedRoute
    }

    internal sealed interface ByteRangeResult {
        data class Satisfiable(val start: Long, val endInclusive: Long) : ByteRangeResult
        data object Unsatisfiable : ByteRangeResult
        data object Ignore : ByteRangeResult
    }

    internal companion object {
        private const val BIND_ADDRESS = "0.0.0.0"
        private const val SERVER_BACKLOG = 50
        private const val TOKEN_BYTE_LENGTH = 16 // 128-bit session token
        private const val SOCKET_READ_TIMEOUT_MS = 15_000
        private const val MAX_HEADER_LINE_LENGTH = 4096
        private const val MAX_HEADER_COUNT = 64
        private const val DEFAULT_MAX_CONCURRENT_CONNECTIONS = 24
        private const val MEDIA_CACHE_CONTROL = "no-store"
        private const val ART_CACHE_CONTROL = "private, max-age=300"
        private const val HEX_CHARS = "0123456789abcdef"

        private val resourceIdRegex = Regex("^([0-9]{1,19})(?:\\.[a-zA-Z0-9]{1,8})?$")
        private val singleRangeRegex = Regex("^bytes=(\\d*)-(\\d*)$")

        fun parseRoute(rawTarget: String, expectedTokenBytes: ByteArray): ParsedRoute? {
            if (!rawTarget.startsWith("/")) return null
            val path = rawTarget.substringBefore('?').substringBefore('#')
            if (path.isEmpty() || path.contains("..") || path.contains('\\') || path.contains("//")) {
                return null
            }
            val lowerPath = path.lowercase(Locale.ROOT)
            if (lowerPath.contains("%2e") ||
                lowerPath.contains("%2f") ||
                lowerPath.contains("%5c") ||
                lowerPath.contains("%00") ||
                path.indexOf('\u0000') >= 0
            ) {
                return null
            }

            // Expected exact structure: /<route>/<token>/<trackId>[.<ext>]
            val segments = path.substring(1).split('/')
            if (segments.size != 3) return null

            val routeName = segments[0]
            val providedToken = segments[1]
            val resource = segments[2]

            val providedTokenBytes = providedToken.toByteArray(StandardCharsets.US_ASCII)
            if (!MessageDigest.isEqual(providedTokenBytes, expectedTokenBytes)) {
                return null
            }

            val match = resourceIdRegex.matchEntire(resource) ?: return null
            val trackId = match.groupValues[1].toLongOrNull()?.takeIf { it > 0L } ?: return null

            return when (routeName) {
                "media" -> ParsedRoute.Media(trackId)
                "art" -> ParsedRoute.Artwork(trackId)
                else -> null
            }
        }

        fun parseByteRange(rawRangeHeader: String, totalLength: Long): ByteRangeResult {
            val trimmed = rawRangeHeader.trim()
            if (!trimmed.startsWith("bytes=", ignoreCase = true)) {
                return ByteRangeResult.Ignore
            }
            val spec = trimmed.substring(6).trim()
            // Multi-range requests are not needed for Cast; serve full 200 per RFC 9110.
            if (spec.contains(',')) {
                return ByteRangeResult.Ignore
            }
            if (totalLength <= 0L) {
                return ByteRangeResult.Unsatisfiable
            }

            val normalized = "bytes=$spec".lowercase(Locale.ROOT)
            val match = singleRangeRegex.matchEntire(normalized) ?: return ByteRangeResult.Unsatisfiable
            val startStr = match.groupValues[1]
            val endStr = match.groupValues[2]

            return when {
                startStr.isEmpty() && endStr.isEmpty() -> ByteRangeResult.Unsatisfiable
                startStr.isEmpty() -> {
                    val suffixLength = endStr.toLongOrNull() ?: return ByteRangeResult.Unsatisfiable
                    if (suffixLength <= 0L) return ByteRangeResult.Unsatisfiable
                    val start = maxOf(0L, totalLength - suffixLength)
                    ByteRangeResult.Satisfiable(start = start, endInclusive = totalLength - 1L)
                }
                endStr.isEmpty() -> {
                    val start = startStr.toLongOrNull() ?: return ByteRangeResult.Unsatisfiable
                    if (start >= totalLength) return ByteRangeResult.Unsatisfiable
                    ByteRangeResult.Satisfiable(start = start, endInclusive = totalLength - 1L)
                }
                else -> {
                    val start = startStr.toLongOrNull() ?: return ByteRangeResult.Unsatisfiable
                    val requestedEnd = endStr.toLongOrNull() ?: return ByteRangeResult.Unsatisfiable
                    if (start > requestedEnd || start >= totalLength) {
                        return ByteRangeResult.Unsatisfiable
                    }
                    val end = minOf(requestedEnd, totalLength - 1L)
                    ByteRangeResult.Satisfiable(start = start, endInclusive = end)
                }
            }
        }
    }
}
