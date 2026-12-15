# Changelog

All notable changes to **Sono** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.0] - 2026-12-15

### Added
- **Offline-first SAF music library:** Folder-scoped `ACTION_OPEN_DOCUMENT_TREE` scanner with incremental Room v3 caching and TagLib 2.x metadata/cover-art extraction for `.flac`, `.mp3`, `.m4a`, `.aac`, `.ogg`, `.opus`, `.wav`, `.aiff`, and `.wv`.
- **Two-way `.m3u` / `.m3u8` playlist sync:** Automatic UTF-8 playlist import/export with NFC Unicode normalization, optimistic concurrency control, and Syncthing `.sync-conflict-*.m3u` resolution.
- **Gapless playback & hardware audio:** `MediaLibraryService` + ExoPlayer with persistent queue/position restoration, lockscreen controls, Android Auto browse/search, optional Audio Offload, Android 14+ Bit-Perfect USB DAC output, Sleep Timer, and `ACTION_VIEW` external audio file playback.
- **Material 3 Expressive UI:** Dynamic wallpaper colors, optional AMOLED black surfaces, per-track album-art theming, adaptive bottom bar / rail / drawer chrome, swipeable Now Playing with active listening queue source header (`Now playing · Playlist / Album / Mix / Artist / Folder`), blurred artwork backdrop, squiggly progress slider, Track Info & Tag Editor sheet, custom playlist covers, and a Jetpack Glance Material 3 home screen widget.
- **Lyrics & listening insights:** Embedded and `.lrc` sidecar lyrics with tap-to-seek, optional opt-in LRCLIB auto-fetch (off by default), listening stats (`7 days`, `30 days`, `All time`), automatic time-of-day mixes, and `.sono-backup.json` cross-device backup/restore.
- **Project & CI/CD hardening:** MIT `LICENSE`, `PRIVACY.md`, GitHub Actions CI & hardened release workflows, Dependabot configuration, and GitHub issue templates.
