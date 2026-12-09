# Sono

An offline-first, open-source Android music player built for **Syncthing-synced** `Music/` libraries (`.flac` and `.mp3`), featuring **two-way UTF-8 `.m3u` playlist syncing** and a Material You (Material 3) Compose UI.

## Features

- **Play Store-Compliant SAF Scanning:** Pick your `Music/` root once with `ACTION_OPEN_DOCUMENT_TREE`—no `MANAGE_EXTERNAL_STORAGE` required. Direct `DocumentsContract` queries and incremental `(relativePath, lastModified, fileSize)` diffing keep scans fast.
- **TagLib Metadata & Embedded Cover Art:** Uses `io.github.kyant0:taglib` over detached SAF file descriptors for multi-value Vorbis `ARTIST` / `GENRE` tags, album artists, disc/track numbers, release year, and on-demand embedded or folder cover art via Coil 3.
- **Live Two-Way `.m3u` Playlist Sync:**
  - Automatically detects and parses root `.m3u` / `.m3u8` files on launch, foreground resume, 10s foreground polling, and manual refresh.
  - NFC Unicode normalization, `#EXTM3U` / `#EXTINF` round-trip fidelity, nullable `track_id` linking for staggered Syncthing transfers, and SHA-256 echo-loop prevention.
  - Create, rename, delete, reorder, and edit playlists directly back to disk with Syncthing `.sync-conflict-*.m3u` detection and in-app conflict resolution.
- **Media3 Gapless Playback & Android Auto:** Background `MediaLibraryService` backed by `ExoPlayer`, persistent queue/position restoration, lockscreen artwork, and full Android Auto browse tree (`Songs`, `Albums`, `Artists`, `Playlists`, plus search).
- **Material You UI & Lyrics:**
  - Dynamic color, System / Light / Dark modes, and optional AMOLED pure black theme.
  - Browse by Songs, Albums, Artists, Folders, and Playlists with sorting, search, alphabetical fast scrollbar, draggable queue sheet, and `Palette` artwork ambient glow.
  - Synced `.lrc` sidecar (and embedded tag) lyrics with tap-to-seek and auto-scroll.
  - Jetpack Glance Material 3 home screen widget.

## Module Architecture

```text
:app            ──▶ MainActivity, Hilt Application, Glance widget, R8 & ProfileInstaller
:core:ui        ──▶ SonoTheme, Navigation 3 shell, Coil CoverArtFetcher, screens & ViewModel
:core:media     ──▶ SonoMediaLibraryService, ExoPlayer, SonoBitmapLoader, PlayerConnection
:core:data      ──▶ SafTreeScanner, TagLibMetadataReader, LrcParser, M3uSyncEngine, DataStore
:core:database  ──▶ Room entities, DAOs, incremental sync & relinking transactions
:core:model     ──▶ Pure Kotlin domain models
```

## Building

Requires Android Studio / JDK 17+ and Android SDK `compileSdk = 37` (`minSdk = 31`).

```bash
./gradlew :app:assembleDebug
./gradlew testDebugUnitTest
./gradlew :app:assembleRelease
```
