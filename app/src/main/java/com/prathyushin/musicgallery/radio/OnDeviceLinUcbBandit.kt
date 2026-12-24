package com.prathyushin.musicgallery.radio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 8 interpretable candidate-retrieval strategy arms for the on-device Disjoint LinUCB bandit.
 */
enum class StrategyArm(val armId: Int, val displayLabel: String, val requiresOnline: Boolean = false) {
    COMFORT_FAVORITES(0, "Comfort favorite", false),
    NEGLECTED_DEEP_CUTS(1, "Forgotten gem from your library", false),
    ENERGY_LIFT(2, "Energy lift for this moment", false),
    HARMONIC_SONIC_MATCH(3, "Smooth sonic & key transition", false),
    LOCAL_COOCCURRENCE(4, "Frequently played with your recent songs", false),
    ONLINE_SIMILAR_RECORDINGS(5, "Matched from open discovery", true),
    ARTIST_ALBUM_NEIGHBORHOOD(6, "From an artist neighborhood you enjoy", false),
    DIURNAL_AMBIENT_VIBE(7, "Matches your usual vibe at this hour", false);

    companion object {
        val OFFLINE_ARM_IDS: Set<Int> = entries.filter { !it.requiresOnline }.map { it.armId }.toSet()
        val ALL_ARM_IDS: Set<Int> = entries.map { it.armId }.toSet()
        fun fromId(id: Int): StrategyArm = entries.firstOrNull { it.armId == id } ?: COMFORT_FAVORITES
    }
}

enum class AudioOutputRoute {
    HEADSET,
    CAR_BLUETOOTH,
    SPEAKER
}

/**
 * Assembles the unit-normalized 12-dimensional context vector `x_t` for LinUCB:
 * [bias, sin(2pi*h/24), cos(2pi*h/24), sin(2pi*d/7), cos(2pi*d/7),
 *  rainFlag, normTemp, isHeadset, isCarBluetooth, isSpeaker, sessionEnergyEma, noveltyPref]
 */
data class BanditContextInput(
    val hourOfDay: Int,           // 0..23
    val dayOfWeek: Int,           // 0..6
    val isRaining: Boolean = false,
    val normalizedTemp: Float = 0f, // [-1, +1], 0 offline
    val outputRoute: AudioOutputRoute = AudioOutputRoute.SPEAKER,
    val sessionEnergyEma: Float = 0.5f, // [0, 1]
    val noveltyPref: Float = 0f   // [-1, +1] from Radio Tuner dial
) {
    fun toUnitVector(): FloatArray {
        val hAngle = 2.0 * PI * (hourOfDay.coerceIn(0, 23) / 24.0)
        val dAngle = 2.0 * PI * (dayOfWeek.coerceIn(0, 6) / 7.0)
        val raw = floatArrayOf(
            1.0f,
            sin(hAngle).toFloat(),
            cos(hAngle).toFloat(),
            sin(dAngle).toFloat(),
            cos(dAngle).toFloat(),
            if (isRaining) 1.0f else 0.0f,
            normalizedTemp.coerceIn(-1f, 1f),
            if (outputRoute == AudioOutputRoute.HEADSET) 1.0f else 0.0f,
            if (outputRoute == AudioOutputRoute.CAR_BLUETOOTH) 1.0f else 0.0f,
            if (outputRoute == AudioOutputRoute.SPEAKER) 1.0f else 0.0f,
            sessionEnergyEma.coerceIn(0f, 1f),
            noveltyPref.coerceIn(-1f, 1f)
        )
        var sumSq = 0.0
        for (v in raw) sumSq += v * v
        val norm = sqrt(sumSq).toFloat().coerceAtLeast(1e-6f)
        for (i in raw.indices) raw[i] /= norm
        return raw
    }
}

data class BanditArmSnapshot(
    val armId: Int,
    val armName: String,
    val aInvBlob: ByteArray,
    val bVecBlob: ByteArray,
    val pullCount: Int,
    val rewardSum: Double,
    val updatedAtMs: Long
)

/**
 * On-device Disjoint LinUCB Contextual Bandit using exact Sherman-Morrison O(d^2) rank-1 updates.
 * Total persistent state for K=8 arms and d=12 context features is 4.88 KB (576 + 48 bytes per arm).
 */
class OnDeviceLinUcbBandit(
    val d: Int = 12,
    val k: Int = 8,
    val discountGamma: Float = 0.98f
) {
    private val aInv: Array<FloatArray> = Array(k) { identityMatrix(d) }
    private val bVec: Array<FloatArray> = Array(k) { FloatArray(d) }
    private val pullCounts: IntArray = IntArray(k)
    private val rewardSums: DoubleArray = DoubleArray(k)

    /**
     * Elevated exploration alpha = 1.0 on Day 1, decaying smoothly to 0.6 after 50 logged events.
     */
    fun currentAlpha(): Float {
        val totalPulls = pullCounts.sum()
        if (totalPulls >= 50) return 0.6f
        val progress = totalPulls / 50f
        return 1.0f - 0.4f * progress
    }

    fun scoreArms(
        x: FloatArray,
        alpha: Float = currentAlpha(),
        eligibleArms: Set<Int> = StrategyArm.OFFLINE_ARM_IDS
    ): List<Pair<Int, Float>> {
        require(x.size == d) { "Context vector size ${x.size} != $d" }
        return eligibleArms.filter { it in 0 until k }.map { arm ->
            val inv = aInv[arm]
            val b = bVec[arm]
            val theta = matVecMul(inv, b, d)
            val ax = matVecMul(inv, x, d)
            val mean = dot(theta, x)
            val variance = dot(x, ax).coerceAtLeast(1e-6f)
            arm to (mean + alpha * sqrt(variance))
        }.sortedByDescending { it.second }
    }

    /**
     * Exact Sherman-Morrison O(d^2) rank-1 inverse update (468 FLOPs for d=12).
     */
    fun update(arm: Int, x: FloatArray, reward: Float) {
        if (arm !in 0 until k) return
        require(x.size == d) { "Context vector size ${x.size} != $d" }
        val inv = aInv[arm]
        val b = bVec[arm]
        val gamma = discountGamma.coerceIn(0.85f, 1.0f)
        if (gamma < 1.0f) {
            // Discounted LinUCB (D-LinUCB): smoothly forgets stale preferences across mood/season shifts
            val invGamma = 1.0f / gamma
            for (idx in inv.indices) inv[idx] *= invGamma
            for (idx in b.indices) b[idx] *= gamma
        }
        val ax = matVecMul(inv, x, d)
        val denom = (1.0f + dot(x, ax)).coerceAtLeast(1e-6f)
        for (i in 0 until d) {
            val rowOffset = i * d
            val axi = ax[i]
            for (j in 0 until d) {
                inv[rowOffset + j] -= (axi * ax[j]) / denom
            }
        }
        for (i in 0 until d) {
            b[i] += reward * x[i]
        }
        pullCounts[arm] += 1
        rewardSums[arm] += reward.toDouble()
    }

    /**
     * Shannon entropy (in bits, max log2(8) = 3.0 bits) across arm selections.
     * Target >= 2.2 bits to confirm healthy exploration without filter-bubble collapse.
     */
    fun computeArmSelectionEntropy(): Double {
        val total = pullCounts.sum()
        if (total <= 0) return 0.0
        var entropy = 0.0
        for (count in pullCounts) {
            if (count > 0) {
                val p = count.toDouble() / total.toDouble()
                entropy -= p * (ln(p) / ln(2.0))
            }
        }
        return entropy
    }

    fun getPullCount(arm: Int): Int = if (arm in 0 until k) pullCounts[arm] else 0
    fun getTotalPulls(): Int = pullCounts.sum()

    fun exportSnapshots(nowMs: Long = System.currentTimeMillis()): List<BanditArmSnapshot> {
        return (0 until k).map { arm ->
            BanditArmSnapshot(
                armId = arm,
                armName = StrategyArm.fromId(arm).name,
                aInvBlob = floatsToBytes(aInv[arm]),
                bVecBlob = floatsToBytes(bVec[arm]),
                pullCount = pullCounts[arm],
                rewardSum = rewardSums[arm],
                updatedAtMs = nowMs
            )
        }
    }

    fun restoreSnapshots(snapshots: List<BanditArmSnapshot>) {
        for (snap in snapshots) {
            if (snap.armId !in 0 until k) continue
            val restoredInv = bytesToFloats(snap.aInvBlob)
            val restoredB = bytesToFloats(snap.bVecBlob)
            if (restoredInv.size == d * d) aInv[snap.armId] = restoredInv
            if (restoredB.size == d) bVec[snap.armId] = restoredB
            pullCounts[snap.armId] = snap.pullCount.coerceAtLeast(0)
            rewardSums[snap.armId] = snap.rewardSum
        }
    }

    companion object {
        fun identityMatrix(d: Int): FloatArray = FloatArray(d * d).apply {
            for (i in 0 until d) this[i * d + i] = 1f
        }

        fun matVecMul(mat: FloatArray, vec: FloatArray, d: Int): FloatArray {
            val out = FloatArray(d)
            for (i in 0 until d) {
                val rowOffset = i * d
                var sum = 0f
                for (j in 0 until d) {
                    sum += mat[rowOffset + j] * vec[j]
                }
                out[i] = sum
            }
            return out
        }

        fun dot(a: FloatArray, b: FloatArray): Float {
            var sum = 0f
            val len = minOf(a.size, b.size)
            for (i in 0 until len) sum += a[i] * b[i]
            return sum
        }

        fun floatsToBytes(values: FloatArray): ByteArray {
            val buf = ByteBuffer.allocate(values.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (v in values) buf.putFloat(v)
            return buf.array()
        }

        fun bytesToFloats(bytes: ByteArray): FloatArray {
            if (bytes.isEmpty() || bytes.size % 4 != 0) return FloatArray(0)
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            return FloatArray(bytes.size / 4) { buf.getFloat() }
        }
    }
}
