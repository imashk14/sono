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
