# Changelog

All notable changes to **Sono** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.1.1] - 2026-12-22

### Added
- **In-app UI redirects:** Tappable artist, album, and queue source links on Now Playing; tappable genre rows on Listening Stats (filtering the Songs tab by genre); clickable artist header on Album Detail; **"Go to artist"** and **"Go to album"** buttons in Track Info; long-press track actions from the Playing Queue; and a shared multi-artist picker sheet.

### Fixed
- **Artist recognition & biography matching:** Added Unicode-safe tiered exact/alias matching for MusicBrainz (`limit=15`) and Deezer, local discography (`release-groups`), genre, and lifespan verification for ambiguous homonyms, HTTP `429`/`503` retries with partial-failure cache protection, MediaWiki search fallback with strict music-artist summary validation, and automatic invalidation of stale/bogus cached bios and portraits.
- **Homonym-safe artist portraits:** Prefer direct MusicBrainz → Deezer artist ID relations, then verified Wikipedia images, and skip name-only Deezer searches when multiple homonyms share the artist name.
- **Listening Stats artist/album resolution & backstack:** Improved artist and album lookup across casing, whitespace, multi-artist tags, and track-ID fallbacks (showing circular fetched portraits and chevron cues), and popped `NowPlaying` cleanly when navigating back to the route directly underneath it.

## [1.1.0] - 2026-12-17

### Added
- **Opt-in artist info & photo lookup:** Added `ArtistInfoClient` (MusicBrainz + Wikipedia REST + Deezer public search) and `ArtistImageStore` (`filesDir/artist_images`) with Room v4 (`artist_metadata`) offline caching and 30-day/7-day TTLs.
- **Opt-in controls & privacy docs:** Added **Auto-fetch artist info** toggle (off by default) in Onboarding and Settings, manual fetch/refresh on the Artist Detail screen, and updated `PRIVACY.md`.

### Changed
- **Artists grid:** Replaced the Artists list with an adaptive `LazyVerticalGrid` of M3E `ArtistGridCard` items featuring circular (`CircleShape`) artist portraits.
- **Reworked Artist Detail page (M3E):** Redesigned `ArtistDetailScreen` with Sono's app theme, circular (`CircleShape`) hero portrait, info chips (type, origin, active years, genres, runtime, plays), expandable `About` bio card with Wikipedia attribution/link, and a two-pane landscape layout.

## [1.0.1] - 2026-12-17

### Fixed
- **Splash-screen & rotation state desync:** Drive `SplashScreen.setKeepOnScreenCondition` from `SonoUiViewModel.isInitialLoadComplete` and replace `rememberSaveable` one-shot guards in `SonoAppShell` so landscape rotation and Activity recreation no longer leave the app stuck on a black screen or logo screen.
- **Startup service deadlock:** Add a 200ms timeout to the initial audio-preference read in `SonoMediaLibraryService.onCreate` so the main thread cannot hang on the splash screen during cold start.
- **AMOLED black in Settings:** Apply `MaterialTheme.colorScheme.surface` (`#000000`) to `SettingsSheet`'s `ModalBottomSheet` container when AMOLED pure black is enabled in dark theme.

## [1.0.0] - 2026-12-15

### Added
- **Offline-first SAF music library:** Folder-scoped `ACTION_OPEN_DOCUMENT_TREE` scanner with incremental Room v3 caching and TagLib 2.x metadata/cover-art extraction for `.flac`, `.mp3`, `.m4a`, `.aac`, `.ogg`, `.opus`, `.wav`, `.aiff`, and `.wv`.
- **Two-way `.m3u` / `.m3u8` playlist sync:** Automatic UTF-8 playlist import/export with NFC Unicode normalization, optimistic concurrency control, and Syncthing `.sync-conflict-*.m3u` resolution.
- **Gapless playback & hardware audio:** `MediaLibraryService` + ExoPlayer with persistent queue/position restoration, lockscreen controls, Android Auto browse/search, optional Audio Offload, Android 14+ Bit-Perfect USB DAC output, Sleep Timer, and `ACTION_VIEW` external audio file playback.
- **Material 3 Expressive UI:** Dynamic wallpaper colors, optional AMOLED black surfaces, per-track album-art theming, adaptive bottom bar / rail / drawer chrome, swipeable Now Playing with active listening queue source header (`Now playing · Playlist / Album / Mix / Artist / Folder`), blurred artwork backdrop, squiggly progress slider, Track Info & Tag Editor sheet, custom playlist covers, and a Jetpack Glance Material 3 home screen widget.
- **Lyrics & listening insights:** Embedded and `.lrc` sidecar lyrics with tap-to-seek, optional opt-in LRCLIB auto-fetch (off by default), listening stats (`7 days`, `30 days`, `All time`), automatic time-of-day mixes, and `.sono-backup.json` cross-device backup/restore.
- **Project & CI/CD hardening:** MIT `LICENSE`, `PRIVACY.md`, GitHub Actions CI & hardened release workflows, Dependabot configuration, and GitHub issue templates.
