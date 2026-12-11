package com.prathyushin.musicgallery.platform

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SystemHealthSnapshot(
    val lastExitReason: String = "Clean start",
    val lastExitTimestampMs: Long = 0L,
    val memoryTrimEvents: Int = 0,
    val lowMemoryGuardActive: Boolean = false,
    val heapUsedMb: Int = 0,
    val heapMaxMb: Int = 0
)

/**
 * Android 17 background audio & MemoryLimiter hardening monitor.
 * Inspects historical ApplicationExitInfo anomalies (LMK, ANR, crash) and triggers
 * proactive shader/cache unloading on background memory pressure.
 */
class SystemHardeningMonitor(
    context: Context,
    private val onReleaseHeavyCaches: () -> Unit
) : ComponentCallbacks2 {
    private val appContext = context.applicationContext
    private val _snapshot = MutableStateFlow(collectSnapshot(trimCount = 0, lowMem = false))
    val snapshot: StateFlow<SystemHealthSnapshot> = _snapshot.asStateFlow()

    fun register() {
        appContext.registerComponentCallbacks(this)
        refresh()
    }

    fun unregister() {
        runCatching { appContext.unregisterComponentCallbacks(this) }
    }

    fun refresh() {
        val cur = _snapshot.value
        _snapshot.value = collectSnapshot(cur.memoryTrimEvents, cur.lowMemoryGuardActive)
    }

    override fun onTrimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            onReleaseHeavyCaches()
            val cur = _snapshot.value
            _snapshot.value = collectSnapshot(
                trimCount = cur.memoryTrimEvents + 1,
                lowMem = level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
            )
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) = Unit

    @Deprecated("Deprecated in Android API 34")
    override fun onLowMemory() {
        onReleaseHeavyCaches()
        val cur = _snapshot.value
        _snapshot.value = collectSnapshot(cur.memoryTrimEvents + 1, lowMem = true)
    }

    private fun collectSnapshot(trimCount: Int, lowMem: Boolean): SystemHealthSnapshot {
        val rt = Runtime.getRuntime()
        val usedMb = ((rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)).toInt()
        val maxMb = (rt.maxMemory() / (1024 * 1024)).toInt()
        var reasonLabel = "Clean start"
        var exitTs = 0L

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val latest = am?.getHistoricalProcessExitReasons(appContext.packageName, 0, 1)?.firstOrNull()
                if (latest != null) {
                    exitTs = latest.timestamp
                    reasonLabel = when (latest.reason) {
                        ApplicationExitInfo.REASON_LOW_MEMORY -> "Low Memory (LMK)"
                        ApplicationExitInfo.REASON_ANR -> "ANR Watchdog"
                        ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE -> "Crash"
                        ApplicationExitInfo.REASON_USER_REQUESTED -> "Closed by user"
                        ApplicationExitInfo.REASON_EXIT_SELF -> "Clean exit"
                        else -> "System reclaim (${latest.reason})"
                    }
                }
            }
        }
        return SystemHealthSnapshot(
            lastExitReason = reasonLabel,
            lastExitTimestampMs = exitTs,
            memoryTrimEvents = trimCount,
            lowMemoryGuardActive = lowMem,
            heapUsedMb = usedMb,
            heapMaxMb = maxMb
        )
    }
}
