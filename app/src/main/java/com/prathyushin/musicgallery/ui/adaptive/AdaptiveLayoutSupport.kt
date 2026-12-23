package com.prathyushin.musicgallery.ui.adaptive

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

enum class AdaptiveWidthClass {
    COMPACT,   // < 600dp (phones)
    MEDIUM,    // 600dp..839dp (unfolded foldables / small tablets)
    EXPANDED   // >= 840dp (tablets / desktop / landscape foldables)
}

data class AdaptiveWindowState(
    val widthClass: AdaptiveWidthClass,
    val isLandscape: Boolean,
    val isDualPaneReady: Boolean,
    val isTabletopCandidate: Boolean,
    val isTelevision: Boolean = false
)

fun isAndroidTvDevice(context: Context): Boolean {
    val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    return uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
}

@Composable
fun rememberIsTelevision(): Boolean {
    val context = LocalContext.current
    return remember(context) { isAndroidTvDevice(context) }
}

@Composable
fun rememberAdaptiveWindowState(forceTabletopPreview: Boolean = false): AdaptiveWindowState {
    val cfg = LocalConfiguration.current
    val isTv = rememberIsTelevision()
    val w = cfg.screenWidthDp
    val h = cfg.screenHeightDp
    val widthClass = when {
        isTv || w >= 840 -> AdaptiveWidthClass.EXPANDED
        w >= 600 -> AdaptiveWidthClass.MEDIUM
        else -> AdaptiveWidthClass.COMPACT
    }
    val landscape = isTv || cfg.orientation == Configuration.ORIENTATION_LANDSCAPE || w > h
    val dualPane = widthClass != AdaptiveWidthClass.COMPACT
    val tabletop = !isTv && (forceTabletopPreview || (w >= 600 && h >= 520 && kotlin.math.abs(w - h) < 220))
    return AdaptiveWindowState(
        widthClass = widthClass,
        isLandscape = landscape,
        isDualPaneReady = dualPane,
        isTabletopCandidate = tabletop,
        isTelevision = isTv
    )
}
