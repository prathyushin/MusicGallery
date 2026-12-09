# MusicGallery Changelog

## 6.0.0-alpha01 (`v6.0-liquid-glass`)
- Introduced the Liquid Glass design system with specular borders, reactive album-art color extraction (`Palette`), and a crisp floating bottom navigation pill.
- Fixed the blurred navigation bar icons, frozen mini-player progress bar, and Android 10+ scoped-storage album artwork loading.
- Upgraded `PlaybackController` to expose live position updates, shuffle/repeat (`OFF` / `ALL` / `ONE`) state, queue operations (`playNext`, `addToQueue`, reorder, remove), and a Sleep Timer.
- Built a new `NowPlayingScreen` with 3D Cover-Flow, interactive waveform scrubber, Up Next queue sheet, and offline `.lrc` synchronized lyrics.
- Added local SQLite persistence (`MusicGalleryDatabase`) for Liked Songs, custom Playlists, and 7-day listening statistics.
- Added interactive Album, Artist, Folder, Favorites, and Playlist drill-down screens plus a weekly Listening Stats dashboard (minutes played, ranked Top Artists, On Repeat).

## 5.2-engine-foundation
- Connection-safe `MediaController` command queue in `PlaybackController`.

## 5.1.0
- Flow design system with floating navigation and Media3 1.11.0.

## 4.0.0-alpha01
- Dedicated `MediaSessionService` background playback architecture.

## 3.1.0-alpha01
- First usable Jetpack Compose + Media3 release line.

## 1.0
- Original installable offline MusicGallery APK.
