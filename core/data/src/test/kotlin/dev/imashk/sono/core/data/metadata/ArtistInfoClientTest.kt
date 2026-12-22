package dev.imashk.sono.core.data.metadata

import dev.imashk.sono.core.model.AppBuildInfo
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class ArtistInfoClientTest {

    private fun fakeClient(
        handler: (String) -> ArtistInfoClient.HttpResponse,
    ): ArtistInfoClient = ArtistInfoClient(
        appBuildInfo = AppBuildInfo("1.1.0"),
        httpGetOverride = handler,
        musicBrainzMinIntervalMs = 0L,
        retryBackoffMs = 0L,
    )

    @Test
    fun `musicBrainz search parsing and exact match selection`() {
        val json = """
            {
              "artists": [
                {
                  "id": "partial-1",
                  "name": "Radiohead Tribute",
                  "type": "Group",
                  "score": 100
                },
                {
                  "id": "a74b1b7f-71a5-4011-9441-d0b5e4122711",
                  "name": "Radiohead",
                  "sort-name": "Radiohead",
                  "type": "Group",
                  "score": 98,
                  "country": "GB",
                  "area": { "name": "United Kingdom" },
                  "begin-area": { "name": "Abingdon" },
                  "life-span": { "begin": "1985", "ended": false }
                }
              ]
            }
        """.trimIndent()

        val parsed = ArtistInfoClient.parseMusicBrainzSearch(json)
        assertEquals(2, parsed.size)

        val best = ArtistInfoClient.selectBestMusicBrainzArtist(parsed, "radiohead")
        assertNotNull(best)
        assertEquals("a74b1b7f-71a5-4011-9441-d0b5e4122711", best?.id)
        assertEquals("Abingdon, United Kingdom", ArtistInfoClient.formatOrigin(best?.beginArea?.name, best?.area?.name, best?.country))
        assertEquals("1985–present", ArtistInfoClient.formatActiveYears(best?.lifeSpan))
    }

    @Test
    fun `musicBrainz strict matching rejects tribute and substring-only candidates`() {
        val candidates = listOf(
            MusicBrainzSearchArtist(id = "1", name = "Radiohead Tribute", type = "Group", score = 100),
            MusicBrainzSearchArtist(id = "2", name = "Fallout Shelter", type = "Group", score = 100),
            MusicBrainzSearchArtist(id = "3", name = "Asia", type = "Group", score = 100),
        )
        assertNull(ArtistInfoClient.selectBestMusicBrainzArtist(candidates, "Radiohead"))
        assertNull(ArtistInfoClient.selectBestMusicBrainzArtist(candidates, "Fallout"))
        assertNull(ArtistInfoClient.selectBestMusicBrainzArtist(candidates, "Sia"))
    }

    @Test
    fun `musicBrainz supports diacritics, punctuation, aliases, The prefix, symbols, and CJK`() {
        assertEquals(
            ArtistInfoClient.MATCH_TIER_LOOSE_EXACT,
            ArtistInfoClient.artistNameMatchTier("Beyoncé", "Beyonce"),
        )
        assertEquals(
            ArtistInfoClient.MATCH_TIER_LOOSE_EXACT,
            ArtistInfoClient.artistNameMatchTier("Simon & Garfunkel", "Simon and Garfunkel"),
        )
        assertEquals(
            ArtistInfoClient.MATCH_TIER_THE_VARIANT,
            ArtistInfoClient.artistNameMatchTier("The Beatles", "Beatles"),
        )
        assertEquals(
            ArtistInfoClient.MATCH_TIER_EXACT,
            ArtistInfoClient.artistNameMatchTier("!!!", "!!!"),
        )
        assertEquals(
            ArtistInfoClient.MATCH_TIER_EXACT,
            ArtistInfoClient.artistNameMatchTier("宇多田ヒカル", "宇多田ヒカル"),
        )
        // Japanese kana with dakuten must NOT fold to unvoiced kana.
        assertEquals(
            ArtistInfoClient.MATCH_TIER_NONE,
            ArtistInfoClient.artistNameMatchTier("が", "か"),
        )

        val pinkCandidate = MusicBrainzSearchArtist(
            id = "pink-id",
            name = "P!nk",
            type = "Person",
            score = 95,
            aliases = listOf(MusicBrainzAlias(name = "Pink", type = "Artist name")),
        )
        assertEquals(
            "pink-id",
            ArtistInfoClient.selectBestMusicBrainzArtist(listOf(pinkCandidate), "Pink")?.id,
        )
    }

    @Test
    fun `musicBrainz homonym disambiguation prefers notable artist and local context`() {
        val emptyStub = MusicBrainzSearchArtist(
            id = "stub-id",
            name = "Fallout",
            score = 100,
        )
        val notableMetalBand = MusicBrainzSearchArtist(
            id = "metal-id",
            name = "Fallout",
            type = "Group",
            score = 100,
            lifeSpan = MusicBrainzLifeSpan(begin = "1979", end = "1982", ended = true),
            tags = listOf(
                MusicBrainzTag(name = "heavy metal", count = 8),
                MusicBrainzTag(name = "doom metal", count = 5),
            ),
        )
        val indieBand = MusicBrainzSearchArtist(
            id = "indie-id",
            name = "Fallout",
            type = "Group",
            score = 100,
            lifeSpan = MusicBrainzLifeSpan(begin = "2018", ended = false),
            tags = listOf(
                MusicBrainzTag(name = "indie rock", count = 2),
            ),
        )
        val tributeBand = MusicBrainzSearchArtist(
            id = "tribute-id",
            name = "Fallout",
            type = "Group",
            score = 100,
            disambiguation = "tribute band",
            tags = listOf(
                MusicBrainzTag(name = "heavy metal", count = 20),
                MusicBrainzTag(name = "rock", count = 20),
            ),
        )

        // Without local context, notable non-tribute metal band beats empty stub and tribute.
        assertEquals(
            "metal-id",
            ArtistInfoClient.selectBestMusicBrainzArtist(
                listOf(emptyStub, tributeBand, indieBand, notableMetalBand),
                "Fallout",
            )?.id,
        )

        // With local indie rock / 2021 context, indie band wins over the 1979 metal band.
        assertEquals(
            "indie-id",
            ArtistInfoClient.selectBestMusicBrainzArtist(
                listOf(emptyStub, notableMetalBand, indieBand),
                "Fallout",
                context = ArtistLookupContext(
                    localGenres = listOf("Indie Rock"),
                    localReleaseYears = listOf(2021),
                ),
            )?.id,
        )
    }

    @Test
    fun `musicBrainz detail parsing extracts genres, wikipedia title, and wikidata id`() {
        val json = """
            {
              "id": "a74b1b7f-71a5-4011-9441-d0b5e4122711",
              "name": "Radiohead",
              "type": "Group",
              "country": "GB",
              "area": { "name": "United Kingdom" },
              "begin-area": { "name": "Abingdon" },
              "life-span": { "begin": "1985-01-01", "end": "2020-12-31", "ended": true },
              "genres": [
                { "name": "art rock", "count": 12 },
                { "name": "alternative rock", "count": 18 },
                { "name": "electronic", "count": 7 },
                { "name": "experimental rock", "count": 5 },
                { "name": "indie rock", "count": 4 },
                { "name": "britpop", "count": 2 }
              ],
              "tags": [
                { "name": "ignored tag", "count": 99 }
              ],
              "relations": [
                {
                  "type": "wikidata",
                  "url": { "resource": "https://www.wikidata.org/wiki/Q44190" }
                },
                {
                  "type": "wikipedia",
                  "url": { "resource": "https://en.wikipedia.org/wiki/Radiohead_%28band%29" }
                }
              ]
            }
        """.trimIndent()

        val detail = ArtistInfoClient.parseMusicBrainzDetail(json)
        assertNotNull(detail)
        requireNotNull(detail)

        assertEquals("1985–2020", ArtistInfoClient.formatActiveYears(detail.lifeSpan))
        assertEquals(
            listOf("Alternative Rock", "Art Rock", "Electronic", "Experimental Rock", "Indie Rock"),
            ArtistInfoClient.extractGenres(detail),
        )
        assertEquals("Radiohead (band)", ArtistInfoClient.extractEnglishWikipediaTitle(detail.relations))
        assertEquals("Q44190", ArtistInfoClient.extractWikidataEntityId(detail.relations))
    }

    @Test
    fun `musicBrainz extracts tags when genres list is empty`() {
        val json = """
            {
              "id": "123",
              "name": "Example",
              "genres": [],
              "tags": [
                { "name": "ambient", "count": 5 },
                { "name": "zero count", "count": 0 },
                { "name": "Ambient", "count": 2 }
              ]
            }
        """.trimIndent()

        val detail = ArtistInfoClient.parseMusicBrainzDetail(json)
        requireNotNull(detail)
        assertEquals(listOf("Ambient"), ArtistInfoClient.extractGenres(detail))
    }

    @Test
    fun `wikidata sitelink parsing distinguishes found, missing enwiki, and invalid`() {
        val foundJson = """
            {
              "entities": {
                "Q44190": {
                  "id": "Q44190",
                  "sitelinks": {
                    "enwiki": {
                      "site": "enwiki",
                      "title": "Radiohead"
                    }
                  }
                }
              }
            }
        """.trimIndent()

        assertEquals("Radiohead", ArtistInfoClient.parseWikidataEnglishTitle(foundJson, "Q44190"))
        assertEquals(
            WikidataTitleResult.Found("Radiohead"),
            ArtistInfoClient.parseWikidataEnglishTitleResult(foundJson, "Q44190"),
        )
        assertNull(ArtistInfoClient.parseWikidataEnglishTitle(foundJson, "Q99999"))
        assertEquals(
            WikidataTitleResult.Invalid,
            ArtistInfoClient.parseWikidataEnglishTitleResult(foundJson, "Q99999"),
        )

        val noEnwikiJson = """
            {
              "entities": {
                "Q12345": {
                  "id": "Q12345",
                  "sitelinks": {
                    "frwiki": { "site": "frwiki", "title": "Artiste" }
                  }
                }
              }
            }
        """.trimIndent()
        assertEquals(
            WikidataTitleResult.NoEnglishWiki,
            ArtistInfoClient.parseWikidataEnglishTitleResult(noEnwikiJson, "Q12345"),
        )
    }

    @Test
    fun `wikipedia summary parsing handles standard and disambiguation pages`() {
        val standardJson = """
            {
              "type": "standard",
              "title": "Radiohead",
              "extract": "Radiohead are an English rock band formed in Abingdon, Oxfordshire, in 1985.",
              "thumbnail": { "source": "https://upload.wikimedia.org/thumb.jpg" },
              "originalimage": { "source": "https://upload.wikimedia.org/orig.jpg" },
              "content_urls": {
                "desktop": { "page": "https://en.wikipedia.org/wiki/Radiohead" }
              }
            }
        """.trimIndent()

        val standard = ArtistInfoClient.parseWikipediaSummary(standardJson)
        requireNotNull(standard)
        assertTrue(ArtistInfoClient.isUsableWikipediaSummary(standard))
        assertEquals("https://upload.wikimedia.org/orig.jpg", ArtistInfoClient.selectWikipediaImageUrl(standard))
        assertEquals("https://en.wikipedia.org/wiki/Radiohead", standard.contentUrls?.desktop?.page)

        val disambigJson = """
            {
              "type": "disambiguation",
              "title": "Muse",
              "extract": "Muse may refer to:"
            }
        """.trimIndent()

        val disambig = ArtistInfoClient.parseWikipediaSummary(disambigJson)
        requireNotNull(disambig)
        assertFalse(ArtistInfoClient.isUsableWikipediaSummary(disambig))
    }

    @Test
    fun `wikipedia artist summary validation accepts composers and rejects non-artists and type mismatches`() {
        val hansZimmer = WikipediaSummaryResponse(
            type = "standard",
            title = "Hans Zimmer",
            description = "German film score composer",
            extract = "Hans Florian Zimmer is a German film score composer and music producer.",
        )
        assertTrue(
            ArtistInfoClient.isMatchingMusicArtistWikipediaSummary(
                summary = hansZimmer,
                targetName = "Hans Zimmer",
                artistTypeHint = "Person",
            ),
        )

        val falloutBand = WikipediaSummaryResponse(
            type = "standard",
            title = "Fallout (band)",
            description = "American heavy metal band",
            extract = "Fallout was an American heavy metal band formed in Brooklyn, New York.",
        )
        assertTrue(
            ArtistInfoClient.isMatchingMusicArtistWikipediaSummary(
                summary = falloutBand,
                targetName = "Fallout",
                artistTypeHint = "Group",
            ),
        )
        assertFalse(
            ArtistInfoClient.isMatchingMusicArtistWikipediaSummary(
                summary = falloutBand,
                targetName = "Fallout",
                artistTypeHint = "Person",
            ),
        )

        val nuclearFallout = WikipediaSummaryResponse(
            type = "standard",
            title = "Nuclear fallout",
            description = "Residual radioactive material",
            extract = "Nuclear fallout is the residual radioactive material propelled into the upper atmosphere.",
        )
        assertFalse(
            ArtistInfoClient.isMatchingMusicArtistWikipediaSummary(
                summary = nuclearFallout,
                targetName = "Fallout",
            ),
        )
    }

    @Test
    fun `fetchArtistInfo rejects nuclear fallout and resolves Fallout band via wikipedia search`() = runTest {
        val client = fakeClient { url ->
            when {
                url.contains("musicbrainz.org/ws/2/artist/?") -> ArtistInfoClient.HttpResponse.Success(
                    """{"artists":[{"id":"mb-fallout","name":"Fallout","type":"Group","score":100}]}""",
                )
                url.contains("musicbrainz.org/ws/2/artist/mb-fallout") -> ArtistInfoClient.HttpResponse.Success(
                    """{"id":"mb-fallout","name":"Fallout","type":"Group","relations":[],"genres":[],"tags":[]}""",
                )
                url.endsWith("/page/summary/Fallout") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "type":"standard",
                        "title":"Nuclear fallout",
                        "description":"Residual radioactive material",
                        "extract":"Nuclear fallout is the residual radioactive material propelled into the upper atmosphere following a nuclear blast.",
                        "content_urls":{"desktop":{"page":"https://en.wikipedia.org/wiki/Nuclear_fallout"}}
                    }""",
                )
                url.contains("en.wikipedia.org/w/api.php") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "query":{"search":[
                            {"title":"Fallout (franchise)","snippet":"video game series"},
                            {"title":"Fallout (song)","snippet":"song by Marianas Trench"},
                            {"title":"Fallout (band)","snippet":"American heavy metal band formed in 1979"}
                        ]}
                    }""",
                )
                url.endsWith("/page/summary/Fallout_%28band%29") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "type":"standard",
                        "title":"Fallout (band)",
                        "description":"American heavy metal band",
                        "extract":"Fallout was an American heavy metal band formed in Brooklyn, New York in 1979.",
                        "content_urls":{"desktop":{"page":"https://en.wikipedia.org/wiki/Fallout_(band)"}}
                    }""",
                )
                url.contains("api.deezer.com") -> ArtistInfoClient.HttpResponse.Success("""{"data":[]}""")
                else -> ArtistInfoClient.HttpResponse.NotFound
            }
        }

        val result = client.fetchArtistInfo("Fallout")
        assertTrue(result is ArtistInfoFetchResult.Found)
        val found = result as ArtistInfoFetchResult.Found
        assertEquals("https://en.wikipedia.org/wiki/Fallout_(band)", found.wikipediaUrl)
        assertTrue(found.bio.orEmpty().contains("heavy metal band"))
    }

    @Test
    fun `fetchArtistInfo rejects all non-artist Fallout results when no band article exists`() = runTest {
        val client = fakeClient { url ->
            when {
                url.contains("musicbrainz.org/ws/2/artist/?") -> ArtistInfoClient.HttpResponse.Success(
                    """{"artists":[{"id":"mb-fallout","name":"Fallout","type":"Group","score":100}]}""",
                )
                url.contains("musicbrainz.org/ws/2/artist/mb-fallout") -> ArtistInfoClient.HttpResponse.Success(
                    """{"id":"mb-fallout","name":"Fallout","type":"Group","relations":[],"genres":[],"tags":[]}""",
                )
                url.endsWith("/page/summary/Fallout") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "type":"standard",
                        "title":"Nuclear fallout",
                        "description":"Residual radioactive material",
                        "extract":"Nuclear fallout is the residual radioactive material propelled into the upper atmosphere."
                    }""",
                )
                url.contains("en.wikipedia.org/w/api.php") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "query":{"search":[
                            {"title":"Fallout (franchise)","snippet":"video game series"},
                            {"title":"Fallout (song)","snippet":"2011 single by Marianas Trench"},
                            {"title":"Fallout (album)","snippet":"studio album by Catfish"}
                        ]}
                    }""",
                )
                url.contains("api.deezer.com") -> ArtistInfoClient.HttpResponse.Success("""{"data":[]}""")
                else -> ArtistInfoClient.HttpResponse.NotFound
            }
        }

        val result = client.fetchArtistInfo("Fallout")
        assertTrue(result is ArtistInfoFetchResult.Found)
        val found = result as ArtistInfoFetchResult.Found
        assertNull(found.bio)
        assertNull(found.wikipediaUrl)
    }

    @Test
    fun `fetchArtistInfo resolves Muse, Ghost, Future, and lowercase daft punk via search fallback`() = runTest {
        // Muse (direct disambiguation -> Muse (band))
        val museClient = fakeClient { url ->
            when {
                url.contains("musicbrainz.org") -> ArtistInfoClient.HttpResponse.Success("""{"artists":[]}""")
                url.endsWith("/page/summary/Muse") -> ArtistInfoClient.HttpResponse.Success(
                    """{"type":"disambiguation","title":"Muse","extract":"Muse may refer to:"}""",
                )
                url.contains("en.wikipedia.org/w/api.php") -> ArtistInfoClient.HttpResponse.Success(
                    """{"query":{"search":[{"title":"Muse (band)","snippet":"English rock band"}]}}""",
                )
                url.endsWith("/page/summary/Muse_%28band%29") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "type":"standard",
                        "title":"Muse (band)",
                        "description":"English rock band",
                        "extract":"Muse are an English rock band from Teignmouth, Devon.",
                        "content_urls":{"desktop":{"page":"https://en.wikipedia.org/wiki/Muse_(band)"}}
                    }""",
                )
                url.contains("api.deezer.com") -> ArtistInfoClient.HttpResponse.Success("""{"data":[]}""")
                else -> ArtistInfoClient.HttpResponse.NotFound
            }
        }
        val muse = museClient.fetchArtistInfo("Muse") as ArtistInfoFetchResult.Found
        assertEquals("https://en.wikipedia.org/wiki/Muse_(band)", muse.wikipediaUrl)

        // Ghost (supernatural spirits -> Ghost (Swedish band))
        val ghostClient = fakeClient { url ->
            when {
                url.contains("musicbrainz.org") -> ArtistInfoClient.HttpResponse.Success("""{"artists":[]}""")
                url.endsWith("/page/summary/Ghost") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "type":"standard",
                        "title":"Ghost",
                        "description":"Soul or spirit of a dead person",
                        "extract":"In folklore, a ghost is the soul or spirit of a dead person."
                    }""",
                )
                url.contains("en.wikipedia.org/w/api.php") -> ArtistInfoClient.HttpResponse.Success(
                    """{"query":{"search":[{"title":"Ghost (Swedish band)","snippet":"Swedish rock band"}]}}""",
                )
                url.endsWith("/page/summary/Ghost_%28Swedish_band%29") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "type":"standard",
                        "title":"Ghost (Swedish band)",
                        "description":"Swedish rock band",
                        "extract":"Ghost is a Swedish rock band formed in Linköping in 2006.",
                        "content_urls":{"desktop":{"page":"https://en.wikipedia.org/wiki/Ghost_(Swedish_band)"}}
                    }""",
                )
                url.contains("api.deezer.com") -> ArtistInfoClient.HttpResponse.Success("""{"data":[]}""")
                else -> ArtistInfoClient.HttpResponse.NotFound
            }
        }
        val ghost = ghostClient.fetchArtistInfo("Ghost") as ArtistInfoFetchResult.Found
        assertEquals("https://en.wikipedia.org/wiki/Ghost_(Swedish_band)", ghost.wikipediaUrl)

        // Future (time concept -> Future (rapper))
        val futureClient = fakeClient { url ->
            when {
                url.contains("musicbrainz.org") -> ArtistInfoClient.HttpResponse.Success("""{"artists":[]}""")
                url.endsWith("/page/summary/Future") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "type":"standard",
                        "title":"Future",
                        "description":"Time after the present",
                        "extract":"The future is the time after the present."
                    }""",
                )
                url.contains("en.wikipedia.org/w/api.php") -> ArtistInfoClient.HttpResponse.Success(
                    """{"query":{"search":[{"title":"Future (rapper)","snippet":"American rapper (born 1983)"}]}}""",
                )
                url.endsWith("/page/summary/Future_%28rapper%29") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "type":"standard",
                        "title":"Future (rapper)",
                        "description":"American rapper (born 1983)",
                        "extract":"Nayvadius DeMun Cash, known professionally as Future, is an American rapper and singer.",
                        "content_urls":{"desktop":{"page":"https://en.wikipedia.org/wiki/Future_(rapper)"}}
                    }""",
                )
                url.contains("api.deezer.com") -> ArtistInfoClient.HttpResponse.Success("""{"data":[]}""")
                else -> ArtistInfoClient.HttpResponse.NotFound
            }
        }
        val future = futureClient.fetchArtistInfo("Future") as ArtistInfoFetchResult.Found
        assertEquals("https://en.wikipedia.org/wiki/Future_(rapper)", future.wikipediaUrl)

        // Lowercase "daft punk" (404 on direct summary -> search resolves "Daft Punk")
        val daftClient = fakeClient { url ->
            when {
                url.contains("musicbrainz.org") -> ArtistInfoClient.HttpResponse.Success("""{"artists":[]}""")
                url.endsWith("/page/summary/daft_punk") -> ArtistInfoClient.HttpResponse.NotFound
                url.contains("en.wikipedia.org/w/api.php") -> ArtistInfoClient.HttpResponse.Success(
                    """{"query":{"search":[{"title":"Daft Punk","snippet":"French electronic music duo"}]}}""",
                )
                url.endsWith("/page/summary/Daft_Punk") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "type":"standard",
                        "title":"Daft Punk",
                        "description":"French electronic music duo",
                        "extract":"Daft Punk were a French electronic music duo formed in 1993 in Paris.",
                        "content_urls":{"desktop":{"page":"https://en.wikipedia.org/wiki/Daft_Punk"}}
                    }""",
                )
                url.contains("api.deezer.com") -> ArtistInfoClient.HttpResponse.Success("""{"data":[]}""")
                else -> ArtistInfoClient.HttpResponse.NotFound
            }
        }
        val daft = daftClient.fetchArtistInfo("daft punk") as ArtistInfoFetchResult.Found
        assertEquals("https://en.wikipedia.org/wiki/Daft_Punk", daft.wikipediaUrl)
    }

    @Test
    fun `secondary musicBrainz detail probe adopts runner-up when top match is empty stub`() = runTest {
        val client = fakeClient { url ->
            when {
                url.contains("musicbrainz.org/ws/2/artist/?") -> ArtistInfoClient.HttpResponse.Success(
                    """{"artists":[
                        {"id":"stub-1","name":"Echo","score":100},
                        {"id":"real-2","name":"Echo","score":99}
                    ]}""",
                )
                url.contains("musicbrainz.org/ws/2/artist/stub-1") -> ArtistInfoClient.HttpResponse.Success(
                    """{"id":"stub-1","name":"Echo","genres":[],"tags":[],"relations":[]}""",
                )
                url.contains("musicbrainz.org/ws/2/artist/real-2") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "id":"real-2",
                        "name":"Echo",
                        "type":"Group",
                        "genres":[{"name":"rock","count":3}],
                        "relations":[
                            {"type":"wikipedia","url":{"resource":"https://en.wikipedia.org/wiki/Echo_(band)"}}
                        ]
                    }""",
                )
                url.endsWith("/page/summary/Echo_%28band%29") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "type":"standard",
                        "title":"Echo (band)",
                        "description":"Rock band",
                        "extract":"Echo is a rock band.",
                        "content_urls":{"desktop":{"page":"https://en.wikipedia.org/wiki/Echo_(band)"}}
                    }""",
                )
                url.contains("api.deezer.com") -> ArtistInfoClient.HttpResponse.Success("""{"data":[]}""")
                else -> ArtistInfoClient.HttpResponse.NotFound
            }
        }

        val found = client.fetchArtistInfo("Echo") as ArtistInfoFetchResult.Found
        assertEquals("real-2", found.mbid)
        assertEquals("https://en.wikipedia.org/wiki/Echo_(band)", found.wikipediaUrl)
        assertEquals(listOf("Rock"), found.genres)
    }

    @Test
    fun `wikidata NoEnglishWiki suppresses unverified wikipedia fallback search`() = runTest {
        var wikiCalled = false
        val client = fakeClient { url ->
            when {
                url.contains("musicbrainz.org/ws/2/artist/?") -> ArtistInfoClient.HttpResponse.Success(
                    """{"artists":[{"id":"mb-obscure","name":"Fallout","type":"Group","score":100}]}""",
                )
                url.contains("musicbrainz.org/ws/2/artist/mb-obscure") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "id":"mb-obscure",
                        "name":"Fallout",
                        "type":"Group",
                        "relations":[{"type":"wikidata","url":{"resource":"https://www.wikidata.org/wiki/Q77777"}}]
                    }""",
                )
                url.contains("wikidata.org") -> ArtistInfoClient.HttpResponse.Success(
                    """{"entities":{"Q77777":{"id":"Q77777","sitelinks":{"dewiki":{"site":"dewiki","title":"Fallout"}}}}}""",
                )
                url.contains("wikipedia.org") -> {
                    wikiCalled = true
                    ArtistInfoClient.HttpResponse.Success("""{"type":"standard","title":"Fallout (band)","extract":"Wrong band"}""")
                }
                url.contains("api.deezer.com") -> ArtistInfoClient.HttpResponse.Success("""{"data":[]}""")
                else -> ArtistInfoClient.HttpResponse.NotFound
            }
        }

        val found = client.fetchArtistInfo("Fallout") as ArtistInfoFetchResult.Found
        assertEquals("mb-obscure", found.mbid)
        assertNull(found.bio)
        assertFalse(wikiCalled)
    }

    @Test
    fun `musicBrainz retries on 503 and partial error guard prevents caching deezer-only result`() = runTest {
        // 503 followed by 200 succeeds.
        var mbSearchAttempts = 0
        val retryClient = fakeClient { url ->
            when {
                url.contains("musicbrainz.org/ws/2/artist/?") -> {
                    mbSearchAttempts++
                    if (mbSearchAttempts == 1) {
                        ArtistInfoClient.HttpResponse.Failure("HTTP 503", statusCode = 503)
                    } else {
                        ArtistInfoClient.HttpResponse.Success(
                            """{"artists":[{"id":"ok-id","name":"Boards of Canada","type":"Group","score":100}]}""",
                        )
                    }
                }
                url.contains("musicbrainz.org/ws/2/artist/ok-id") -> ArtistInfoClient.HttpResponse.Success(
                    """{"id":"ok-id","name":"Boards of Canada","type":"Group","relations":[]}""",
                )
                url.contains("api.deezer.com") -> ArtistInfoClient.HttpResponse.Success("""{"data":[]}""")
                else -> ArtistInfoClient.HttpResponse.NotFound
            }
        }
        val retried = retryClient.fetchArtistInfo("Boards of Canada") as ArtistInfoFetchResult.Found
        assertEquals("ok-id", retried.mbid)
        assertEquals(2, mbSearchAttempts)

        // Persistent MB 503 + Deezer image only -> returns Error (not 30-day cached Found).
        val partialFailClient = fakeClient { url ->
            when {
                url.contains("musicbrainz.org") -> ArtistInfoClient.HttpResponse.Failure("HTTP 503", statusCode = 503)
                url.contains("api.deezer.com") -> ArtistInfoClient.HttpResponse.Success(
                    """{"data":[{"id":1,"name":"Muse","picture_xl":"https://cdn/muse.jpg","nb_fan":100000}]}""",
                )
                else -> ArtistInfoClient.HttpResponse.NotFound
            }
        }
        val errorResult = partialFailClient.fetchArtistInfo("Muse")
        assertTrue(errorResult is ArtistInfoFetchResult.Error)
    }

    @Test
    fun `placeholder artists return NotFound with zero HTTP calls`() = runTest {
        var calls = 0
        val client = fakeClient {
            calls++
            ArtistInfoClient.HttpResponse.NotFound
        }
        assertEquals(ArtistInfoFetchResult.NotFound, client.fetchArtistInfo("Unknown Artist"))
        assertEquals(ArtistInfoFetchResult.NotFound, client.fetchArtistInfo("Various Artists"))
        assertEquals(ArtistInfoFetchResult.NotFound, client.fetchArtistInfo("Original Soundtrack"))
        assertEquals(0, calls)
    }

    @Test
    fun `deezer search parsing selects exact match, rejects substrings, and filters placeholder images`() {
        val json = """
            {
              "data": [
                {
                  "id": 1,
                  "name": "Coldplay",
                  "picture_big": "https://e-cdns-images.dzcdn.net/images/artist//500x500-000000-80-0-0.jpg",
                  "picture_xl": "https://e-cdns-images.dzcdn.net/images/artist//1000x1000-000000-80-0-0.jpg",
                  "nb_fan": 999999
                },
                {
                  "id": 2,
                  "name": "Coldplay Tribute",
                  "picture_xl": "https://e-cdns-images.dzcdn.net/images/artist/tribute/1000x1000.jpg",
                  "nb_fan": 500
                },
                {
                  "id": 3,
                  "name": "Coldplay",
                  "picture_big": "https://e-cdns-images.dzcdn.net/images/artist/real/500x500.jpg",
                  "picture_xl": "https://e-cdns-images.dzcdn.net/images/artist/real/1000x1000.jpg",
                  "nb_fan": 12000000
                }
              ]
            }
        """.trimIndent()

        val artists = ArtistInfoClient.parseDeezerSearch(json)
        assertEquals(3, artists.size)
        assertNull(ArtistInfoClient.selectDeezerImageUrl(artists[0]))

        val best = ArtistInfoClient.selectBestDeezerArtist(artists, "coldplay")
        assertNotNull(best)
        assertEquals(3L, best?.id)
        assertEquals(
            "https://e-cdns-images.dzcdn.net/images/artist/real/1000x1000.jpg",
            ArtistInfoClient.selectDeezerImageUrl(best!!),
        )

        // Substring-only matches are rejected.
        val substringOnly = listOf(
            DeezerArtist(id = 10, name = "Asia", pictureXl = "https://cdn/asia.jpg", nbFan = 500_000),
            DeezerArtist(id = 11, name = "Fallout Shelter", pictureXl = "https://cdn/fs.jpg", nbFan = 50_000),
        )
        assertNull(ArtistInfoClient.selectBestDeezerArtist(substringOnly, "Sia"))
        assertNull(ArtistInfoClient.selectBestDeezerArtist(substringOnly, "Fallout"))
    }

    @Test
    fun `isLikelyInvalidCachedBio flags bogus cached articles and keeps valid artist bios`() {
        assertTrue(
            ArtistInfoClient.isLikelyInvalidCachedBio(
                artistName = "Fallout",
                bio = "Nuclear fallout is the residual radioactive material propelled into the upper atmosphere.",
                wikipediaUrl = "https://en.wikipedia.org/wiki/Nuclear_fallout",
            ),
        )
        assertTrue(
            ArtistInfoClient.isLikelyInvalidCachedBio(
                artistName = "Future",
                bio = "The future is the time after the present. Its arrival is considered inevitable.",
                wikipediaUrl = "https://en.wikipedia.org/wiki/Future",
            ),
        )
        assertTrue(
            ArtistInfoClient.isLikelyInvalidCachedBio(
                artistName = "Fallout",
                bio = "Fallout is a song recorded by Canadian pop rock band Marianas Trench.",
                wikipediaUrl = "https://en.wikipedia.org/wiki/Fallout_(song)",
            ),
        )
        assertFalse(
            ArtistInfoClient.isLikelyInvalidCachedBio(
                artistName = "Radiohead",
                bio = "Radiohead are an English rock band formed in Abingdon, Oxfordshire, in 1985.",
                wikipediaUrl = "https://en.wikipedia.org/wiki/Radiohead",
            ),
        )
        assertFalse(
            ArtistInfoClient.isLikelyInvalidCachedBio(
                artistName = "Daft Punk",
                bio = "Daft Punk were a French electronic music duo formed in 1993 in Paris.",
                wikipediaUrl = "https://en.wikipedia.org/wiki/Daft_Punk",
            ),
        )
        assertFalse(
            ArtistInfoClient.isLikelyInvalidCachedBio(
                artistName = "Hatsune Miku",
                bio = "Hatsune Miku is a Vocaloid software voicebank developed by Crypton Future Media and performs live concerts.",
                wikipediaUrl = "https://en.wikipedia.org/wiki/Hatsune_Miku",
            ),
        )
    }

    @Test
    fun `url builders encode artist names, quotes, backslashes, and titles properly`() {
        val mbSearch = ArtistInfoClient.buildMusicBrainzSearchUrl("Björk")
        assertTrue(mbSearch.startsWith("https://musicbrainz.org/ws/2/artist/?query="))
        assertTrue(mbSearch.endsWith("&fmt=json&limit=15"))
        val decodedQuery = URLDecoder.decode(
            mbSearch.substringAfter("query=").substringBefore("&fmt="),
            "UTF-8",
        )
        assertEquals("artist:\"Björk\" OR alias:\"Björk\"", decodedQuery)

        val escapedSearch = ArtistInfoClient.buildMusicBrainzSearchUrl("A \"B\" \\ C")
        val decodedEscaped = URLDecoder.decode(
            escapedSearch.substringAfter("query=").substringBefore("&fmt="),
            "UTF-8",
        )
        assertEquals("artist:\"A \\\"B\\\" \\\\ C\" OR alias:\"A \\\"B\\\" \\\\ C\"", decodedEscaped)

        val mbDetail = ArtistInfoClient.buildMusicBrainzDetailUrl("abc-123")
        assertEquals("https://musicbrainz.org/ws/2/artist/abc-123?inc=url-rels+genres+tags+release-groups&fmt=json", mbDetail)

        val wiki = ArtistInfoClient.buildWikipediaSummaryUrl("Daft Punk")
        assertEquals("https://en.wikipedia.org/api/rest_v1/page/summary/Daft_Punk", wiki)

        val wikiSearch = ArtistInfoClient.buildWikipediaArtistSearchUrl("Fallout")
        assertTrue(wikiSearch.startsWith("https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch="))
        assertTrue(wikiSearch.endsWith("&srnamespace=0&srlimit=10&format=json&utf8=1"))

        val deezer = ArtistInfoClient.buildDeezerSearchUrl("Daft Punk")
        assertEquals("https://api.deezer.com/search/artist?q=Daft+Punk&limit=5", deezer)

        val deezerArtist = ArtistInfoClient.buildDeezerArtistUrl("12345")
        assertEquals("https://api.deezer.com/artist/12345", deezerArtist)
    }

    @Test
    fun `extractDeezerArtistId parses musicBrainz deezer relations`() {
        val relations = listOf(
            MusicBrainzRelation(
                type = "streaming",
                url = MusicBrainzRelationUrl("https://www.deezer.com/artist/54321?utm_source=mb"),
            ),
            MusicBrainzRelation(
                type = "wikipedia",
                url = MusicBrainzRelationUrl("https://en.wikipedia.org/wiki/Fallout_(band)"),
            ),
        )
        assertEquals("54321", ArtistInfoClient.extractDeezerArtistId(relations))
    }

    @Test
    fun `portrait selection prefers direct deezer relation, then wikipedia, and skips ambiguous deezer search`() = runTest {
        // 1. Direct MB -> Deezer relation wins over Wikipedia image even on ambiguous name.
        val directClient = fakeClient { url ->
            when {
                url.contains("musicbrainz.org/ws/2/artist/?") -> ArtistInfoClient.HttpResponse.Success(
                    """{"artists":[
                        {"id":"mb-1","name":"Fallout","type":"Group","score":100},
                        {"id":"mb-2","name":"Fallout","type":"Group","score":98}
                    ]}""",
                )
                url.contains("musicbrainz.org/ws/2/artist/mb-1") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "id":"mb-1","name":"Fallout","type":"Group",
                        "relations":[
                            {"type":"wikipedia","url":{"resource":"https://en.wikipedia.org/wiki/Fallout_(band)"}},
                            {"type":"streaming","url":{"resource":"https://www.deezer.com/artist/999"}}
                        ]
                    }""",
                )
                url.endsWith("/page/summary/Fallout_%28band%29") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "type":"standard","title":"Fallout (band)",
                        "extract":"Fallout was an American heavy metal band.",
                        "originalimage":{"source":"https://upload.wikimedia.org/band.jpg"}
                    }""",
                )
                url.endsWith("/artist/999") -> ArtistInfoClient.HttpResponse.Success(
                    """{"id":999,"name":"Fallout","picture_xl":"https://cdn.deezer.com/verified_band.jpg"}""",
                )
                else -> ArtistInfoClient.HttpResponse.NotFound
            }
        }
        val direct = directClient.fetchArtistInfo("Fallout") as ArtistInfoFetchResult.Found
        assertEquals("https://cdn.deezer.com/verified_band.jpg", direct.imageUrl)

        // 2. Ambiguous MB homonyms without Deezer relation or Wikipedia image skip unverified Deezer search.
        var deezerSearchCalled = false
        val ambiguousNoImageClient = fakeClient { url ->
            when {
                url.contains("musicbrainz.org/ws/2/artist/?") -> ArtistInfoClient.HttpResponse.Success(
                    """{"artists":[
                        {"id":"mb-1","name":"Fallout","type":"Group","score":100},
                        {"id":"mb-2","name":"Fallout","type":"Group","score":98}
                    ]}""",
                )
                url.contains("musicbrainz.org/ws/2/artist/mb-1") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "id":"mb-1","name":"Fallout","type":"Group",
                        "relations":[{"type":"wikipedia","url":{"resource":"https://en.wikipedia.org/wiki/Fallout_(band)"}}]
                    }""",
                )
                url.endsWith("/page/summary/Fallout_%28band%29") -> ArtistInfoClient.HttpResponse.Success(
                    """{"type":"standard","title":"Fallout (band)","extract":"Fallout was an American heavy metal band."}""",
                )
                url.contains("api.deezer.com/search/artist") -> {
                    deezerSearchCalled = true
                    ArtistInfoClient.HttpResponse.Success(
                        """{"data":[{"id":7,"name":"Fallout","picture_xl":"https://cdn.deezer.com/vault_boy.jpg","nb_fan":99999}]}""",
                    )
                }
                else -> ArtistInfoClient.HttpResponse.NotFound
            }
        }
        val ambiguous = ambiguousNoImageClient.fetchArtistInfo("Fallout") as ArtistInfoFetchResult.Found
        assertNull(ambiguous.imageUrl)
        assertFalse(deezerSearchCalled)

        // 3. Unambiguous artist still falls back to Deezer search when Wikipedia has no image.
        val unambiguousClient = fakeClient { url ->
            when {
                url.contains("musicbrainz.org/ws/2/artist/?") -> ArtistInfoClient.HttpResponse.Success(
                    """{"artists":[{"id":"mb-unique","name":"Khruangbin","type":"Group","score":100}]}""",
                )
                url.contains("musicbrainz.org/ws/2/artist/mb-unique") -> ArtistInfoClient.HttpResponse.Success(
                    """{"id":"mb-unique","name":"Khruangbin","type":"Group","relations":[]}""",
                )
                url.contains("api.deezer.com/search/artist") -> ArtistInfoClient.HttpResponse.Success(
                    """{"data":[{"id":42,"name":"Khruangbin","picture_xl":"https://cdn.deezer.com/khruangbin.jpg","nb_fan":500000}]}""",
                )
                else -> ArtistInfoClient.HttpResponse.NotFound
            }
        }
        val unambiguous = unambiguousClient.fetchArtistInfo("Khruangbin") as ArtistInfoFetchResult.Found
        assertEquals("https://cdn.deezer.com/khruangbin.jpg", unambiguous.imageUrl)
    }

    @Test
    fun `ambiguous Fallout soundtrack rejects unrelated UK punk and Brooklyn metal bands`() = runTest {
        var wikiSearchCalled = false
        val client = fakeClient { url ->
            when {
                url.contains("musicbrainz.org/ws/2/artist/?") -> ArtistInfoClient.HttpResponse.Success(
                    """{"artists":[
                        {"id":"uk-punk","name":"Fallout","type":"Group","score":100,"area":{"name":"Surrey, United Kingdom"},"tags":[{"name":"anarcho-punk","count":2}]},
                        {"id":"bk-metal","name":"Fallout","type":"Group","score":99,"begin-area":{"name":"New York"},"life-span":{"begin":"1979","end":"1982","ended":true},"tags":[{"name":"heavy metal","count":2}]}
                    ]}""",
                )
                url.contains("musicbrainz.org/ws/2/artist/uk-punk") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "id":"uk-punk","name":"Fallout","type":"Group",
                        "area":{"name":"Surrey, United Kingdom"},
                        "genres":[{"name":"punk","count":1},{"name":"anarcho-punk","count":1}],
                        "relations":[],
                        "release-groups":[{"id":"rg-self","title":"Fallout"}]
                    }""",
                )
                url.contains("musicbrainz.org/ws/2/artist/bk-metal") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "id":"bk-metal","name":"Fallout","type":"Group",
                        "begin-area":{"name":"New York"},
                        "life-span":{"begin":"1979","end":"1982","ended":true},
                        "genres":[{"name":"heavy metal","count":2}],
                        "relations":[{"type":"wikipedia","url":{"resource":"https://en.wikipedia.org/wiki/Fallout_(band)"}}],
                        "release-groups":[{"id":"rg-1","title":"Rock Hard / Batteries Not Included"}]
                    }""",
                )
                url.contains("en.wikipedia.org") -> {
                    wikiSearchCalled = true
                    ArtistInfoClient.HttpResponse.Success(
                        """{"type":"standard","title":"Fallout (band)","extract":"Fallout was an American heavy metal band."}""",
                    )
                }
                else -> ArtistInfoClient.HttpResponse.NotFound
            }
        }

        val result = client.fetchArtistInfo(
            artistName = "Fallout",
            context = ArtistLookupContext(
                localReleaseYears = listOf(2015),
                localAlbums = listOf("Fallout 4 (Soundtrack Selections Featuring Lynda Carter)"),
                localTrackTitles = listOf("Baby It's Just You"),
            ),
        )
        assertEquals(ArtistInfoFetchResult.NotFound, result)
        assertFalse(wikiSearchCalled)
    }

    @Test
    fun `ambiguous Fallout with Batteries Not Included verifies Brooklyn metal band via release groups`() = runTest {
        val client = fakeClient { url ->
            when {
                url.contains("musicbrainz.org/ws/2/artist/?") -> ArtistInfoClient.HttpResponse.Success(
                    """{"artists":[
                        {"id":"uk-punk","name":"Fallout","type":"Group","score":100,"area":{"name":"Surrey, United Kingdom"},"tags":[{"name":"anarcho-punk","count":3}]},
                        {"id":"bk-metal","name":"Fallout","type":"Group","score":99,"begin-area":{"name":"New York"},"life-span":{"begin":"1979","end":"1982","ended":true},"tags":[{"name":"heavy metal","count":1}]}
                    ]}""",
                )
                url.contains("musicbrainz.org/ws/2/artist/uk-punk") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "id":"uk-punk","name":"Fallout","type":"Group",
                        "area":{"name":"Surrey, United Kingdom"},
                        "genres":[{"name":"punk","count":1}],
                        "relations":[],
                        "release-groups":[{"id":"rg-self","title":"System Reject"}]
                    }""",
                )
                url.contains("musicbrainz.org/ws/2/artist/bk-metal") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "id":"bk-metal","name":"Fallout","type":"Group",
                        "begin-area":{"name":"New York"},
                        "life-span":{"begin":"1979","end":"1982","ended":true},
                        "genres":[{"name":"heavy metal","count":1}],
                        "relations":[{"type":"wikipedia","url":{"resource":"https://en.wikipedia.org/wiki/Fallout_(band)"}}],
                        "release-groups":[{"id":"rg-1","title":"Rock Hard / Batteries Not Included"}]
                    }""",
                )
                url.endsWith("/page/summary/Fallout_%28band%29") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "type":"standard","title":"Fallout (band)",
                        "description":"American heavy metal band",
                        "extract":"Fallout was an American heavy metal band formed in 1979 based in Brooklyn, New York City.",
                        "content_urls":{"desktop":{"page":"https://en.wikipedia.org/wiki/Fallout_(band)"}}
                    }""",
                )
                else -> ArtistInfoClient.HttpResponse.NotFound
            }
        }

        val found = client.fetchArtistInfo(
            artistName = "Fallout",
            context = ArtistLookupContext(
                localReleaseYears = listOf(1981),
                localAlbums = listOf("Batteries Not Included"),
                localTrackTitles = listOf("Batteries Not Included"),
            ),
        ) as ArtistInfoFetchResult.Found
        assertEquals("bk-metal", found.mbid)
        assertEquals("New York", found.origin)
        assertEquals("https://en.wikipedia.org/wiki/Fallout_(band)", found.wikipediaUrl)
    }

    @Test
    fun `dominant ambiguous artist is accepted even when local track is not in release groups`() = runTest {
        val client = fakeClient { url ->
            when {
                url.contains("musicbrainz.org/ws/2/artist/?") -> ArtistInfoClient.HttpResponse.Success(
                    """{"artists":[
                        {"id":"muse-uk","name":"Muse","type":"Group","score":100,"life-span":{"begin":"1994","ended":false},"tags":[{"name":"alternative rock","count":22}]},
                        {"id":"muse-small","name":"Muse","type":"Group","score":90,"tags":[{"name":"pop","count":1}]}
                    ]}""",
                )
                url.contains("musicbrainz.org/ws/2/artist/muse-uk") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "id":"muse-uk","name":"Muse","type":"Group",
                        "life-span":{"begin":"1994","ended":false},
                        "genres":[{"name":"alternative rock","count":22}],
                        "relations":[{"type":"wikidata","url":{"resource":"https://www.wikidata.org/wiki/Q22151"}}],
                        "release-groups":[{"id":"rg-abs","title":"Absolution"}]
                    }""",
                )
                url.contains("wikidata.org") -> ArtistInfoClient.HttpResponse.Success(
                    """{"entities":{"Q22151":{"id":"Q22151","sitelinks":{"enwiki":{"site":"enwiki","title":"Muse (band)"}}}}}""",
                )
                url.endsWith("/page/summary/Muse_%28band%29") -> ArtistInfoClient.HttpResponse.Success(
                    """{
                        "type":"standard","title":"Muse (band)",
                        "extract":"Muse are an English rock band from Teignmouth, Devon.",
                        "content_urls":{"desktop":{"page":"https://en.wikipedia.org/wiki/Muse_(band)"}}
                    }""",
                )
                else -> ArtistInfoClient.HttpResponse.NotFound
            }
        }

        val found = client.fetchArtistInfo(
            artistName = "Muse",
            context = ArtistLookupContext(
                localReleaseYears = listOf(2003),
                localAlbums = listOf("Rare B-Side Compilation"),
                localTrackTitles = listOf("Unreleased Demo"),
            ),
        ) as ArtistInfoFetchResult.Found
        assertEquals("muse-uk", found.mbid)
        assertEquals("https://en.wikipedia.org/wiki/Muse_(band)", found.wikipediaUrl)
    }

    @Test
    fun `matchesLocalDiscography strips edition suffixes and never substring-matches`() {
        val detail = MusicBrainzArtistDetail(
            releaseGroups = listOf(
                MusicBrainzReleaseGroup(id = "1", title = "Fallout"),
                MusicBrainzReleaseGroup(id = "2", title = "Ok Computer (Remastered)"),
                MusicBrainzReleaseGroup(id = "3", title = "Rock Hard / Batteries Not Included"),
            ),
        )
        assertFalse(
            ArtistInfoClient.matchesLocalDiscography(
                detail,
                ArtistLookupContext(
                    localAlbums = listOf("Fallout 4 (Soundtrack Selections Featuring Lynda Carter)"),
                    localTrackTitles = listOf("Baby It's Just You"),
                ),
            ),
        )
        assertTrue(
            ArtistInfoClient.matchesLocalDiscography(
                detail,
                ArtistLookupContext(localAlbums = listOf("OK Computer [Deluxe Edition]")),
            ),
        )
        assertTrue(
            ArtistInfoClient.matchesLocalDiscography(
                detail,
                ArtistLookupContext(localAlbums = listOf("Batteries Not Included")),
            ),
        )
    }
}
