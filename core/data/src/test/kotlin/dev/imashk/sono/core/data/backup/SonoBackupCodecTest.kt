package dev.imashk.sono.core.data.backup

import dev.imashk.sono.core.database.dao.PlaylistBackupLookup
import dev.imashk.sono.core.database.dao.TrackBackupLookup
import dev.imashk.sono.core.database.entity.ListeningEventEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SonoBackupCodecTest {

    @Test
    fun `encode and decode round-trips payload and ignores unknown fields`() {
        val original = SonoBackupPayload(
            schemaVersion = 1,
            exportedAtMs = 1_700_000_000_000L,
            listeningEvents = listOf(
                BackupListeningEvent(
                    trackRelativePath = "Artist/Album/01 Track.flac",
                    trackFingerprint = "abc123",
                    fileSize = 24_000_000L,
                    durationMs = 215_000L,
                    trackTitle = "Track One",
                    artistName = "Artist A",
                    albumKey = "album_key_1",
                    albumTitle = "Album One",
                    playedAtMs = 1_699_999_000_000L,
                    durationListenedMs = 210_000L,
                    completed = true,
                    genres = listOf("Electronic", "Ambient"),
                    playlistRelativePath = "Night Mix.m3u8",
                    playlistName = "Night Mix",
                ),
            ),
            recentTrackPaths = listOf("Artist/Album/01 Track.flac"),
            recentTrackFingerprints = listOf("abc123"),
            preferences = BackupUserPreferences(
                themeMode = "DARK",
                dynamicColor = false,
                albumDynamicColor = true,
                amoledBlack = true,
                bitPerfectUsbAudio = false,
                audioOffloadEnabled = true,
                autoFetchLyrics = true,
                trackListeningStats = true,
                autoMixesEnabled = false,
                songSortOrder = "ARTIST_ASC",
            ),
            playlistIconCovers = mapOf(
                "night mix.m3u8" to BackupPlaylistIconCover(
                    iconKey = "nightlight",
                    colorKey = "midnight",
                ),
            ),
        )

        val encoded = SonoBackupCodec.encode(original)
        val decoded = SonoBackupCodec.decode(encoded)
        assertEquals(original, decoded)

        val withFutureField = encoded.toString(Charsets.UTF_8)
            .replaceFirst("{", "{\"futureField\":\"ignored\",")
            .toByteArray(Charsets.UTF_8)
        assertEquals(original, SonoBackupCodec.decode(withFutureField))
    }

    @Test
    fun `mergeBackupEvents deduplicates and prefers richer metadata`() {
        val sparse = BackupListeningEvent(
            trackRelativePath = null,
            trackFingerprint = null,
            trackTitle = "Midnight",
            artistName = "Artist A",
            albumKey = "alb1",
            albumTitle = "Album 1",
            playedAtMs = 1_000L,
            durationListenedMs = 180_000L,
            completed = true,
            genres = emptyList(),
        )
        val rich = sparse.copy(
            trackRelativePath = "Artist A/Album 1/01 Midnight.flac",
            trackFingerprint = "fp_1",
            fileSize = 12_345_678L,
            durationMs = 180_000L,
            genres = listOf("Indie"),
            playlistRelativePath = "Chill.m3u",
            playlistName = "Chill",
        )
        val secondEvent = sparse.copy(
            trackTitle = "Sunrise",
            playedAtMs = 2_000L,
        )

        val merged = SonoBackupCodec.mergeBackupEvents(
            primary = listOf(sparse),
            secondary = listOf(rich, secondEvent),
        )

        assertEquals(2, merged.size)
        assertEquals("Sunrise", merged[0].trackTitle)
        assertEquals("Artist A/Album 1/01 Midnight.flac", merged[1].trackRelativePath)
        assertEquals("fp_1", merged[1].trackFingerprint)
        assertEquals(listOf("Indie"), merged[1].genres)
        assertEquals("Chill.m3u", merged[1].playlistRelativePath)
    }

    @Test
    fun `planRestore matches moved and renamed tracks via metadata fingerprint and file signature`() {
        val movedTrack = TrackBackupLookup(
            id = 42L,
            relativePath = "Music/New Folder/Renamed File.flac",
            title = "Echoes",
            albumTitle = "Horizon",
            albumKey = "horizon::artist",
            artistsDisplay = "Artist X, Guest Y",
            trackNumber = 3,
            discNumber = 1,
            durationMs = 245_000L,
            fileSize = 31_457_280L,
        )
        val movedFingerprint = SonoBackupCodec.computeTrackFingerprint(movedTrack)

        val retaggedSameAudio = TrackBackupLookup(
            id = 55L,
            relativePath = "Archive/Unknown/07 Track.mp3",
            title = "Updated Tag Title",
            albumTitle = "Updated Album",
            albumKey = "updated::key",
            artistsDisplay = "Artist Z",
            trackNumber = 7,
            discNumber = 1,
            durationMs = 198_123L,
            fileSize = 8_765_432L,
        )

        val genericOne = TrackBackupLookup(
            id = 101L,
            relativePath = "A/Intro.flac",
            title = "Intro",
            albumTitle = "First",
            albumKey = "first::dup",
            artistsDisplay = "Same Artist",
            trackNumber = 1,
            discNumber = 1,
            durationMs = 60_000L,
            fileSize = 5_000_000L,
        )
        val genericTwo = TrackBackupLookup(
            id = 102L,
            relativePath = "B/Intro.flac",
            title = "Intro",
            albumTitle = "Second",
            albumKey = "second::dup",
            artistsDisplay = "Same Artist",
            trackNumber = 1,
            discNumber = 1,
            durationMs = 75_000L,
            fileSize = 6_000_000L,
        )

        val playlists = listOf(
            PlaylistBackupLookup(id = 9L, relativePath = "Favorites.m3u8", name = "Favorites"),
        )

        val incoming = listOf(
            // Moved + renamed file, old path no longer exists, matched by metadata fingerprint
            BackupListeningEvent(
                trackRelativePath = "Downloads/Old Folder/03 - Echoes.flac",
                trackFingerprint = movedFingerprint,
                fileSize = 31_457_280L,
                durationMs = 245_000L,
                trackTitle = "Echoes",
                artistName = "Artist X",
                albumKey = "horizon::artist",
                albumTitle = "Horizon",
                playedAtMs = 5_000L,
                durationListenedMs = 240_000L,
                completed = true,
                playlistRelativePath = "favorites.m3u8",
                playlistName = "Favorites",
            ),
            // Moved + retagged file, matched via unique fileSize + durationMs
            BackupListeningEvent(
                trackRelativePath = "Old/07 Track.mp3",
                trackFingerprint = "stale_fingerprint",
                fileSize = 8_765_432L,
                durationMs = 198_123L,
                trackTitle = "Old Tag Title",
                artistName = "Artist Z",
                albumKey = "old::key",
                albumTitle = "Old Album",
                playedAtMs = 4_000L,
                durationListenedMs = 190_000L,
                completed = true,
            ),
            // Ambiguous artist+title with different albumKey and no fingerprint/fileSize should stay unlinked (null)
            BackupListeningEvent(
                trackRelativePath = "Missing/Intro.flac",
                trackFingerprint = null,
                fileSize = 0L,
                durationMs = 0L,
                trackTitle = "Intro",
                artistName = "Same Artist",
                albumKey = "third::dup",
                albumTitle = "Third",
                playedAtMs = 3_000L,
                durationListenedMs = 50_000L,
                completed = true,
            ),
        )

        val existingOrphan = ListeningEventEntity(
            id = 77L,
            trackId = null,
            trackTitle = "Echoes",
            artistName = "Artist X",
            albumKey = "horizon::artist",
            albumTitle = "Horizon",
            playedAtMs = 2_000L,
            durationListenedMs = 245_000L,
            completed = true,
            playlistId = null,
            playlistName = "Favorites",
        )

        val plan = SonoBackupCodec.planRestore(
            incomingEvents = incoming,
            existingEvents = listOf(existingOrphan),
            tracks = listOf(movedTrack, retaggedSameAudio, genericOne, genericTwo),
            playlists = playlists,
        )

        assertEquals(3, plan.eventsToInsert.size)
        assertEquals(42L, plan.eventsToInsert[0].trackId)
        assertEquals(9L, plan.eventsToInsert[0].playlistId)
        assertEquals(55L, plan.eventsToInsert[1].trackId)
        assertNull(plan.eventsToInsert[2].trackId)

        // Existing orphaned event should also be relinked by albumKey+title & playlistName
        assertEquals(42L, plan.trackRelinks[77L])
        assertEquals(9L, plan.playlistRelinks[77L])
    }

    @Test
    fun `resolveRecentTrackIds preserves order, deduplicates, and falls back to fingerprint for moved files`() {
        val track1 = TrackBackupLookup(
            id = 10L,
            relativePath = "Music/NewDir/Song1.flac",
            title = "Song 1",
            albumTitle = "Album",
            albumKey = "album",
            artistsDisplay = "Artist",
            trackNumber = 1,
            discNumber = 1,
            durationMs = 200_000L,
            fileSize = 20_000_000L,
        )
        val track2 = TrackBackupLookup(
            id = 20L,
            relativePath = "Music/Song2.flac",
            title = "Song 2",
            albumTitle = "Album",
            albumKey = "album",
            artistsDisplay = "Artist",
            trackNumber = 2,
            discNumber = 1,
            durationMs = 210_000L,
            fileSize = 21_000_000L,
        )
        val fp1 = SonoBackupCodec.computeTrackFingerprint(track1)
        val fp2 = SonoBackupCodec.computeTrackFingerprint(track2)

        val resolved = SonoBackupCodec.resolveRecentTrackIds(
            recentTrackPaths = listOf(
                "OldDir/Song1.flac", // moved, should resolve via fp1
                "music/song2.flac", // case-insensitive path match
                "OldDir/Song1.flac", // duplicate
            ),
            recentTrackFingerprints = listOf(fp1, fp2, fp1),
            tracks = listOf(track1, track2),
        )

        assertEquals(listOf(10L, 20L), resolved)
        assertTrue(resolved.size == 2)
    }

    @Test
    fun `decode defaults playlistIconCovers to emptyMap when absent in legacy payloads`() {
        val legacyJson = """
            {
              "schemaVersion": 1,
              "exportedAtMs": 1700000000000,
              "listeningEvents": []
            }
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val decoded = SonoBackupCodec.decode(legacyJson)
        assertEquals(emptyMap<String, BackupPlaylistIconCover>(), decoded.playlistIconCovers)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `decode rejects future schemaVersion above CURRENT_SCHEMA_VERSION`() {
        val futureJson = """
            {
              "schemaVersion": ${SonoBackupCodec.CURRENT_SCHEMA_VERSION + 1},
              "exportedAtMs": 1700000000000,
              "listeningEvents": []
            }
        """.trimIndent().toByteArray(Charsets.UTF_8)
        SonoBackupCodec.decode(futureJson)
    }
}
