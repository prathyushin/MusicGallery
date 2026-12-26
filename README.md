<div align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/logo-dark.png">
    <source media="(prefers-color-scheme: light)" srcset="assets/logo-light.png">
    <img alt="Music Gallery" src="assets/logo-light.png" width="320">
  </picture>

  <h1>Music Gallery</h1>
  <p><strong>A Hybrid Liquid Glass music platform for Android — equal-priority offline listening &amp; legal open-catalog streaming, audiophile DSP, and podcast/audiobook studio with zero accounts, zero ads, and zero trackers.</strong></p>

  <p>
    <a href="https://github.com/prathyushin/MusicGallery/releases">
      <img alt="Latest Release" src="https://img.shields.io/github/v/release/prathyushin/MusicGallery?style=for-the-badge&color=3781FC&label=Release" />
    </a>
    <a href="https://github.com/prathyushin/MusicGallery/releases">
      <img alt="GitHub All Releases Downloads" src="https://img.shields.io/github/downloads/prathyushin/MusicGallery/total?style=for-the-badge&color=64DBE8&label=Downloads" />
    </a>
    <img alt="Live Visitors" src="https://komarev.com/ghpvc/?username=prathyushin-MusicGallery&style=for-the-badge&color=3781FC&label=Listeners+%26+Views" />
    <img alt="Android" src="https://img.shields.io/badge/Android-9%20to%2017%20(API%2028%E2%80%9337)-3DDC84?style=for-the-badge&logo=android&logoColor=white" />
    <img alt="APK Size" src="https://img.shields.io/badge/Release%20APK-~11.4%20MB-04141E?style=for-the-badge" />
  </p>

  <p>
    <a href="#highlights">Highlights</a> ·
    <a href="#hybrid-music-platform--5-stage-streaming-pipeline">Hybrid Platform &amp; Streaming</a> ·
    <a href="#features">Full Feature Set</a> ·
    <a href="#architecture">Architecture</a> ·
    <a href="#build-from-source">Build from Source</a> ·
    <a href="#privacy--legal">Privacy &amp; Legal</a>
  </p>

</div>

---

**Music Gallery** is a **Hybrid Music Platform** that treats **Offline Listening** and **Legal Open Streaming** with equal priority — combining a fast local library, a 5-stage Media3 streaming pipeline, local CSV playlist imports from Spotify/Apple Music, audiophile DSP, and a MONO-inspired Liquid Glass interface in a lean **~11.4 MB** R8-optimized APK with zero accounts, zero ads, and zero third-party telemetry.

## Highlights

- **Unified Hybrid Music Platform:** One unified library combining **Local**, **Downloaded**, and **Streamed** tracks with origin badges and instant filters, local-first playback with seamless stream fallback, a dedicated **Offline Download Manager** queue, and Wi-Fi-aware prefetching.
- **MONO-Style Immersive Now Playing & Minimal Opening Reveal:** Full-bleed high-resolution artwork with a soft lower-third gradient scrim, bold lower-third title & artist, circular Liquid Glass action row, minimal metadata footer, and an Apple-inspired pure-white opening reveal animating the original black tree emblem and handwritten *Music Gallery* wordmark.
- **Local Spotify & Apple Music CSV Playlist Import:** Import Exportify or TuneMyMusic CSV exports completely locally with zero accounts or API keys — matched first against the on-device FTS5 index, then against open CC catalogs (Audius, Openverse, Internet Archive), saving still-unmatched tracks to a local **Wanted Tracks** list and seeding cold-start recommendations with a gentle `0.25` prior.
- **5-Stage Streaming Pipeline (`StreamingPipelineEngine`):** Explicit `IDLE → SELECT → RESOLVE → BUFFER → PLAY → FEEDBACK` state machine with an ID-only playback queue, strict source priority (`local > cached > Subsonic > CC catalogs > radio`), rolling 20-attempt source health & buffering latency tracking, 1s retry + automatic failover + 24h unavailable skip + 5-min unhealthy cooldown, and skip-triggered queue tail re-ranking.
- **Artwork & Cover Studio:** Multi-API accurate album artwork fetching, custom playlist cover designer, multi-track `OpenAlbumAssembler`, and `OriginalTrackVerifier` version clustering.
- **Switchable UI/UX & Living Atmosphere:** Switch between **Music Gallery Liquid** and **Music Gallery Studio**, reorder Home sections via drag-or-tap, and enjoy festival-first seasonal atmospheres (Onam Pookkalam, Diwali Diya Embers, Holi Pigment Bloom, Christmas warmth, NYE Bokeh, Winter snow, gyroscope Monsoon rain, and Circadian lighting).
- **Tactile Sound Playground & Audiophile DSP:** 4-Stem Live Remix Deck + XY Liquid Glass FX Pad (`.wav` export), 2D binaural Spatial Ambient Orb Stage, Personalized Left/Right Ear-Calibration EQ, `.wav` Impulse Response convolution reverb, USB/BT MIDI mapping, 10-band EQ, Skip Silence, and Music Haptics.
- **Android 17 & Cross-Device Offline Ecosystem:** Native Spatial Audio + 3D Head-Tracking, Bluetooth LE Audio Auracast Silent Disco (QR & NFC), Android 17 AppFunctions (`musicgallery://action/...`), Foldable Tabletop layouts, Zero-Cloud LAN Sync & Handoff (mDNS), and Multi-Device LAN Speaker Mesh (NTP clock sync).

## Hybrid Music Platform & 5-Stage Streaming Pipeline

Built on **AndroidX Media3 `1.11.1`** (`mg-stream://` late `ResolvingDataSource`, HLS support, and dual `SimpleCache` pools with configurable size caps and LRU eviction that protects finished and liked tracks):

- **Open Music Hub (Multi-Source Legal Catalogs):** Stream and download Creative Commons & Public Domain music from **Openverse**, **Internet Archive & Free Music Archive**, **Audius**, **ccMixter**, **Musopen / Wikimedia Commons**, **LibriVox** audiobooks, **Jamendo** (optional BYOK), and **Podcast Index** (optional BYOK), with clear **Offline Ready** / **Stream Only** badges and one-tap **License & Attribution** sheets.
- **Network-Adaptive Prefetch & Quality:** On Wi-Fi, resolves `N+1`/`N+2` ahead of time, prebuffers the first 15s of `N+1` once `N ≥ 50%` for gapless switching, and streams up to 320 kbps. On mobile data, caps bitrate at 128 kbps and resolves only `N+1`. Offline mode automatically filters the pool to local and cached tracks.
- **Geo-Spatial "Sonic Globe" (Pure Compose Canvas):** Zero-bloat vector globe with 11 global & Indian city pins to tune into live **Radio Browser** stations (`LIVE · ICY / HLS`) or real **Openverse** field ambience.
- **Weather-Paired World Soundscapes:** Live CC0/CC-BY rain, hearth fire, ocean waves, forest, and **xeno-canto** wildlife recordings paired with the active season and weather.
- **ListenBrainz JSPF & Smart Link Resolver:** Import ListenBrainz Weekly Exploration / Weekly Jams JSPF playlists or paste public music URLs (resolved via Songlink/Odesli & MusicBrainz, zero scraping) to match directly against your local library or Open Music.
- **Self-Hosted & Federated Audio:** Optional **Navidrome / OpenSubsonic**, **Jellyfin**, **Funkwhale**, and **PeerTube** connections with AES-256-GCM encrypted credential storage.

## Features

### Playback, Search & On-Device Intelligence
- **Media3 / ExoPlayer `1.11.1` Core:** Gapless playback, configurable crossfade, volume normalization, Skip Silence, speed/pitch controls, song-count & timed sleep timers, headset auto-resume, live peak telemetry, and shake-to-skip.
- **Indic & Multilingual FTS5 Search:** SQLite FTS5 (`unicode61` diacritic-aware + ICU Romanized transliteration) across local tracks and offline lyrics, paired with scope chips (`All · Local · Live Radio · Open Music · Audiobooks`) and language/tradition chips (`Malayalam · Hindi · Tamil · Telugu · Carnatic · Hindustani · English`).
- **On-Device Contextual Bandit & Adaptive Mixes:** Disjoint LinUCB bandit (`OnDeviceLinUcbBandit`) + acoustic energy/RMS indexing with configurable **Online Mix** controls powering *Daylist*, *Similar Tracks*, *Moods & Vibes*, *Rediscover*, *Deep Cuts*, *Energy Flow*, *Constellation*, *Weather Mix*, *Trending Online*, *Surprise Me*, and *Crate Rush* — validated with an internal **Synthetic Listener Laboratory** (12+ personas, 60-day chronological holdout, A/B diffing).
- **Dual-Space Podcast & `.m4b` Audiobook Studio:** `.m4b` auto-detection, smart chapters, 3–8s Smart Rewind-on-Resume, timestamped quote highlights, and offline chapter recaps.
- **Library Hygiene, Security & Backups:** Duplicate detector, folder exclusion manager, unknown-tag cleaner, JSON backup & restore, Android Keystore / AES-256-GCM credential encryption, strict HTTPS & `InputSanitizer`, rate limiting, and opt-in offline ListenBrainz/Last.fm scrobble queue.
- **Widgets & Recaps:** Monthly & yearly listening recaps, shareable Taste Blend cards, and native Home Screen Widgets (`4×1` Capsule, `4×2` Hero, `2×2` Vinyl, `4×2` Cassette, `4×2` Synced Lyrics, `2×2` Ambient, `4×4` Studio Dashboard).

## Architecture

| Layer | Stack |
|---|---|
| UI & Motion | Jetpack Compose (BOM `2026.08.00`), Material 3, Custom Canvas & Liquid Glass Shaders |
| Audio & Streaming | AndroidX Media3 / ExoPlayer `1.11.1` (+ HLS & `ResolvingDataSource`), `StreamingPipelineEngine`, `AudioTrack` DSP, `Spatializer`, `MediaSessionService` |
| Search & Persistence | Local SQLite (`MusicGalleryDatabase`, `SmartQueueDatabase`, FTS5 `IndicSearchDatabase`), `DualAudioCacheManager`, `OfflineDownloadManager`, `SessionStore` |
| Security | Android Keystore / AES-256-GCM `SecureCredentialCipher`, `InputSanitizer`, `NetworkRateLimiter`, HTTPS-only network config |
| Platform & QA | Kotlin `2.2.20`, AGP `9.1.1`, Gradle `9.3.1`, `minSdk 28`, `compileSdk 37`, `targetSdk 37`, **306 passing unit & Robolectric tests (70 suites)** |
| Ecosystem | Android `NsdManager` mDNS (`_musicgallery._tcp.`), NTP Speaker Mesh sync, `desktop-companion/` protocol |

## Build from Source

```bash
# Clone the repository
git clone https://github.com/prathyushin/MusicGallery.git
cd MusicGallery

# Run all unit & Robolectric tests
./gradlew testDebugUnitTest

# Build R8-optimized release APK (~11.4 MB)
./gradlew lintVitalRelease assembleRelease
```

## Privacy & Legal

Music Gallery is 100% offline-first with zero user accounts, zero ads, and zero third-party telemetry SDKs. The complete legal agreement is also bundled offline inside the app under **Settings → Privacy Policy & Terms**.

- [Comprehensive Legal Agreement (Privacy Policy, EULA & Terms of Service)](LEGAL_AGREEMENT.md)
- [Privacy Policy](PRIVACY.md)
- [Terms of Service](TERMS.md)
- [Security Policy](SECURITY.md)

---

<div align="center">
  <sub>Built by <strong>Prathyush</strong> · Hybrid Offline-First Android Audio · Music Gallery</sub>
</div>
