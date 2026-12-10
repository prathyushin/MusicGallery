<div align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/logo-dark.png">
    <source media="(prefers-color-scheme: light)" srcset="assets/logo-light.png">
    <img alt="Music Gallery" src="assets/logo-light.png" width="320">
  </picture>

  <p><strong>An offline-first Android music player and podcast studio built with Jetpack Compose and Media3.</strong></p>

  <p>
    <a href="https://github.com/prathyushin/MusicGallery/releases">
      <img alt="GitHub All Releases Downloads" src="https://img.shields.io/github/downloads/prathyushin/MusicGallery/total?style=for-the-badge&color=1DB954&label=Downloads" />
    </a>
    <a href="https://github.com/prathyushin/MusicGallery/releases/latest">
      <img alt="Latest Release" src="https://img.shields.io/github/v/release/prathyushin/MusicGallery?include_prereleases&style=for-the-badge&color=0A84FF&label=Release" />
    </a>
    <img alt="Build Status" src="https://img.shields.io/badge/Status-Building%20Now-F59E0B?style=for-the-badge" />
  </p>

  <p>
    <a href="#features">Features</a> ·
    <a href="#architecture">Architecture</a> ·
    <a href="#build-from-source">Build</a> ·
    <a href="#roadmap">Roadmap</a>
  </p>
</div>

---

> **🚧 Building Right Now — V6.0 In Progress**
>
> Music Gallery V6.0 (`v6.0-liquid-glass`) is currently in active development and being built right now. Please stay tuned—full release notes, screenshots, and the official APK will be published on the [Releases](https://github.com/prathyushin/MusicGallery/releases) page once this build is ready!

Music Gallery is designed for listeners who keep their own audio libraries and want a fast, tactile player without accounts, ads, or cloud lock-in. It combines a Liquid Glass interface with an on-device audio engine, adaptive listening algorithms, a separate editorial Podcast Studio, and a full Yearly Wrap-Up—all running locally on Android 9+.

> **Active Branch:** `v6.0-liquid-glass` · **Min SDK:** Android 9 (API 28) · **Target SDK:** API 37

## Features

### Interface & Personalization
- **Liquid Glass UI:** Translucent frosted surfaces, specular highlights, floating pill navigation, and real-time artwork color extraction (`androidx.palette`).
- **Deep Customization:** Switch between Dynamic or preset accents, card corner radii, Now Playing artwork layouts, waveform/minimal scrubbers, and toggleable Home Screen sections.
- **Seasonal & Regional Atmosphere:** Subtle ambient weather effects (winter snow, Christmas glow, summer sun, spring bloom, autumn leaves) with optional regional calendar support (including India/Kerala monsoon and festival seasons).
- **Home Screen Widgets:** Three native widgets—Compact Pill (`4×1`), Glass Card (`4×2`), and Minimal Tile (`2×2`).

### Offline Smart-Queue & Discovery
- **Start Radio from Any Song:** Ranks your local library using a pure, deterministic queue ranker that enforces artist diversity (max 1 track per artist in any 5-track window), applies time-decayed play history, and reacts to early skips (`<10s`) for the rest of the session.
- **Content-Fingerprinted Indexing:** Tracks are keyed by a partial SHA-256 content fingerprint + file size rather than file path alone, keeping playback history intact if files are moved or renamed. Non-music clips (ringtones, voice notes, call recordings, `<45s` or `>20m`) are filtered automatically.
- **Background Acoustic Analysis:** A battery-friendly `WorkManager` job decodes three short 10-second slices per track via `MediaExtractor` and `MediaCodec` (skipping silence) to compute RMS loudness and energy without decoding full files.
- **Moods, Weather & Habit Mixes:** Auto-generated offline mixes across 8 moods (*Happy, Chill, Energetic, Workout, Hip-Hop, Focus, Late Night, Melancholy*), Weather-Matched Mixes, Time-of-Day Habit Mixes, and *Rediscover Gems*.

### Recaps & Yearly Wrap-Up
- **Weekly & Monthly Recaps:** Track minutes listened, active days, unique artists, Top Artists, and On Repeat songs with a month-by-month switcher.
- **Interactive Yearly Wrap-Up:** A 7-slide animated recap featuring a 12-month bar chart, longest listening streak, `#1` song reveal, Top 5 songs/artists/albums, measured acoustic signature (`energy` and `dBFS`), and a `1080×1920` shareable PNG poster.

### Audio Engine & Library
- **Media3 Playback Service:** Dedicated `MediaSessionService` + `ExoPlayer` with gapless playback, wake lock, noisy-audio handling, persistent session restore, and custom system media notification actions (`Favorite` and `Repeat`).
- **Built-in Audio Effects:** 5-band Equalizer with presets, Bass Boost, 3D Virtualizer, and configurable Crossfade.
- **Audio Inspector & Tag Overrides:** Inspect codec, bitrate, sample rate, and file details, and save local metadata overrides (title, artist, album, year) in SQLite.
- **Synchronized Lyrics:** Automatic local `.lrc` parsing and live line highlighting in Now Playing.

### Podcast Studio
- **Separate Editorial Space:** A dedicated light-surface Podcast Studio built inside the app with its own mode switcher, independent episode progress tracking, and variable playback speeds.

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| Language | Kotlin `2.2.20`, Coroutines |
| UI | Jetpack Compose (BOM `2026.08.00`), Material 3, Coil |
| Playback | AndroidX Media3 (`ExoPlayer`, `MediaSessionService`) `1.11.0` |
| Persistence | Local SQLite (`MusicGalleryDatabase`, `SmartQueueDatabase`), SharedPreferences |
| Background Work | AndroidX WorkManager `2.10.0`, `MediaExtractor` / `MediaCodec` |
| Testing | JUnit 4 (`RadioQueueRankerTest`, `RecapEngineTest`, `VibeRecommendationEngineTest`) |

## Architecture

```text
app/src/main/java/com/prathyushin/musicgallery/
├── data/          # SQLite library DB, RecapEngine, AudioInspector, LyricsParser, SessionStore
├── library/       # RealLibraryViewModel & MediaStore scanning
├── model/         # Track, AlbumGroup, ArtistGroup, Playlist, Podcast models
├── playback/      # MusicPlaybackService, PlaybackController, AudioEffectsEngine
├── podcast/       # PodcastFeedRepository
├── radio/         # SmartQueueDatabase, TrackFingerprint, AudioSliceAnalyzer,
│                  # LibraryIndexWorker, RadioQueueRanker, VibeRecommendationEngine
├── ui/
│   ├── components/# LiquidGlass, ArtworkPalette, SeasonalAtmosphere, EqualizerSheet, TrackInfoSheet
│   └── screens/   # Home, Library, Search, Detail, NowPlaying, Stats, YearlyWrap, PodcastStudio
└── widget/        # 4x1 Pill, 4x2 Card, and 2x2 Minimal Tile AppWidgetProviders
```

## Build from Source

Requires Android Studio (or JDK 17 + Android SDK 37).

```bash
# Clone the repository
git clone https://github.com/prathyushin/MusicGallery.git
cd MusicGallery

# Build debug APK
./gradlew assembleDebug

# Run local unit tests (ranker, recap engine, mood/weather algorithms)
./gradlew testDebugUnitTest
```

## Roadmap

- **V6.0 (Current):** Offline Liquid Glass core, Podcast Studio, EQ/Crossfade, widgets, seasonal atmosphere, Monthly/Yearly Wrap-Up, and v1 Smart-Queue + Vibe Engine.
- **V6.1:** Drop-in ONNX Runtime Mobile audio embeddings into the existing `embeddings` table (`SmartQueueDatabase`) without changing the schema or ranker API.
- **V6.2+ (Connected Phase):** Live weather sync for atmospheric mixes, online podcast RSS discovery, and optional metadata/lyrics enrichment.

---

<div align="center">
  Built by <strong>Prathyush</strong>
</div>
