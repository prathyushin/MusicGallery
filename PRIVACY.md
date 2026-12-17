# Privacy Policy — Music Gallery

**Effective Date:** December 2026  
**Developer:** Prathyush & Pranav (`prathyushin/MusicGallery`)

Music Gallery is an **offline-first, ad-free music player**. It does not require a central user account and does not upload your music library or listening history to the developer.

## 1. Data Stored Locally on Your Device

Your library metadata, playlists, favorites, listening stats, equalizer presets, theme preferences, and optional self-hosted server settings remain on your device:
- **Self-Hosted Server Credentials**: Optional Navidrome, Subsonic, or Jellyfin passwords and tokens are encrypted at rest using Android Keystore AES-256-GCM and are transmitted only to the personal server URL you explicitly configure.
- **Local Crash Summaries**: Uncaught crash summaries are saved in app-private storage. They are not uploaded automatically.

## 2. Optional Network Features

Network requests occur when you explicitly use an online feature:
- **Open Music**: Streams and downloads audio from the selected open catalog.
- **Live Internet Radio**: Queries public radio directories and streams the station you select.
- **Synced Lyrics**: Optionally fetches time-synced lyrics.
- **Live Weather Mixes**: Optionally queries weather for your selected city.
- **Update Checks**: Checks the public Music Gallery release metadata for updates.

## 3. User-Submitted Feedback & Bug Reports

When you choose **Settings → Report a bug or send feedback → Send report**, Music Gallery sends the report to the Music Gallery support service hosted on Cloudflare Workers and Cloudflare D1.

Depending on your choices, a report may contain:
- The category and message you typed.
- App version and build number.
- Android version, Android API level, and device manufacturer/model.
- Theme and experience-mode settings.
- A locally saved crash summary, only when you enable the optional diagnostics setting.
- An email address, only if you voluntarily enter one in the optional reply-contact field.

Reports are not sent in the background. No account or Gmail/GitHub app is required. Music Gallery does not attach audio files, music-library contents, playlists, or listening history to reports. The service uses the request IP transiently for edge rate limiting; raw IP addresses are not stored in the report database. Cloudflare may process connection metadata under its own service terms.

Reports are visible only in the password-protected developer dashboard. If the developer enables private Telegram alerts, a short preview containing the report ID, category, app version, and a message excerpt may also be sent to the developer's private chat; optional contact details and crash diagnostics are not forwarded to Telegram. The developer may retain reports while investigating product issues and can delete them from the support database. Do not include passwords, private keys, or other sensitive information in a report.

## 4. Data Deletion & Control

You can choose not to submit a report, leave the optional contact field empty, and disable diagnostics. A locally stored crash summary can be cleared from the feedback screen. Submitted reports can be deleted by the developer from the private support dashboard.

You can clear app-local preferences, stats, and caches through Android System Settings. This does not delete a report that you already submitted to the support service.

## 5. Contact

For privacy questions, use the public Music Gallery repository or its published support contact details.
