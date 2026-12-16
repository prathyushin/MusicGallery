# Privacy Policy — Music Gallery

**Effective Date:** December 2026  
**Developer:** Prathyush & Pranav (`prathyushin/MusicGallery`)

Music Gallery is an **offline-first, ad-free, tracker-free** Android music player. We do not operate central user accounts, ad networks, or behavioral analytics servers.

## 1. Data Stored Locally on Your Device
All library metadata, playlists, favorites, listening stats, equalizer presets, theme preferences, and optional self-hosted server settings remain strictly on your device:
- **Self-Hosted Server Credentials**: Optional Navidrome, Subsonic, or Jellyfin passwords and tokens are encrypted at rest using **Android Keystore AES-256-GCM** and are transmitted only to the personal server URL you explicitly configure.
- **Local Crash Logs**: Uncaught crash summaries are saved locally in app-private storage so you can choose whether to review and send them via Email or GitHub Issues under **Settings → Report a bug or send feedback**. Nothing is uploaded automatically.

## 2. Optional Network Features (User-Initiated Only)
Music Gallery works completely offline. Network requests occur only when you explicitly use an optional online feature:
- **Open Music (Internet Archive & Free Music Archive)**: Streams and downloads Creative Commons / Public Domain audio from `archive.org`.
- **Live Internet Radio (Radio Browser)**: Queries public radio directories (`*.api.radio-browser.info`) and streams the station you select.
- **Synced Lyrics (LRCLIB)**: Optionally fetches time-synced `.lrc` lyrics from `lrclib.net` and caches them locally.
- **Live Weather Mixes**: Optionally queries Open-Meteo for your selected city (no GPS tracking required).
- **Update Checks**: Checks `version.json` on GitHub to notify you of new releases.

## 3. Data Deletion & Control
Because Music Gallery has no cloud account or remote database:
- You can disconnect and wipe self-hosted server credentials at any time in **Settings → Network Audio & Radio → Disconnect**.
- You can remove cached tracks individually or clear all app data via Android System Settings to permanently erase all local preferences, stats, and caches.

## 4. Contact
Questions or privacy concerns? Open an issue at `https://github.com/prathyushin/MusicGallery/issues` or email `prathyush0321@gmail.com`.
