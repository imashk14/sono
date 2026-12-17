package dev.imashk.sono.core.data.metadata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistInfoClientTest {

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
    fun `wikidata sitelink parsing resolves english wikipedia title`() {
        val json = """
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

        assertEquals("Radiohead", ArtistInfoClient.parseWikidataEnglishTitle(json, "Q44190"))
        assertNull(ArtistInfoClient.parseWikidataEnglishTitle(json, "Q99999"))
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
    fun `deezer search parsing selects exact match and filters placeholder images`() {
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
    }

    @Test
    fun `url builders encode artist names and titles properly`() {
        val mbSearch = ArtistInfoClient.buildMusicBrainzSearchUrl("Björk")
        assertTrue(mbSearch.startsWith("https://musicbrainz.org/ws/2/artist/?query="))
        assertTrue(mbSearch.endsWith("&fmt=json&limit=5"))

        val mbDetail = ArtistInfoClient.buildMusicBrainzDetailUrl("abc-123")
        assertEquals("https://musicbrainz.org/ws/2/artist/abc-123?inc=url-rels+genres+tags&fmt=json", mbDetail)

        val wiki = ArtistInfoClient.buildWikipediaSummaryUrl("Daft Punk")
        assertEquals("https://en.wikipedia.org/api/rest_v1/page/summary/Daft_Punk", wiki)

        val deezer = ArtistInfoClient.buildDeezerSearchUrl("Daft Punk")
        assertEquals("https://api.deezer.com/search/artist?q=Daft+Punk&limit=5", deezer)
    }
}
