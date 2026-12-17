package dev.imashk.sono.core.data.metadata

import dev.imashk.sono.core.model.AppBuildInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ArtistInfoFetchResult {
    data class Found(
        val mbid: String? = null,
        val imageUrl: String? = null,
        val bio: String? = null,
        val artistType: String? = null,
        val origin: String? = null,
        val activeYears: String? = null,
        val genres: List<String> = emptyList(),
        val wikipediaUrl: String? = null,
    ) : ArtistInfoFetchResult

    data object NotFound : ArtistInfoFetchResult

    data class Error(val message: String) : ArtistInfoFetchResult
}

@Serializable
internal data class MusicBrainzSearchResponse(
    val artists: List<MusicBrainzSearchArtist> = emptyList(),
)

@Serializable
internal data class MusicBrainzSearchArtist(
    val id: String = "",
    val name: String = "",
    @SerialName("sort-name")
    val sortName: String? = null,
    val type: String? = null,
    val score: Int = 0,
    val country: String? = null,
    val area: MusicBrainzArea? = null,
    @SerialName("begin-area")
    val beginArea: MusicBrainzArea? = null,
    @SerialName("life-span")
    val lifeSpan: MusicBrainzLifeSpan? = null,
)

@Serializable
internal data class MusicBrainzArtistDetail(
    val id: String = "",
    val name: String = "",
    val type: String? = null,
    val country: String? = null,
    val area: MusicBrainzArea? = null,
    @SerialName("begin-area")
    val beginArea: MusicBrainzArea? = null,
    @SerialName("life-span")
    val lifeSpan: MusicBrainzLifeSpan? = null,
    val genres: List<MusicBrainzTag> = emptyList(),
    val tags: List<MusicBrainzTag> = emptyList(),
    val relations: List<MusicBrainzRelation> = emptyList(),
)

@Serializable
internal data class MusicBrainzArea(
    val name: String? = null,
)

@Serializable
internal data class MusicBrainzLifeSpan(
    val begin: String? = null,
    val end: String? = null,
    val ended: Boolean? = null,
)

@Serializable
internal data class MusicBrainzTag(
    val name: String = "",
    val count: Int = 0,
)

@Serializable
internal data class MusicBrainzRelation(
    val type: String? = null,
    val url: MusicBrainzRelationUrl? = null,
)

@Serializable
internal data class MusicBrainzRelationUrl(
    val resource: String = "",
)

@Serializable
internal data class WikipediaSummaryResponse(
    val type: String? = null,
    val title: String? = null,
    val extract: String? = null,
    val thumbnail: WikipediaImage? = null,
    @SerialName("originalimage")
    val originalImage: WikipediaImage? = null,
    @SerialName("content_urls")
    val contentUrls: WikipediaContentUrls? = null,
)

@Serializable
internal data class WikipediaImage(
    val source: String? = null,
)

@Serializable
internal data class WikipediaContentUrls(
    val desktop: WikipediaDesktopUrl? = null,
)

@Serializable
internal data class WikipediaDesktopUrl(
    val page: String? = null,
)

@Serializable
internal data class DeezerArtistSearchResponse(
    val data: List<DeezerArtist> = emptyList(),
)

@Serializable
internal data class DeezerArtist(
    val id: Long = 0L,
    val name: String = "",
    @SerialName("picture_big")
    val pictureBig: String? = null,
    @SerialName("picture_xl")
    val pictureXl: String? = null,
    @SerialName("nb_fan")
    val nbFan: Int = 0,
)

@Singleton
class ArtistInfoClient @Inject constructor(
    private val appBuildInfo: AppBuildInfo,
) {
    constructor() : this(AppBuildInfo("0.1.0"))

    private val musicBrainzRateMutex = Mutex()
    @Volatile
    private var lastMusicBrainzRequestAtMs: Long = 0L

    suspend fun fetchArtistInfo(artistName: String): ArtistInfoFetchResult = withContext(Dispatchers.IO) {
        val cleanName = artistName.trim()
        if (cleanName.isEmpty() || cleanName.equals("Unknown Artist", ignoreCase = true)) {
            return@withContext ArtistInfoFetchResult.NotFound
        }

        var hadNetworkError = false
        var lastErrorMessage: String? = null

        // 1. MusicBrainz search -> detail
        var mbid: String? = null
        var artistType: String? = null
        var origin: String? = null
        var activeYears: String? = null
        var genres: List<String> = emptyList()
        var wikiTitleFromMb: String? = null
        var wikidataIdFromMb: String? = null

        when (val searchResp = executeMusicBrainzGet(buildMusicBrainzSearchUrl(cleanName))) {
            is HttpResponse.Success -> {
                val searchArtists = parseMusicBrainzSearch(searchResp.body)
                val best = selectBestMusicBrainzArtist(searchArtists, cleanName)
                if (best != null && best.id.isNotBlank()) {
                    mbid = best.id
                    artistType = best.type?.takeIf { it.isNotBlank() }
                    origin = formatOrigin(best.beginArea?.name, best.area?.name, best.country)
                    activeYears = formatActiveYears(best.lifeSpan)

                    when (val detailResp = executeMusicBrainzGet(buildMusicBrainzDetailUrl(best.id))) {
                        is HttpResponse.Success -> {
                            val detail = parseMusicBrainzDetail(detailResp.body)
                            if (detail != null) {
                                artistType = detail.type?.takeIf { it.isNotBlank() } ?: artistType
                                origin = formatOrigin(
                                    detail.beginArea?.name,
                                    detail.area?.name,
                                    detail.country,
                                ) ?: origin
                                activeYears = formatActiveYears(detail.lifeSpan) ?: activeYears
                                genres = extractGenres(detail)
                                wikiTitleFromMb = extractEnglishWikipediaTitle(detail.relations)
                                wikidataIdFromMb = extractWikidataEntityId(detail.relations)
                            }
                        }

                        is HttpResponse.NotFound -> Unit
                        is HttpResponse.Failure -> {
                            hadNetworkError = true
                            lastErrorMessage = detailResp.message
                        }
                    }
                }
            }

            is HttpResponse.NotFound -> Unit
            is HttpResponse.Failure -> {
                hadNetworkError = true
                lastErrorMessage = searchResp.message
            }
        }

        // 2. Resolve Wikipedia title (via MB Wikipedia relation -> Wikidata sitelink -> direct artist name)
        var resolvedWikiTitle = wikiTitleFromMb
        if (resolvedWikiTitle == null && wikidataIdFromMb != null) {
            when (val wdResp = executeGet(buildWikidataUrl(wikidataIdFromMb))) {
                is HttpResponse.Success -> {
                    resolvedWikiTitle = parseWikidataEnglishTitle(wdResp.body, wikidataIdFromMb)
                }

                is HttpResponse.NotFound -> Unit
                is HttpResponse.Failure -> {
                    hadNetworkError = true
                    lastErrorMessage = lastErrorMessage ?: wdResp.message
                }
            }
        }

        // 3. Wikipedia REST summary for bio, canonical URL, and fallback image
        var bio: String? = null
        var wikipediaUrl: String? = null
        var wikipediaImageUrl: String? = null
        val wikiTitleCandidate = resolvedWikiTitle ?: cleanName
        when (val wikiResp = executeGet(buildWikipediaSummaryUrl(wikiTitleCandidate))) {
            is HttpResponse.Success -> {
                val summary = parseWikipediaSummary(wikiResp.body)
                if (summary != null && isUsableWikipediaSummary(summary)) {
                    bio = summary.extract?.trim()?.takeIf { it.isNotEmpty() }
                    wikipediaUrl = summary.contentUrls?.desktop?.page?.trim()?.takeIf { it.isNotEmpty() }
                    wikipediaImageUrl = selectWikipediaImageUrl(summary)
                }
            }

            is HttpResponse.NotFound -> Unit
            is HttpResponse.Failure -> {
                hadNetworkError = true
                lastErrorMessage = lastErrorMessage ?: wikiResp.message
            }
        }

        // 4. Deezer public search for high-res square artist portrait
        var deezerImageUrl: String? = null
        when (val deezerResp = executeGet(buildDeezerSearchUrl(cleanName))) {
            is HttpResponse.Success -> {
                val artists = parseDeezerSearch(deezerResp.body)
                val best = selectBestDeezerArtist(artists, cleanName)
                deezerImageUrl = best?.let(::selectDeezerImageUrl)
            }

            is HttpResponse.NotFound -> Unit
            is HttpResponse.Failure -> {
                hadNetworkError = true
                lastErrorMessage = lastErrorMessage ?: deezerResp.message
            }
        }

        val finalImageUrl = deezerImageUrl ?: wikipediaImageUrl
        val hasAnyInfo = mbid != null ||
            finalImageUrl != null ||
            bio != null ||
            artistType != null ||
            origin != null ||
            activeYears != null ||
            genres.isNotEmpty() ||
            wikipediaUrl != null

        when {
            hasAnyInfo -> ArtistInfoFetchResult.Found(
                mbid = mbid,
                imageUrl = finalImageUrl,
                bio = bio,
                artistType = artistType,
                origin = origin,
                activeYears = activeYears,
                genres = genres,
                wikipediaUrl = wikipediaUrl,
            )

            hadNetworkError -> ArtistInfoFetchResult.Error(
                lastErrorMessage ?: "Network error while fetching artist info",
            )

            else -> ArtistInfoFetchResult.NotFound
        }
    }

    private suspend fun executeMusicBrainzGet(urlString: String): HttpResponse {
        musicBrainzRateMutex.withLock {
            currentCoroutineContext().ensureActive()
            val elapsed = System.currentTimeMillis() - lastMusicBrainzRequestAtMs
            if (lastMusicBrainzRequestAtMs > 0L && elapsed < MUSICBRAINZ_MIN_INTERVAL_MS) {
                delay(MUSICBRAINZ_MIN_INTERVAL_MS - elapsed)
            }
            val response = executeGet(urlString)
            lastMusicBrainzRequestAtMs = System.currentTimeMillis()
            return response
        }
    }

    private suspend fun executeGet(urlString: String): HttpResponse {
        currentCoroutineContext().ensureActive()
        var connection: HttpURLConnection? = null
        return try {
            val userAgent = "Sono/${appBuildInfo.versionName} (https://github.com/imashk14/sono)"
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "application/json")
            }
            val code = connection.responseCode
            currentCoroutineContext().ensureActive()
            when {
                code in 200..299 -> HttpResponse.Success(readCappedText(connection))
                code == HttpURLConnection.HTTP_NOT_FOUND -> HttpResponse.NotFound
                else -> HttpResponse.Failure("HTTP $code from $urlString")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            HttpResponse.Failure(e.message ?: "Network error while fetching artist info")
        } catch (e: Exception) {
            HttpResponse.Failure(e.message ?: "Unexpected error while fetching artist info")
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
                    throw IOException("Response exceeded 1 MB limit")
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
        private const val MUSICBRAINZ_BASE_URL = "https://musicbrainz.org/ws/2"
        private const val WIKIPEDIA_REST_BASE_URL = "https://en.wikipedia.org/api/rest_v1/page/summary"
        private const val WIKIDATA_API_URL = "https://www.wikidata.org/w/api.php"
        private const val DEEZER_SEARCH_URL = "https://api.deezer.com/search/artist"
        private const val MUSICBRAINZ_MIN_INTERVAL_MS = 1_100L
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 8_000
        private const val MAX_RESPONSE_BYTES = 1024 * 1024
        private const val MAX_GENRES = 5

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

        internal fun buildMusicBrainzSearchUrl(artistName: String): String {
            val escaped = artistName.replace("\"", "\\\"")
            val query = encode("artist:\"$escaped\"")
            return "$MUSICBRAINZ_BASE_URL/artist/?query=$query&fmt=json&limit=5"
        }

        internal fun buildMusicBrainzDetailUrl(mbid: String): String =
            "$MUSICBRAINZ_BASE_URL/artist/${encode(mbid)}?inc=url-rels+genres+tags&fmt=json"

        internal fun buildWikipediaSummaryUrl(title: String): String {
            val normalized = title.trim().replace(' ', '_')
            val encoded = URLEncoder.encode(normalized, "UTF-8").replace("+", "%20")
            return "$WIKIPEDIA_REST_BASE_URL/$encoded"
        }

        internal fun buildWikidataUrl(entityId: String): String =
            "$WIKIDATA_API_URL?action=wbgetentities&ids=${encode(entityId)}&props=sitelinks&sitefilter=enwiki&format=json"

        internal fun buildDeezerSearchUrl(artistName: String): String =
            "$DEEZER_SEARCH_URL?q=${encode(artistName)}&limit=5"

        internal fun parseMusicBrainzSearch(body: String): List<MusicBrainzSearchArtist> =
            runCatching {
                json.decodeFromString<MusicBrainzSearchResponse>(body).artists
            }.getOrDefault(emptyList())

        internal fun parseMusicBrainzDetail(body: String): MusicBrainzArtistDetail? =
            runCatching {
                json.decodeFromString<MusicBrainzArtistDetail>(body)
            }.getOrNull()

        internal fun selectBestMusicBrainzArtist(
            candidates: List<MusicBrainzSearchArtist>,
            targetName: String,
        ): MusicBrainzSearchArtist? {
            if (candidates.isEmpty()) return null
            val targetNorm = normalizeForMatch(targetName)
            return candidates
                .filter { it.id.isNotBlank() && it.name.isNotBlank() }
                .maxByOrNull { candidate ->
                    val nameNorm = normalizeForMatch(candidate.name)
                    val exactBonus = when {
                        nameNorm == targetNorm -> 1_000
                        nameNorm.contains(targetNorm) || targetNorm.contains(nameNorm) -> 200
                        else -> 0
                    }
                    val metadataBonus = (if (!candidate.type.isNullOrBlank()) 20 else 0) +
                        (if (candidate.area != null || candidate.beginArea != null) 10 else 0)
                    exactBonus + candidate.score + metadataBonus
                }
        }

        internal fun formatOrigin(
            beginArea: String?,
            area: String?,
            country: String?,
        ): String? {
            val cleanBegin = beginArea?.trim()?.takeIf { it.isNotEmpty() }
            val cleanArea = area?.trim()?.takeIf { it.isNotEmpty() }
            val cleanCountry = country?.trim()?.takeIf { it.isNotEmpty() }
            return when {
                cleanBegin != null && cleanArea != null && !cleanBegin.equals(cleanArea, ignoreCase = true) ->
                    "$cleanBegin, $cleanArea"
                cleanBegin != null -> cleanBegin
                cleanArea != null -> cleanArea
                else -> cleanCountry
            }
        }

        internal fun formatActiveYears(lifeSpan: MusicBrainzLifeSpan?): String? {
            if (lifeSpan == null) return null
            val beginYear = extractYear(lifeSpan.begin) ?: return null
            val endYear = extractYear(lifeSpan.end)
            return when {
                endYear != null && endYear == beginYear -> beginYear
                endYear != null -> "$beginYear–$endYear"
                lifeSpan.ended == true -> beginYear
                else -> "$beginYear–present"
            }
        }

        internal fun extractGenres(detail: MusicBrainzArtistDetail): List<String> {
            val source = if (detail.genres.isNotEmpty()) {
                detail.genres
            } else {
                detail.tags.filter { it.count > 0 }
            }
            val seen = HashSet<String>()
            val result = ArrayList<String>(MAX_GENRES)
            for (tag in source.sortedByDescending { it.count }) {
                val cleaned = formatGenreLabel(tag.name) ?: continue
                if (seen.add(cleaned.lowercase(Locale.ROOT))) {
                    result.add(cleaned)
                    if (result.size >= MAX_GENRES) break
                }
            }
            return result
        }

        internal fun extractEnglishWikipediaTitle(relations: List<MusicBrainzRelation>): String? {
            val wikiUrls = relations.mapNotNull { rel ->
                val url = rel.url?.resource?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                if (rel.type.equals("wikipedia", ignoreCase = true) || url.contains("wikipedia.org/wiki/")) {
                    url
                } else {
                    null
                }
            }
            val preferred = wikiUrls.firstOrNull { it.contains("en.wikipedia.org/wiki/", ignoreCase = true) }
                ?: return null
            val rawTitle = preferred.substringAfter("/wiki/", "").substringBefore('#').trim()
            if (rawTitle.isEmpty()) return null
            val decoded = runCatching { URLDecoder.decode(rawTitle, "UTF-8") }.getOrDefault(rawTitle)
            return decoded.replace('_', ' ').trim().takeIf { it.isNotEmpty() }
        }

        internal fun extractWikidataEntityId(relations: List<MusicBrainzRelation>): String? {
            for (rel in relations) {
                val url = rel.url?.resource?.trim().orEmpty()
                if (rel.type.equals("wikidata", ignoreCase = true) || url.contains("wikidata.org/wiki/")) {
                    val id = url.substringAfterLast('/').substringBefore('?').substringBefore('#').trim()
                    if (id.startsWith("Q") && id.drop(1).all { it.isDigit() }) {
                        return id
                    }
                }
            }
            return null
        }

        internal fun parseWikidataEnglishTitle(body: String, entityId: String): String? =
            runCatching {
                val root = json.parseToJsonElement(body).jsonObject
                val entities = root["entities"] as? JsonObject ?: return null
                val entity = entities[entityId] as? JsonObject ?: return null
                val sitelinks = entity["sitelinks"] as? JsonObject ?: return null
                val enwiki = sitelinks["enwiki"] as? JsonObject ?: return null
                enwiki["title"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotEmpty() }
            }.getOrNull()

        internal fun parseWikipediaSummary(body: String): WikipediaSummaryResponse? =
            runCatching {
                json.decodeFromString<WikipediaSummaryResponse>(body)
            }.getOrNull()

        internal fun isUsableWikipediaSummary(summary: WikipediaSummaryResponse): Boolean {
            if (summary.type.equals("disambiguation", ignoreCase = true)) return false
            return !summary.extract.isNullOrBlank()
        }

        internal fun selectWikipediaImageUrl(summary: WikipediaSummaryResponse): String? =
            summary.originalImage?.source?.trim()?.takeIf { it.isNotEmpty() }
                ?: summary.thumbnail?.source?.trim()?.takeIf { it.isNotEmpty() }

        internal fun parseDeezerSearch(body: String): List<DeezerArtist> =
            runCatching {
                json.decodeFromString<DeezerArtistSearchResponse>(body).data
            }.getOrDefault(emptyList())

        internal fun selectBestDeezerArtist(
            candidates: List<DeezerArtist>,
            targetName: String,
        ): DeezerArtist? {
            if (candidates.isEmpty()) return null
            val targetNorm = normalizeForMatch(targetName)
            return candidates
                .filter { it.name.isNotBlank() && selectDeezerImageUrl(it) != null }
                .maxByOrNull { candidate ->
                    val nameNorm = normalizeForMatch(candidate.name)
                    val exactBonus = when {
                        nameNorm == targetNorm -> 1_000_000_000
                        nameNorm.contains(targetNorm) || targetNorm.contains(nameNorm) -> 10_000_000
                        else -> 0
                    }
                    exactBonus + candidate.nbFan
                }
        }

        internal fun selectDeezerImageUrl(artist: DeezerArtist): String? {
            val candidate = artist.pictureXl?.trim()?.takeIf { it.isNotEmpty() }
                ?: artist.pictureBig?.trim()?.takeIf { it.isNotEmpty() }
                ?: return null
            // Deezer returns ".../images/artist//500x500..." when an artist has no custom portrait.
            if (candidate.contains("/images/artist//")) return null
            return candidate
        }

        private fun extractYear(dateString: String?): String? {
            val trimmed = dateString?.trim() ?: return null
            if (trimmed.length < 4) return null
            val year = trimmed.take(4)
            return if (year.all { it.isDigit() }) year else null
        }

        private fun formatGenreLabel(raw: String): String? {
            val cleaned = raw.trim().replace(Regex("\\s+"), " ")
            if (cleaned.isEmpty()) return null
            return cleaned.split(' ').joinToString(" ") { word ->
                if (word.isEmpty()) {
                    word
                } else {
                    word.replaceFirstChar { ch ->
                        if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
                    }
                }
            }
        }

        private fun normalizeForMatch(value: String): String =
            value.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

        private fun encode(value: String): String =
            URLEncoder.encode(value, "UTF-8")
    }
}
