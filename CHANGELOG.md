# Changelog

All notable changes to **Sono** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.2.0] - 2026-12-22

### Added
- **Google Cast (local network):** Added `LocalCastMediaServer` (embedded zero-dependency LAN HTTP server with per-session 128-bit random path tokens, constant-time validation, CORS, `206 Partial Content` / `416` byte-range seeking, and bounded 64 KB `FileChannel` streaming that runs only while casting), `LanAddressResolver`, and `CastMimeTypes`.
- **Cast playback & queue windowing:** Added `media3-cast:1.11.1`, `mediarouter:1.9.1`, `play-services-cast-framework:23.0.0`, `SonoCastOptionsProvider` (with R8 keep rule and disabled duplicate Cast notification/MediaSession), `SonoCastManager`, `SonoCastMediaItemConverter`, and `CastQueueBuilder` (40-item / 48 KB windowing to stay under Chromecast's 64 KB `QUEUE_LOAD` limit), with seamless Local ↔ Cast handoff (paused local restore on disconnect) and graceful fallback when Google Play services is absent.
- **Cast UI & Android 17 support:** Added M3E `CastSheet` (active device card, remote volume slider, Disconnect, segmented device picker, error/unsupported states), `HomeScreen` header Cast button, active **`Casting to …`** status pill, `MediaTransferReceiver`, hardware volume key forwarding (`±5%`) while casting, and on-demand Android 17 `ACCESS_LOCAL_NETWORK` permission prompting.
- **Privacy & docs:** Documented optional local-network Google Cast streaming and Android 17 `ACCESS_LOCAL_NETWORK` in `PRIVACY.md` (Section 5), and refreshed `README.md` with updated features and 6 Stitch screenshots.

### Changed
- **Now Playing layout:** Restored centered `NowPlayingTopBar` symmetry (`Back` — centered title/source — `i`), moved the **Cast** button into the bottom toolbar (replacing the Lyrics toggle), added top-right expand/collapse icons on the 3-line lyrics preview card and full `LyricsPanel`, and switched the badge row to `FlowRow` so audio quality badges never truncate next to the Cast pill.

### Fixed
- **Fixed-volume TV volume control & contrast:** Detected `PLAYBACK_VOLUME_FIXED` Cast routes (such as Chromecast HD with IR/CEC remotes) and routed adjustments to `RemoteMediaClient.setStreamVolume` / `setStreamMute` with 80 ms throttling and 450 ms echo suppression, deduplicated `-member` routes, and switched active Cast icons/controls from `primary` to high-contrast `onPrimaryContainer` on `primaryContainer`.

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
