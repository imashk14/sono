# Privacy Policy

**Sono** is an offline-first, open-source Android music player designed to respect your privacy.

## 1. No Accounts, Analytics, or Telemetry
- Sono does **not** require an account, login, or registration.
- Sono does **not** collect, store, or transmit usage analytics, crash telemetry, advertising identifiers, or device fingerprints.

## 2. Folder-Scoped Storage Access (SAF)
- Sono uses Android's **Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`)** so you only grant access to the specific `Music/` folder you choose.
- Sono does **not** request broad storage permissions (`MANAGE_EXTERNAL_STORAGE` or `READ_MEDIA_AUDIO`).
- All audio scanning, metadata/tag editing, playlist syncing (`.m3u` / `.m3u8`), listening history, and optional `.sono-backup.json` backups stay strictly local to your device and your chosen `Music/` folder.

## 3. Optional Opt-In Lyrics Lookup (LRCLIB)
- By default, Sono operates **100% offline** and makes zero network requests.
- If you explicitly opt into **Auto-Fetch Lyrics** (in Onboarding or Settings), or manually trigger a lyrics lookup, Sono sends only the track's metadata (**track title, artist name, album name, and duration**) to the public [LRCLIB](https://lrclib.net/) API (`https://lrclib.net/api/get`) to retrieve synced `.lrc` lyrics.
- No personal data, file paths, or device identifiers are sent, and you can disable automatic lyrics lookup at any time in Settings.

## 4. Optional Opt-In Artist Info & Portraits (MusicBrainz, Wikipedia, Deezer)
- Automatic artist info fetching is **disabled by default** (`OFF`).
- If you explicitly opt into **Auto-Fetch Artist Info** (in Onboarding or Settings), or manually tap **Fetch artist info** / refresh on an Artist page, Sono sends only the **artist name** to public, keyless APIs:
  - [MusicBrainz](https://musicbrainz.org/) (`https://musicbrainz.org/ws/2/artist/`) for artist type, origin, active years, genres, and Wikipedia/Wikidata links.
  - [Wikipedia APIs](https://en.wikipedia.org/api/rest_v1/) (and [Wikidata](https://www.wikidata.org/) when resolving links) for a plain-text artist biography and fallback image.
  - [Deezer Public Search](https://api.deezer.com/search/artist) for an artist portrait image.
- Fetched metadata and downscaled JPEG portraits are cached locally on your device so artist pages work offline.
- No personal data, file paths, listening history, or device identifiers are sent, and you can disable automatic artist info lookup or clear cached artist metadata/images at any time in Settings.

## 5. Optional Google Cast (Local Network)
- Google Cast discovery and streaming are **inactive by default** and only activate when you explicitly tap the Cast button to connect to a device on your local Wi-Fi network.
- While a Cast session is active, Sono temporarily runs a lightweight local HTTP server inside the app to stream the requested local audio files and album artwork directly to your Cast receiver over your **local Wi-Fi network**.
- Each Cast session generates a random per-session access token to authorize local requests. The server stops immediately when you disconnect or when the playback service stops.
- Audio files, artwork, and listening history are **never** uploaded to the cloud or external servers by Sono.
- Cast device discovery and session control rely on optional Google Cast / Google Play services components on your device; Sono remains fully functional without Google Play services.
- On Android 17+, Sono requests the `ACCESS_LOCAL_NETWORK` permission only when you open Cast, never at startup.
