package com.prathyushin.musicgallery.ui.adaptive

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration

enum class AdaptiveWidthClass {
    COMPACT,   // < 600dp (phones)
    MEDIUM,    // 600dp..839dp (unfolded foldables / small tablets)
    EXPANDED   // >= 840dp (tablets / desktop / landscape foldables)
}

data class AdaptiveWindowState(
    val widthClass: AdaptiveWidthClass,
    val isLandscape: Boolean,
    val isDualPaneReady: Boolean,
    val isTabletopCandidate: Boolean
)

@Composable
fun rememberAdaptiveWindowState(forceTabletopPreview: Boolean = false): AdaptiveWindowState {
    val cfg = LocalConfiguration.current
    val w = cfg.screenWidthDp
    val h = cfg.screenHeightDp
    val widthClass = when {
        w >= 840 -> AdaptiveWidthClass.EXPANDED
        w >= 600 -> AdaptiveWidthClass.MEDIUM
        else -> AdaptiveWidthClass.COMPACT
    }
    val landscape = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE || w > h
    val dualPane = widthClass != AdaptiveWidthClass.COMPACT
    val tabletop = forceTabletopPreview || (w >= 600 && h >= 520 && kotlin.math.abs(w - h) < 220)
    return AdaptiveWindowState(
        widthClass = widthClass,
        isLandscape = landscape,
        isDualPaneReady = dualPane,
        isTabletopCandidate = tabletop
    )
}
