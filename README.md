<div align="center">

<img src="docs/assets/sono-logo.svg" alt="Sono logo" width="112" height="112" />

# Sono

**An offline-first, open-source Android music player built for Syncthing-synced `Music/` libraries**

*Gapless `.flac` & `.mp3` playback · Two-way UTF-8 `.m3u` playlist sync · Material 3 Expressive UI*

[![GitHub Release](https://img.shields.io/github/v/release/imashk14/sono?style=for-the-badge&color=FBBC04&labelColor=2B1A45)](https://github.com/imashk14/sono/releases)
![Android 12+](https://img.shields.io/badge/Android-12%2B%20(API%2031%2B)-3DDC84?style=for-the-badge&logo=android&logoColor=white&labelColor=2B1A45)
![Kotlin 2.4.0](https://img.shields.io/badge/Kotlin-2.4.0-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white&labelColor=2B1A45)
![Material 3 Expressive](https://img.shields.io/badge/Material%203-Expressive-FBBC04?style=for-the-badge&logo=materialdesign&logoColor=white&labelColor=2B1A45)

</div>

---

> [!NOTE]
> **Disclaimer:** Sono is largely vibecoded (built with AI assistance). While tested on real libraries, expect occasional rough edges—always keep backups of your `Music/` library and `.m3u` playlists!

## 📸 Screenshots

<div align="center">

| Home | Songs | Playlists | Now Playing |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home.png" alt="Home screen" width="200" /> | <img src="docs/screenshots/songs.png" alt="Songs screen" width="200" /> | <img src="docs/screenshots/playlists.png" alt="Playlists screen" width="200" /> | <img src="docs/screenshots/now-playing.png" alt="Now Playing screen" width="200" /> |

</div>

---

## ✨ Features

### 📂 Syncthing-Ready Library & Metadata
- **Folder-Scoped Access:** Pick your `Music/` folder once—no broad storage permissions required. Fast incremental scans keep large libraries snappy.
- **Rich Tags & In-App Tag Editor:** Full support for `.flac` and `.mp3` tags—including multi-value artists and genres, album artists, disc/track numbers, release year, bitrate/sample rate/channel info, and embedded or folder cover art—with an in-app **Track Info & Tag Editor** that writes tag changes directly back to the audio file while preserving lyrics and ReplayGain tags.
- **Private & Offline-First:** No accounts, no analytics, and no background telemetry. Network access is only used if you opt into automatic lyrics lookup.

### 🔄 Live Two-Way `.m3u` Playlist Sync
- **Automatic Sync:** Detects and imports `.m3u` / `.m3u8` playlists in your `Music/` root automatically, even when Syncthing delivers playlists before the audio files finish transferring.
- **Two-Way Editing:** Create, rename, delete, reorder, and edit playlists directly back to `.m3u` files on disk.
- **Conflict Resolution:** Automatically spots Syncthing `.sync-conflict-*.m3u` files and lets you resolve them cleanly in-app.

### 🎧 Gapless Playback, USB DAC & Android Auto
- **Gapless Audio:** Smooth `.flac` and `.mp3` playback with persistent queue/position restore and lockscreen controls.
- **Bit-Perfect USB DAC & Offload:** Optional Audio Offload and Bit-Perfect USB DAC output on Android 14+.
- **Android Auto:** Full browse tree (`Songs`, `Albums`, `Artists`, `Playlists`) plus voice and text search.

### 🎨 Material 3 Expressive UI & Custom Covers
- **Expressive Theming:** Dynamic wallpaper colors, System / Light / Dark modes, optional AMOLED pure black surfaces, and toggleable per-track album-art theming.
- **Adaptive Layout & Gestures:** Floating navigation bar on phones with a morphing Now Playing orb (tap to open, swipe left/right to skip, press-and-hold to play/pause), navigation rail/drawer on larger screens, and a pinned search bar across Home, Songs, and Playlists.
- **Custom Playlist Covers:** Personalize playlists with your own images or expressive icon and color presets.
- **Swipeable Now Playing & Widget:** Blurred artwork backdrop, swipe-to-skip cover art, squiggly progress slider, codec/quality badge, Track Info (`i`) & tag editor sheet, draggable queue sheet, and a Material 3 home screen widget.

### 🎤 Synced Lyrics & LRCLIB Auto-Fetch
- **Synced & Embedded Lyrics:** Displays `.lrc` sidecars and embedded lyrics on the Now Playing screen with tap-to-seek.
- **LRCLIB Auto-Fetch:** Optionally downloads synced lyrics from LRCLIB and saves `.lrc` sidecars directly into `Music/` so Syncthing syncs them across your devices.

### 📊 Listening Stats, Auto Mixes & Synced Backup
- **Listening Stats:** Track your top 5 songs, artists, albums, playlists, and genres, plus a Monday–Sunday daily listening bar chart and day-part habits across selectable time ranges (`7 days`, `30 days`, `All time`).
- **Automatic Time-of-Day Mixes:** Personalized Morning, Afternoon, Evening, and Late Night mixes generated from your listening patterns, ready to play or save as `.m3u` playlists.
- **Cross-Device Backup:** Automatically backs up listening stats, playlist covers, and preferences to `.sono-backup.json` in `Music/` with Syncthing conflict handling and restore controls.

---

## 📲 Download

Pre-built APKs are available on [GitHub Releases](https://github.com/imashk14/sono/releases).

---

## 🏗️ Module Architecture

```text
:app            ──▶ MainActivity, Hilt Application, Glance widget, R8 keep rules & ProfileInstaller
:core:ui        ──▶ SonoTheme, Navigation 3 shell, Coil CoverArtFetcher, M3E screens & ViewModel
:core:media     ──▶ SonoMediaLibraryService, ExoPlayer, BitPerfectUsbAudioOutputProvider, SonoBitmapLoader, PlayerConnection
:core:data      ──▶ SafTreeScanner, TagLibMetadataReader, LrcParser, LrclibClient, SafLyricsWriter, M3uCodec/M3uSyncEngine, ListeningBackupManager, PlaylistCoverStore, Repositories, DataStore
:core:database  ──▶ Room database (v3), entities, DAOs, incremental sync, relinking & listening history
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
