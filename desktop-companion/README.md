# Music Gallery Desktop Companion (Compose Multiplatform 1.13)

Companion specification for Windows, macOS, and Linux sharing the Kotlin core and Skia/AGSL Liquid Glass shaders.

## Zero-Cloud LAN Protocol (`_musicgallery._tcp.`)
- **Discovery**: mDNS service `_musicgallery._tcp.` on port `47620`
- **Handoff Schema**: `mg.handoff.v1` JSON packet (`device`, `title`, `artist`, `positionMs`, `isPlaying`, `sentEpochMs`)
- **Clock Sync (Speaker Mesh)**: 4-timestamp NTP offset `((t2 - t1) + (t3 - t4)) / 2`
- **AOT Cold Start**: Built with Compose Multiplatform 1.13 `AotPrebuild` target for instant desktop startup
