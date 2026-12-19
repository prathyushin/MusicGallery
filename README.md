<div align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/logo-dark.png">
    <source media="(prefers-color-scheme: light)" srcset="assets/logo-light.png">
    <img alt="Music Gallery" src="assets/logo-light.png" width="320">
  </picture>

  <h1>Music Gallery</h1>
  <p><strong>An offline-first Liquid Glass music player, legal open-catalog streaming suite, tactile sound playground, and audiobook/podcast studio for Android — zero accounts, zero ads, zero lock-in.</strong></p>

  <p>
    <a href="https://github.com/prathyushin/MusicGallery/releases">
      <img alt="Latest Release" src="https://img.shields.io/github/v/release/prathyushin/MusicGallery?style=for-the-badge&color=3781FC&label=Release" />
    </a>
    <a href="https://github.com/prathyushin/MusicGallery/releases">
      <img alt="GitHub All Releases Downloads" src="https://img.shields.io/github/downloads/prathyushin/MusicGallery/total?style=for-the-badge&color=64DBE8&label=Downloads" />
    </a>
    <img alt="Live Visitors" src="https://komarev.com/ghpvc/?username=prathyushin-MusicGallery&style=for-the-badge&color=3781FC&label=Listeners+%26+Views" />
    <img alt="Android" src="https://img.shields.io/badge/Android-9%20to%2017%20(API%2028–37)-3DDC84?style=for-the-badge&logo=android&logoColor=white" />
    <img alt="APK Size" src="https://img.shields.io/badge/Release%20APK-~8.8%20MB-04141E?style=for-the-badge" />
  </p>

  <p>
    <a href="#highlights">Highlights</a> ·
    <a href="#legal-open-streaming--world-studio">Open Streaming & World Studio</a> ·
    <a href="#features">Full Feature Set</a> ·
    <a href="#architecture">Architecture</a> ·
    <a href="#build-from-source">Build from Source</a>
  </p>

  <p>
    <a href="https://github.com/prathyushin/MusicGallery/releases">
      <img alt="Music Gallery Launch Countdown — 22 Dec 2026 10:00 AM IST" src="assets/launch-countdown.svg" width="760" />
    </a>
  </p>
  <p><em>Pre-Christmas Launch — <strong>22 December 2026 · 10:00 AM IST</strong> · Built natively in Kotlin &amp; Jetpack Compose.</em></p>
</div>

---

**Music Gallery** is crafted for listeners who own their audio libraries and want flagship design, audiophile DSP, and 100% legal open-licensed streaming without subscriptions, ads, or cloud tracking. Everything — acoustic analysis, Indic & multilingual search, 4-stem remixing, ear-calibrated EQ, `.m4b` audiobooks, living atmospheric physics, and LAN multi-device sync — runs cleanly in a lean **~8.8 MB** R8-optimized APK.

## Highlights

- **Switchable UI/UX Design Styles:** Instantly toggle in **Settings → Appearance & Player** between **Music Gallery Liquid** (full refractive Liquid Glass + living atmosphere) and **Music Gallery Studio** (calm artwork-first stage, in-place lyrics flip, live audio quality & output device pills, quiet *Listen Now* home, and a 4-tab frosted bar).
- **Full-Bleed Liquid Glass Brand & Adaptive Icons:** Deep Black Pearl (`#04141E`), Electric Cobalt (`#3781FC`), Turquoise Sea (`#64DBE8`), and Flush Orange (`#FF6D04`) palette with full-bleed Liquid Glass adaptive launcher icons, Android 12+ matching splash icon, and Android 13–17 Material You `<monochrome>` themed icon support.
- **Optical Liquid Glass & Living Atmosphere:** Real-time `ArtworkPalette` color extraction, circadian lighting (Golden Hour caustics, Midnight Fireflies, Dawn Mist dew), gyroscope-tilted Monsoon rain droplets, Lunar Phase & Eclipse Corona astronomy, and regional festival micro-atmospheres (Onam Pookkalam, Diwali Diya Embers, Holi Pigment Bloom, NYE Bokeh, Christmas warmth).
- **Designer's Playground & Tactile Hardware Skins:** Transparent Cassette Deck, Iridescent CD/MiniDisc jewel case (gyro diffraction), Tactile Click-Wheel, Analog Twin-Needle VU & CRT Oscilloscope, Modular drag-and-drop Now Playing stack, Zen Gallery Mode, Glass Lab live tuning sliders, Kinetic & Word-Synced Lyrics, and Experience Modes (**Pure Player / Audiophile / Full Studio**).
- **Tactile Sound Playground & Audiophile DSP:** 4-Stem Live Remix Deck + XY Liquid Glass FX Pad with 16-bit `.wav` export, 2D binaural draggable Spatial Ambient Orb Stage, Personalized Left/Right Ear-Calibration EQ, pure-Kotlin `.wav` Impulse Response convolution reverb, USB/BT MIDI controller mapping, and 10-band EQ with Bass Boost, Virtualizer, Skip Silence, and Music Haptics.
- **Android 17 & Cross-Device Offline Ecosystem:** Native Spatial Audio + 3D Head-Tracking, Bluetooth LE Audio Auracast Silent Disco (QR & NFC join), Android 17 AppFunctions (`musicgallery://action/...`) hands-free routines, Foldable Tabletop adaptive layouts, Zero-Cloud LAN Sync & Handoff (mDNS), and Multi-Device LAN Speaker Mesh (NTP clock sync).

## Legal Open Streaming & World Studio

Music Gallery stays 100% offline-first while offering an optional, strictly legal, ad-free open streaming suite built on Media3 `1.11.1` (`mg://` stream URI resolver, HLS support, and license-gated dual `SimpleCache` pools):

- **Open Music Hub (8 Open Catalogs):** Stream and save Creative Commons & Public Domain audio from **Openverse** (5.2M+ CC tracks, zero API key), **Internet Archive & Free Music Archive**, **Audius**, **ccMixter**, **Musopen / Wikimedia Commons**, **LibriVox** audiobooks, **Jamendo** (optional BYOK), and **Podcast Index** (optional BYOK). Every card displays clear capability pills (**Offline Ready** vs. **Stream Only**) and a one-tap **License & Attribution** sheet with local report/hide controls.
- **Geo-Spatial "Sonic Globe" (Pure Compose Canvas):** Zero-bloat vector globe with 11 global & Indian city pins (Kochi, Chennai, Mumbai, New Delhi, Tokyo, Reykjavík, London, New York, Rio de Janeiro, Nairobi, Sydney) to tune into live **Radio Browser** stations (`LIVE · ICY / HLS`) or real **Openverse** field ambience from that place.
- **Weather-Paired World Soundscapes:** Stream live CC0/CC-BY rain, hearth fire, ocean waves, forest, and **xeno-canto** wildlife field recordings matched to the current season and weather — zero bundled loop bloat.
- **ListenBrainz JSPF Weekly Mix Resolver:** Import your ListenBrainz Weekly Exploration & Weekly Jams JSPF playlists and resolve each track in priority order: **Local Offline Library** → **Open Catalogs**.
- **Smart Music Link Resolver:** Paste any public music URL to resolve canonical metadata via Songlink/Odesli and MusicBrainz (zero scraping), matching it directly to your local library or Open Music.
- **Self-Hosted & Federated Audio:** Optional **Navidrome / OpenSubsonic**, **Jellyfin**, **Funkwhale**, and **PeerTube** pod connections with AES-256-GCM encrypted credential storage.

## Features

### Playback, Search & Library Intelligence
- **Media3 / ExoPlayer `1.11.1` Core:** Gapless playback, configurable crossfade, volume normalization, Skip Silence, speed/pitch controls, song-count & timed sleep timers, headset auto-resume, live peak telemetry, and shake-to-skip.
- **Indic & Multilingual Scoped Search:** SQLite FTS5 (`unicode61` diacritic-aware + ICU Romanized transliteration) across local tracks and offline lyrics, paired with horizontal scope chips (`All · Local · Live Radio · Open Music · Audiobooks`) and language/tradition chips (`Malayalam · Hindi · Tamil · Telugu · Carnatic · Hindustani · English`).
- **Offline Smart Radio & Adaptive Mixes:** On-device acoustic energy/RMS indexing with artist diversity windows powering *Daylist*, *Similar Tracks*, *Moods & Vibes*, *Rediscover*, *Deep Cuts*, *Energy Flow*, *Constellation*, *Weather Mix*, *Surprise Me*, and *Crate Rush*.
- **Dual-Space Podcast & `.m4b` Audiobook Studio:** `.m4b` auto-detection, smart chapters, 3–8 second Smart Rewind-on-Resume, timestamped quote highlights, and offline "Catch Me Up" chapter recaps.
- **Library Hygiene, Security & Backups:** Duplicate detector, folder exclusion manager, unknown-tag cleaner, JSON backup & restore, AES-256-GCM local credential encryption, strict HTTPS & input sanitization, rate limiting, and opt-in offline ListenBrainz/Last.fm scrobble queue.
- **Personalized Notifications & Widgets:** Personalized update notifications (`Hey <Your Name>`), yearly/monthly listening recaps, shareable Taste Blend cards, and native Home Screen Widgets (`4×1` Pill, `4×2` Glass Card, `2×2` Minimal Tile).

## Architecture

| Layer | Stack |
|---|---|
| UI & Motion | Jetpack Compose (BOM `2026.08.00`), Material 3, Custom Canvas & Liquid Glass Shaders |
| Audio & Media | AndroidX Media3 / ExoPlayer `1.11.1` (+ HLS & `ResolvingDataSource`), `AudioTrack` DSP, `Spatializer`, `MediaSessionService` |
| Search & Persistence | Local SQLite (`MusicGalleryDatabase` + FTS5 `IndicSearchDatabase`), `DualAudioCacheManager`, `SessionStore`, `.mgtheme` |
| Security | Android Keystore / AES-256-GCM `SecureCredentialCipher`, `InputSanitizer`, `NetworkRateLimiter`, HTTPS-only network config |
| Platform & QA | Kotlin `2.2.20`, AGP `9.1.1`, Gradle `9.3.1`, `minSdk 28`, `compileSdk 37`, `targetSdk 37`, **91 passing unit & Robolectric tests (23 suites)** |
| Ecosystem | Android `NsdManager` mDNS (`_musicgallery._tcp.`), NTP Speaker Mesh sync, `desktop-companion/` protocol |

## Build from Source

```bash
# Clone the repository
git clone https://github.com/prathyushin/MusicGallery.git
cd MusicGallery

# Run all unit & Robolectric tests
./gradlew testDebugUnitTest

# Build R8-optimized release APK (~8.8 MB)
./gradlew lintVitalRelease assembleRelease
```

---

<div align="center">
  <sub>Built by <strong>Prathyush</strong> · Offline-First Android Audio · Music Gallery</sub>
</div>
