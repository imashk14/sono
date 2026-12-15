package dev.imashk.sono.core.data.metadata

import dev.imashk.sono.core.model.AppBuildInfo
import dev.imashk.sono.core.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

sealed interface LrclibFetchResult {
    data class Found(
        val rawLyrics: String,
        val isSynced: Boolean,
    ) : LrclibFetchResult

    data object NotFound : LrclibFetchResult

    data class Error(val message: String) : LrclibFetchResult
}

@Serializable
internal data class LrclibRecord(
    val id: Long = 0L,
    val trackName: String? = null,
    val artistName: String? = null,
    val albumName: String? = null,
    val duration: Double? = null,
    val instrumental: Boolean = false,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
)

@Singleton
class LrclibClient @Inject constructor(
    private val appBuildInfo: AppBuildInfo,
) {
    constructor() : this(AppBuildInfo("0.1.0"))
    private val trackMutexes = ConcurrentHashMap<Long, Mutex>()
    private val recentResults = ConcurrentHashMap<Long, Pair<Long, LrclibFetchResult>>()

    suspend fun fetchLyrics(track: Track): LrclibFetchResult = withContext(Dispatchers.IO) {
        val title = track.title.trim()
        val artist = primaryArtistForLookup(track)
        if (title.isEmpty() || artist.isEmpty()) {
            return@withContext LrclibFetchResult.NotFound
        }

        val mutex = trackMutexes.getOrPut(track.id) { Mutex() }
        mutex.withLock {
            currentCoroutineContext().ensureActive()
            val now = System.currentTimeMillis()
            val cached = recentResults[track.id]
            if (cached != null && now - cached.first <= DEBOUNCE_WINDOW_MS) {
                return@withLock cached.second
            }

            val result = performFetch(track = track, title = title, artist = artist)
            if (result !is LrclibFetchResult.Error) {
                recentResults[track.id] = System.currentTimeMillis() to result
            }
            result
        }
    }

    private suspend fun performFetch(
        track: Track,
        title: String,
        artist: String,
    ): LrclibFetchResult {
        val album = track.albumTitle.trim().takeUnless {
            it.isEmpty() || it.equals("Unknown Album", ignoreCase = true)
        }
        val durationSec = if (track.durationMs > 0L) {
            ((track.durationMs + 500L) / 1000L).toInt().takeIf { it > 0 }
        } else {
            null
        }

        // 1. Exact lookup via /api/get
        val getUrl = buildGetUrl(
            trackName = title,
            artistName = artist,
            albumName = album,
            durationSec = durationSec,
        )
        when (val exactResponse = executeGet(getUrl)) {
            is HttpResponse.Success -> {
                val record = parseSingleRecord(exactResponse.body)
                if (record != null) {
                    val extracted = extractLyrics(record)
                    if (extracted != null) {
                        return extracted
                    }
                    if (record.instrumental) {
                        return LrclibFetchResult.NotFound
                    }
                }
            }

            is HttpResponse.NotFound -> {
                // Fall through to /api/search
            }

            is HttpResponse.Failure -> {
                return LrclibFetchResult.Error(exactResponse.message)
            }
        }

        // 2. Fallback lookup via /api/search
        val searchUrl = buildSearchUrl(
            trackName = title,
            artistName = artist,
        )
        return when (val searchResponse = executeGet(searchUrl)) {
            is HttpResponse.Success -> {
                val records = parseSearchRecords(searchResponse.body)
                val best = selectBestMatch(
                    records = records,
                    targetDurationSec = durationSec,
                    targetAlbum = album,
                )
                if (best != null) {
                    extractLyrics(best) ?: LrclibFetchResult.NotFound
                } else {
                    LrclibFetchResult.NotFound
                }
            }

            is HttpResponse.NotFound -> LrclibFetchResult.NotFound
            is HttpResponse.Failure -> LrclibFetchResult.Error(searchResponse.message)
        }
    }

    private suspend fun executeGet(urlString: String): HttpResponse {
        currentCoroutineContext().ensureActive()
        var connection: HttpURLConnection? = null
        return try {
            val userAgent = "Sono/${appBuildInfo.versionName} (https://github.com/imashk14/sono)"
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "application/json")
            }
            val code = connection.responseCode
            currentCoroutineContext().ensureActive()
            when {
                code in 200..299 -> {
                    val body = readCappedText(connection)
                    HttpResponse.Success(body)
                }

                code == HttpURLConnection.HTTP_NOT_FOUND -> HttpResponse.NotFound
                else -> HttpResponse.Failure("LRCLIB returned HTTP $code")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            HttpResponse.Failure(e.message ?: "Network error while fetching lyrics")
        } catch (e: Exception) {
            HttpResponse.Failure(e.message ?: "Unexpected error while fetching lyrics")
        } finally {
            connection?.disconnect()
        }
    }

    private fun readCappedText(connection: HttpURLConnection): String {
        connection.inputStream.use { stream ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            val out = ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_RESPONSE_BYTES) {
                    throw IOException("LRCLIB response exceeded 1 MB limit")
                }
                out.write(buffer, 0, read)
            }
            return out.toByteArray().toString(Charsets.UTF_8)
        }
    }

    private sealed interface HttpResponse {
        data class Success(val body: String) : HttpResponse
        data object NotFound : HttpResponse
        data class Failure(val message: String) : HttpResponse
    }

    companion object {
        private const val BASE_URL = "https://lrclib.net/api"
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 8_000
        private const val MAX_DURATION_DELTA_SEC = 5.0
        private const val MAX_RESPONSE_BYTES = 1024 * 1024
        private const val DEBOUNCE_WINDOW_MS = 5_000L

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

        internal fun primaryArtistForLookup(track: Track): String {
            val firstListed = track.artists.firstOrNull { it.isNotBlank() }?.trim()
            val candidate = firstListed
                ?: track.artistsDisplay.trim().takeUnless {
                    it.isEmpty() || it.equals("Unknown Artist", ignoreCase = true)
                }
                ?: track.albumArtist?.trim().orEmpty()
            return candidate.takeUnless { it.equals("Unknown Artist", ignoreCase = true) }.orEmpty()
        }

        internal fun buildGetUrl(
            trackName: String,
            artistName: String,
            albumName: String?,
            durationSec: Int?,
        ): String {
            val params = ArrayList<String>(4)
            params.add("track_name=${encode(trackName)}")
            params.add("artist_name=${encode(artistName)}")
            if (!albumName.isNullOrBlank()) {
                params.add("album_name=${encode(albumName)}")
            }
            if (durationSec != null && durationSec > 0) {
                params.add("duration=$durationSec")
            }
            return "$BASE_URL/get?${params.joinToString("&")}"
        }

        internal fun buildSearchUrl(
            trackName: String,
            artistName: String,
        ): String {
            val params = listOf(
                "track_name=${encode(trackName)}",
                "artist_name=${encode(artistName)}",
            )
            return "$BASE_URL/search?${params.joinToString("&")}"
        }

        internal fun parseSingleRecord(body: String): LrclibRecord? = runCatching {
            json.decodeFromString<LrclibRecord>(body)
        }.getOrNull()

        internal fun parseSearchRecords(body: String): List<LrclibRecord> = runCatching {
            json.decodeFromString<List<LrclibRecord>>(body)
        }.getOrDefault(emptyList())

        internal fun extractLyrics(record: LrclibRecord): LrclibFetchResult.Found? {
            val synced = record.syncedLyrics?.trim()
            if (!synced.isNullOrEmpty()) {
                return LrclibFetchResult.Found(rawLyrics = synced, isSynced = true)
            }
            val plain = record.plainLyrics?.trim()
            if (!plain.isNullOrEmpty()) {
                return LrclibFetchResult.Found(rawLyrics = plain, isSynced = false)
            }
            return null
        }

        internal fun selectBestMatch(
            records: List<LrclibRecord>,
            targetDurationSec: Int?,
            targetAlbum: String?,
        ): LrclibRecord? {
            val candidates = records.filter { extractLyrics(it) != null }
            if (candidates.isEmpty()) return null

            val durationFiltered = if (targetDurationSec != null && targetDurationSec > 0) {
                candidates.filter { record ->
                    val dur = record.duration
                    dur != null && abs(dur - targetDurationSec) <= MAX_DURATION_DELTA_SEC
                }
            } else {
                candidates
            }

            return durationFiltered.minWithOrNull(
                compareBy<LrclibRecord>(
                    // Prefer synced lyrics (0) over plain lyrics (1)
                    { if (!it.syncedLyrics.isNullOrBlank()) 0 else 1 },
                    // Prefer matching album name when known
                    {
                        if (!targetAlbum.isNullOrBlank() &&
                            it.albumName?.trim().equals(targetAlbum.trim(), ignoreCase = true)
                        ) {
                            0
                        } else {
                            1
                        }
                    },
                    // Prefer closest duration match
                    { record ->
                        if (targetDurationSec != null && targetDurationSec > 0 && record.duration != null) {
                            abs(record.duration - targetDurationSec)
                        } else {
                            Double.MAX_VALUE
                        }
                    },
                ),
            )
        }

        private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())
    }
}
