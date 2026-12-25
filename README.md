<div align="center">

<img src="docs/assets/sono-logo.svg" alt="Sono logo" width="112" height="112" />

# Sono

**An offline-first, open-source Android music player built for Syncthing-synced `Music/` libraries**

*Gapless lossless & lossy playback (`.flac`, `.mp3`, `.m4a`, `.aac`, `.ogg`, `.opus`, `.wav`, `.aiff`, `.wv`) · Two-way UTF-8 `.m3u` playlist sync · Material 3 Expressive UI*

[![GitHub Release](https://img.shields.io/github/v/release/imashk14/sono?style=for-the-badge&color=FBBC04&labelColor=2B1A45)](https://github.com/imashk14/sono/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-3DDC84?style=for-the-badge&labelColor=2B1A45)](LICENSE)
![Android 12+](https://img.shields.io/badge/Android-12%2B%20(API%2031%2B)-3DDC84?style=for-the-badge&logo=android&logoColor=white&labelColor=2B1A45)
![Kotlin 2.4.0](https://img.shields.io/badge/Kotlin-2.4.0-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white&labelColor=2B1A45)
![Material 3 Expressive](https://img.shields.io/badge/Material%203-Expressive-FBBC04?style=for-the-badge&logo=materialdesign&logoColor=white&labelColor=2B1A45)

</div>

---

> [!NOTE]
> **Disclaimer:** Sono is largely vibecoded (built with AI assistance). While tested on real libraries, expect occasional rough edges—always keep backups of your `Music/` library and `.m3u` playlists!

## 📸 Screenshots

<div align="center">

| Home | Songs | Playlists |
| :---: | :---: | :---: |
| <img src="docs/screenshots/home.png" alt="Home screen" width="220" /> | <img src="docs/screenshots/songs.png" alt="Songs screen" width="220" /> | <img src="docs/screenshots/playlists.png" alt="Playlists screen" width="220" /> |

| Now Playing | Artist Detail | Listening Stats |
| :---: | :---: | :---: |
| <img src="docs/screenshots/now-playing.png" alt="Now Playing screen" width="220" /> | <img src="docs/screenshots/artist-detail.png" alt="Artist Detail screen" width="220" /> | <img src="docs/screenshots/listening-stats.png" alt="Listening Stats screen" width="220" /> |

</div>

---

## ✨ Features

### 📂 Syncthing-Ready Library & Metadata
- **Folder-Scoped Access:** Pick your `Music/` folder once—no broad storage permissions required. Fast incremental scans keep large libraries snappy.
- **Rich Tags & In-App Tag Editor:** Full support for `.flac`, `.mp3`, `.m4a`, `.aac`, `.ogg`, `.opus`, `.wav`, `.aiff`, and `.wv` tags—including multi-value artists and genres, album artists, disc/track numbers, release year, bitrate/sample rate/channel info, and embedded or folder cover art—with an in-app **Track Info & Tag Editor** that writes tag changes directly back to the audio file while preserving lyrics and ReplayGain tags.
- **Private & Offline-First:** No accounts, no analytics, and no background telemetry. Network access is strictly off by default and used only if you opt in to lyrics lookup (LRCLIB), artist info & portraits (MusicBrainz, Wikipedia, Deezer), or initiate local-network Google Cast. See [PRIVACY.md](PRIVACY.md).

### 🔄 Live Two-Way `.m3u` Playlist Sync
- **Automatic Sync:** Detects and imports `.m3u` / `.m3u8` playlists in your `Music/` root automatically, even when Syncthing delivers playlists before the audio files finish transferring.
- **Two-Way Editing:** Create, rename, delete, reorder, and edit playlists directly back to `.m3u` files on disk.
- **Conflict Resolution:** Automatically spots Syncthing `.sync-conflict-*.m3u` files and lets you resolve them cleanly in-app.

### 🎧 Gapless Playback, Google Cast, USB DAC & Android Auto
- **Gapless Audio & External Files:** Smooth gapless playback across `.flac`, `.mp3`, `.m4a`, `.aac`, `.ogg`, `.opus`, `.wav`, `.aiff`, and `.wv` with persistent queue/position restore, lockscreen controls, and `ACTION_VIEW` support to play audio files opened from external file managers.
- **Google Cast (Local Network):** Cast local audio & artwork to Chromecast and Google TV devices via a temporary, per-session token-protected LAN HTTP server that runs only while casting. Includes stream-volume fallback for fixed-volume TVs, hardware volume button support, on-demand Android 17 `ACCESS_LOCAL_NETWORK` permission, and graceful fallback without Google Play services.
- **Sleep Timer:** Built-in Sleep Timer with preset durations or end-of-track stop.
- **Bit-Perfect USB DAC & Offload:** Optional Audio Offload and Bit-Perfect USB DAC output on Android 14+.
- **Android Auto:** Full browse tree (`Songs`, `Albums`, `Artists`, `Playlists`) plus voice and text search.

### 🎨 Material 3 Expressive UI, Artists & Custom Covers
- **Expressive Theming:** Dynamic wallpaper colors, System / Light / Dark modes, optional AMOLED pure black surfaces, and toggleable per-track album-art theming.
- **Adaptive Layout & Gestures:** Floating navigation bar on phones with a morphing Now Playing orb (tap to open, swipe left/right to skip, press-and-hold to play/pause), navigation rail/drawer on larger screens, and a pinned search bar across Home, Songs, and Playlists.
- **Artists Grid & Artist Pages:** Circular artists grid and detail pages with optional opt-in biography, origin, active years, genres, and portraits (MusicBrainz, Wikipedia, Deezer), cached locally for offline viewing.
- **Custom Playlist Covers:** Personalize playlists with your own images or expressive icon and color presets.
- **Swipeable Now Playing & Widget:** Blurred artwork backdrop, swipe-to-skip cover art, 3-line lyrics preview card with expand/collapse icons, squiggly progress slider, codec/quality and active **`Casting to …`** badges, clickable artist/album/source redirects, bottom-toolbar Cast button, Track Info (`i`) & tag editor sheet, draggable queue sheet, and a Material 3 home screen widget.

### 🎤 Synced Lyrics & LRCLIB Auto-Fetch
- **Synced & Embedded Lyrics:** Displays `.lrc` sidecars and embedded lyrics on the Now Playing screen with tap-to-seek.
- **LRCLIB Auto-Fetch (Opt-In, Off by Default):** Optionally downloads synced lyrics from LRCLIB when enabled in Onboarding or Settings and saves `.lrc` sidecars directly into `Music/` so Syncthing syncs them across your devices.

### 📊 Listening Stats, Auto Mixes & Synced Backup
- **Listening Stats:** Track your top 5 songs, artists, albums, playlists, and genres, plus a Monday–Sunday daily listening bar chart and day-part habits across selectable time ranges (`7 days`, `30 days`, `All time`).
- **Automatic Time-of-Day Mixes:** Personalized Morning, Afternoon, Evening, and Late Night mixes generated from your listening patterns, ready to play or save as `.m3u` playlists.
- **Cross-Device Backup:** Automatically backs up listening stats, playlist covers, and preferences to `.sono-backup.json` in `Music/` with Syncthing conflict handling and restore controls.

---

## 📲 Download

- **GitHub Releases:** Pre-built signed APKs and `SHA256SUMS.txt` are available on [GitHub Releases](https://github.com/imashk14/sono/releases).
- **Obtainium:** Add `https://github.com/imashk14/sono` in [Obtainium](https://obtainium.imranr.dev/) to receive automatic updates directly from GitHub Releases.
- **IzzyOnDroid / F-Droid:** Fastlane metadata is included under [`fastlane/metadata/android/en-US/`](fastlane/metadata/android/en-US/) and release APKs omit encrypted dependency metadata (`dependenciesInfo`) for F-Droid-compatible distribution.

---

## 🏗️ Module Architecture

```text
:app            ──▶ MainActivity, Hilt Application, Glance widget, R8 keep rules & ProfileInstaller
:core:ui        ──▶ SonoTheme, Navigation 3 shell, Coil CoverArtFetcher, CastSheet, M3E screens & ViewModel
:core:media     ──▶ SonoMediaLibraryService, ExoPlayer, LocalCastMediaServer, SonoCastManager, CastQueueBuilder, SonoCastOptionsProvider, BitPerfectUsbAudioOutputProvider, SonoBitmapLoader, PlayerConnection
:core:data      ──▶ SafTreeScanner, TagLibMetadataReader, LrcParser, LrclibClient, SafLyricsWriter, M3uCodec/M3uSyncEngine, ListeningBackupManager, PlaylistCoverStore, Repositories, DataStore
:core:database  ──▶ Room database (v4), entities, DAOs, incremental sync, relinking & listening history
:core:model     ──▶ Pure Kotlin domain models
```

> 📖 See [docs/ARCHITECTURE_AND_ROADMAP.md](docs/ARCHITECTURE_AND_ROADMAP.md) for the full Room schema, SAF/Syncthing sync edge-case mitigations, and implementation details.

---

## 🛠️ Building

Requires **Android Studio** / **JDK 17+**, AGP `9.5.3`, Kotlin `2.4.0`, and Android SDK `compileSdk = 37` (`minSdk = 31`). Debug builds use `dev.imashk.sono.debug` (**Sono Debug**) so they can be installed side-by-side with release builds (`dev.imashk.sono`).

```bash
./gradlew :app:assembleDebug
./gradlew testDebugUnitTest
./gradlew :app:assembleRelease
```

---

## 📄 License & Privacy

- Licensed under the [MIT License](LICENSE).
- See [PRIVACY.md](PRIVACY.md) and [CHANGELOG.md](CHANGELOG.md) for privacy details and release history.
