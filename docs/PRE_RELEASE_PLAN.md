# Sono — Pre-Release Fix & Readiness Plan

> **Status:** Implemented (automated checks passed; manual device smoke verification remaining)  
> **Target:** First public open-source release via **GitHub Releases**

---

## Confirmed Decisions

- **License:** **MIT License** (permissive "allow everything" license with standard `AS IS` no-warranty disclaimer—important for software that modifies audio tags and `.m3u` files; `0BSD` is an alternative if even attribution is not desired).
- **Distribution Target:** **GitHub Releases** (publish signed `Sono-*.apk` + `SHA256SUMS.txt` on GitHub Release; keep `mapping.txt` and `.aab` as workflow artifacts). **Google Play Store** readiness is tracked in the [Future Goal — Google Play Store Readiness](#future-goal--google-play-store-readiness) section.
- **Favorites:** **Remove** all unused/non-persistent Favorites code (`favoriteTrackIds`, `toggleFavorite()`, `playFavorites()`, unused `NowPlayingScreen` params, unreachable `HomeScreen` Favorites button, and any related test references).
- **Scope:** **Everything** — all Critical/High/Medium fixes across `:core:database`, `:core:data`, `:core:media`, `:core:ui`, `:app`, `.github/workflows/`, and repository docs, plus all Phase 4 public-release features.

---

## Phase 1 — Data Integrity, SAF Safety & Database Fixes (`:core:database`, `:core:data`)

### 1.1 Prevent Silent Library & Playlist Wipes on SAF Failures
- [x] **`SafTreeScanner.kt`:** Verify `contentResolver.persistedUriPermissions` before scanning; throw a typed `SafAccessException` when root `contentResolver.query(...)` returns `null` instead of treating it as an empty directory.
- [x] **`SafTreeScanner.kt`:** Add a `visitedDocIds` cycle guard and `coroutineContext.ensureActive()` checks during BFS traversal.
- [x] **`SafTreeScanner.kt`:** Restrict `.sync-conflict-*.m3u(8)` discovery to the root directory (`parentRelPath.isEmpty()`).
- [x] **`LibraryRepository.kt`:** Re-throw `CancellationException` in `syncLibrary()` (never surface `"Job was cancelled"` as a scan error); abort track/playlist deletion on failed/partial SAF scans and surface a clear permission-revoked state.
- [x] **`LibraryRepository.kt`:** Guard `recordListeningEvent()` against concurrent deletion of `trackId`/`playlistId` foreign keys (`SQLiteConstraintException`).
- [x] **`LibraryRepository.kt`:** Deduplicate identical NFC-normalized `relativePath` entries before `applyTrackSync()`.
- [x] **`LibraryRepository.kt`:** Clear Room tables and in-memory caches (`_folderArtUris`, `_lyricsUris`, `_folderDocIds`) when switching or clearing `musicTreeUri`.

### 1.2 Harden TagLib Reads & In-Place Tag Writes
- [x] **`TagLibMetadataReader.kt`:** Abort `writeTrackMetadata()` if the initial `"r"` metadata read returns `null` so untouched tags (ReplayGain, embedded lyrics, MusicBrainz IDs, custom Vorbis comments) are never wiped.
- [x] **`TagLibMetadataReader.kt` & `LibraryRepository.kt`:** Acquire `syncMutex` and verify `lastModified`/`fileSize` before writing tags to guard against concurrent scans or Syncthing edits.
- [x] **`TagLibMetadataReader.kt`:** Remove `ORIGINALDATE` / `DESCRIPTION` fallback keys when clearing year or comment.
- [x] **`TagLibMetadataReader.kt`:** Stop splitting artist names on commas (use semicolon/newline or chip-based multi-artist editing so names like `"Tyler, The Creator"` are preserved intact).
- [x] **`TagLibMetadataReader.kt`:** Avoid `readPictures = true` full-byte allocations during library scans (use a lightweight presence check or defer to on-demand cover loading).
- [x] **`TagLibMetadataReader.kt`:** Open separate FDs (or seek cleanly) instead of sharing kernel file offsets via `pfd.dup()`.
- [x] **Locale Safety:** Replace all bare `.uppercase()`/`.lowercase()` calls with `Locale.ROOT` across `TagLibMetadataReader.kt`, `SafTreeScanner.kt`, `LibraryModels.kt`, and `ListeningBackupManager.kt` (prevents broken tag parsing on Turkish/Azerbaijani locales).

### 1.3 Fix Room `TrackWithRelations`, Single-Track Lookups & Schema Hygiene
- [x] **`LibraryDao.kt`:** Fix `TrackWithRelations` / `Track.artists` loading to filter `role = 'TRACK_ARTIST'`, preserve `position` ordering, and deduplicate (eliminating duplicate artist entries and `"Various Artists"` leakage).
- [x] **`LibraryDao.kt` & `LibraryRepository.kt`:** Add `getTrackById(id: Long)` so `SonoBitmapLoader`, `SonoMediaLibraryService`, and `SonoPlayerWidget` do not load the entire library into memory for single-track lookups.
- [x] **Schema Tracking (`3.json`):** `core/database/schemas/dev.imashk.sono.core.database.SonoDatabase/3.json` tracked in git.
- [x] **Migration Tests:** Add Room `MigrationTestHelper` tests covering `1 -> 2 -> 3`.

### 1.4 Fix SAF Truncation, `.m3u` Sync & `.sono-backup.json` Safety
- [x] **Remove Unsafe `"w"` Fallback:** In `M3uSyncEngine.kt`, `ListeningBackupManager.kt`, and `SafLyricsWriter.kt`, eliminate the non-truncating `"w"` fallback when `"wt"` fails (use `ParcelFileDescriptor` + `Os.ftruncate(..., 0)` or recreate/fail cleanly so shrinking files never leave trailing garbage bytes).
- [x] **`M3uSyncEngine.kt`:** Change `diskMeta.lastModified > existing.lastModified` to `!=` (Syncthing preserves older peer mtimes); match entry removals by `normalizedPath` instead of blind positional fallback after external reload; check `DocumentsContract.deleteDocument()` return values before deleting Room rows; deduplicate NFC paths.
- [x] **`M3uCodec.kt`:** Strip `\r`/`\n` from `extinfTitle` and `rawRelativePath` on encode; sanitize trailing dots/spaces, control chars, and Windows reserved filenames (`CON`, `PRN`, `NUL`, etc.) in `sanitizePlaylistFileName()`; handle float `#EXTINF` durations; prevent duplicate display names across `.m3u`/`.m3u8`.
- [x] **`ListeningBackupManager.kt` & `SonoBackupCodec.kt`:** Abort sync instead of overwriting `.sono-backup.json` when an existing file fails to read/parse; never delete conflict backup files that failed to merge; fix the `.sono-backup.json` + `sono-backup.json` infinite rewrite loop; reject `schemaVersion > CURRENT_SCHEMA_VERSION`; cap `readDocumentBytes()`; batch `applyUserPreferences()` into a single DataStore transaction; avoid fragile unprotected `onStop()` writes.
- [x] **`SafLyricsWriter.kt`:** Serialize per-track writes with a mutex and delete orphaned 0-byte `.lrc` files if writing fails.

### 1.5 Harden DataStore, `LrclibClient`, `CoverArtLoader` & `PlaylistCoverStore`
- [x] **`UserPreferencesRepository.kt`:** Add `ReplaceFileCorruptionHandler` and `.catch { if (it is IOException) emit(emptyPreferences()) else throw it }` to all exposed preference flows.
- [x] **`UserPreferencesRepository.kt`:** Change `autoFetchLyrics` default to `false` (true opt-in matching `README.md` privacy claims).
- [x] **`LrclibClient.kt`:** Cap response body size, enable `coerceInputValues = true`, deduplicate/debounce rapid requests, stop saving arbitrary duration-mismatched lyrics to disk, respect coroutine cancellation, clear negative cache after tag edits, and pass the real app version in `User-Agent`.
- [x] **`CoverArtLoader.kt`:** Cap folder cover image reads (e.g., 10 MB max) to prevent OOM on oversized artwork.
- [x] **`PlaylistCoverStore.kt`:** Move `File.isFile`/`length()` checks off the collector thread via `flowOn(Dispatchers.IO)`, wrap rename/delete hooks in `runCatching`, and prune orphaned cover files/entries after playlist sync.

---

## Phase 2 — Playback Reliability, USB DAC, Widget & Platform Fixes (`:core:media`, `:app`)

### 2.1 Playback Error Recovery, Reconnection & Clean Shutdown
- [x] **`SonoMediaLibraryService.kt`:** Implement `onPlayerError(PlaybackException)` with structured logging, user-facing error state in `PlayerConnection`, and guarded auto-skip to the next playable track.
- [x] **`SonoMediaLibraryService.kt`:** Fix `onDestroy()` / `onTaskRemoved()` persistence race so state commits before `serviceScope.cancel()`; stop the service on `onTaskRemoved()` when in `STATE_ENDED` or `STATE_IDLE`.
- [x] **`SonoMediaLibraryService.kt`:** Persist queue edits on `onTimelineChanged` / `onMediaMetadataChanged`, clear persisted queue state when the queue is emptied, and separate lightweight position saves from full queue CSV writes.
- [x] **`SonoMediaLibraryService.kt` & `core/media/AndroidManifest.xml`:** Implement `onPlaybackResumption()` and declare `androidx.media3.session.MediaButtonReceiver` for Bluetooth/system media resumption; coordinate `restorePlaybackIfEmpty()` so an incoming cold-start play/skip is not cancelled by `playWhenReady = false`.
- [x] **`SonoMediaLibraryService.kt`:** Broadcast `ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION` and `ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION` so system/third-party equalizers work.
- [x] **`PlayerConnection.kt`:** Attach `MediaController.Listener.onDisconnected` to clear dead references and reconnect on demand; retry failed initial `connect()` calls.
- [x] **`PlayerConnection.kt`:** Pause the 250ms position ticker when no UI collectors are active; fix `shuffleAndPlay()` start index, `playNext()` insertion under shuffle, and `skipToNext()` / `nextTrackId` wrap-around respecting `repeatMode` and `shuffleModeEnabled`.

### 2.2 Bit-Perfect USB DAC Hardening
- [x] **`BitPerfectUsbAudioOutputProvider.kt` & `BitPerfectPcmConverter.kt`:**
  - Fix sub-frame remainder (`0 < remaining < inputFrameSize`) spin-hang in `write()`.
  - Clear `pendingInputBuffer` in `catch` on `WriteException`.
  - Check removed device IDs against `activeDevice` in `onAudioDevicesRemoved`.
  - Pin `AudioOutput` via `setPreferredDevice(device)` to avoid routing races.
  - Make `deviceCallbackRegistered` thread-safe and eliminate duplicate `onFormatSupportChanged()` callbacks.
  - Avoid truncating 32-bit integer PCM via `setEnableAudioFloatOutput(true)` when bit-perfect is active, and avoid silently truncating 24/32-bit to 16-bit without reporting fallback.
  - Expose an observable `StateFlow` of active Bit-Perfect status (active state, negotiated sample rate / bit depth, or fallback reason).

### 2.3 Glance Widget, Backup Rules & Platform Compliance
- [x] **`SonoPlayerWidget.kt`, `WidgetBitmapUtils.kt`, `GlancePlaybackWidgetNotifier.kt`:**
  - Await `PlayerConnection` connection/execution in widget `ActionCallback`s before returning so Android 12+ FGS-start exemptions are preserved.
  - Fix stale artwork fallback (`trackId == initialSnapshot.trackId`); clear `IS_PLAYING = false` in `onDestroy()` and on cold process start.
  - Scale widget bitmaps down to <= 192–256px to prevent `TransactionTooLargeException`; stop calling `WindowManager` on `ApplicationContext`.
  - Add a launch `PendingIntent` and readable light/dark styling to `widget_error_fallback.xml`; add `android:previewLayout` to `sono_player_widget_info.xml`; raise widget button touch targets to `48.dp`.
  - Include a revision/mtime query param on `sono://art/<id>` so `CacheBitmapLoader` and `WidgetArtworkCache` invalidate after cover-art edits.
- [x] **Android Auto Backup (`backup_rules.xml`, `data_extraction_rules.xml`, `AndroidManifest.xml`):**
  - Exclude Room DB, WorkManager DB, and SAF-bound DataStore keys (and set `android:allowBackup="false"`) so reinstalls/device transfers cleanly run onboarding instead of restoring invalid SAF URIs that throw `SecurityException`.
- [x] **`MainActivity.kt` & `AndroidManifest.xml`:**
  - Remove redundant outer `SonoTheme`, hold the splash screen via `installSplashScreen().setKeepOnScreenCondition`, add `android:enableOnBackInvokedCallback="true"` for Android 13–15 predictive back, and support widget/notification deep-linking to `NowPlaying` via `onNewIntent()`.
  - Add structured `Log.w`/`Log.e` diagnostics across `:core:media` and `:app` error paths.
- [x] **Android Auto Browse Fixes (`SonoMediaLibraryService.kt`):**
  - Handle `album::`/`artist::`/`playlist::` IDs and `requestMetadata.searchQuery` in `onAddMediaItems()`/`onGetItem()`, handle `params?.isRecent` in `onGetLibraryRoot()`, guard `paginate()` against integer overflow, and use `getTrackById()`.

---

## Phase 3 — UI Performance, State Restoration, Favorites Removal & UX Polish (`:core:ui`)

### 3.1 ViewModel & Recomposition Performance
- [x] **`SonoUiViewModel.kt`:** Split slow derived library/stats/playlists flows (computed with `.flowOn(Dispatchers.Default)`) from fast `playerState`/`localUiState` so playback ticks never re-sort or re-group the library.
- [x] **`SonoUiViewModel.kt`:** Remove unsynchronized mutable fields from inside `combine`, make `backfilledAudioPropertyTrackIds` thread-safe and mark only on success, wrap all `viewModelScope.launch` calls safely, and switch `statusMessage` to a queued event (`Channel` or unique event ID).
- [x] **`SonoUiViewModel.kt` & `SonoUiModels.kt`:** Scope `searchQuery` per tab, memoize `recentTracks`/`tracksForAlbum`/`tracksForArtist`, and fix `currentTrack` / `skipNext` behavior when the queue is empty.
- [x] **`NowPlayingScreen.kt`, `HomeScreen.kt` & `MediaSquigglySlider.kt`:** Scope smooth lyrics timer and squiggly wave `phaseRad` reads strictly to leaf/draw scopes so `NowPlayingScreen` does not recompose at 60–120 FPS; align swipeable `ContinueListeningCard` commit timeout/animation handling alongside `SwipeableTrackArtwork` (animation/repeat-one race); eliminate direct state mutations during composition. (Note: `AutoTimePlaylistArtwork` already delegates to `PlaylistTileMosaicContent` / `resolveTrackArtworkTiles`, and `AutoTimePlaylist` uses 4 day-part slots.)

### 3.2 Navigation & Process-Death State Restoration
- [x] **Rename & Split `SonoRootPlaceholder.kt`:** Refactor into `SonoAppShell.kt` and `SonoNavigationState.kt` while preserving the new `NowPlayingOrbTrigger` gestures (tap, horizontal swipe to skip, press-and-hold play/pause).
- [x] **Persist Back Stack & Forms:** Save `SonoNavigationState` via `rememberSaveable` + `kotlinx.serialization`, prevent duplicate `NavKey`s across tabs, keep `Home` as the root exit destination, add fallback UI when a detail target is `null`, and switch `TrackInfoSheet` edit fields and sheet/dialog flags to `rememberSaveable`.

### 3.3 Remove Unused Favorites Feature
- [x] **Delete Dead Code:** Remove `favoriteTrackIds`, `toggleFavorite()`, and `playFavorites()` from `SonoUiViewModel.kt` and `SonoUiModels.kt`; remove unused `isFavorite`/`onToggleFavorite` parameters from `NowPlayingScreen.kt`; remove the unreachable Favorites UI in `HomeScreen.kt`; clean up any related test references.

### 3.4 Error Handling, Confirmations, Accessibility & Polish
- [x] **SAF & Tag Editor Errors:** Catch `SecurityException` on the read-only SAF fallback in the folder picker; display `scanState.errorMessage` even when cached tracks exist (dismissible banner with "Re-grant folder access"); fix blank error state, numeric validation, and unsaved-changes confirmation in `TrackInfoSheet.kt`.
- [x] **Destructive Action Confirmations & Undo:** Add confirmation dialogs for Restore Backup, Change Music Folder, Reset Playlist Cover, and Syncthing Conflict Resolution (with scrollable conflict list and track-count preview); add Undo snackbars for playlist/queue removals; ensure snackbars render visibly above `ModalBottomSheet`s.
- [x] **Track Menu Consistency:** Add a visible `⋮` overflow button on track rows, wire context menus on `PlaylistDetailScreen` and `ListeningStatsScreen`, and add **Go to Album**, **Go to Artist**, and **Track Info / Edit Tags** to `TrackActionsSheet`.
- [x] **Landscape & Accessibility:** Make left panes vertically scrollable on `isMediumOrWider` in `OnboardingScreen`, `LibraryDetailScreens`, and `PlaylistsScreen`; raise all interactive touch targets (`36–44dp`) to `48.dp`; improve `NowPlayingScreen` dark-mode top scrim contrast; add TalkBack `stateDescription`/`contentDescription` improvements.
- [x] **UI Bug Fixes:** Fix `formatDuration` for `>= 1h` (`"1:02:05"`), fix `ListeningStatsCalculator` play-count drop bug, fix `FastScrollbar` bottom-reach and `dp` offset bugs, fix `QueueBottomSheet` auto-scroll on open and drag-to-reorder bugs, and include `lastModified` in Coil/Palette cache keys.
- [x] **Strings & Formatting:** Extract hardcoded UI strings in `:core:ui` (including `ContinueListeningCard` `"UP NEXT"`/`"PREVIOUS"`, weekday chart minute labels `"<1m"`/`"Nm"`, and 4-slot time-of-day mix copy), widget, and `:core:media` into `strings.xml` with proper plurals and consistent `Locale.getDefault()`.
- [x] **Settings (`SettingsSheet.kt`):** Add **About** (app version, GitHub link, MIT license), **Open-Source Licenses**, **Privacy Notice** (disclosing optional LRCLIB lookups), currently selected `Music/` folder display, and **Clear listening history / Clear cover & lyrics cache** controls.

---

## Phase 4 — Public-Release Features (`:core:data`, `:core:media`, `:core:ui`, `:app`)

- [x] **Expand Supported Audio Formats:** Expand `SafTreeScanner.kt` (and onboarding/README copy) from `.flac`/`.mp3` to `.flac`, `.mp3`, `.m4a`, `.aac`, `.ogg`, `.opus`, `.wav`, `.aiff`, and `.wv`.
- [x] **External Audio Intent (`ACTION_VIEW`):** Support opening `audio/*` URIs from external file managers in `AndroidManifest.xml` and `MainActivity.kt`.
- [x] **Sleep Timer:** Add preset timer durations and an end-of-track option in Now Playing controls.
- [x] **Queue & Playlist Extras:** Add **Clear Queue** and **Save Queue as `.m3u` Playlist** in `QueueSheet.kt`, a **Shuffle** button on `PlaylistDetailScreen`, and **Play All / Shuffle** actions for Folders in `SongsScreen`.
- [x] **Bit-Perfect USB DAC Status Badge:** Display active Bit-Perfect status (negotiated sample rate / bit depth, fallback reason, or Android 12–13 notice) in Settings and the Now Playing quality badge.

---

## Phase 5 — Build, R8, Repository Docs & GitHub Actions (`.github/`, `:app`, root)

### 5.1 R8 & `:app` Cleanup
- [x] **Full R8 Shrinking & Resource Shrinking:** Remove the narrow `packageScope` restriction in `app/build.gradle.kts` and enable `isShrinkResources = true`, with verified `app/src/main/keepRules/rules.keep` covering TagLib, Glance `ActionCallback`, `kotlinx.serialization`, Hilt, Room, and Media3.
- [x] **Cleanup:** Remove unused direct dependencies in `app/build.gradle.kts` (`material-icons-extended`, `navigation3-*`, `hilt-navigation-compose`, `kotlinx-serialization-json`, `work-runtime-ktx`, and `profileinstaller`) and delete unused template files (`ExampleUnitTest.kt`, `ExampleInstrumentedTest.kt`, `colors.xml`).

### 5.2 Harden `.github/workflows/release.yml` & Add PR CI
- [x] **Fail Closed on Signing:** Hard-fail release runs if keystore secrets are missing (never publish a debug-signed release); verify the built release APK with `apksigner verify`.
- [x] **Minimize Secret Exposure:** Pass `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` via step-scoped `env:` on the build step only (never write secrets to `$GITHUB_ENV`), delete the temporary keystore immediately after build, and split into `build` (`contents: read`) and `publish` (`contents: write`) jobs.
- [x] **Safe Version & Tag Handling:** Replace inline `${{ github.ref }}` / `${{ github.ref_name }}` interpolation with `$GITHUB_REF` / `$GITHUB_REF_NAME`, validate tags against strict SemVer `vMAJOR.MINOR.PATCH[-prerelease]` (failing instead of falling back to `RUN_NUMBER`), and guard `workflow_dispatch` against overwriting an existing tag on a different commit.
- [x] **Release Outputs & Supply Chain:** Run `lintRelease` before building release binaries; upload `app/build/outputs/mapping/release/mapping.txt` (90-day retention) and `.aab` as workflow artifacts; generate `SHA256SUMS.txt` and attach only `Sono-*.apk` + `SHA256SUMS.txt` to the GitHub Release; set `persist-credentials: false` on `actions/checkout` (actions remain on verified major tags with a note to pin commit SHAs online / via Dependabot).
- [x] **PR CI & Repo Automation:** Add `.github/workflows/ci.yml` (`push` to `main` and `pull_request`: `testDebugUnitTest`, `lintDebug`, `:app:assembleDebug`), `.github/dependabot.yml`, and `.github/ISSUE_TEMPLATE/` (bug report & feature request).

### 5.3 Open-Source Documentation
- [x] Add `LICENSE` (**MIT License**).
- [x] Add `PRIVACY.md` (documenting offline-first behavior and optional LRCLIB network lookups).
- [x] Add `CHANGELOG.md` and update `README.md` (expanded audio formats, opt-in lyrics default, MIT license badge, and build/release notes).

---

## Phase 6 — Verification & Regression Testing

- [x] **Unit & Migration Tests:** Added/updated tests covering Room migrations (`1 -> 2 -> 3`) and `TrackWithRelations`, `SafPathUtils`, `TagMetadataMapper` Turkish locale normalization & comma-in-artist preservation, `M3uCodec`, `SonoBackupCodec`, `LrclibClient`, `BitPerfectAudioTest`, `MediaItemMapperTest`, `MediaHardeningTest`, `SonoNavigationStateTest`, `ListeningStatsCalculatorTest`, `ExpressiveUiComponentsTest`, and `AppWidgetAndIntentTest`.
- [x] **Automated Build & Lint:** Ran `./gradlew testDebugUnitTest :app:lintDebug :app:lintRelease :app:assembleRelease :app:bundleRelease :core:database:compileDebugAndroidTestKotlin --stacktrace` and `apksigner verify --verbose` (all passed).
- [ ] **Manual Device Smoke Checklist:** Verify R8-shrunk release install, cold-start widget tap, Bluetooth resumption, rotation while editing tags, SAF permission revoke/re-grant, Syncthing `.m3u`/`.sono-backup.json` conflict resolution, `ACTION_VIEW` file playback, Sleep Timer, and newly supported audio formats.

---

## Future Goal — Google Play Store Readiness

> Deferred until after the initial GitHub Releases launch.

- [ ] **Play App Signing & `.aab` Track:** Enroll in Play App Signing, upload `.aab` + `mapping.txt` / native debug symbols.
- [ ] **Play Data Safety & Privacy Policy URL:** Host `PRIVACY.md` at a public URL and complete Play Console Data Safety disclosures (`INTERNET` + optional LRCLIB metadata lookup).
- [ ] **Full Android Auto Play Store Review Compliance:** Add a dedicated `ContentProvider` serving `content://` browse artwork with URI read permissions and validate with Google's Desktop Head Unit (DHU).
- [ ] **Baseline Profile:** Generate and bundle `baseline-prof.txt` with `profileinstaller` for faster cold startup.
- [ ] **Localization & Store Listing:** Add multi-language `strings.xml` translations and prepare Play Store listing assets (feature graphic, phone/tablet screenshots, content rating).
