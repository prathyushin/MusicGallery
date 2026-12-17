# MusicGallery — Standing Context (.unslop-anything/chart.md)

## Platform & Stack
- Android native (Jetpack Compose, Material 3, AndroidX Media3 / ExoPlayer)
- Primary surfaces: Local offline audio library, tactile Now Playing stage, network audio/radio, open music catalog, typography & motion craft studios.

## Reference Screens (Zero-Finding Baseline)
- `MusicUiHomeScreen.kt`, `MusicUiNowPlayingStage.kt`, `MotionCraft.kt`
- `TypographyStudioSection.kt`, `TypographyTokens.kt`, `MusicGalleryTypography.kt`

## Accepted Exceptions (Waivers on the Record)
1. **Optical diffraction sheen (`TactileDeckRenderers.kt`)**: Intentional tactile optical-disc surface craft, not a decorative hero gradient. Must respect reduced motion (`ANIMATOR_DURATION_SCALE == 0`), expose no TalkBack semantics, sit clear of foreground text contrast regions, and stay within Macrobenchmark frame budgets.
2. **Fixed-enum `AlertDialog`s (`MainActivity.kt`)**: Native Material 3 single-choice dialogs strictly limited to small fixed enums (`<= 6` choices). Multi-step or dynamic-length selectors must use `ModalBottomSheet`.
3. **Technical codec/unit uppercase (`LocalMusicGalleryType.audioSpecLabel`)**: Uppercase permitted exclusively for genuine audio specs (`FLAC`, `PCM`, `DSD`, `EQ`, `kHz`, `dB`), never for prose section eyebrows.
