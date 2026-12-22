package dev.imashk.sono.core.media.cast

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger

class LocalCastMediaServerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var mediaFile: File
    private lateinit var mediaBytes: ByteArray
    private lateinit var artBytes: ByteArray
    private val mediaOpenCount = AtomicInteger(0)
    private val artLoadCount = AtomicInteger(0)

    private lateinit var server: LocalCastMediaServer
    private lateinit var endpoint: CastServerEndpoint

    @Before
    fun setUp() {
        // 192 KB deterministic payload spanning multiple 64 KB stream chunks.
        mediaBytes = ByteArray(192 * 1024) { idx -> (idx * 31 + 7).toByte() }
        mediaFile = tempFolder.newFile("sample.flac").apply {
            writeBytes(mediaBytes)
        }
        // Valid JPEG magic header bytes followed by deterministic data.
        artBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) +
            ByteArray(2048) { idx -> (idx and 0xFF).toByte() }

        mediaOpenCount.set(0)
        artLoadCount.set(0)

        server = LocalCastMediaServer(
            mediaSourceProvider = CastMediaSourceProvider { trackId ->
                mediaOpenCount.incrementAndGet()
                if (trackId != 42L) return@CastMediaSourceProvider null
                val raf = RandomAccessFile(mediaFile, "r")
                FileChannelCastMediaStream(
                    channel = raf.channel,
                    mimeType = "audio/flac",
                    contentLength = mediaBytes.size.toLong(),
                    onClose = { raf.close() },
                )
            },
            artProvider = CastArtProvider { trackId ->
                artLoadCount.incrementAndGet()
                if (trackId != 42L) return@CastArtProvider null
                CastArtPayload(bytes = artBytes, mimeType = "image/jpeg")
            },
            lanHostProvider = LanHostProvider { "127.0.0.1" },
        )
        endpoint = checkNotNull(server.start())
    }

    @After
    fun tearDown() {
        server.stop()
    }

    @Test
    fun `start returns fresh 128-bit hex token and null when no LAN IP`() {
        assertEquals(32, endpoint.token.length)
        assertTrue(endpoint.token.matches(Regex("^[0-9a-f]{32}$")))
        assertEquals(endpoint, server.start()) // idempotent while running

        server.stop()
        assertFalse(server.isRunning)
        assertNull(server.endpoint)

        val secondEndpoint = checkNotNull(server.start())
        assertNotEquals(endpoint.token, secondEndpoint.token)

        val offlineServer = LocalCastMediaServer(
            mediaSourceProvider = { null },
            artProvider = { null },
            lanHostProvider = { null },
        )
        assertNull(offlineServer.start())
        assertFalse(offlineServer.isRunning)
    }

    @Test
    fun `GET media returns 200 with full bytes and Cast headers`() {
        val url = endpoint.mediaUrl(trackId = 42L, fileExtension = "flac")
        val response = sendRawHttp("GET", pathOf(url))

        assertEquals(200, response.statusCode)
        assertEquals("audio/flac", response.header("content-type"))
        assertEquals("bytes", response.header("accept-ranges"))
        assertEquals(mediaBytes.size.toString(), response.header("content-length"))
        assertEquals("close", response.header("connection"))
        assertCorsHeaders(response)
        assertArrayEquals(mediaBytes, response.body)
    }

    @Test
    fun `GET media without extension also serves track`() {
        val response = sendRawHttp("GET", "/media/${endpoint.token}/42")
        assertEquals(200, response.statusCode)
        assertEquals("audio/flac", response.header("content-type"))
        assertArrayEquals(mediaBytes, response.body)
    }

    @Test
    fun `HEAD media returns identical headers without body`() {
        val url = endpoint.mediaUrl(trackId = 42L, fileExtension = "flac")
        val response = sendRawHttp("HEAD", pathOf(url))

        assertEquals(200, response.statusCode)
        assertEquals("audio/flac", response.header("content-type"))
        assertEquals("bytes", response.header("accept-ranges"))
        assertEquals(mediaBytes.size.toString(), response.header("content-length"))
        assertCorsHeaders(response)
        assertEquals(0, response.body.size)
    }

    @Test
    fun `OPTIONS preflight returns 204 with CORS headers`() {
        val url = endpoint.mediaUrl(trackId = 42L, fileExtension = "flac")
        val response = sendRawHttp("OPTIONS", pathOf(url))

        assertEquals(204, response.statusCode)
        assertCorsHeaders(response)
        assertEquals(0, response.body.size)
    }

    @Test
    fun `Range start-end returns 206 with exact slice`() {
        val start = 1000
        val end = 70_000 // crosses 64 KB chunk boundary
        val url = endpoint.mediaUrl(trackId = 42L, fileExtension = "flac")
        val response = sendRawHttp(
            method = "GET",
            path = pathOf(url),
            headers = mapOf("Range" to "bytes=$start-$end"),
        )

        assertEquals(206, response.statusCode)
        assertEquals("bytes $start-$end/${mediaBytes.size}", response.header("content-range"))
        assertEquals((end - start + 1).toString(), response.header("content-length"))
        assertEquals("bytes", response.header("accept-ranges"))
        assertCorsHeaders(response)
        assertArrayEquals(mediaBytes.copyOfRange(start, end + 1), response.body)
    }

    @Test
    fun `Range open-ended returns 206 from start to EOF`() {
        val start = mediaBytes.size - 512
        val url = endpoint.mediaUrl(trackId = 42L, fileExtension = "flac")
        val response = sendRawHttp(
            method = "GET",
            path = pathOf(url),
            headers = mapOf("Range" to "bytes=$start-"),
        )

        assertEquals(206, response.statusCode)
        assertEquals("bytes $start-${mediaBytes.size - 1}/${mediaBytes.size}", response.header("content-range"))
        assertEquals("512", response.header("content-length"))
        assertArrayEquals(mediaBytes.copyOfRange(start, mediaBytes.size), response.body)
    }

    @Test
    fun `Range suffix returns 206 with last N bytes`() {
        val suffix = 1024
        val start = mediaBytes.size - suffix
        val url = endpoint.mediaUrl(trackId = 42L, fileExtension = "flac")
        val response = sendRawHttp(
            method = "GET",
            path = pathOf(url),
            headers = mapOf("Range" to "bytes=-$suffix"),
        )

        assertEquals(206, response.statusCode)
        assertEquals("bytes $start-${mediaBytes.size - 1}/${mediaBytes.size}", response.header("content-range"))
        assertEquals(suffix.toString(), response.header("content-length"))
        assertArrayEquals(mediaBytes.copyOfRange(start, mediaBytes.size), response.body)
    }

    @Test
    fun `Range end past EOF is clamped to total minus one`() {
        val start = mediaBytes.size - 128
        val url = endpoint.mediaUrl(trackId = 42L, fileExtension = "flac")
        val response = sendRawHttp(
            method = "GET",
            path = pathOf(url),
            headers = mapOf("Range" to "bytes=$start-${mediaBytes.size + 9999}"),
        )

        assertEquals(206, response.statusCode)
        assertEquals("bytes $start-${mediaBytes.size - 1}/${mediaBytes.size}", response.header("content-range"))
        assertEquals("128", response.header("content-length"))
        assertArrayEquals(mediaBytes.copyOfRange(start, mediaBytes.size), response.body)
    }

    @Test
    fun `out-of-range and invalid byte ranges return 416`() {
        val url = endpoint.mediaUrl(trackId = 42L, fileExtension = "flac")
        val invalidRanges = listOf(
            "bytes=${mediaBytes.size}-",
            "bytes=${mediaBytes.size + 100}-${mediaBytes.size + 200}",
            "bytes=500-100",
            "bytes=-0",
            "bytes=-",
        )
        for (range in invalidRanges) {
            val response = sendRawHttp(
                method = "GET",
                path = pathOf(url),
                headers = mapOf("Range" to range),
            )
            assertEquals("Expected 416 for Range: $range", 416, response.statusCode)
            assertEquals("bytes */${mediaBytes.size}", response.header("content-range"))
            assertCorsHeaders(response)
        }
    }

    @Test
    fun `HEAD with Range returns 206 headers without body`() {
        val url = endpoint.mediaUrl(trackId = 42L, fileExtension = "flac")
        val response = sendRawHttp(
            method = "HEAD",
            path = pathOf(url),
            headers = mapOf("Range" to "bytes=10-25"),
        )

        assertEquals(206, response.statusCode)
        assertEquals("bytes 10-25/${mediaBytes.size}", response.header("content-range"))
        assertEquals("16", response.header("content-length"))
        assertEquals(0, response.body.size)
    }

    @Test
    fun `bad or missing token returns 404 without invoking providers`() {
        val badToken = "0".repeat(32)
        val paths = listOf(
            "/media/$badToken/42.flac",
            "/art/$badToken/42.jpg",
            "/media/42.flac",
            "/media//42.flac",
            "/media/${endpoint.token.dropLast(1)}/42.flac",
            "/media/${endpoint.token}x/42.flac",
        )
        for (path in paths) {
            val response = sendRawHttp("GET", path)
            assertEquals("Expected 404 for $path", 404, response.statusCode)
            assertCorsHeaders(response)
        }
        assertEquals(0, mediaOpenCount.get())
        assertEquals(0, artLoadCount.get())
    }

    @Test
    fun `path traversal and malformed paths return 404`() {
        val traversalPaths = listOf(
            "/media/${endpoint.token}/../42.flac",
            "/media/${endpoint.token}/42.flac/extra",
            "/media/${endpoint.token}/%2e%2e/42.flac",
            "/media/${endpoint.token}/42%2f.flac",
            "/media/${endpoint.token}/42\\foo.flac",
            "/media/${endpoint.token}/42%00.flac",
            "/media//${endpoint.token}/42.flac",
            "/unknown/${endpoint.token}/42.flac",
            "/media/${endpoint.token}/notanumber.flac",
            "/media/${endpoint.token}/0.flac",
            "/media/${endpoint.token}/-5.flac",
            "/media/${endpoint.token}/42.flac.exe",
        )
        for (path in traversalPaths) {
            val response = sendRawHttp("GET", path)
            assertEquals("Expected 404 for $path", 404, response.statusCode)
        }
        assertEquals(0, mediaOpenCount.get())
        assertEquals(0, artLoadCount.get())
    }

    @Test
    fun `unknown track id with valid token returns 404`() {
        val mediaRes = sendRawHttp("GET", endpoint.mediaUrl(trackId = 999L, fileExtension = "mp3").let(::pathOf))
        assertEquals(404, mediaRes.statusCode)
        assertCorsHeaders(mediaRes)

        val headMediaRes = sendRawHttp("HEAD", endpoint.mediaUrl(trackId = 999L, fileExtension = "mp3").let(::pathOf))
        assertEquals(404, headMediaRes.statusCode)
        assertEquals(0, headMediaRes.body.size)
        assertCorsHeaders(headMediaRes)

        val headBadRoute = sendRawHttp("HEAD", "/media/invalid-token/42.flac")
        assertEquals(404, headBadRoute.statusCode)
        assertEquals(0, headBadRoute.body.size)
        assertCorsHeaders(headBadRoute)

        val artRes = sendRawHttp("GET", endpoint.artworkUrl(trackId = 999L).let(::pathOf))
        assertEquals(404, artRes.statusCode)
        assertCorsHeaders(artRes)

        val headArtRes = sendRawHttp("HEAD", endpoint.artworkUrl(trackId = 999L).let(::pathOf))
        assertEquals(404, headArtRes.statusCode)
        assertEquals(0, headArtRes.body.size)
        assertCorsHeaders(headArtRes)
    }

    @Test
    fun `unsupported HTTP method returns 405`() {
        val response = sendRawHttp("POST", pathOf(endpoint.mediaUrl(trackId = 42L, fileExtension = "flac")))
        assertEquals(405, response.statusCode)
        assertEquals("GET, HEAD, OPTIONS", response.header("allow"))
        assertCorsHeaders(response)
    }

    @Test
    fun `artwork endpoint serves bytes with cache-control and CORS`() {
        val artUrl = endpoint.artworkUrl(trackId = 42L, revision = 12345L)
        val conn = URI(artUrl).toURL().openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "GET"
            assertEquals(200, conn.responseCode)
            assertEquals("image/jpeg", conn.contentType)
            assertEquals("private, max-age=300", conn.getHeaderField("Cache-Control"))
            assertEquals("*", conn.getHeaderField("Access-Control-Allow-Origin"))
            val body = conn.inputStream.readBytes()
            assertArrayEquals(artBytes, body)
        } finally {
            conn.disconnect()
        }

        val headRes = sendRawHttp("HEAD", "/art/${endpoint.token}/42.jpg")
        assertEquals(200, headRes.statusCode)
        assertEquals("image/jpeg", headRes.header("content-type"))
        assertEquals("private, max-age=300", headRes.header("cache-control"))
        assertEquals(artBytes.size.toString(), headRes.header("content-length"))
        assertEquals(0, headRes.body.size)
    }

    @Test
    fun `concurrent range and art requests complete accurately`() {
        runBlocking {
            val jobs = (0 until 12).map { index ->
                async(Dispatchers.IO) {
                    if (index % 3 == 0) {
                        val res = sendRawHttp("GET", "/art/${endpoint.token}/42.jpg")
                        assertEquals(200, res.statusCode)
                        assertArrayEquals(artBytes, res.body)
                    } else {
                        val start = index * 4096
                        val end = start + 8191
                        val res = sendRawHttp(
                            method = "GET",
                            path = "/media/${endpoint.token}/42.flac",
                            headers = mapOf("Range" to "bytes=$start-$end"),
                        )
                        assertEquals(206, res.statusCode)
                        assertArrayEquals(mediaBytes.copyOfRange(start, end + 1), res.body)
                    }
                }
            }
            jobs.awaitAll()
        }
    }

    @Test
    fun `client aborting mid-stream leaves server healthy for subsequent requests`() {
        Socket().use { socket ->
            socket.soTimeout = 2_000
            socket.connect(InetSocketAddress("127.0.0.1", endpoint.port), 2_000)
            val req = "GET /media/${endpoint.token}/42.flac HTTP/1.1\r\n" +
                "Host: 127.0.0.1:${endpoint.port}\r\n" +
                "Connection: close\r\n\r\n"
            socket.getOutputStream().write(req.toByteArray(StandardCharsets.ISO_8859_1))
            socket.getOutputStream().flush()
            // Read only a small slice then abruptly close socket.
            val chunk = ByteArray(128)
            socket.getInputStream().read(chunk)
        }

        val followUp = sendRawHttp(
            method = "GET",
            path = "/media/${endpoint.token}/42.flac",
            headers = mapOf("Range" to "bytes=0-63"),
        )
        assertEquals(206, followUp.statusCode)
        assertArrayEquals(mediaBytes.copyOfRange(0, 64), followUp.body)
    }

    @Test
    fun `stop immediately releases server socket`() {
        val port = endpoint.port
        assertTrue(server.isRunning)

        server.stop()
        assertFalse(server.isRunning)

        val refused = try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress("127.0.0.1", port), 1_000)
            }
            false
        } catch (_: IOException) {
            true
        }
        assertTrue("Expected port $port to refuse connections after stop()", refused)
    }

    @Test
    fun `CastMimeTypes resolves audio and image types safely`() {
        assertEquals("audio/flac", CastMimeTypes.resolveAudioMimeType("flac", null))
        assertEquals("audio/flac", CastMimeTypes.resolveAudioMimeType("FLAC", "application/octet-stream"))
        assertEquals("audio/flac", CastMimeTypes.resolveAudioMimeType(null, "audio/x-flac"))
        assertEquals("audio/mpeg", CastMimeTypes.resolveAudioMimeType("mp3", null))
        assertEquals("audio/mp4", CastMimeTypes.resolveAudioMimeType("m4a", null))
        assertEquals("audio/opus", CastMimeTypes.resolveAudioMimeType("ogg", "audio/ogg; codecs=opus"))
        assertEquals("audio/wav", CastMimeTypes.resolveAudioMimeType(null, "audio/x-wav"))
        assertEquals("audio/webm", CastMimeTypes.resolveAudioMimeType("webm", null))
        assertEquals("audio/aac", CastMimeTypes.resolveAudioMimeType("aac", null))
        assertEquals("flac", CastMimeTypes.safeExtensionFor(".FLAC"))
        assertEquals("m4a", CastMimeTypes.safeExtensionFor(null, "audio/mp4"))
        assertNull(CastMimeTypes.safeExtensionFor("../mp3"))
        assertEquals("image/png", CastMimeTypes.resolveImageMimeType(null, byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)))
        assertEquals("image/jpeg", CastMimeTypes.resolveImageMimeType("image/jpg"))
        assertEquals("jpg", CastMimeTypes.imageExtensionForMimeType("image/jpeg"))
    }

    @Test
    fun `LanAddressResolver prefers wifi or ethernet site-local IPv4`() {
        val candidates = listOf(
            LanAddressResolver.LanIpv4Candidate("10.0.2.15", "rmnet0", isSiteLocal = true, isUsable = true, isPreferredTransport = false),
            LanAddressResolver.LanIpv4Candidate("192.168.1.42", "wlan0", isSiteLocal = true, isUsable = true, isPreferredTransport = true),
            LanAddressResolver.LanIpv4Candidate("169.254.1.2", "wlan0", isSiteLocal = false, isUsable = false, isPreferredTransport = true),
            LanAddressResolver.LanIpv4Candidate("127.0.0.1", "lo", isSiteLocal = false, isUsable = false, isPreferredTransport = false),
        )
        assertEquals("192.168.1.42", LanAddressResolver.selectBestLanIpv4(candidates))
    }

    private fun assertCorsHeaders(response: RawHttpResponse) {
        assertEquals("*", response.header("access-control-allow-origin"))
        assertEquals("GET, HEAD, OPTIONS", response.header("access-control-allow-methods"))
        assertEquals("Range, Content-Type", response.header("access-control-allow-headers"))
        assertEquals("Content-Length, Content-Range, Accept-Ranges", response.header("access-control-expose-headers"))
    }

    private fun pathOf(url: String): String {
        val uri = URI(url)
        return if (uri.rawQuery != null) "${uri.rawPath}?${uri.rawQuery}" else uri.rawPath
    }

    private fun sendRawHttp(
        method: String,
        path: String,
        headers: Map<String, String> = emptyMap(),
    ): RawHttpResponse {
        Socket().use { socket ->
            socket.soTimeout = 5_000
            socket.connect(InetSocketAddress("127.0.0.1", endpoint.port), 2_000)
            val out: OutputStream = socket.getOutputStream()
            val req = buildString {
                append("$method $path HTTP/1.1\r\n")
                append("Host: 127.0.0.1:${endpoint.port}\r\n")
                headers.forEach { (k, v) -> append("$k: $v\r\n") }
                append("Connection: close\r\n\r\n")
            }
            out.write(req.toByteArray(StandardCharsets.ISO_8859_1))
            out.flush()

            val raw = socket.getInputStream().readBytes()
            val separator = "\r\n\r\n".toByteArray(StandardCharsets.ISO_8859_1)
            val splitIndex = indexOfBytes(raw, separator)
            check(splitIndex >= 0) { "Malformed HTTP response: ${String(raw, StandardCharsets.ISO_8859_1)}" }

            val headerText = String(raw, 0, splitIndex, StandardCharsets.ISO_8859_1)
            val body = raw.copyOfRange(splitIndex + separator.size, raw.size)
            val lines = headerText.split("\r\n")
            val statusCode = lines.first().split(' ')[1].toInt()
            val parsedHeaders = linkedMapOf<String, String>()
            for (line in lines.drop(1)) {
                val idx = line.indexOf(':')
                if (idx > 0) {
                    parsedHeaders[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                }
            }
            return RawHttpResponse(statusCode, parsedHeaders, body)
        }
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray): Int {
        outer@ for (i in 0..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private data class RawHttpResponse(
        val statusCode: Int,
        val headers: Map<String, String>,
        val body: ByteArray,
    ) {
        fun header(name: String): String? = headers[name.lowercase()]
    }
}
