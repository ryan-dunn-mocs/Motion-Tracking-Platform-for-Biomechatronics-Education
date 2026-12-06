package com.example.motiontracking.sensors

data class SensorData(
    val sensorId: String,
    val q0: Float,
    val q1: Float,
    val q2: Float,
    val q3: Float,
    val timestampMs: Long = System.currentTimeMillis()
) {
    fun isValid(): Boolean =
        sensorId in SensorIds.ALL &&
        q0.isFinite() && q1.isFinite() && q2.isFinite() && q3.isFinite() &&
        (q0 * q0 + q1 * q1 + q2 * q2 + q3 * q3) > 1.0e-8f
}
