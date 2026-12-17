# Artist Grid & Artist Detail Page Rework Plan

This plan outlines the rework of Sono's **Artists** section (converting it from a list to a Material 3 Expressive grid) and **Artist Detail** screen (adding automatic artist photos, descriptions, and structured metadata using M3E).

---

## Confirmed Design Decisions

1. **Opt-in network fetching (`autoFetchArtistInfo = false` by default)**:
   - Mirrors the existing **Auto-fetch lyrics** pattern (`LyricsPreferences.autoFetchLyrics` in `UserPreferencesRepository`).
   - Configurable in `OnboardingScreen` and `SettingsSheet`, with a manual **"Fetch artist info"** / refresh trigger on `ArtistDetailScreen` so Sono stays 100% offline unless the user opts in or triggers a lookup manually.
2. **Strictly circular artist portraits (`CircleShape`)**:
   - Artist photos and fallback artwork use `CircleShape` (no squares or rounded squares) on both the Artists grid and the Artist Detail screen.
3. **Use Sono's app theme**:
   - `ArtistDetailScreen` uses Sono's `MaterialTheme.colorScheme` (including wallpaper dynamic color and AMOLED `#000000` black surfaces) rather than extracting per-artist photo colors.

---

## 1. Data Sources & Privacy

To stay consistent with Sono's account-free, keyless, privacy-first design (`PRIVACY.md` and `LrclibClient.kt`):

- **Basic Info & External Links — MusicBrainz API** (`https://musicbrainz.org/ws/2/artist/...`, no API key; `User-Agent: Sono/<version> (https://github.com/imashk14/sono)`):
  - Fetches MBID, artist type (`Person` / `Group` / etc.), origin/area & country, active years (`begin–end` or `begin–present`), top tags/genres, and URL relations (Wikipedia / Wikidata).
  - Respect MusicBrainz rate limits (≤ 1 req/sec with per-request spacing and mutex deduplication).
- **Biography — Wikipedia REST API** (`https://en.wikipedia.org/api/rest_v1/page/summary/<title>`):
  - Fetches a clean plain-text summary extract and canonical Wikipedia article URL, resolved via MusicBrainz's Wikipedia/Wikidata relation with a search fallback if needed.
- **Artist Photo — Deezer Public Search + Wikipedia Lead Image Fallback**:
  - Queries Deezer's keyless public `/search/artist?q=...` endpoint for high-resolution square artist portraits (`picture_xl`), falling back to Wikipedia's `originalimage` / `thumbnail` if unavailable.
  - When offline or not found, falls back seamlessly to the artist's existing local album artwork (`TrackCoverRequest`) and `OrbitalArtworkPalette`.
- **Privacy & User Controls**:
  - Add an `ArtistInfoPreferences(val autoFetchArtistInfo: Boolean = false)` setting to `UserPreferencesRepository` (key `auto_fetch_artist_info`), `OnboardingScreen`, and `SettingsSheet`.
  - Document the optional MusicBrainz, Wikipedia, and Deezer lookups in `PRIVACY.md` alongside LRCLIB.

---

## 2. Local Caching & Database (Room v4 + Disk Image Store)

### Database Schema (`core/database`)
- Bump `SonoDatabase` version from `3` to `4` with `MIGRATION_3_4` in `SonoDatabase.kt` and add exported schema `4.json`.
- Add `ArtistMetadataEntity` (`artist_metadata` table) and DAO methods in `LibraryDao.kt`:
  - `artist_name` (normalized lookup key, unique index)
  - `mbid: String?`
  - `image_file_path: String?`
  - `bio: String?`
  - `artist_type: String?`
  - `origin: String?`
  - `active_years: String?`
  - `genres: String` (newline-delimited, matching `listening_events.genre_names`)
  - `wikipedia_url: String?`
  - `status: String` (`FOUND` / `NOT_FOUND`)
  - `fetched_at_ms: Long`
- **Cache TTLs**:
  - `FOUND`: 30 days (instant offline display; manual refresh bypasses TTL).
  - `NOT_FOUND`: 7 days (prevents repeated network requests for unknown/obscure artists).

### Disk Image Cache (`core/data`)
- Create an `ArtistImageStore` (following the `PlaylistCoverStore` pattern) that downloads, downscales, and JPEG-compresses artist photos into `File(context.filesDir, "artist_images")`.
- Coil loads cached `File` instances directly with zero extra network fetcher setup and full offline availability.
- Wire **Settings → Clear caches** (`clearCaches`) to also prune/clear cached artist images and `artist_metadata` rows if desired.

---

## 3. Artists Grid Page (`core/ui/.../SongsScreen.kt`)

In `LibrarySection.ARTISTS`:
- Replace `LazyColumn` + `ArtistListRow` with `LazyVerticalGrid`:
  - `columns = GridCells.Adaptive(minSize = 156.dp)` (matching `LibrarySection.ALBUMS`).
  - Consistent `contentPadding`, `horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md)`, and `verticalArrangement = Arrangement.spacedBy(SonoSpacing.md)`.
- Replace `ArtistListRow` with an M3E **`ArtistGridCard`**:
  - Container: `Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow)` with expressive press-scale animation (`animateFloatAsState` using `MaterialTheme.motionScheme.fastSpatialSpec()`, scaling to `0.97f`).
  - Portrait: Centered **circular** (`CircleShape`) artist photo (`TrackArtwork` / `AsyncImage` clipped to `CircleShape`, no square or rounded-square corners) with generous top/side padding, falling back to local album artwork or `OrbitalArtworkPalette`.
  - Labels: Centered artist name (`MaterialTheme.typography.titleSmallEmphasized`, `maxLines = 1`, `TextOverflow.Ellipsis`) and subtitle (`"$albumLabel · $songLabel"`, `MaterialTheme.typography.bodySmall`, `MaterialTheme.colorScheme.onSurfaceVariant`).
- When `autoFetchArtistInfo` is enabled, lazily queue background fetches with low concurrency and rate-limiting for visible/unfetched artists; update `UiArtist` reactively from Room.

---

## 4. Reworked Artist Detail Page (`core/ui/.../LibraryDetailScreens.kt`)

All styling in `ArtistDetailScreen` strictly uses Sono's app theme (`MaterialTheme.colorScheme`, honoring dynamic wallpaper colors and AMOLED `#000000` black).

### Compact Layout (Phone Portrait)
1. **Top Action Bar**:
   - `DetailBackHeader(sectionLabel = "Artists", onBackClick = onBackClick)` paired with a tonal **Refresh / Fetch artist info** `FilledTonalIconButton` (showing a compact `LoadingIndicator` while fetching).
2. **M3E Circular Hero Header**:
   - Large **circular** (`CircleShape`) artist portrait (e.g., `160.dp`, using `imageFile` → local album art fallback → `OrbitalArtworkPalette`).
   - `headlineLargeEmphasized` artist title (`SonoBrandFontFamily`) below the portrait.
   - Concise metadata line (`onSurfaceVariant`): e.g. `Group · London, UK · 1993–present` when remote info is available, or `$albumCountLabel · $songCountLabel` when offline/unfetched.
3. **Expressive Play / Shuffle Bar**:
   - Connected primary `Play` pill button + `FilledTonalButton` `Shuffle` pill button (`PlayAndShuffleRow`).
4. **Basic Info Chips Row**:
   - Horizontal `LazyRow` of tonal pill chips (`Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh)`):
     - Library stats: album count, song count, total runtime (e.g. `1h 42m`), and local play count (when listening stats are enabled).
     - Remote metadata (when fetched): artist type, origin, active years, and top genres (merged/deduplicated with local track genres).
5. **Expandable "About" Bio Card**:
   - `Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow)` with `animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())`.
   - When bio is available: collapses to 3 lines with a **"Read more" / "Show less"** toggle, `Wikipedia · MusicBrainz` attribution caption, and an **"Open on Wikipedia"** tonal chip/button.
   - When loading: shows M3E `LoadingIndicator`.
   - When not yet fetched (e.g. `autoFetchArtistInfo` is off): shows a compact prompt with a **"Fetch artist info"** button (`FilledTonalButton`) so users can fetch on demand.
6. **Discography & Songs**:
   - **Albums** horizontal carousel (`titleLargeEmphasized` section header, sorted newest-first with release year subtitle).
   - **Songs** segmented list (`segmentedListItemShape`, `2.dp` item spacing, `surfaceContainerLow`, active playback indicator).

### Medium / Expanded Layout (Landscape / Tablet, `isMediumOrWider`)
- Adaptive two-pane layout (`widthIn(max = SonoSpacing.maxContentWidth)`):
  - **Left sticky scrollable pane (`~320.dp`)**: Circular (`CircleShape`) artist portrait, `headlineSmallEmphasized` artist name, concise subtitle, `PlayAndShuffleRow`, Basic Info chips (`FlowRow`), and the expandable **About** bio card.
  - **Right pane (`weight(1f)`)**: `LazyColumn` containing the **Albums** horizontal carousel and the segmented **Songs** list.

---

## 5. Implementation Checklist & Verification Plan

### Files to Add / Update
- `core/model`: Add `ArtistInfo` / `ArtistInfoStatus` domain model.
- `core/database`: Add `ArtistMetadataEntity`, `MIGRATION_3_4`, DAO queries in `LibraryDao.kt`, and `4.json` schema.
- `core/data`:
  - Add `ArtistInfoClient` (MusicBrainz + Wikipedia REST + Deezer public search with rate limiting & tests).
  - Add `ArtistImageStore` (disk download/downscale/clear cache).
  - Add `ArtistInfoPreferences` to `UserPreferencesRepository`.
  - Expose artist metadata observation and fetch methods in `LibraryRepository`.
- `core/ui`:
  - Update `UiArtist` and `SonoUiState` in `SonoUiModels.kt`.
  - Wire artist metadata flows, background fetch queue, and manual refresh in `SonoUiViewModel.kt`.
  - Add opt-in toggle to `OnboardingScreen.kt` and `SettingsSheet.kt`.
  - Replace `ArtistListRow` with `LazyVerticalGrid` + `ArtistGridCard` (`CircleShape`) in `SongsScreen.kt`.
  - Rework `ArtistDetailScreen` in `LibraryDetailScreens.kt` using `CircleShape` and app theme colors.
- `PRIVACY.md`: Document optional artist info & photo lookups.

### Verification
1. **Unit tests**:
   - MusicBrainz, Wikipedia, and Deezer JSON parsing & edge-case tests (`:core:data:testDebugUnitTest`).
   - Room `MIGRATION_3_4` schema migration test in `SonoDatabaseMigrationTest`.
   - UI state / ViewModel tests (`:core:ui:testDebugUnitTest`, `:app:testDebugUnitTest`).
2. **Android VM visual verification**:
   - Verify circular portraits in the Artists grid and Artist Detail page in portrait, landscape, light, dark, and AMOLED `#000000` modes.
   - Verify opt-in behavior (no network calls when disabled; manual "Fetch artist info" and auto-fetch when enabled; cached offline rendering).
