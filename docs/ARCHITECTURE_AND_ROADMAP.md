# Sono — Architecture & Implementation Overview

> **Goal:** Personal & open-source offline Android music player designed for Syncthing-synced `Music/` libraries (`.flac`, `.mp3`, `.m4a`, `.aac`, `.ogg`, `.opus`, `.wav`, `.aiff`, `.wv`) with live, two-way UTF-8 `.m3u` playlist syncing and a Material 3 Expressive UI.

---

## 1. Confirmed Requirements & Constraints

- **Distribution:** Google Play Store compatible (no `MANAGE_EXTERNAL_STORAGE` or broad media permissions).
- **Library Scope & Size:** Single user-selected `Music/` root folder (`< 5,000` tracks).
- **Audio Formats & Tags:** `.flac`, `.mp3`, `.m4a`, `.aac`, `.ogg`, `.opus`, `.wav`, `.aiff`, and `.wv` with embedded cover art, Unicode filenames (NFC-normalized), Album Artist, track/disc numbers, release year, audio bitrate/sample rate, embedded/sidecar `.lrc` lyrics, and multi-value Vorbis tags (`ARTIST`, `GENRE`).
- **Playlist Format:** UTF-8 `.m3u` / `.m3u8` files stored in the root of `Music/`, using `#EXTM3U` / `#EXTINF` and relative paths (e.g., `Pop/Artist - Song.flac`). Two-way sync supported.
- **Min / Target SDK:** `minSdk = 31` (Android 12+), `compileSdk = 37`, `targetSdk = 37`.
- **Architecture Style:** Multi-module Gradle project (`:app`, `:core:model`, `:core:database`, `:core:data`, `:core:media`, `:core:ui`) with Hilt DI, AGP 9 built-in Kotlin (`2.4.0`), and KSP (`2.3.15`).

---

## 2. Tech Stack & Libraries

| Layer | Choice | Notes |
| :--- | :--- | :--- |
| **UI & Theme** | Jetpack Compose (BOM `2026.06.00`) + Material 3 Expressive (`1.5.0`) + `material-kolor` (`5.0.1`) + `graphics-shapes` (`1.1.0`) + `material3-adaptive` (`1.3.0`) | `MaterialExpressiveTheme` with `MotionScheme.expressive()`, Roboto Flex typography, dynamic wallpaper colors (`minSdk = 31`), optional AMOLED black, and toggleable album-art dynamic `ColorScheme` (`ColorSpec.SpecVersion.SPEC_2025`). |
| **Navigation** | Jetpack Navigation 3 (`1.2.2`) + `kotlinx-serialization` (`1.13.0`) | Type-safe backstack management for top-level adaptive destinations (`Home`, `Songs`, `Playlists`), `NowPlaying`, `ListeningStats`, and nested `AlbumDetail`, `ArtistDetail`, `PlaylistDetail`, and `AutoPlaylistDetail` screens. |
| **Audio & Session** | `androidx.media3:media3-exoplayer`, `media3-session` & `media3-cast` (`1.11.1`), `mediarouter` (`1.9.1`), `play-services-cast-framework` (`23.0.0`) | Plays SAF `content://` URIs and external `ACTION_VIEW` intents natively; gapless playback across FLAC, MP3, M4A/AAC, OGG, Opus, WAV, AIFF, and WavPack; `MediaLibraryService` for background playback, Sleep Timer, Android Auto browse/search, lockscreen controls, optional Audio Offload, Android 14+ Bit-Perfect USB DAC output, and optional local-network Google Cast via `LocalCastMediaServer` + `RemoteCastPlayer` with graceful Play Services-less fallback. |
| **Tag, Art & Lyrics** | `io.github.kyant0:taglib` (`1.0.6`) + `LrclibClient` + `ArtistInfoClient` | JNI wrapper over C++ TagLib 2.x; accepts detached POSIX file descriptors (`ParcelFileDescriptor.detachFd()`) directly from SAF with zero temp-file copying; reads audio properties and multi-value Vorbis `ARTIST`/`GENRE` tags, and writes tag edits via `TagLib.savePropertyMap()` while preserving untouched `PropertyMap` entries (embedded lyrics, ReplayGain, MusicBrainz IDs). Optional opt-in LRCLIB lookup (off by default) saves synced `.lrc` sidecars via `SafLyricsWriter`; optional opt-in `ArtistInfoClient` (MusicBrainz, Wikipedia, Deezer) caches artist metadata & portraits offline via `ArtistImageStore`. |
| **Image Loading & Color** | `io.coil-kt.coil3:coil-compose` (`3.4.0`) + `palette-ktx` (`1.1.0`) | Custom `CoverArtFetcher` extracts embedded album art on demand via `TagLib.getPictures(fd)` (with folder art fallback), caches downsampled thumbnails, prefetches adjacent tracks, and extracts `Palette` colors via an LRU cache. |
| **Persistence & Backup** | Room (`2.8.5` via KSP, DB v4) + Preferences DataStore (`1.3.0`) | Room caches tracks (including bitrate/sample rate), multi-artist/genre cross-refs, `artist_metadata`, `.m3u` playlist mappings, and `listening_events`; DataStore stores SAF tree URI, theme/audio/lyrics/artist-info/backup preferences, sort orders, recents, and playback restoration state. `ListeningBackupManager` & `SonoBackupCodec` sync `.sono-backup.json` in `Music/` root. |
| **Widget & Runtime** | Jetpack Glance Material 3 (`1.2.0`) + `profileinstaller` (`1.4.1`) | Responsive Material 3 home screen playback widget and startup profile support; root build overrides R8 to `9.5.36` for AGP `9.5.3` `packageScope` stability. |
| **DI & Async** | Hilt (`2.61`) + Kotlin Coroutines / Flow (`1.11.0`) | Decoupled module graph across UI, `MediaLibraryService`, repositories, and sync engines. |

---

## 3. Storage Permission Strategy

**Selected Strategy:** Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`) with persisted read/write permissions (`FLAG_GRANT_READ_URI_PERMISSION or FLAG_GRANT_WRITE_URI_PERMISSION`) and raw `DocumentsContract` queries.

### Why SAF + Raw `DocumentsContract`?
- **Play Store compliant:** Requires zero broad storage permissions (`MANAGE_EXTERNAL_STORAGE` is rejected for music players; `READ_MEDIA_AUDIO` is unnecessary when scanning only the user-chosen `Music/` tree).
- **Full two-way `.m3u` write access:** Allows creating, updating, and reordering `.m3u` files directly inside `Music/` with no per-file user confirmation dialogs.
- **Fast traversal:** Avoids `DocumentFile.listFiles()` (which triggers `3 × N` IPC Binder calls). Queries `DocumentsContract.buildChildDocumentsUriUsingTree()` directly (1 cursor query per directory), scanning `< 5,000` files quickly and only opening `TagLib` for files whose `(relative_path, last_modified, file_size)` changed.
- **Live `.m3u` detection:** Syncthing writes outside `ExternalStorageProvider` notifications. Querying the root `Music/` directory alone takes 1 IPC call (`~5–15 ms`) and runs automatically on app launch, `ProcessLifecycleOwner` `ON_START`, a 10-second foreground-only ticker, and manual/pull-to-refresh.

---

## 4. System Architecture & Module Graph

```text
:app            ──▶ MainActivity (with Cast hardware volume key forwarding), Hilt Application, Glance widget, R8 keep rules & ProfileInstaller
:core:ui        ──▶ SonoTheme (M3E + MaterialKolor), Navigation 3 shell, Coil CoverArtFetcher, CastSheet, M3E screens & ViewModel
:core:media     ──▶ SonoMediaLibraryService, ExoPlayer, LocalCastMediaServer, LanAddressResolver, CastMimeTypes, SonoCastManager, CastQueueBuilder, SonoCastMediaItemConverter, SonoCastOptionsProvider, BitPerfectUsbAudioOutputProvider, SonoBitmapLoader, PlayerConnection
:core:data      ──▶ SafTreeScanner, TagLibMetadataReader, LrcParser, LrclibClient, SafLyricsWriter, ArtistInfoClient, ArtistImageStore, M3uCodec/M3uSyncEngine, ListeningBackupManager, PlaylistCoverStore, Repositories, DataStore
:core:database  ──▶ Room Database (v4), Entities, DAOs, Transactional diff/relink, artist metadata cache & listening history queries
:core:model     ──▶ Pure Kotlin domain models (Track, Album, Artist, Playlist, TrackFileDetails, TrackMetadataEdit, ListeningEvent)
```

### Dependency Rules
- `:core:model` depends only on Kotlin stdlib / Coroutines.
- `:core:database` depends on `:core:model`.
- `:core:data` depends on `:core:model` and `:core:database`.
- `:core:media` depends on `:core:model` and `:core:data`.
- `:core:ui` depends on `:core:model`, `:core:data`, and `:core:media`.
- `:app` ties all modules together.

### UI & Navigation Structure (`:core:ui`)
- **Adaptive Chrome (`SonoRootPlaceholder` & `SonoChromeComponents`):** Compact devices use a floating bottom bar (`SonoFloatingBottomBar`) paired with a morphing `NowPlayingOrbTrigger` (tap to open Now Playing, horizontal swipe for next/previous, press-and-hold with a circular progress ring to toggle play/pause); medium and expanded screens switch to `SonoNavigationRail` and `SonoNavigationDrawerContent` with window-size-aware content padding.
- **Unified Search Header (`SonoPinnedSearchHeader`):** Home, Songs, and Playlists share a pinned `56.dp` pill search bar (`SonoSearchBar` / `SonoSearchBarButton`) that stays anchored at the top with a subtle tonal elevation transition (`surface` → `surfaceContainerLow`) when scrolling.
- **Primary Tabs & Detail Routes:**
  - **Onboarding:** Expressive SAF folder picker with opt-in toggle cards (off by default) for LRCLIB auto-fetch lyrics and automatic `.sono-backup.json` listening stats backup.
  - **Home:** Library stats, Cast & Settings header actions, swipeable **Continue Listening** card (album-tinted wash, progress bar, resume/skip controls, and sliding `UP NEXT`/`PREVIOUS` side-card swipe transitions), quick actions (**Shuffle all**, **Playlists**), **Listening Stats** summary card, **Right now** time-of-day automatic mix, `HorizontalMultiBrowseCarousel` for Albums, and **Recently played**.
  - **Songs:** Connected `ToggleButton` selector for **Songs**, **Albums**, **Artists** (adaptive circular `CircleShape` portrait grid), and **Folders**, plus sorting menu, alphabetical fast scrollbar, and nested Album/Artist detail screens (reworked M3E `ArtistDetailScreen` with circular hero portrait, metadata chips, expandable Wikipedia bio, local discography, and manual fetch/refresh).
  - **Playlists:** Unified `PlaylistArtworkContent` / `PlaylistTileMosaicContent` rendering (album-deduplicated 2×2 mosaic, single cover, geometric placeholder, or custom photo / expressive icon + color via `PlaylistCoverStore` and `PlaylistCoverCustomizerSheet`) across grid cards, detail headers, and stats rows; automatic time-of-day mixes (`AutoTimePlaylist` / `AutoPlaylistDetailScreen` for Morning, Afternoon, Evening, and Late Night with **Save as `.m3u`**), `.m3u` sync & conflict resolution sheets, playlist detail screen with drag-to-reorder, and track picker.
  - **Listening Stats (`ListeningStatsScreen`):** Time-range filtering (`7 days`, `30 days`, `All time`), Monday–Sunday daily activity bar chart with minute labels, top-5 tracks/artists/albums/playlists/genres (with resilient artist/album resolution and clickable genre filtering), day-part breakdown, automatic mixes, and manual/automatic `.sono-backup.json` export & restore.
  - **Now Playing:** Centered symmetric top bar (`Back` — tappable source title — `i`), blurred `NowPlayingArtworkBackdrop`, swipeable track artwork (`SwipeableTrackArtwork`) with peeking adjacent covers and M3E directional transitions, 3-line lyrics preview card with top-right expand icon & full synced `.lrc` view with collapse button (plus opt-in LRCLIB auto-fetch), clickable artist/album redirects, squiggly progress slider (`MediaSquigglySlider`), morphing `ButtonGroup` transport controls, `HorizontalFloatingToolbar` utility actions (Shuffle, **Cast**, Add to Playlist, Queue, Sleep Timer, Repeat), `FlowRow` codec/quality & active **`Casting to …`** badges, **Track Info (`i`) & Tag Editor sheet** (`TrackInfoBottomSheet` with quick artist/album navigation, read-only file/audio details, and TagLib tag editing synced to Room and Media3 `PlayerConnection`), and draggable Queue / Cast / Settings sheets. Also handles `ACTION_VIEW` intents from external file managers.

---

## 5. Room Database Schema (v4)

### Tables & Relationships
- **`tracks`**:
  - `id` (PK), `relative_path` (Unique, NFC-normalized e.g. `Pop/Artist - Song.flac`), `document_uri`, `folder_path` (indexed for Folders view)
  - `last_modified`, `file_size` (incremental scan cache keys)
  - `title`, `album_title`, `album_artist` (nullable), `album_key` (indexed grouping key), `artists_display` (pre-joined string for smooth scrolling)
  - `track_number`, `disc_number`, `release_year`, `duration_ms`, `bitrate_kbps`, `sample_rate_hz`, `has_embedded_art`
- **`artists`** & **`track_artist_cross_ref`**:
  - Stores normalized artist names and preserves multi-value tag order (`position`) and role (`TRACK_ARTIST` vs `ALBUM_ARTIST`).
- **`artist_metadata`**:
  - Caches opt-in fetched artist details (MusicBrainz MBID, type, origin, active years, genres, Wikipedia summary extract & article URL, local portrait image path in `filesDir/artist_images`, fetch timestamp & status) for offline display with TTL-based refresh.
- **`genres`** & **`track_genre_cross_ref`**:
  - Stores multi-value genre tags per track.
- **`playlists`**:
  - `id` (PK), `relative_path` (Unique, e.g. `Chill.m3u`), `document_uri`, `name`
  - `last_modified`, `file_size`, `content_hash` (SHA-256 of written/parsed bytes to prevent two-way sync echo loops)
- **`playlist_entries`**:
  - `id` (PK), `playlist_id` (FK → `playlists` ON DELETE CASCADE), `position` (0-based)
  - `raw_relative_path` (original text line from `.m3u` for clean round-trip fidelity)
  - `normalized_path` (indexed NFC + forward-slash path)
  - `track_id` (Nullable FK → `tracks` ON DELETE SET NULL — preserves entries when Syncthing delivers `.m3u` before the `.flac` finishes transferring)
  - `extinf_duration_sec`, `extinf_title`
- **`listening_events`**:
  - `id` (PK), `track_id` (Nullable FK → `tracks` ON DELETE SET NULL), `track_title`, `artist_name`, `album_key`, `album_title`
  - `played_at_ms` (indexed), `duration_listened_ms`, `completed`, `genre_names`
  - `playlist_id` (Nullable FK → `playlists` ON DELETE SET NULL, indexed), `playlist_name`

---

## 6. `.m3u` Sync Edge Cases & Mitigations

1. **Unicode Normalization (`NFC` vs `NFD`) & UTF-8 BOM:**
   Strip leading `\uFEFF` on parse and normalize lookup keys (`tracks.relative_path` and `playlist_entries.normalized_path`) with `Normalizer.Form.NFC`. Preserve `raw_relative_path` for clean two-way writes.
2. **Syncthing Temporary & Conflict Files:**
   Ignore entries starting with `.` (`.stfolder`, `.stignore`, `.syncthing.*.tmp`) or `~syncthing~` or ending in `.tmp`. Detect `*.sync-conflict-*.m3u` separately and surface a non-destructive conflict resolution sheet instead of treating them as normal playlists.
3. **Relative Path Quirks:**
   Convert `\` → `/`, strip leading `./` and `/`, resolve `..` safely within `Music/`, and only try percent-decoding (`%20`) as a fallback (never `URLDecoder`, which mangles literal `+` characters).
4. **In-Progress Transfers:**
   Catch read/parse failures on newly renamed files (`last_modified` near `now` or truncated streams) and retry on the next incremental scan instead of purging DB rows.
5. **Two-Way Writes & Echo-Loop Prevention:**
   Serialize `.m3u` reads/writes with a `Mutex`. Check disk `COLUMN_LAST_MODIFIED` before writing (optimistic concurrency control). Write canonical UTF-8 (`\n` LF, `#EXTM3U` + `#EXTINF`), store its SHA-256 `content_hash`, and update `playlists` immediately so foreground polling ignores Sono's own edits.

---

## 7. Implementation Status

- [x] **Phase 0 — Multi-Module & Build Setup**
  Version catalog, AGP 9 built-in Kotlin modules (`:app`, `:core:model`, `:core:database`, `:core:data`, `:core:media`, `:core:ui`), Hilt, Compose BOM, Navigation 3, Room + KSP, Media3, TagLib, and Coil 3.
- [x] **Phase 1 — Fast SAF Scanner, TagLib Indexer & Room Cache**
  Onboarding `ACTION_OPEN_DOCUMENT_TREE` picker, DataStore persistence, direct `DocumentsContract` tree walker, Syncthing ignore rules, and `TagLib` metadata extraction (tags, cover art, bitrate, sample rate) into Room v3 via incremental diffing.
- [x] **Phase 2 — Reliable Gapless Playback (`:core:media`)**
  `SonoMediaLibraryService` (`MediaLibraryService` + `ExoPlayer`), gapless FLAC/MP3 config, audio focus & noisy receiver, `PlayerConnection` bridge, persistent queue restoration, Audio Offload, and Android 14+ Bit-Perfect USB DAC output.
- [x] **Phase 3 — Live `.m3u` Sync Engine (Read → Two-Way Write)**
  UTF-8 `#EXTM3U`/`#EXTINF` parser with `NFC` normalization, nullable `track_id` linking + post-scan relinking, foreground/lifecycle auto-sync, atomic two-way `.m3u` writer with optimistic locking & echo suppression, and `.sync-conflict` detection.
- [x] **Phase 4 — Material 3 Expressive UI (`:core:ui` & `:app`)**
  `MaterialExpressiveTheme` (`MotionScheme.expressive()`, Roboto Flex, dynamic wallpaper + optional AMOLED + album-art `ColorScheme`), adaptive floating bar / rail / drawer chrome, unified pinned search header across Home/Songs/Playlists, M3E Home & Playlists mosaic cards, 4 library sections in Songs, alphabetical fast scrollbar, swipeable Now Playing with blurred artwork backdrop, squiggly slider, and draggable Queue / Settings sheets.
- [x] **Phase 5 — Polish & Release Readiness**
  R8 keep rules for TagLib & Glance (`app/src/main/keepRules/rules.keep`) + R8 `9.5.36` override for AGP `9.5.3` `packageScope`, `ProfileInstaller`, Syncthing `.sync-conflict` UI, synced `.lrc` & embedded lyrics, Jetpack Glance Material 3 home-screen widget, Android Auto browse tree, Sleep Timer, `ACTION_VIEW` external audio playback, MIT `LICENSE` / `PRIVACY.md` / `CHANGELOG.md`, Dependabot & issue templates, CI workflow, and hardened two-job GitHub release workflow with SemVer validation, `apksigner` verification, and `SHA256SUMS.txt`.
- [x] **Phase 6 — Lyrics Sync, Listening Stats, Custom Covers, Tag Editor & Backup**
  Automatic LRCLIB lyrics lookup & SAF `.lrc` sidecar writer (`LrclibClient`, `SafLyricsWriter`), `listening_events` Room v3 tracking (including playlist attribution), `ListeningStatsScreen` & time-of-day automatic mixes (`AutoPlaylistDetailScreen` with `.m3u` export), custom playlist covers (`PlaylistCoverStore`), in-app Track Info & TagLib tag editor (`TrackInfoBottomSheet` synced to Room & Media3), side-by-side debug app ID (`dev.imashk.sono.debug`), and debounced `.sono-backup.json` SAF sync (`ListeningBackupManager`, `SonoBackupCodec`).
