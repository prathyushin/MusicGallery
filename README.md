<div align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/logo-dark.png">
    <source media="(prefers-color-scheme: light)" srcset="assets/logo-light.png">
    <img alt="Music Gallery" src="assets/logo-light.png" width="320">
  </picture>

  <h1>Music Gallery v6.1.0</h1>
  <p><strong>An offline-first Liquid Glass music player, tactile sound playground, and audiobook/podcast studio for Android — zero accounts, zero ads, zero cloud lock-in.</strong></p>

  <p>
    <a href="https://github.com/prathyushin/MusicGallery/releases/tag/v6.1.0">
      <img alt="Latest Release" src="https://img.shields.io/github/v/release/prathyushin/MusicGallery?style=for-the-badge&color=0A84FF&label=Release" />
    </a>
    <a href="https://github.com/prathyushin/MusicGallery/releases">
      <img alt="GitHub All Releases Downloads" src="https://img.shields.io/github/downloads/prathyushin/MusicGallery/total?style=for-the-badge&color=1DB954&label=Downloads" />
    </a>
    <img alt="Live Visitors" src="https://komarev.com/ghpvc/?username=prathyushin-MusicGallery&style=for-the-badge&color=3781FC&label=Listeners+%26+Views" />
    <img alt="Android" src="https://img.shields.io/badge/Android-9%20to%2017%20(API%2028–37)-3DDC84?style=for-the-badge&logo=android&logoColor=white" />
    <img alt="APK Size" src="https://img.shields.io/badge/Release%20APK-~7.8%20MB-A855F7?style=for-the-badge" />
  </p>

  <p>
    <a href="https://github.com/prathyushin/MusicGallery/releases/tag/v6.1.0"><strong>Download v6.1.0 APK</strong></a> ·
    <a href="#highlights">Highlights</a> ·
    <a href="#features">Full Feature Set</a> ·
    <a href="#architecture">Architecture</a> ·
    <a href="#build-from-source">Build from Source</a>
  </p>
</div>

---

Music Gallery v6.1.0 is built for listeners who own their audio libraries and want flagship craft without subscriptions or tracking. Everything — acoustic analysis, smart offline radio, 4-stem remixing, ear-calibrated EQ, `.m4b` audiobooks, living atmospheric physics, and LAN multi-device sync — runs 100% locally in a ~5.4 MB R8-optimized APK.

## Highlights

- **Optical Liquid Glass & Living Atmosphere:** Refractive frosted surfaces with real-time `ArtworkPalette` extraction, circadian lighting (Golden Hour caustics, Midnight Fireflies, Dawn Mist dew), gyroscope-tilted Monsoon rain droplets, Lunar Phase & Eclipse Corona astronomy, and regional festival micro-atmospheres (Onam Pookkalam, Diwali Diya Embers, Holi Pigment Bloom, NYE Bokeh, tappable Anniversary Prisms).
- **Designer's Playground & Tactile Hardware Skins:** Transparent Cassette Deck (real tape-thickness transfer), Iridescent CD/MiniDisc jewel case (gyro diffraction), Tactile Click-Wheel (DAP rotary haptics), Analog Twin-Needle VU & CRT Oscilloscope, Modular drag-and-drop Now Playing stack, Zen Gallery Mode, Glass Lab live tuning sliders, Kinetic Lyrics, 8 dynamic launcher icons, and One-Tap UI Profiles.
- **Tactile Sound Playground & Audiophile DSP:** 4-Stem Live Remix Deck + XY Liquid Glass FX Pad with 16-bit `.wav` mix export, 2D binaural draggable Spatial Ambient Orb Stage, Personalized Left/Right Ear-Calibration EQ, pure-Kotlin `.wav` Impulse Response convolution reverb, USB/BT MIDI controller mapping, and 10-band EQ with Bass Boost, Virtualizer, Skip Silence, and Music Haptics.
- **Android 17 & Cross-Device Offline Ecosystem:** Native Spatial Audio + 3D Head-Tracking soundstage, Bluetooth LE Audio Auracast Silent Disco (QR & NFC join), Android 17 AppFunctions (`musicgallery://action/...`) hands-free routines, Foldable Tabletop adaptive layouts, Zero-Cloud LAN Sync & Handoff (mDNS), Multi-Device LAN Speaker Mesh (NTP clock sync), and Compose Multiplatform Desktop Companion protocol.
- **Dual-Space Podcast & `.m4b` Audiobook Studio:** Dedicated Podcast & Audiobook space with `.m4b` auto-detection, smart chapters, 3–8 second Smart Rewind-on-Resume, timestamped quote highlights, and offline "Catch Me Up" chapter recaps.

## Features

### Playback & Library Intelligence
- **Media3 / ExoPlayer Core:** Gapless playback, configurable crossfade, volume normalization, Skip Silence, speed/pitch controls, song-count & timed sleep timers, headset auto-resume, and shake-to-skip.
- **One-Tap Large Folder Playlist Import:** Pick any folder on device storage to automatically import all audio tracks into a named playlist, plus Smart Energy-Arc Reorder and `.m3u8` export.
- **Offline Smart Radio & Adaptive Mixes:** On-device acoustic energy/RMS indexing powering *Daylist*, *Similar Tracks*, *Moods & Vibes*, *Rediscover*, *Deep Cuts*, *Energy Flow*, *Constellation*, *Weather Mix*, *Surprise Me*, and *Crate Rush* discovery.
- **Library Hygiene & Backups:** Duplicate detector, folder exclusion manager, unknown-tag cleaner, JSON library/playlist/settings backup & restore, local `.mp4`/`.webm` video canvas sidecars, and opt-in offline ListenBrainz/Last.fm scrobble queue.
- **Yearly Wrap-Up, Monthly Recaps & Listening Streaks:** Complete offline listening analytics, streaks, badges, and shareable Taste Blend cards.
- **Native Home Screen Widgets:** Compact Pill (`4×1`), Glass Card (`4×2`), and Minimal Tile (`2×2`).

## Installation

1. Open the [**Music Gallery v6.1.0 Release**](https://github.com/prathyushin/MusicGallery/releases/tag/v6.1.0) page.
2. Download **`MusicGallery-v6.1.0.apk`** (~5.4 MB, Android 9–17).
3. Install the APK on your device and grant local audio permission (`READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE`) to index your library.

## Architecture

| Layer | Stack |
|---|---|
| UI & Motion | Jetpack Compose (BOM `2026.08.00`), Material 3, Custom Canvas & Liquid Glass Shaders |
| Audio & Media | AndroidX Media3 / ExoPlayer `1.11.0`, `AudioTrack` procedural DSP, `Spatializer`, `MediaSessionService` |
| Persistence | Local SQLite (`MusicGalleryDatabase` v3), `SessionStore`, `.mgtheme` & JSON presets |
| Platform | Kotlin `2.2.20`, AGP `9.1.1`, Gradle `9.3.1`, `minSdk 28`, `compileSdk 37`, `targetSdk 37` |
| Ecosystem | Android `NsdManager` mDNS (`_musicgallery._tcp.`), NTP Speaker Mesh sync, `desktop-companion/` spec |

## Build from Source

```bash
git clone https://github.com/prathyushin/MusicGallery.git
cd MusicGallery
git checkout 6.0.0

# Run full unit test suite (14 suites, 51 tests)
gradle --no-daemon testDebugUnitTest

# Build R8-optimized release APK (~5.4 MB)
gradle --no-daemon assembleRelease
```

---

<div align="center">
  <sub>Built by <strong>Prathyush</strong> · Offline-First Android Audio</sub>
</div>
