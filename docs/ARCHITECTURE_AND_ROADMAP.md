# Sono — Architecture & Phased Implementation Roadmap

> **Goal:** Personal & open-source offline Android music player designed for Syncthing-synced `Music/` libraries (`.flac` / `.mp3`) with live, two-way UTF-8 `.m3u` playlist syncing and a minimal Material You (Material 3) UI.

---

## 1. Confirmed Requirements & Constraints

- **Distribution:** Google Play Store compatible (no `MANAGE_EXTERNAL_STORAGE`).
- **Library Scope & Size:** Single user-selected `Music/` root folder (`< 5,000` tracks).
- **Audio Formats & Tags:** `.flac` and `.mp3` with embedded cover art, Unicode filenames (Polish characters, symbols), Album Artist, track/disc numbers, release year, and multi-value Vorbis tags (`ARTIST`, `GENRE`).
- **Playlist Format:** UTF-8 `.m3u` files stored in the root of `Music/`, using `#EXTM3U` / `#EXTINF` and relative paths (e.g., `Pop/Artist - Song.flac`). Two-way sync supported.
- **Min / Target SDK:** `minSdk = 31` (Android 12+), `compileSdk = 37`, `targetSdk = 37`.
- **Architecture Style:** Multi-module Gradle project (`:app`, `:core:model`, `:core:database`, `:core:data`, `:core:media`, `:core:ui`) with Hilt DI and AGP 9 built-in Kotlin.

---

## 2. Tech Stack & Libraries

| Layer | Choice | Notes |
| :--- | :--- | :--- |
| **UI & Theme** | Jetpack Compose + Material 3 (Compose BOM `2026.06.00`) | Native Material You dynamic colors (`dynamicDarkColorScheme` / `dynamicLightColorScheme`) across 100% of devices (`minSdk = 31`). |
| **Navigation** | Jetpack Navigation 3 (`1.2.2`) + `kotlinx-serialization` | Type-safe backstack management for top-level tabs and nested Album/Artist/Folder/Playlist detail screens. |
| **Audio & Session** | `androidx.media3:media3-exoplayer` & `media3-session` (`1.11.1`) | Plays SAF `content://` URIs natively; gapless FLAC/MP3 playback; `MediaLibraryService` for background playback, lockscreen controls, and Bluetooth/headset media keys. |
| **Tag & Art Parser** | `io.github.kyant0:taglib` (`1.0.6`) | JNI wrapper over C++ TagLib 2.x; accepts detached POSIX file descriptors (`ParcelFileDescriptor.detachFd()`) directly from SAF with zero temp-file copying and preserves multi-value Vorbis `ARTIST`/`GENRE` tags. |
| **Image Loading** | `io.coil-kt.coil3:coil-compose` (`3.4.0`) + `palette-ktx` (`1.1.0`) | Custom `CoverArtFetcher` extracts embedded album art on demand via `TagLib.getPictures(fd)` (with folder art fallback) and caches downsampled thumbnails to disk. |
| **Persistence** | Room (`2.8.5` via KSP) + Preferences DataStore (`1.3.0`) | Room caches tracks, multi-artist/genre cross-refs, and `.m3u` playlist mappings; DataStore stores SAF tree URI, sort orders, and playback restoration state. |
| **DI & Async** | Hilt (`2.61`) + Kotlin Coroutines / Flow | Decoupled module graph across UI, `MediaLibraryService`, repositories, and sync engines. |

---

## 3. Storage Permission Strategy

**Selected Strategy:** Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`) with persisted read/write permissions (`FLAG_GRANT_READ_URI_PERMISSION or FLAG_GRANT_WRITE_URI_PERMISSION`) and raw `DocumentsContract` queries.

### Why SAF + Raw `DocumentsContract`?
- **Play Store compliant:** Requires zero broad storage permissions (`MANAGE_EXTERNAL_STORAGE` is rejected for music players; `READ_MEDIA_AUDIO` is unnecessary when scanning only the user-chosen `Music/` tree).
- **Full two-way `.m3u` write access:** Allows creating, updating, and reordering `.m3u` files directly inside `Music/` with no per-file user confirmation dialogs.
- **Fast traversal:** Avoid `DocumentFile.listFiles()` (which triggers `3 × N` IPC Binder calls). Query `DocumentsContract.buildChildDocumentsUriUsingTree()` directly (1 cursor query per directory), scanning `< 5,000` files in `~150–400 ms`, and only opening `TagLib` for files whose `(relative_path, last_modified, file_size)` changed.
- **Live `.m3u` detection:** Syncthing writes outside `ExternalStorageProvider` notifications. Querying the root `Music/` directory alone takes 1 IPC call (`~5–15 ms`) and runs automatically on app launch, `ProcessLifecycleOwner` `ON_START`, a 10-second foreground-only ticker, and pull-to-refresh.

---

## 4. System Architecture & Module Graph

```text
:app            ──▶ MainActivity, Navigation3 host, Onboarding SAF picker, Hilt Application
:core:ui        ──▶ SonoTheme, Coil CoverArtFetcher, MiniPlayer/NowPlaying, 5 Library Tabs & ViewModels
:core:media     ──▶ SonoMediaLibraryService, ExoPlayer gapless config, PlayerConnection
:core:data      ──▶ SafTreeScanner, TagLibMetadataReader, M3uSyncEngine, Repositories, DataStore
:core:database  ──▶ Room Database, Entities, DAOs, Transactional diff/relink queries
:core:model     ──▶ Pure Kotlin domain models (Track, Album, Artist, Playlist, FolderNode, PlaybackState)
```

### Dependency Rules
- `:core:model` depends only on Kotlin stdlib / Coroutines.
- `:core:database` depends on `:core:model`.
- `:core:data` depends on `:core:model` and `:core:database`.
- `:core:media` depends on `:core:model` and `:core:data`.
- `:core:ui` depends on `:core:model`, `:core:data`, and `:core:media`.
- `:app` ties all modules together.

---

## 5. Room Database Schema

### Tables & Relationships
- **`tracks`**:
  - `id` (PK), `relative_path` (Unique, NFC-normalized e.g. `Pop/Artist - Song.flac`), `document_uri`, `folder_path` (indexed for Folders tab)
  - `last_modified`, `file_size` (incremental scan cache keys)
  - `title`, `album_title`, `album_artist` (nullable), `album_key` (indexed grouping key), `artists_display` (pre-joined string for smooth scrolling)
  - `track_number`, `disc_number`, `release_year`, `duration_ms`, `has_embedded_art`
- **`artists`** & **`track_artist_cross_ref`**:
  - Stores normalized artist names and preserves multi-value tag order (`position`) and role (`TRACK_ARTIST` vs `ALBUM_ARTIST`).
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

---

## 6. `.m3u` Sync Edge Cases & Mitigations

1. **Unicode Normalization (`NFC` vs `NFD`) & UTF-8 BOM:**
   Strip leading `\uFEFF` on parse and normalize lookup keys (`tracks.relative_path` and `playlist_entries.normalized_path`) with `Normalizer.Form.NFC`. Preserve `raw_relative_path` for clean two-way writes.
2. **Syncthing Temporary & Conflict Files:**
   Ignore entries starting with `.` (`.stfolder`, `.stignore`, `.syncthing.*.tmp`) or `~syncthing~` or ending in `.tmp`. Detect `*.sync-conflict-*.m3u` separately and surface a non-destructive conflict warning instead of treating them as normal playlists.
3. **Relative Path Quirks:**
   Convert `\` → `/`, strip leading `./` and `/`, resolve `..` safely within `Music/`, and only try percent-decoding (`%20`) as a fallback (never `URLDecoder`, which mangles literal `+` characters).
4. **In-Progress Transfers:**
   Catch read/parse failures on newly renamed files (`last_modified` near `now` or truncated streams) and retry on the next incremental scan instead of purging DB rows.
5. **Two-Way Writes & Echo-Loop Prevention:**
   Serialize `.m3u` reads/writes with a `Mutex`. Check disk `COLUMN_LAST_MODIFIED` before writing (optimistic concurrency control). Write canonical UTF-8 (`\n` LF, `#EXTM3U` + `#EXTINF`), store its SHA-256 `content_hash`, and update `playlists` immediately so foreground polling ignores Sono's own edits.

---

## 7. Phased Implementation Roadmap

- **Phase 0 — Multi-Module & Build Setup**
  Configure version catalog, AGP 9 built-in Kotlin modules (`:app`, `:core:model`, `:core:database`, `:core:data`, `:core:media`, `:core:ui`), Hilt, Compose Material 3, Navigation 3, Room + KSP, Media3, TagLib, and Coil 3.
- **Phase 1 — Fast SAF Scanner, TagLib Indexer & Room Cache**
  Implement onboarding `ACTION_OPEN_DOCUMENT_TREE` picker, DataStore persistence, direct `DocumentsContract` tree walker, Syncthing ignore rules, and `TagLib` metadata extraction into Room via incremental diffing.
- **Phase 2 — Reliable Gapless Playback (`:core:media`)**
  Implement `SonoMediaLibraryService` (`MediaLibraryService` + `ExoPlayer`), gapless FLAC/MP3 config, audio focus & noisy receiver, `PlayerConnection` state/command bridge, and persistent queue restoration.
- **Phase 3 — Live `.m3u` Sync Engine (Read → Two-Way Write)**
  Implement UTF-8 `#EXTM3U`/`#EXTINF` parser with `NFC` normalization, nullable `track_id` linking + post-scan relinking, foreground/lifecycle auto-sync, and atomic two-way `.m3u` writer with optimistic locking & echo suppression.
- **Phase 4 — Oto-Inspired Material You UI (`:core:ui` & `:app`)**
  Implement `SonoTheme` (dynamic colors + AMOLED dark option), Coil `CoverArtFetcher`, 5 library tabs (Songs, Albums, Artists, Folders, Playlists), fast scrollbar & search, persistent MiniPlayer, expandable Now Playing sheet, and draggable Queue sheet.
- **Phase 5 — Polish & Open-Source Release Readiness**
  Configure R8 keep rules for TagLib JNI, add Compose Baseline Profiles, Syncthing `.sync-conflict` UI, optional `.lrc` sidecar lyrics, Glance home-screen widget, and Android Auto browse tree support.
