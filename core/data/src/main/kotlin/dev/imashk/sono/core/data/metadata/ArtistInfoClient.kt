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
import java.text.Normalizer
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class ArtistLookupContext(
    val localGenres: List<String> = emptyList(),
    val localReleaseYears: List<Int> = emptyList(),
    val localAlbums: List<String> = emptyList(),
    val localTrackTitles: List<String> = emptyList(),
) {
    val hasLocalDiscography: Boolean
        get() = localAlbums.any {
            val trimmed = it.trim()
            trimmed.isNotEmpty() && !trimmed.equals("Unknown Album", ignoreCase = true)
        } || localTrackTitles.any { it.isNotBlank() }
}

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
    val disambiguation: String? = null,
    val country: String? = null,
    val area: MusicBrainzArea? = null,
    @SerialName("begin-area")
    val beginArea: MusicBrainzArea? = null,
    @SerialName("life-span")
    val lifeSpan: MusicBrainzLifeSpan? = null,
    val aliases: List<MusicBrainzAlias> = emptyList(),
    val tags: List<MusicBrainzTag> = emptyList(),
)

@Serializable
internal data class MusicBrainzAlias(
    val name: String = "",
    @SerialName("sort-name")
    val sortName: String? = null,
    val type: String? = null,
    val primary: Boolean? = null,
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
    @SerialName("release-groups")
    val releaseGroups: List<MusicBrainzReleaseGroup> = emptyList(),
)

@Serializable
internal data class MusicBrainzReleaseGroup(
    val id: String = "",
    val title: String = "",
    @SerialName("first-release-date")
    val firstReleaseDate: String? = null,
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
    val description: String? = null,
    val extract: String? = null,
    @SerialName("wikibase_item")
    val wikibaseItem: String? = null,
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
internal data class WikipediaSearchResponse(
    val query: WikipediaSearchQuery? = null,
)

@Serializable
internal data class WikipediaSearchQuery(
    val search: List<WikipediaSearchHit> = emptyList(),
)

@Serializable
internal data class WikipediaSearchHit(
    val title: String = "",
    val snippet: String = "",
)

internal sealed interface WikidataTitleResult {
    data class Found(val title: String) : WikidataTitleResult
    data object NoEnglishWiki : WikidataTitleResult
    data object Invalid : WikidataTitleResult
}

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
class ArtistInfoClient internal constructor(
    private val appBuildInfo: AppBuildInfo,
    private val httpGetOverride: (suspend (String) -> HttpResponse)?,
    private val musicBrainzMinIntervalMs: Long,
    private val retryBackoffMs: Long,
) {
    @Inject
    constructor(appBuildInfo: AppBuildInfo) : this(
        appBuildInfo = appBuildInfo,
        httpGetOverride = null,
        musicBrainzMinIntervalMs = MUSICBRAINZ_MIN_INTERVAL_MS,
        retryBackoffMs = RETRY_BACKOFF_MS,
    )

    constructor() : this(AppBuildInfo("0.1.0"))

    private val musicBrainzRateMutex = Mutex()
    @Volatile
    private var lastMusicBrainzRequestAtMs: Long = 0L

    suspend fun fetchArtistInfo(
        artistName: String,
        context: ArtistLookupContext = ArtistLookupContext(),
    ): ArtistInfoFetchResult = withContext(Dispatchers.IO) {
        val cleanName = artistName.trim()
        if (cleanName.isEmpty() || isSkippedPlaceholderArtist(cleanName)) {
            return@withContext ArtistInfoFetchResult.NotFound
        }

        var hadNetworkError = false
        var lastErrorMessage: String? = null

        // 1. MusicBrainz search -> ranked detail (+ secondary probe when top match is a stub)
        var mbid: String? = null
        var artistType: String? = null
        var origin: String? = null
        var activeYears: String? = null
        var genres: List<String> = emptyList()
        var wikiTitleFromMb: String? = null
        var wikidataIdFromMb: String? = null
        var deezerIdFromMb: String? = null
        var isAmbiguousMbName = false

        when (val searchResp = executeMusicBrainzGet(buildMusicBrainzSearchUrl(cleanName))) {
            is HttpResponse.Success -> {
                val searchArtists = parseMusicBrainzSearch(searchResp.body)
                val ranked = selectBestMusicBrainzArtists(searchArtists, cleanName, context)
                isAmbiguousMbName = ranked.count {
                    artistNameMatchTier(it.name, cleanName) >= MATCH_TIER_LOOSE_EXACT &&
                        !isTributeOrCover(it.disambiguation, cleanName)
                } > 1
                if (ranked.isNotEmpty()) {
                    var selected: MusicBrainzSearchArtist? = null
                    var selectedDetail: MusicBrainzArtistDetail? = null

                    if (isAmbiguousMbName) {
                        val probes = ranked
                            .filter {
                                artistNameMatchTier(it.name, cleanName) >= MATCH_TIER_LOOSE_EXACT &&
                                    !isTributeOrCover(it.disambiguation, cleanName)
                            }
                            .take(MAX_AMBIGUOUS_MB_PROBES)

                        data class ProbedCandidate(
                            val candidate: MusicBrainzSearchArtist,
                            val detail: MusicBrainzArtistDetail,
                            val discographyMatch: Boolean,
                            val localGenreMatch: Boolean,
                            val yearContradicts: Boolean,
                            val totalTagVotes: Int,
                            val hasVerifiedWikiLink: Boolean,
                        )

                        val probedResults = ArrayList<ProbedCandidate>(probes.size)
                        for (candidate in probes) {
                            when (val detailResp = executeMusicBrainzGet(buildMusicBrainzDetailUrl(candidate.id))) {
                                is HttpResponse.Success -> {
                                    val detail = parseMusicBrainzDetail(detailResp.body) ?: continue
                                    val discographyMatch = matchesLocalDiscography(detail, context)
                                    val localGenreMatch = hasLocalGenreOverlap(candidate, detail, context)
                                    val yearContradicts = doesLocalYearContradictLifeSpan(
                                        lifeSpan = detail.lifeSpan ?: candidate.lifeSpan,
                                        localYears = context.localReleaseYears,
                                    )
                                    val totalTagVotes = maxOf(
                                        candidate.tags.filter { it.count > 0 }.sumOf { it.count },
                                        (detail.genres + detail.tags).filter { it.count > 0 }.sumOf { it.count },
                                    )
                                    val hasVerifiedWikiLink =
                                        extractEnglishWikipediaTitle(detail.relations) != null ||
                                            extractWikidataEntityId(detail.relations) != null
                                    val probed = ProbedCandidate(
                                        candidate = candidate,
                                        detail = detail,
                                        discographyMatch = discographyMatch,
                                        localGenreMatch = localGenreMatch,
                                        yearContradicts = yearContradicts,
                                        totalTagVotes = totalTagVotes,
                                        hasVerifiedWikiLink = hasVerifiedWikiLink,
                                    )
                                    probedResults.add(probed)
                                    if (discographyMatch) {
                                        selected = candidate
                                        selectedDetail = detail
                                        break
                                    }
                                }

                                is HttpResponse.NotFound -> Unit
                                is HttpResponse.Failure -> {
                                    hadNetworkError = true
                                    lastErrorMessage = lastErrorMessage ?: detailResp.message
                                }
                            }
                        }

                        if (selected == null && probedResults.isNotEmpty()) {
                            val accepted = if (!context.hasLocalDiscography) {
                                probedResults.firstOrNull {
                                    it.hasVerifiedWikiLink || extractGenres(it.detail).isNotEmpty()
                                } ?: probedResults.first()
                            } else {
                                probedResults.firstOrNull {
                                    it.localGenreMatch && !it.yearContradicts
                                } ?: probedResults.firstOrNull {
                                    !it.yearContradicts &&
                                        (
                                            it.totalTagVotes >= DOMINANT_MB_TAG_VOTES ||
                                                (it.detail.releaseGroups.size >= 25 && it.hasVerifiedWikiLink)
                                            )
                                }
                            }
                            if (accepted != null) {
                                selected = accepted.candidate
                                selectedDetail = accepted.detail
                            }
                        }
                    } else {
                        var singleSelected = ranked.first()
                        var singleDetail: MusicBrainzArtistDetail? = null

                        when (val detailResp = executeMusicBrainzGet(buildMusicBrainzDetailUrl(singleSelected.id))) {
                            is HttpResponse.Success -> {
                                singleDetail = parseMusicBrainzDetail(detailResp.body)
                            }

                            is HttpResponse.NotFound -> Unit
                            is HttpResponse.Failure -> {
                                hadNetworkError = true
                                lastErrorMessage = detailResp.message
                            }
                        }

                        val firstGenres = singleDetail?.let(::extractGenres).orEmpty()
                        val firstWikiTitle = singleDetail?.let { extractEnglishWikipediaTitle(it.relations) }
                        val firstWikidataId = singleDetail?.let { extractWikidataEntityId(it.relations) }

                        // Secondary probe: if top match is an empty stub, check the runner-up candidate.
                        if (singleDetail != null &&
                            firstWikiTitle == null &&
                            firstWikidataId == null &&
                            firstGenres.isEmpty() &&
                            ranked.size >= 2
                        ) {
                            val runnerUp = ranked[1]
                            if (artistNameMatchTier(runnerUp.name, cleanName) >= MATCH_TIER_LOOSE_EXACT &&
                                !isTributeOrCover(runnerUp.disambiguation, cleanName)
                            ) {
                                when (val secondResp = executeMusicBrainzGet(buildMusicBrainzDetailUrl(runnerUp.id))) {
                                    is HttpResponse.Success -> {
                                        val secondDetail = parseMusicBrainzDetail(secondResp.body)
                                        if (secondDetail != null) {
                                            val secondWiki = extractEnglishWikipediaTitle(secondDetail.relations)
                                            val secondWd = extractWikidataEntityId(secondDetail.relations)
                                            val secondGenres = extractGenres(secondDetail)
                                            if (secondWiki != null || secondWd != null || secondGenres.isNotEmpty()) {
                                                singleSelected = runnerUp
                                                singleDetail = secondDetail
                                            }
                                        }
                                    }

                                    is HttpResponse.NotFound -> Unit
                                    is HttpResponse.Failure -> {
                                        hadNetworkError = true
                                        lastErrorMessage = lastErrorMessage ?: secondResp.message
                                    }
                                }
                            }
                        }

                        selected = singleSelected
                        selectedDetail = singleDetail
                    }

                    if (selected != null) {
                        mbid = selected.id
                        artistType = selectedDetail?.type?.takeIf { it.isNotBlank() }
                            ?: selected.type?.takeIf { it.isNotBlank() }
                        origin = selectedDetail?.let {
                            formatOrigin(it.beginArea?.name, it.area?.name, it.country)
                        } ?: formatOrigin(selected.beginArea?.name, selected.area?.name, selected.country)
                        activeYears = selectedDetail?.let { formatActiveYears(it.lifeSpan) }
                            ?: formatActiveYears(selected.lifeSpan)
                        genres = selectedDetail?.let(::extractGenres).orEmpty()
                        wikiTitleFromMb = selectedDetail?.let { extractEnglishWikipediaTitle(it.relations) }
                        wikidataIdFromMb = selectedDetail?.let { extractWikidataEntityId(it.relations) }
                        deezerIdFromMb = selectedDetail?.let { extractDeezerArtistId(it.relations) }
                    }
                }
            }

            is HttpResponse.NotFound -> Unit
            is HttpResponse.Failure -> {
                hadNetworkError = true
                lastErrorMessage = searchResp.message
            }
        }

        // 2. Resolve Wikipedia title via MB relation -> Wikidata sitelink
        var resolvedWikiTitle = wikiTitleFromMb
        var mbConfirmedNoEnglishWiki = false
        if (resolvedWikiTitle == null && wikidataIdFromMb != null) {
            when (val wdResp = executeGetWithRetry(buildWikidataUrl(wikidataIdFromMb))) {
                is HttpResponse.Success -> {
                    when (val wdResult = parseWikidataEnglishTitleResult(wdResp.body, wikidataIdFromMb)) {
                        is WikidataTitleResult.Found -> resolvedWikiTitle = wdResult.title
                        is WikidataTitleResult.NoEnglishWiki -> mbConfirmedNoEnglishWiki = true
                        is WikidataTitleResult.Invalid -> Unit
                    }
                }

                is HttpResponse.NotFound -> Unit
                is HttpResponse.Failure -> {
                    hadNetworkError = true
                    lastErrorMessage = lastErrorMessage ?: wdResp.message
                }
            }
        }

        // 3. Wikipedia REST summary (+ validated direct probe & MediaWiki search fallback)
        var bio: String? = null
        var wikipediaUrl: String? = null
        var wikipediaImageUrl: String? = null
        val triedWikiTitles = HashSet<String>()

        fun applySummary(summary: WikipediaSummaryResponse) {
            bio = summary.extract?.trim()?.takeIf { it.isNotEmpty() }
            wikipediaUrl = summary.contentUrls?.desktop?.page?.trim()?.takeIf { it.isNotEmpty() }
            wikipediaImageUrl = selectWikipediaImageUrl(summary)
        }

        // 3a. Trusted title from MusicBrainz / Wikidata
        if (resolvedWikiTitle != null) {
            triedWikiTitles.add(normalizeWikiTitleKey(resolvedWikiTitle))
            when (val wikiResp = executeGetWithRetry(buildWikipediaSummaryUrl(resolvedWikiTitle))) {
                is HttpResponse.Success -> {
                    val summary = parseWikipediaSummary(wikiResp.body)
                    if (summary != null && isUsableWikipediaSummary(summary)) {
                        applySummary(summary)
                    }
                }

                is HttpResponse.NotFound -> Unit
                is HttpResponse.Failure -> {
                    hadNetworkError = true
                    lastErrorMessage = lastErrorMessage ?: wikiResp.message
                }
            }
        }

        // 3b. Unlinked fallback: direct summary probe + MediaWiki search, strictly validated.
        //     Never run when MusicBrainz returned multiple exact/loose homonyms, to avoid mixing
        //     metadata from one band with a Wikipedia bio from a different band.
        if (bio == null && !mbConfirmedNoEnglishWiki && !isAmbiguousMbName) {
            val directKey = normalizeWikiTitleKey(cleanName)
            if (triedWikiTitles.add(directKey)) {
                when (val wikiResp = executeGetWithRetry(buildWikipediaSummaryUrl(cleanName))) {
                    is HttpResponse.Success -> {
                        val summary = parseWikipediaSummary(wikiResp.body)
                        if (summary != null &&
                            isMatchingMusicArtistWikipediaSummary(
                                summary = summary,
                                targetName = cleanName,
                                artistTypeHint = artistType,
                            )
                        ) {
                            applySummary(summary)
                        }
                    }

                    is HttpResponse.NotFound -> Unit
                    is HttpResponse.Failure -> {
                        hadNetworkError = true
                        lastErrorMessage = lastErrorMessage ?: wikiResp.message
                    }
                }
            }

            if (bio == null) {
                when (val searchResp = executeGetWithRetry(buildWikipediaArtistSearchUrl(cleanName))) {
                    is HttpResponse.Success -> {
                        val hits = parseWikipediaSearch(searchResp.body)
                        val candidates = selectWikipediaSearchCandidates(
                            hits = hits,
                            targetName = cleanName,
                            artistTypeHint = artistType,
                            originHint = origin,
                            context = context,
                        )
                        var probed = 0
                        for (candidateTitle in candidates) {
                            if (probed >= MAX_WIKIPEDIA_SEARCH_PROBES) break
                            val candidateKey = normalizeWikiTitleKey(candidateTitle)
                            if (!triedWikiTitles.add(candidateKey)) continue
                            probed++

                            when (val wikiResp = executeGetWithRetry(buildWikipediaSummaryUrl(candidateTitle))) {
                                is HttpResponse.Success -> {
                                    val summary = parseWikipediaSummary(wikiResp.body)
                                    if (summary != null &&
                                        isMatchingMusicArtistWikipediaSummary(
                                            summary = summary,
                                            targetName = cleanName,
                                            artistTypeHint = artistType,
                                        )
                                    ) {
                                        applySummary(summary)
                                        break
                                    }
                                }

                                is HttpResponse.NotFound -> Unit
                                is HttpResponse.Failure -> {
                                    hadNetworkError = true
                                    lastErrorMessage = lastErrorMessage ?: wikiResp.message
                                }
                            }
                        }
                    }

                    is HttpResponse.NotFound -> Unit
                    is HttpResponse.Failure -> {
                        hadNetworkError = true
                        lastErrorMessage = lastErrorMessage ?: searchResp.message
                    }
                }
            }
        }

        // 4. Deezer artist portrait:
        //    - Prefer direct MB -> Deezer artist ID relation (exact homonym match).
        //    - Otherwise prefer verified Wikipedia image over name-only Deezer search.
        //    - When multiple MusicBrainz homonyms share this name, skip name-only Deezer search
        //      to avoid showing an unrelated artist/franchise image (e.g. Vault Boy for "Fallout").
        var verifiedDeezerImageUrl: String? = null
        var searchedDeezerImageUrl: String? = null

        if (deezerIdFromMb != null) {
            when (val deezerResp = executeGetWithRetry(buildDeezerArtistUrl(deezerIdFromMb))) {
                is HttpResponse.Success -> {
                    val artist = parseDeezerArtist(deezerResp.body)
                    verifiedDeezerImageUrl = artist?.let(::selectDeezerImageUrl)
                }

                is HttpResponse.NotFound -> Unit
                is HttpResponse.Failure -> {
                    hadNetworkError = true
                    lastErrorMessage = lastErrorMessage ?: deezerResp.message
                }
            }
        }

        if (verifiedDeezerImageUrl == null && wikipediaImageUrl == null && !isAmbiguousMbName) {
            when (val deezerResp = executeGetWithRetry(buildDeezerSearchUrl(cleanName))) {
                is HttpResponse.Success -> {
                    val artists = parseDeezerSearch(deezerResp.body)
                    val best = selectBestDeezerArtist(artists, cleanName)
                    searchedDeezerImageUrl = best?.let(::selectDeezerImageUrl)
                }

                is HttpResponse.NotFound -> Unit
                is HttpResponse.Failure -> {
                    hadNetworkError = true
                    lastErrorMessage = lastErrorMessage ?: deezerResp.message
                }
            }
        }

        // Guard against caching a partial network failure (e.g. MB 503 + Deezer image only).
        if (mbid == null && bio == null && hadNetworkError) {
            return@withContext ArtistInfoFetchResult.Error(
                lastErrorMessage ?: "Network error while fetching artist info",
            )
        }

        val finalImageUrl = verifiedDeezerImageUrl ?: wikipediaImageUrl ?: searchedDeezerImageUrl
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
        val first = executeMusicBrainzGetOnce(urlString)
        if (first is HttpResponse.Failure && isRetryableStatus(first.statusCode)) {
            delay(retryDelayMs(first.retryAfterSeconds))
            return executeMusicBrainzGetOnce(urlString)
        }
        return first
    }

    private suspend fun executeMusicBrainzGetOnce(urlString: String): HttpResponse {
        musicBrainzRateMutex.withLock {
            currentCoroutineContext().ensureActive()
            val elapsed = System.currentTimeMillis() - lastMusicBrainzRequestAtMs
            if (lastMusicBrainzRequestAtMs > 0L && elapsed < musicBrainzMinIntervalMs) {
                delay(musicBrainzMinIntervalMs - elapsed)
            }
            val response = executeGet(urlString)
            lastMusicBrainzRequestAtMs = System.currentTimeMillis()
            return response
        }
    }

    private suspend fun executeGetWithRetry(urlString: String): HttpResponse {
        val first = executeGet(urlString)
        if (first is HttpResponse.Failure && isRetryableStatus(first.statusCode)) {
            delay(retryDelayMs(first.retryAfterSeconds))
            return executeGet(urlString)
        }
        return first
    }

    private fun isRetryableStatus(statusCode: Int?): Boolean =
        statusCode == HTTP_TOO_MANY_REQUESTS || statusCode == HttpURLConnection.HTTP_UNAVAILABLE

    private fun retryDelayMs(retryAfterSeconds: Long?): Long =
        retryAfterSeconds?.coerceIn(1L, 5L)?.times(1_000L) ?: retryBackoffMs

    private suspend fun executeGet(urlString: String): HttpResponse {
        currentCoroutineContext().ensureActive()
        httpGetOverride?.let { override ->
            return override(urlString)
        }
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
                else -> {
                    val retryAfter = connection.getHeaderField("Retry-After")?.trim()?.toLongOrNull()
                    HttpResponse.Failure(
                        message = "HTTP $code from $urlString",
                        statusCode = code,
                        retryAfterSeconds = retryAfter,
                    )
                }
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

    internal sealed interface HttpResponse {
        data class Success(val body: String) : HttpResponse
        data object NotFound : HttpResponse
        data class Failure(
            val message: String,
            val statusCode: Int? = null,
            val retryAfterSeconds: Long? = null,
        ) : HttpResponse
    }

    companion object {
        private const val MUSICBRAINZ_BASE_URL = "https://musicbrainz.org/ws/2"
        private const val WIKIPEDIA_REST_BASE_URL = "https://en.wikipedia.org/api/rest_v1/page/summary"
        private const val WIKIPEDIA_ACTION_API_URL = "https://en.wikipedia.org/w/api.php"
        private const val WIKIDATA_API_URL = "https://www.wikidata.org/w/api.php"
        private const val DEEZER_ARTIST_URL = "https://api.deezer.com/artist"
        private const val DEEZER_SEARCH_URL = "https://api.deezer.com/search/artist"
        private const val MUSICBRAINZ_MIN_INTERVAL_MS = 1_100L
        private const val RETRY_BACKOFF_MS = 1_200L
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 8_000
        private const val MAX_RESPONSE_BYTES = 1024 * 1024
        private const val MAX_GENRES = 5
        private const val MAX_WIKIPEDIA_SEARCH_PROBES = 2
        private const val MAX_AMBIGUOUS_MB_PROBES = 3
        private const val DOMINANT_MB_TAG_VOTES = 15

        private val TRAILING_EDITION_REGEX = Regex(
            "\\s*(?:\\[(?:[^\\]]*)\\]|\\((?:[^)]*(?:deluxe|remaster|expanded|anniversary|bonus|edition|version|explicit|clean|single|ep|mono|stereo)[^)]*)\\))\\s*$",
            RegexOption.IGNORE_CASE,
        )

        internal const val MATCH_TIER_NONE = 0
        internal const val MATCH_TIER_THE_VARIANT = 1
        internal const val MATCH_TIER_LOOSE_EXACT = 2
        internal const val MATCH_TIER_EXACT = 3

        private val SKIPPED_PLACEHOLDER_ARTISTS = setOf(
            "unknown artist",
            "unknown",
            "various artists",
            "various",
            "soundtrack",
            "original soundtrack",
        )

        private val COMBINING_DIACRITICAL_MARKS = Regex("\\p{InCombiningDiacriticalMarks}+")
        private val APOSTROPHE_REGEX = Regex("['’`]")
        private val AMPERSAND_PLUS_REGEX = Regex("\\s*[&+]\\s*")
        private val NON_ALNUM_SPACE_REGEX = Regex("[^\\p{L}\\p{N}\\s]")
        private val MULTI_SPACE_REGEX = Regex("\\s+")
        private val HTML_TAG_REGEX = Regex("<[^>]+>")
        private val PAREN_SUFFIX_REGEX = Regex("^(.*?)\\s*\\(([^()]+)\\)\\s*$")

        private val TRIBUTE_OR_COVER_REGEX = Regex(
            "\\b(tribute|cover|karaoke|parody|impersonator)\\b",
            RegexOption.IGNORE_CASE,
        )

        private val NON_ARTIST_DISAMBIGUATOR_REGEX = Regex(
            "\\b(song|single|album|ep|mixtape|soundtrack|discography|film|movie|television|tv series|video game|game|franchise|novel|book|comic|episode|character|record label|label|festival|tour|genre|instrument|city|town|county|state|country|river|plant|animal|species|software|company|magazine|newspaper|disambiguation)\\b",
            RegexOption.IGNORE_CASE,
        )

        private val NON_ARTIST_DESCRIPTION_REGEX = Regex(
            "\\b(song|single|studio album|debut album|live album|compilation album|soundtrack album|album|ep|mixtape|soundtrack|discography|film|movie|television series|tv series|video game|game series|franchise|novel|book|comic|episode|character|record label|music festival|concert tour|tour|festival|series)\\b",
            RegexOption.IGNORE_CASE,
        )

        private val NON_ARTIST_LEAD_REGEX = Regex(
            "\\b(?:is|was|are|were)\\s+(?:a|an|the)\\s+([^.]{0,50}\\b)?(?:song|single|studio album|debut album|live album|compilation album|soundtrack album|album|ep|mixtape|film|movie|video game|television series|tv series|franchise|novel|book|record label|music festival|concert tour)\\b",
            RegexOption.IGNORE_CASE,
        )

        private val LEAD_STOPWORD_REGEX = Regex(
            "\\b(?:by|from|for|in|of|about|on|released|recorded|written|directed|developed|published|created|performed|composed|produced)\\b|[.,;:()]",
            RegexOption.IGNORE_CASE,
        )

        private val ARTIST_ROLE_MODIFIER_REGEX = Regex(
            "\\b(?:composer|songwriter|singer|singer-songwriter|rapper|musician|vocalist|producer|artist|performer|conductor|arranger|instrumentalist|band|group|duo|trio|orchestra|choir)\\b",
            RegexOption.IGNORE_CASE,
        )

        private val UNAMBIGUOUS_ARTIST_ROLE_REGEX = Regex(
            "\\b(band|musician|singer|singer-songwriter|songwriter|rapper|composer|vocalist|instrumentalist|guitarist|pianist|keyboardist|drummer|bassist|violinist|cellist|saxophonist|trumpeter|dj|disc jockey|orchestra|choir|choral|boy band|girl group|supergroup|beatmaker|turntablist|record producer|music producer|recording artist|hip hop artist|electronic artist|cantor|chanteuse|virtuoso)\\b",
            RegexOption.IGNORE_CASE,
        )

        private val GENERIC_ARTIST_ROLE_REGEX = Regex(
            "\\b(duo|trio|quartet|quintet|sextet|ensemble|group|project|collective|act|producer|artist|performer|entertainer)\\b",
            RegexOption.IGNORE_CASE,
        )

        private val SOLO_ARTIST_ROLE_REGEX = Regex(
            "\\b(singer|singer-songwriter|songwriter|rapper|musician|composer|vocalist|instrumentalist|guitarist|pianist|keyboardist|drummer|bassist|violinist|cellist|saxophonist|trumpeter|dj|disc jockey|record producer|music producer|producer|beatmaker|turntablist|cantor|chanteuse|virtuoso)\\b",
            RegexOption.IGNORE_CASE,
        )

        private val GROUP_ARTIST_ROLE_REGEX = Regex(
            "\\b(band|group|duo|trio|quartet|quintet|sextet|ensemble|orchestra|choir|choral|boy band|girl group|supergroup|project|collective|act)\\b",
            RegexOption.IGNORE_CASE,
        )

        private val MUSIC_CONTEXT_REGEX = Regex(
            "\\b(music|musical|rock|pop|hip hop|rap|jazz|metal|electronic|folk|indie|punk|soul|r&b|country|classical|ambient|techno|house|trance|dubstep|reggae|blues|funk|disco|synth|vocal|vocaloid|voicebank|singing|k-pop|j-pop|album|albums|single|singles|song|songs|record|records|recording|concert|concerts|band|singer|rapper|dj|soundtrack)\\b",
            RegexOption.IGNORE_CASE,
        )

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

        internal fun isSkippedPlaceholderArtist(name: String): Boolean =
            normalizeStrict(name) in SKIPPED_PLACEHOLDER_ARTISTS

        private fun normalizeWikiTitleKey(title: String): String =
            title.trim().replace('_', ' ').replace(MULTI_SPACE_REGEX, " ")

        internal fun normalizeStrict(value: String): String =
            value.trim().lowercase(Locale.ROOT).replace(MULTI_SPACE_REGEX, " ")

        internal fun normalizeLoose(value: String): String {
            val strict = normalizeStrict(value)
            if (strict.isEmpty()) return ""
            val decomposed = Normalizer.normalize(value, Normalizer.Form.NFD)
            val withoutLatinMarks = COMBINING_DIACRITICAL_MARKS.replace(decomposed, "")
            val recomposed = Normalizer.normalize(withoutLatinMarks, Normalizer.Form.NFC)
            val lowered = recomposed.lowercase(Locale.ROOT)
                .replace("ø", "o")
                .replace("ł", "l")
                .replace("æ", "ae")
                .replace("œ", "oe")
                .replace("ß", "ss")
                .replace("ð", "d")
                .replace("þ", "th")
            val result = lowered
                .replace(APOSTROPHE_REGEX, "")
                .replace(AMPERSAND_PLUS_REGEX, " and ")
                .replace(NON_ALNUM_SPACE_REGEX, " ")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
            return result.ifEmpty { strict }
        }

        internal fun artistNameMatchTier(candidate: String, target: String): Int {
            val candStrict = normalizeStrict(candidate)
            val targetStrict = normalizeStrict(target)
            if (candStrict.isEmpty() || targetStrict.isEmpty()) return MATCH_TIER_NONE
            if (candStrict == targetStrict) return MATCH_TIER_EXACT

            val candLoose = normalizeLoose(candidate)
            val targetLoose = normalizeLoose(target)
            if (candLoose.isNotEmpty() && candLoose == targetLoose) return MATCH_TIER_LOOSE_EXACT

            val candHasThe = candLoose.startsWith("the ")
            val targetHasThe = targetLoose.startsWith("the ")
            if (candHasThe || targetHasThe) {
                val candNoThe = candLoose.removePrefix("the ").trim()
                val targetNoThe = targetLoose.removePrefix("the ").trim()
                if (candNoThe.isNotEmpty() && candNoThe == targetNoThe) {
                    return MATCH_TIER_THE_VARIANT
                }
            }
            return MATCH_TIER_NONE
        }

        internal fun buildMusicBrainzSearchUrl(artistName: String): String {
            val escaped = artistName
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
            val query = encode("artist:\"$escaped\" OR alias:\"$escaped\"")
            return "$MUSICBRAINZ_BASE_URL/artist/?query=$query&fmt=json&limit=15"
        }

        internal fun buildMusicBrainzDetailUrl(mbid: String): String =
            "$MUSICBRAINZ_BASE_URL/artist/${encode(mbid)}?inc=url-rels+genres+tags+release-groups&fmt=json"

        internal fun normalizeReleaseTitle(raw: String): String {
            var current = raw.trim()
            while (true) {
                val stripped = TRAILING_EDITION_REGEX.replace(current, "").trim()
                if (stripped == current || stripped.isEmpty()) break
                current = stripped
            }
            return normalizeLoose(current)
        }

        internal fun matchesLocalDiscography(
            detail: MusicBrainzArtistDetail,
            context: ArtistLookupContext,
        ): Boolean {
            if (detail.releaseGroups.isEmpty()) return false
            val localNormalized = HashSet<String>()
            for (album in context.localAlbums) {
                val trimmed = album.trim()
                if (trimmed.isEmpty() || trimmed.equals("Unknown Album", ignoreCase = true)) continue
                normalizeReleaseTitle(trimmed).takeIf { it.length >= 2 }?.let(localNormalized::add)
                normalizeLoose(trimmed).takeIf { it.length >= 2 }?.let(localNormalized::add)
            }
            for (title in context.localTrackTitles) {
                val trimmed = title.trim()
                if (trimmed.isEmpty()) continue
                normalizeReleaseTitle(trimmed).takeIf { it.length >= 2 }?.let(localNormalized::add)
                normalizeLoose(trimmed).takeIf { it.length >= 2 }?.let(localNormalized::add)
            }
            if (localNormalized.isEmpty()) return false

            for (rg in detail.releaseGroups) {
                val rgRaw = rg.title.trim()
                if (rgRaw.isEmpty()) continue
                val parts = listOf(rgRaw) + rgRaw.split(" / ").map { it.trim() }
                for (part in parts) {
                    val normClean = normalizeReleaseTitle(part)
                    val normLoose = normalizeLoose(part)
                    if ((normClean.length >= 2 && normClean in localNormalized) ||
                        (normLoose.length >= 2 && normLoose in localNormalized)
                    ) {
                        return true
                    }
                }
            }
            return false
        }

        private fun hasLocalGenreOverlap(
            candidate: MusicBrainzSearchArtist,
            detail: MusicBrainzArtistDetail,
            context: ArtistLookupContext,
        ): Boolean {
            val localGenresNorm = context.localGenres
                .map { normalizeLoose(it) }
                .filter { it.isNotEmpty() }
                .toSet()
            if (localGenresNorm.isEmpty()) return false
            val remoteTags = (candidate.tags + detail.genres + detail.tags)
                .filter { it.count > 0 }
                .map { normalizeLoose(it.name) }
            return remoteTags.any { it in localGenresNorm }
        }

        private fun doesLocalYearContradictLifeSpan(
            lifeSpan: MusicBrainzLifeSpan?,
            localYears: List<Int>,
        ): Boolean {
            if (lifeSpan == null) return false
            val validYears = localYears.filter { it > 0 }
            if (validYears.isEmpty()) return false
            val beginYear = extractYear(lifeSpan.begin)?.toIntOrNull()
            val endYear = extractYear(lifeSpan.end)?.toIntOrNull()
            if (lifeSpan.ended == true && endYear != null && validYears.all { it > endYear + 5 }) {
                return true
            }
            if (beginYear != null && validYears.min() < beginYear - 2) {
                return true
            }
            return false
        }

        internal fun buildWikipediaSummaryUrl(title: String): String {
            val normalized = title.trim().replace(' ', '_')
            val encoded = URLEncoder.encode(normalized, "UTF-8").replace("+", "%20")
            return "$WIKIPEDIA_REST_BASE_URL/$encoded"
        }

        internal fun buildWikipediaArtistSearchUrl(artistName: String): String {
            val escaped = artistName.replace("\"", "\\\"")
            val query = "intitle:\"$escaped\" (band OR musician OR singer OR rapper OR composer OR \"record producer\" OR DJ OR \"musical group\" OR \"music duo\" OR vocalist)"
            return "$WIKIPEDIA_ACTION_API_URL?action=query&list=search&srsearch=${encode(query)}&srnamespace=0&srlimit=10&format=json&utf8=1"
        }

        internal fun buildWikidataUrl(entityId: String): String =
            "$WIKIDATA_API_URL?action=wbgetentities&ids=${encode(entityId)}&props=sitelinks&sitefilter=enwiki&format=json"

        internal fun buildDeezerArtistUrl(artistId: String): String =
            "$DEEZER_ARTIST_URL/${encode(artistId)}"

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
            context: ArtistLookupContext = ArtistLookupContext(),
        ): MusicBrainzSearchArtist? =
            selectBestMusicBrainzArtists(candidates, targetName, context).firstOrNull()

        internal fun selectBestMusicBrainzArtists(
            candidates: List<MusicBrainzSearchArtist>,
            targetName: String,
            context: ArtistLookupContext = ArtistLookupContext(),
        ): List<MusicBrainzSearchArtist> {
            if (candidates.isEmpty()) return emptyList()
            val localGenresNorm = context.localGenres
                .map { normalizeLoose(it) }
                .filter { it.isNotEmpty() }
                .toSet()
            val localYears = context.localReleaseYears.filter { it > 0 }
            val minLocalYear = localYears.minOrNull()
            val maxLocalYear = localYears.maxOrNull()

            return candidates
                .filter { it.id.isNotBlank() && it.name.isNotBlank() }
                .mapNotNull { candidate ->
                    val nameTier = artistNameMatchTier(candidate.name, targetName)
                    val aliasTier = candidate.aliases.maxOfOrNull { alias ->
                        artistNameMatchTier(alias.name, targetName)
                    } ?: MATCH_TIER_NONE
                    if (nameTier == MATCH_TIER_NONE && aliasTier == MATCH_TIER_NONE) {
                        return@mapNotNull null
                    }

                    val tierScore = when {
                        nameTier == MATCH_TIER_EXACT -> 1_200
                        nameTier == MATCH_TIER_LOOSE_EXACT -> 1_050
                        nameTier == MATCH_TIER_THE_VARIANT -> 900
                        aliasTier == MATCH_TIER_EXACT -> 950
                        aliasTier == MATCH_TIER_LOOSE_EXACT -> 850
                        else -> 700
                    }

                    val positiveTags = candidate.tags.filter { it.count > 0 }
                    val tagPopularityScore =
                        positiveTags.sumOf { it.count }.coerceAtMost(50) * 6 +
                            positiveTags.size.coerceAtMost(10) * 15

                    val metadataScore =
                        (if (!candidate.type.isNullOrBlank()) 25 else 0) +
                            (if (!candidate.beginArea?.name.isNullOrBlank()) 15 else 0) +
                            (if (!candidate.area?.name.isNullOrBlank() || !candidate.country.isNullOrBlank()) 15 else 0) +
                            (if (extractYear(candidate.lifeSpan?.begin) != null) 20 else 0)

                    val tributePenalty = if (isTributeOrCover(candidate.disambiguation, targetName)) -400 else 0

                    var localGenreScore = 0
                    if (localGenresNorm.isNotEmpty() && positiveTags.isNotEmpty()) {
                        var matches = 0
                        for (tag in positiveTags) {
                            val tagNorm = normalizeLoose(tag.name)
                            if (tagNorm in localGenresNorm) {
                                matches++
                            }
                        }
                        localGenreScore = (matches * 250).coerceAtMost(500)
                    }

                    var localYearScore = 0
                    val beginYear = extractYear(candidate.lifeSpan?.begin)?.toIntOrNull()
                    if (beginYear != null && minLocalYear != null && maxLocalYear != null) {
                        val endYear = extractYear(candidate.lifeSpan?.end)?.toIntOrNull()
                        localYearScore = if (endYear != null) {
                            when {
                                localYears.any { it in (beginYear - 1)..(endYear + 2) } -> 100
                                minLocalYear < beginYear - 2 -> -40
                                else -> 0
                            }
                        } else {
                            when {
                                maxLocalYear >= beginYear - 1 -> 60
                                minLocalYear < beginYear - 2 -> -40
                                else -> 0
                            }
                        }
                    }

                    val totalScore = tierScore +
                        candidate.score +
                        tagPopularityScore +
                        metadataScore +
                        tributePenalty +
                        localGenreScore +
                        localYearScore
                    candidate to totalScore
                }
                .sortedByDescending { it.second }
                .map { it.first }
        }

        private fun isTributeOrCover(disambiguation: String?, targetName: String): Boolean {
            if (disambiguation.isNullOrBlank()) return false
            if (TRIBUTE_OR_COVER_REGEX.containsMatchIn(targetName)) return false
            return TRIBUTE_OR_COVER_REGEX.containsMatchIn(disambiguation)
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

        internal fun extractDeezerArtistId(relations: List<MusicBrainzRelation>): String? {
            for (rel in relations) {
                val url = rel.url?.resource?.trim().orEmpty()
                if (!url.contains("deezer.com/", ignoreCase = true)) continue
                val afterArtist = url.substringAfter("/artist/", "")
                if (afterArtist.isEmpty()) continue
                val id = afterArtist.substringBefore('/').substringBefore('?').substringBefore('#').trim()
                if (id.isNotEmpty() && id.all { it.isDigit() }) {
                    return id
                }
            }
            return null
        }

        internal fun parseWikidataEnglishTitleResult(body: String, entityId: String): WikidataTitleResult =
            runCatching {
                val root = json.parseToJsonElement(body).jsonObject
                val entities = root["entities"] as? JsonObject ?: return WikidataTitleResult.Invalid
                val entity = entities[entityId] as? JsonObject ?: return WikidataTitleResult.Invalid
                val sitelinks = entity["sitelinks"] as? JsonObject
                val enwiki = sitelinks?.get("enwiki") as? JsonObject
                val title = enwiki?.get("title")?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotEmpty() }
                if (title != null) {
                    WikidataTitleResult.Found(title)
                } else {
                    WikidataTitleResult.NoEnglishWiki
                }
            }.getOrDefault(WikidataTitleResult.Invalid)

        internal fun parseWikidataEnglishTitle(body: String, entityId: String): String? =
            (parseWikidataEnglishTitleResult(body, entityId) as? WikidataTitleResult.Found)?.title

        internal fun parseWikipediaSummary(body: String): WikipediaSummaryResponse? =
            runCatching {
                json.decodeFromString<WikipediaSummaryResponse>(body)
            }.getOrNull()

        internal fun parseWikipediaSearch(body: String): List<WikipediaSearchHit> =
            runCatching {
                json.decodeFromString<WikipediaSearchResponse>(body).query?.search.orEmpty()
            }.getOrDefault(emptyList())

        internal fun splitWikipediaTitle(title: String): Pair<String, String?> {
            val trimmed = title.trim()
            val match = PAREN_SUFFIX_REGEX.matchEntire(trimmed) ?: return trimmed to null
            val base = match.groupValues[1].trim()
            val disambig = match.groupValues[2].trim().takeIf { it.isNotEmpty() }
            return base to disambig
        }

        internal fun isUsableWikipediaSummary(summary: WikipediaSummaryResponse): Boolean {
            if (summary.type.equals("disambiguation", ignoreCase = true)) return false
            return !summary.extract.isNullOrBlank()
        }

        internal fun isMatchingMusicArtistWikipediaSummary(
            summary: WikipediaSummaryResponse,
            targetName: String,
            artistTypeHint: String? = null,
        ): Boolean {
            if (!isUsableWikipediaSummary(summary)) return false
            val title = summary.title?.trim()?.takeIf { it.isNotEmpty() } ?: return false
            val (baseTitle, disambiguator) = splitWikipediaTitle(title)
            if (artistNameMatchTier(baseTitle, targetName) == MATCH_TIER_NONE) return false

            if (disambiguator != null && isNonArtistDisambiguator(disambiguator)) {
                return false
            }

            val description = summary.description?.trim().orEmpty()
            val extractLead = extractLeadText(summary.extract.orEmpty())

            if (isWorkOrNonArtistDescription(description) || isWorkOrNonArtistLead(extractLead)) {
                return false
            }

            val hasArtistSignal =
                (disambiguator != null && hasMusicArtistRole(disambiguator)) ||
                    hasMusicArtistRole(description) ||
                    hasMusicArtistRole(extractLead)
            if (!hasArtistSignal) return false

            if (!isConsistentWithArtistType(artistTypeHint, disambiguator, description, extractLead)) {
                return false
            }

            return true
        }

        internal fun selectWikipediaSearchCandidates(
            hits: List<WikipediaSearchHit>,
            targetName: String,
            artistTypeHint: String? = null,
            originHint: String? = null,
            context: ArtistLookupContext = ArtistLookupContext(),
        ): List<String> {
            if (hits.isEmpty()) return emptyList()
            val originTokens = originHint
                ?.split(',', ' ')
                ?.map { normalizeLoose(it) }
                ?.filter { it.length >= 3 }
                ?.toSet()
                .orEmpty()
            val genreTokens = context.localGenres
                .map { normalizeLoose(it) }
                .filter { it.length >= 3 }
                .toSet()
            val yearStrings = context.localReleaseYears
                .filter { it > 0 }
                .map { it.toString() }
                .toSet()

            val seen = HashSet<String>()
            return hits.mapIndexedNotNull { index, hit ->
                val rawTitle = hit.title.trim()
                if (rawTitle.isEmpty()) return@mapIndexedNotNull null
                val (baseTitle, disambiguator) = splitWikipediaTitle(rawTitle)
                val titleTier = artistNameMatchTier(baseTitle, targetName)
                if (titleTier == MATCH_TIER_NONE) return@mapIndexedNotNull null
                if (disambiguator != null && isNonArtistDisambiguator(disambiguator)) {
                    return@mapIndexedNotNull null
                }

                val cleanSnippet = HTML_TAG_REGEX.replace(hit.snippet, " ")
                val combinedText = listOfNotNull(disambiguator, cleanSnippet).joinToString(" ")
                val combinedNorm = normalizeLoose(combinedText)

                var score = when (titleTier) {
                    MATCH_TIER_EXACT -> 400
                    MATCH_TIER_LOOSE_EXACT -> 300
                    else -> 200
                }

                if (disambiguator != null && hasMusicArtistRole(disambiguator)) {
                    score += 200
                }

                if (!artistTypeHint.isNullOrBlank()) {
                    val isGroup = hasGroupOnlyRole(disambiguator, cleanSnippet)
                    val isSolo = hasSoloOnlyRole(disambiguator, cleanSnippet)
                    when {
                        artistTypeHint.equals("Person", ignoreCase = true) -> {
                            if (isSolo) score += 120
                            if (isGroup) score -= 200
                        }
                        artistTypeHint.equals("Group", ignoreCase = true) -> {
                            if (isGroup) score += 120
                            if (isSolo) score -= 200
                        }
                    }
                }

                if (originTokens.isNotEmpty() && originTokens.any { combinedNorm.contains(it) }) {
                    score += 100
                }
                if (genreTokens.isNotEmpty() && genreTokens.any { combinedNorm.contains(it) }) {
                    score += 100
                }
                if (yearStrings.isNotEmpty() && yearStrings.any { combinedText.contains(it) }) {
                    score += 100
                }

                score += (10 - index).coerceAtLeast(0) * 8
                rawTitle to score
            }
                .sortedByDescending { it.second }
                .mapNotNull { (title, _) ->
                    val key = normalizeStrict(title)
                    if (seen.add(key)) title else null
                }
        }

        internal fun isLikelyInvalidCachedBio(
            artistName: String,
            bio: String?,
            wikipediaUrl: String?,
        ): Boolean {
            if (bio.isNullOrBlank()) return false
            val lead = extractLeadText(bio)
            if (isWorkOrNonArtistLead(lead)) return true
            return !hasMusicArtistRole(lead) && !MUSIC_CONTEXT_REGEX.containsMatchIn(bio)
        }

        private fun isNonArtistDisambiguator(disambiguator: String): Boolean {
            if (hasMusicArtistRole(disambiguator)) return false
            return NON_ARTIST_DISAMBIGUATOR_REGEX.containsMatchIn(disambiguator)
        }

        private fun isWorkOrNonArtistDescription(description: String): Boolean {
            if (description.isBlank()) return false
            if (hasMusicArtistRole(description)) return false
            return NON_ARTIST_DESCRIPTION_REGEX.containsMatchIn(description)
        }

        private fun isWorkOrNonArtistLead(lead: String): Boolean {
            if (lead.isBlank()) return false
            for (match in NON_ARTIST_LEAD_REGEX.findAll(lead)) {
                val between = match.groupValues.getOrNull(1).orEmpty()
                if (ARTIST_ROLE_MODIFIER_REGEX.containsMatchIn(between)) {
                    continue
                }
                val afterStart = match.range.last + 1
                val tail = if (afterStart < lead.length) {
                    lead.substring(afterStart, (afterStart + 36).coerceAtMost(lead.length))
                } else {
                    ""
                }
                val immediateTail = LEAD_STOPWORD_REGEX.split(tail, limit = 2).firstOrNull().orEmpty()
                if (ARTIST_ROLE_MODIFIER_REGEX.containsMatchIn(immediateTail)) {
                    continue
                }
                return true
            }
            return false
        }

        private fun hasMusicArtistRole(text: String): Boolean {
            if (text.isBlank()) return false
            if (UNAMBIGUOUS_ARTIST_ROLE_REGEX.containsMatchIn(text)) return true
            return GENERIC_ARTIST_ROLE_REGEX.containsMatchIn(text) &&
                MUSIC_CONTEXT_REGEX.containsMatchIn(text)
        }

        private fun hasGroupOnlyRole(disambiguator: String?, text: String): Boolean {
            val scope = listOfNotNull(disambiguator, text).joinToString(" ")
            return GROUP_ARTIST_ROLE_REGEX.containsMatchIn(scope) &&
                !SOLO_ARTIST_ROLE_REGEX.containsMatchIn(scope)
        }

        private fun hasSoloOnlyRole(disambiguator: String?, text: String): Boolean {
            val scope = listOfNotNull(disambiguator, text).joinToString(" ")
            val hasBorn = text.contains("(born ", ignoreCase = true)
            val hasGroup = GROUP_ARTIST_ROLE_REGEX.containsMatchIn(scope)
            return (hasBorn || SOLO_ARTIST_ROLE_REGEX.containsMatchIn(scope)) && !hasGroup
        }

        private fun isConsistentWithArtistType(
            artistTypeHint: String?,
            disambiguator: String?,
            description: String,
            extractLead: String,
        ): Boolean {
            if (artistTypeHint.isNullOrBlank()) return true
            val primaryText = listOfNotNull(disambiguator, description).joinToString(" ")
                .ifBlank { extractLead }
            return when {
                artistTypeHint.equals("Person", ignoreCase = true) ->
                    !hasGroupOnlyRole(disambiguator, primaryText)
                artistTypeHint.equals("Group", ignoreCase = true) ->
                    !hasSoloOnlyRole(disambiguator, primaryText)
                else -> true
            }
        }

        private fun extractLeadText(extract: String): String {
            val trimmed = extract.trim()
            if (trimmed.isEmpty()) return ""
            val limit = trimmed.length.coerceAtMost(320)
            val prefix = trimmed.substring(0, limit)
            var sentences = 0
            for (i in prefix.indices) {
                val ch = prefix[i]
                if ((ch == '.' || ch == '!' || ch == '?') &&
                    (i + 1 == prefix.length || prefix[i + 1].isWhitespace())
                ) {
                    sentences++
                    if (sentences >= 2) {
                        return prefix.substring(0, i + 1)
                    }
                }
            }
            return prefix
        }

        internal fun selectWikipediaImageUrl(summary: WikipediaSummaryResponse): String? =
            summary.originalImage?.source?.trim()?.takeIf { it.isNotEmpty() }
                ?: summary.thumbnail?.source?.trim()?.takeIf { it.isNotEmpty() }

        internal fun parseDeezerArtist(body: String): DeezerArtist? =
            runCatching {
                json.decodeFromString<DeezerArtist>(body)
            }.getOrNull()

        internal fun parseDeezerSearch(body: String): List<DeezerArtist> =
            runCatching {
                json.decodeFromString<DeezerArtistSearchResponse>(body).data
            }.getOrDefault(emptyList())

        internal fun selectBestDeezerArtist(
            candidates: List<DeezerArtist>,
            targetName: String,
        ): DeezerArtist? {
            if (candidates.isEmpty()) return null
            return candidates
                .filter { it.name.isNotBlank() && selectDeezerImageUrl(it) != null }
                .mapNotNull { candidate ->
                    val tier = artistNameMatchTier(candidate.name, targetName)
                    if (tier == MATCH_TIER_NONE) return@mapNotNull null
                    val score = tier.toLong() * 1_000_000_000L + candidate.nbFan.toLong()
                    candidate to score
                }
                .maxByOrNull { it.second }
                ?.first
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
            val cleaned = raw.trim().replace(MULTI_SPACE_REGEX, " ")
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

        private fun encode(value: String): String =
            URLEncoder.encode(value, "UTF-8")
    }
}
