# Sono

An offline-first, open-source Android music player built for **Syncthing-synced** `Music/` libraries (`.flac` and `.mp3`), featuring **two-way UTF-8 `.m3u` playlist syncing** and a **Material 3 Expressive** Compose UI.

## Features

- **Play Store-Compliant SAF Scanning:** Pick your `Music/` root once with `ACTION_OPEN_DOCUMENT_TREE`—no `MANAGE_EXTERNAL_STORAGE` or broad media permissions required. Direct `DocumentsContract` queries and incremental `(relativePath, lastModified, fileSize)` diffing keep scans fast.
- **TagLib Metadata & Embedded Cover Art:** Uses `io.github.kyant0:taglib` over detached SAF file descriptors for multi-value Vorbis `ARTIST` / `GENRE` tags, album artists, disc/track numbers, release year, bitrate/sample rate info, and on-demand embedded or folder cover art via Coil 3.
- **Live Two-Way `.m3u` Playlist Sync:**
  - Automatically detects and parses root `.m3u` / `.m3u8` files on launch, foreground resume, 10s foreground polling, and manual refresh.
  - NFC Unicode normalization, `#EXTM3U` / `#EXTINF` round-trip fidelity, nullable `track_id` linking for staggered Syncthing transfers, and SHA-256 echo-loop prevention.
  - Create, rename, delete, reorder, and edit playlists directly back to disk with Syncthing `.sync-conflict-*.m3u` detection and in-app conflict resolution.
- **Media3 Gapless Playback, USB Audio & Android Auto:**
  - Background `MediaLibraryService` backed by `ExoPlayer` with gapless FLAC/MP3 playback, persistent queue/position restoration, and lockscreen artwork.
  - Optional Audio Offload and **Bit-Perfect USB DAC** output (Android 14+ / API 34+) via `AudioMixerAttributes`.
  - Full Android Auto browse tree (`Songs`, `Albums`, `Artists`, `Playlists`, plus voice/text search).
- **Material 3 Expressive UI, Lyrics & Widget:**
  - Built on `MaterialExpressiveTheme` (`MotionScheme.expressive()`), Roboto Flex typography, dynamic wallpaper colors, System / Light / Dark modes, optional AMOLED pure black surfaces, and toggleable per-track **album-art dynamic theming** (`material-kolor`).
  - Expressive onboarding with toggleable **LRCLIB auto-fetch lyrics** (saves `.lrc` sidecars directly to `Music/`) and **automatic listening stats & settings backup** (`.sono-backup.json` in `Music/` root with Syncthing conflict handling).
  - Adaptive navigation chrome (`SonoFloatingBottomBar` with morphing `NowPlayingOrbTrigger` on compact screens; navigation rail / drawer on larger screens).
  - Consistent pinned search header across **Home**, **Songs**, and **Playlists**.
  - Expressive **Home** dashboard (Continue Listening card, Listening Stats summary, current time-of-day mix, quick actions, Album multi-browse carousel, Recently Played), connected-tab **Songs** browser (`Songs`, `Albums`, `Artists`, `Folders` with sort & fast scrollbar), and **Playlists** 2×2 artwork mosaic grid with **custom playlist covers** (image or icon/color), quick-play controls, and **automatic time-of-day mixes** saveable as `.m3u`.
  - Dedicated **Listening Stats** screen (`ListeningStatsScreen`) with time-range filtering, top tracks/artists/albums/genres, day-part activity, and backup/restore controls.
  - Swipeable **Now Playing** screen with adjacent cover prefetching & peeking, blurred artwork backdrop, squiggly progress slider, codec/quality badge, draggable queue sheet, and synced `.lrc` sidecar + embedded lyrics with tap-to-seek.
  - Jetpack Glance Material 3 home screen widget.

## Module Architecture

```text
:app            ──▶ MainActivity, Hilt Application, Glance widget, R8 keep rules & ProfileInstaller
:core:ui        ──▶ SonoTheme, Navigation 3 shell, Coil CoverArtFetcher, M3E screens & ViewModel
:core:media     ──▶ SonoMediaLibraryService, ExoPlayer, BitPerfectUsbAudioOutputProvider, SonoBitmapLoader, PlayerConnection
:core:data      ──▶ SafTreeScanner, TagLibMetadataReader, LrcParser, LrclibClient, SafLyricsWriter, M3uCodec/M3uSyncEngine, ListeningBackupManager, PlaylistCoverStore, Repositories, DataStore
:core:database  ──▶ Room database (v3), entities, DAOs, incremental sync, relinking & listening history
:core:model     ──▶ Pure Kotlin domain models
```

## Building

Requires Android Studio / JDK 17+, AGP `9.5.3`, Kotlin `2.4.0`, and Android SDK `compileSdk = 37` (`minSdk = 31`).

```bash
./gradlew :app:assembleDebug
./gradlew testDebugUnitTest
./gradlew :app:assembleRelease
```
