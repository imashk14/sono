package dev.imashk.sono.core.data.saf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.Normalizer

class SafPathUtilsTest {

    @Test
    fun `ignores syncthing temp and hidden files`() {
        assertTrue(SafPathUtils.isIgnoredSyncthingOrHidden(".stfolder"))
        assertTrue(SafPathUtils.isIgnoredSyncthingOrHidden(".stignore"))
        assertTrue(SafPathUtils.isIgnoredSyncthingOrHidden(".syncthing.song.flac.tmp"))
        assertTrue(SafPathUtils.isIgnoredSyncthingOrHidden("~syncthing~Chill.m3u.tmp"))
        assertTrue(SafPathUtils.isIgnoredSyncthingOrHidden("track.tmp"))

        assertFalse(SafPathUtils.isIgnoredSyncthingOrHidden("Midnight Signal.flac"))
        assertFalse(SafPathUtils.isIgnoredSyncthingOrHidden("Chill.m3u"))
    }

    @Test
    fun `detects syncthing conflict playlists separately`() {
        assertTrue(SafPathUtils.isSyncConflictPlaylist("Chill.sync-conflict-20261209-120000-XYZ.m3u"))
        assertTrue(SafPathUtils.isSyncConflictPlaylist("Chill.sync-conflict-20261209-120000-XYZ.m3u8"))
        assertFalse(SafPathUtils.isSyncConflictPlaylist("Chill.m3u"))
        assertFalse(SafPathUtils.isSyncConflictPlaylist("Song.sync-conflict-20261209-120000-XYZ.flac"))
    }

    @Test
    fun `normalizes decomposed unicode to NFC`() {
        val nfd = Normalizer.normalize("Łódź - Żółć.flac", Normalizer.Form.NFD)
        val nfc = SafPathUtils.normalizeNfc(nfd)
        assertEquals("Łódź - Żółć.flac", nfc)
        assertTrue(Normalizer.isNormalized(nfc, Normalizer.Form.NFC))
    }

    @Test
    fun `recognizes supported audio and folder art files`() {
        assertTrue(SafPathUtils.isSupportedAudioFile("Song.FLAC", "application/octet-stream"))
        assertTrue(SafPathUtils.isSupportedAudioFile("Song.mp3", "audio/mpeg"))
        assertTrue(SafPathUtils.isSupportedAudioFile("Song.m4a", "audio/mp4"))
        assertTrue(SafPathUtils.isSupportedAudioFile("Song.aac", "audio/aac"))
        assertTrue(SafPathUtils.isSupportedAudioFile("Song.ogg", "audio/ogg"))
        assertTrue(SafPathUtils.isSupportedAudioFile("Song.opus", "audio/opus"))
        assertTrue(SafPathUtils.isSupportedAudioFile("Song.wav", "audio/wav"))
        assertTrue(SafPathUtils.isSupportedAudioFile("Song.aiff", "audio/aiff"))
        assertTrue(SafPathUtils.isSupportedAudioFile("Song.wv", "audio/x-wavpack"))
        assertFalse(SafPathUtils.isSupportedAudioFile("Notes.txt", "text/plain"))

        assertTrue(SafPathUtils.isFolderCoverArt("Cover.JPG"))
        assertTrue(SafPathUtils.isFolderCoverArt("folder.png"))
        assertFalse(SafPathUtils.isFolderCoverArt("banner.jpg"))

        assertTrue(SafPathUtils.isLyricsFile("Electronic/Midnight Signal.LRC"))
        assertFalse(SafPathUtils.isLyricsFile("Electronic/Midnight Signal.flac"))
    }

    @Test
    fun `extracts base playlist filename from syncthing conflict`() {
        assertEquals(
            "Chill.m3u",
            SafPathUtils.basePlaylistNameFromConflict("Chill.sync-conflict-20261209-120000-XYZ.m3u"),
        )
        assertEquals(
            "Late Night.m3u8",
            SafPathUtils.basePlaylistNameFromConflict("Late Night.sync-conflict-20261209-120000-XYZ.m3u8"),
        )
    }

    @Test
    fun `derives NFC-normalized sidecar lrc filename from track relative path`() {
        assertEquals(
            "Midnight Signal.lrc",
            SafPathUtils.sidecarLrcFileName("Electronic/Midnight Signal.flac"),
        )
        assertEquals(
            "01. Track.Name.lrc",
            SafPathUtils.sidecarLrcFileName("01. Track.Name.mp3"),
        )
        val nfdPath = Normalizer.normalize("Polska/Łódź.flac", Normalizer.Form.NFD)
        assertEquals(
            "Łódź.lrc",
            SafPathUtils.sidecarLrcFileName(nfdPath),
        )
    }

    @Test
    fun `basePathWithoutExtension strips only filename extension and preserves dotted folders`() {
        assertEquals(
            "artist/vol. 1/track",
            SafPathUtils.basePathWithoutExtension("Artist/Vol. 1/Track.flac"),
        )
        assertEquals(
            "artist/vol. 1/track",
            SafPathUtils.basePathWithoutExtension("Artist/Vol. 1/Track"),
        )
        assertEquals(
            "artist/vol. 1/01. track.name",
            SafPathUtils.basePathWithoutExtension("Artist/Vol. 1/01. Track.Name.opus"),
        )
    }
}
