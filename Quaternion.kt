package com.example.motiontracking.math

import kotlin.math.sqrt

/** Quaternion stored as (w, x, y, z). */
data class Quaternion(val w: Float, val x: Float, val y: Float, val z: Float) {
    fun normalized(): Quaternion {
        val n = sqrt(w * w + x * x + y * y + z * z)
        if (n < 1.0e-8f || !n.isFinite()) return IDENTITY
        return Quaternion(w / n, x / n, y / n, z / n)
    }

    fun conjugate() = Quaternion(w, -x, -y, -z)

    operator fun times(b: Quaternion) = Quaternion(
        w * b.w - x * b.x - y * b.y - z * b.z,
        w * b.x + x * b.w + y * b.z - z * b.y,
        w * b.y - x * b.z + y * b.w + z * b.x,
        w * b.z + x * b.y - y * b.x + z * b.w
    )

    /** Rotates a vector using q * (0,v) * conjugate(q). */
    fun rotate(v: FloatArray): FloatArray {
        require(v.size == 3)
        val q = normalized()
        val r = q * Quaternion(0f, v[0], v[1], v[2]) * q.conjugate()
        return floatArrayOf(r.x, r.y, r.z)
    }

    fun inverseUnit() = normalized().conjugate()

    companion object {
        val IDENTITY = Quaternion(1f, 0f, 0f, 0f)
    }
}
