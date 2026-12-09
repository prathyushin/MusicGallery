# MusicGallery

**An offline-first Android music player built with Jetpack Compose, Media3, and a Liquid Glass interface.**

> **Built by Pratyush**

## Current release line

### V6.0 — Liquid Glass Offline Core

- **Version:** `6.0.0-alpha01` (versionCode `60`)
- **Branch:** `v6.0-liquid-glass`
- **Minimum Android:** Android 9 / API 28+

## Key features

- **Liquid Glass UI & Dynamic Artwork Aura:** Layered frosted surfaces with specular borders, crisp floating pill navigation, and real-time album-art color extraction (`androidx.palette`).
- **Immersive Now Playing:** 3D Cover-Flow artwork pager, interactive waveform scrubber, active shuffle and 3-state repeat (`OFF` / `ALL` / `ONE`), sleep timer, drag-free queue reordering/removal, and local `.lrc` synchronized lyrics.
- **Full Offline Library:** MediaStore scanning with Android 10+ `loadThumbnail` artwork loading, Songs, Albums, Artists, Folders, Liked Songs, and custom Playlists persisted in local SQLite.
- **Weekly Listening Stats:** Tracks minutes played, unique artists, total plays, ranked Top Artists, and On Repeat songs over the last 7 days.
- **Background Playback Engine:** Dedicated Media3 `MediaSessionService` + `ExoPlayer` with gapless playback, wake lock, noisy-audio handling, and connection-safe command queuing.

## Build from source

```bash
gradle --no-daemon assembleDebug
```

## Roadmap

1. **V6.0 (Current):** Complete offline-first architecture, Liquid Glass UI, local stats, playlists, queue management, and `.lrc` lyrics.
2. **V6.1 (Next):** Built-in 5-band Equalizer & Bass Boost, tag editor, and crossfade controls.
3. **V6.2+ (Online Phase):** Optional podcast RSS subscriptions, online lyrics lookup, and self-hosted library sync.
