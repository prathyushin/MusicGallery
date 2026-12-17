package com.prathyushin.musicgallery.playback

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.media.Spatializer
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.cos
import kotlin.math.sin

data class VirtualSoundNode(
    val id: String,
    val label: String,
    val baseAngleDeg: Float,
    val distance: Float
)

data class SpatialAudioState(
    val isSpatializerAvailable: Boolean = false,
    val isSpatializerEnabled: Boolean = false,
    val isHeadTrackerAvailable: Boolean = false,
    val headTrackingActive: Boolean = false,
    val yawDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val immersiveLevel: String = "Stereo"
)

/**
 * Integrates Android Spatializer (API 32+), live Head-Tracker availability listeners (API 33+),
 * and real-time orientation tracking to drive multi-channel spatial awareness and the 3D Soundstage.
 */
class SpatialAudioEngine(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    private val _state = MutableStateFlow(readInitialState())
    val state: StateFlow<SpatialAudioState> = _state.asStateFlow()

    private var baselineYaw: Float? = null
    private var sensorListener: SensorEventListener? = null
    private var spatializerStateListener: Any? = null
    private var headTrackerListener: Any? = null

    init {
        registerSpatializerListeners()
    }

    private fun registerSpatializerListeners() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S_V2 || audioManager == null) return
        runCatching {
            val sp = audioManager?.spatializer ?: return
            val executor = appContext.mainExecutor
            val stateCb = object : Spatializer.OnSpatializerStateChangedListener {
                override fun onSpatializerEnabledChanged(spat: Spatializer, enabled: Boolean) {
                    _state.value = _state.value.copy(isSpatializerEnabled = enabled)
                }
                override fun onSpatializerAvailableChanged(spat: Spatializer, available: Boolean) {
                    _state.value = _state.value.copy(isSpatializerAvailable = available)
                }
            }
            spatializerStateListener = stateCb
            sp.addOnSpatializerStateChangedListener(executor, stateCb)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val htCb = Spatializer.OnHeadTrackerAvailableListener { _, available ->
                    _state.value = _state.value.copy(isHeadTrackerAvailable = available)
                }
                headTrackerListener = htCb
                sp.addOnHeadTrackerAvailableListener(executor, htCb)
            }
        }
    }

    private fun readInitialState(): SpatialAudioState {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S_V2 || audioManager == null) {
            return SpatialAudioState()
        }
        return runCatching {
            val sp = audioManager?.spatializer ?: return SpatialAudioState()
            val level = when (sp.immersiveAudioLevel) {
                Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_MULTICHANNEL -> "Multi-Channel Spatial"
                Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_OTHER -> "Spatial Audio"
                else -> "Stereo"
            }
            SpatialAudioState(
                isSpatializerAvailable = sp.isAvailable,
                isSpatializerEnabled = sp.isEnabled,
                isHeadTrackerAvailable = sp.isHeadTrackerAvailable,
                immersiveLevel = level
            )
        }.getOrDefault(SpatialAudioState())
    }

    fun refreshCapabilities() {
        val current = readInitialState()
        _state.value = _state.value.copy(
            isSpatializerAvailable = current.isSpatializerAvailable,
            isSpatializerEnabled = current.isSpatializerEnabled,
            isHeadTrackerAvailable = current.isHeadTrackerAvailable,
            immersiveLevel = current.immersiveLevel
        )
    }

    fun setHeadTrackingActive(enabled: Boolean) {
        if (_state.value.headTrackingActive == enabled) return
        if (enabled) {
            startOrientationTracking()
        } else {
            stopOrientationTracking()
        }
        _state.value = _state.value.copy(headTrackingActive = enabled)
    }

    fun setManualHeadYaw(yawDeg: Float) {
        _state.value = _state.value.copy(yawDegrees = yawDeg.coerceIn(-180f, 180f))
    }

    fun recenterHead() {
        baselineYaw = null
        _state.value = _state.value.copy(yawDegrees = 0f, pitchDegrees = 0f)
    }

    private fun startOrientationTracking() {
        stopOrientationTracking()
        val sm = sensorManager ?: return
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return
        val rotationMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientation)
                val rawYaw = Math.toDegrees(orientation[0].toDouble()).toFloat()
                val rawPitch = Math.toDegrees(orientation[1].toDouble()).toFloat()
                val base = baselineYaw ?: rawYaw.also { baselineYaw = it }
                val relYaw = normalizeAngle(rawYaw - base)
                _state.value = _state.value.copy(
                    yawDegrees = relYaw,
                    pitchDegrees = rawPitch.coerceIn(-60f, 60f)
                )
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensorListener = listener
        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    fun stopOrientationTracking() {
        sensorListener?.let { sensorManager?.unregisterListener(it) }
        sensorListener = null
        baselineYaw = null
    }

    fun release() {
        stopOrientationTracking()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2 && audioManager != null) {
            runCatching {
                val sp = audioManager?.spatializer ?: return
                (spatializerStateListener as? Spatializer.OnSpatializerStateChangedListener)?.let {
                    sp.removeOnSpatializerStateChangedListener(it)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    (headTrackerListener as? Spatializer.OnHeadTrackerAvailableListener)?.let {
                        sp.removeOnHeadTrackerAvailableListener(it)
                    }
                }
            }
        }
        spatializerStateListener = null
        headTrackerListener = null
    }

    companion object {
        val DEFAULT_SOUNDSTAGE_NODES = listOf(
            VirtualSoundNode("vocals", "Vocals", 0f, 0.55f),
            VirtualSoundNode("drums", "Drums", 180f, 0.72f),
            VirtualSoundNode("bass", "Bass", -45f, 0.78f),
            VirtualSoundNode("melody", "Melody", 50f, 0.80f),
            VirtualSoundNode("atmos", "Ambience", -130f, 0.88f)
        )

        fun normalizeAngle(deg: Float): Float {
            var a = deg % 360f
            if (a > 180f) a -= 360f
            if (a < -180f) a += 360f
            return a
        }

        /** Computes rotated 2D soundstage coordinates (-1..1) given head yaw in degrees. */
        fun projectNode(node: VirtualSoundNode, headYawDeg: Float): Pair<Float, Float> {
            val rad = Math.toRadians((node.baseAngleDeg - headYawDeg).toDouble())
            val x = (sin(rad) * node.distance).toFloat()
            val y = (-cos(rad) * node.distance).toFloat()
            return x to y
        }
    }
}
