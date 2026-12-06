package com.example.motiontracking.visualization

import com.example.motiontracking.sensors.SensorData
import com.example.motiontracking.sensors.WitMotionManager

/**
 * Connects live WIT sensor readings to the skeleton controller
 * and forwards the updated sensor positions to the OpenGL view.
 */
class SensorSkeletonCoordinator(
    private val glView: SkeletonGLView,
    onError: (String, Throwable?) -> Unit = { _, _ -> }
) {
    val controller = SkeletonController { pose ->
        // GLSurfaceView queues the buffer update on its own GL thread.
        glView.updateSkeleton(pose)
    }

    val sensors = WitMotionManager(
        onQuaternion = { sample: SensorData -> controller.onSensorData(sample) },
        onError = onError
    )

    fun calibrate(): Boolean = controller.calibrate()

    fun close() = sensors.close()
}
