# MUSIC GALLERY — COMPREHENSIVE PRIVACY POLICY

**Effective Date:** December 24, 2026  
**Developer, Author, and Data Controller:** Prathyush (prathyushin)  
**Application Covered:** Music Gallery (Android Application, Podcast Studio, Source Code & Associated Components)  
**Official Code Repository:** <https://github.com/prathyushin/MusicGallery>

> For the complete combined legal agreement including the End User License Agreement & Terms of Service, see [LEGAL_AGREEMENT.md](LEGAL_AGREEMENT.md) and [TERMS.md](TERMS.md).

---

## 1. Core Privacy Philosophy & Offline Architecture

Music Gallery is engineered with a strict offline-first architecture prioritizing maximum user data privacy, autonomy, and information security. The Developer adheres strictly to principles of data minimization and purpose limitation. Under no circumstances does the Application collect, harvest, profile, monetise, sell, or share personal user data for commercial, advertising, behavioral tracking, or analytical purposes.

- **1.1 Complete Absence of Account & Server Infrastructure:** The Application operates entirely without user registration, account creation, remote authentication tokens, cloud profile management systems, or centralized backend servers.
- **1.2 Absolute Elimination of Telemetry & Ad Frameworks:** The Application codebase contains zero third-party software development kits (SDKs), telemetry hooks, analytics trackers, behavioral profiling engines, dynamic ad networks, or third-party crash reporting suites.
- **1.3 Strict On-Device Execution & Processing:** All audio processing, DSP signal analysis, acoustic fingerprinting, playback histories, recaps, EQ modifications, and listening analytics are computed exclusively on local physical hardware.

---

## 2. Information Access, Processing & Network Operations

### 2.1 Local Storage & System Permissions

- **Scope of Permissions:** To index local media files, the Application requests standard operating system storage permissions, specifically `READ_MEDIA_AUDIO` (Android 13+) or `READ_EXTERNAL_STORAGE` (Android 12 and legacy versions).
- **Legal & Functional Purpose:** Permissions are requested and utilized strictly to query local device file systems, parse audio metadata, render track information, extract embedded artwork, and perform user-directed audio playback operations.
- **On-Device Storage Model:** File paths, ID3/VORBIS metadata tags, playlists, custom equalizer presets, and listening preferences are stored strictly inside an encrypted local SQLite database instance. No storage contents ever leave the device.

### 2.2 Network Interactivity & Third-Party Services

The `INTERNET` permission is asserted exclusively to execute user-initiated, client-side network queries. The Application does not maintain proprietary API servers. Third-party endpoint interactions are detailed below:

- **LRCLIB API (Synchronized Lyrics):** Transmits non-identifiable, plaintext track title and artist strings to retrieve public lyric data. Retrieved lyrics are saved locally to system cache.
- **Podcast Studio (RSS Feed Aggregation):** Establishes direct HTTP requests to retrieve XML feed files and media streams specified manually and explicitly by the user.
- **Open-Meteo API (Live Weather Themes):** When dynamic atmospheric themes are enabled, coarse location metrics are transmitted to Open-Meteo without registration, user tracking, or persistent identification logging.
- **GitHub Releases Endpoint (Update Checks):** Queries public GitHub REST API endpoints to compare release version numbers and notify users of available software updates.

---

## 3. User Data Rights, Control & Portability

- **Complete Local Autonomy:** Users retain total and exclusive control over all local application state, cached resources, playlists, metadata edits, and internal app settings.
- **Data Portability & Backups:** Users may export app configuration state, playlists, and user preferences into a portable JSON structure for manual data transfer.
- **Right of Eradication & Deletion:** Clearing system application data or uninstalling the Application instantly and irrevocably purges all local databases, cached responses, and app configurations.

---

## 4. Protection of Children’s Privacy

The Application complies with the Children’s Online Privacy Protection Act (COPPA), General Data Protection Regulation (GDPR), and applicable global privacy statutes. Because no personally identifiable information (PII) is harvested, processed remotely, or transmitted to remote servers, the Application is entirely safe for use by minors without parental data tracking risk.

---

## 5. Amendments to Privacy Policy

The Data Controller reserves the unconditioned right to modify this Privacy Policy at any time to reflect software changes, statutory obligations, or technical updates. Revised agreements will be published directly to the official GitHub repository.

---

**GitHub Repository:** <https://github.com/prathyushin/MusicGallery>  
**Developer and Data Controller:** Prathyush (prathyushin)
