package com.example.motiontracking.visualization

import com.example.motiontracking.math.Quaternion
import com.example.motiontracking.sensors.SensorData
import com.example.motiontracking.sensors.SensorIds

/**
 * Converts the nine assigned WIT sensor orientations into nine display points.
 * Each point represents one physical sensor location/segment marker:
 * 0 BODY, 1 FLU, 2 RRU, 3 RLL, 4 FRU, 5 FLL, 6 FRL, 7 RLU, 8 RRL.
 *
 * The connecting lines are a visual guide only. 
 */
class SkeletonController(
    private val onPose: (Array<FloatArray>) -> Unit
) {
    private val current = mutableMapOf<String, Quaternion>()
    private val neutralRelative = mutableMapOf<String, Quaternion>()
    private val updatedAt = mutableMapOf<String, Long>()

    @Synchronized
    fun onSensorData(data: SensorData) {
        if (!data.isValid()) return
        current[data.sensorId] = Quaternion(data.q0, data.q1, data.q2, data.q3).normalized()
        updatedAt[data.sensorId] = data.timestampMs
        onPose(buildSensorPoints())
    }

    /** Call while the participant is holding the agreed neutral pose. */
    @Synchronized
    fun calibrate(): Boolean {
        if (!SensorIds.ALL.all { current.containsKey(it) }) return false
        val chest = current[SensorIds.BODY] ?: return false
        val chestInverse = chest.inverseUnit()
        neutralRelative.clear()
        for (id in SensorIds.ALL - SensorIds.BODY) {
            val orientation = current[id] ?: return false
            neutralRelative[id] = (chestInverse * orientation).normalized()
        }
        neutralRelative[SensorIds.BODY] = Quaternion.IDENTITY
        onPose(buildSensorPoints())
        return true
    }

    @Synchronized
    fun connectedSensorCount(): Int = current.keys.count { it in SensorIds.ALL }

    @Synchronized
    fun missingSensors(): Set<String> = SensorIds.ALL - current.keys

    @Synchronized
    fun sensorAgeMs(id: String, nowMs: Long = System.currentTimeMillis()): Long? =
        updatedAt[id]?.let { (nowMs - it).coerceAtLeast(0L) }

    private fun segmentDelta(id: String): Quaternion {
        val chest = current[SensorIds.BODY] ?: return Quaternion.IDENTITY
        val limb = current[id] ?: return Quaternion.IDENTITY
        val neutral = neutralRelative[id] ?: return Quaternion.IDENTITY
        val currentInChestFrame = chest.inverseUnit() * limb
        return (currentInChestFrame * neutral.inverseUnit()).normalized()
    }

    /** Returns exactly nine XYZ points, one for each assigned sensor. */
    private fun buildSensorPoints(): Array<FloatArray> {
        val p = Array(9) { FloatArray(3) }
        p[0] = v(0f, 0.55f, 0f) // BODY: sternum/chest sensor

        // Left arm: FLU upper arm, then RRU forearm.
        p[1] = add(p[0], segmentDelta(SensorIds.FLU).rotate(v(-0.48f, -0.20f, 0f)))
        p[2] = add(p[1], segmentDelta(SensorIds.RRU).rotate(v(-0.18f, -0.42f, 0f)))

        // Right arm: RLL upper arm, then FRU forearm.
        p[3] = add(p[0], segmentDelta(SensorIds.RLL).rotate(v(0.48f, -0.20f, 0f)))
        p[4] = add(p[3], segmentDelta(SensorIds.FRU).rotate(v(0.18f, -0.42f, 0f)))

        // Left leg: FLL thigh, then FRL shin.
        p[5] = add(p[0], add(v(-0.18f, -0.45f, 0f), segmentDelta(SensorIds.FLL).rotate(v(0f, -0.38f, 0f))))
        p[6] = add(p[5], segmentDelta(SensorIds.FRL).rotate(v(-0.02f, -0.42f, 0f)))

        // Right leg: RLU thigh, then RRL shin.
        p[7] = add(p[0], add(v(0.18f, -0.45f, 0f), segmentDelta(SensorIds.RLU).rotate(v(0f, -0.38f, 0f))))
        p[8] = add(p[7], segmentDelta(SensorIds.RRL).rotate(v(0.02f, -0.42f, 0f)))

        return p
    }

    private fun v(x: Float, y: Float, z: Float) = floatArrayOf(x, y, z)
    private fun add(a: FloatArray, b: FloatArray) =
        floatArrayOf(a[0] + b[0], a[1] + b[1], a[2] + b[2])
}
