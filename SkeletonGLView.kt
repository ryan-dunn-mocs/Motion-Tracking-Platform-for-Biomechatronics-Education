package com.example.motiontracking.visualization

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.view.MotionEvent
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/** OpenGL ES 2.0 view for nine sensor markers. */
class SkeletonGLView(context: Context) : GLSurfaceView(context) {
    private val skeletonRenderer = SkeletonRenderer()
    private var previousX = 0f
    private var previousY = 0f

    init {
        setEGLContextClientVersion(2)
        setRenderer(skeletonRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    /** Positions must contain nine XYZ points in SensorIds display order. */
    fun updateSkeleton(positions: Array<FloatArray>) {
        require(positions.size == 9) { "Visualization requires exactly 9 sensor points" }
        val safeCopy = Array(9) { i ->
            require(positions[i].size == 3) { "Sensor point $i must contain X, Y, Z" }
            require(positions[i].all { it.isFinite() }) { "Sensor point coordinates must be finite" }
            positions[i].copyOf()
        }
        queueEvent { skeletonRenderer.updateSkeleton(safeCopy) }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                previousX = event.x
                previousY = event.y
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - previousX
                val dy = event.y - previousY
                previousX = event.x
                previousY = event.y
                queueEvent { skeletonRenderer.rotate(dx, dy) }
                return true
            }
        }
        return true
    }
}

private class SkeletonRenderer : GLSurfaceView.Renderer {
    companion object {
        // Each line joins sensor markers along one of the four limbs.
        // Point 0 is BODY
        private val CONNECTIONS = intArrayOf(
            0, 1, 1, 2, // left upper arm -> forearm
            0, 3, 3, 4, // right upper arm -> forearm
            0, 5, 5, 6, // left thigh -> shin
            0, 7, 7, 8  // right thigh -> shin
        )

        private const val VERTEX_SHADER = """
            attribute vec4 aPosition;
            uniform mat4 uMvp;
            uniform float uPointSize;
            void main() {
                gl_Position = uMvp * aPosition;
                gl_PointSize = uPointSize;
            }
        """
        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec4 uColor;
            void main() { gl_FragColor = uColor; }
        """
    }

    private var program = 0
    private var positionHandle = 0
    private var mvpHandle = 0
    private var colorHandle = 0
    private var pointSizeHandle = 0
    private var pointBuffer: FloatBuffer = floatBuffer(FloatArray(9 * 3))
    private var connectionBuffer: FloatBuffer = floatBuffer(FloatArray(CONNECTIONS.size * 3))
    private var points = defaultPoints()
    private val projection = FloatArray(16)
    private val view = FloatArray(16)
    private val model = FloatArray(16)
    private val vp = FloatArray(16)
    private val mvp = FloatArray(16)
    private var rotationX = -8f
    private var rotationY = -15f

    fun updateSkeleton(newPoints: Array<FloatArray>) {
        points = Array(9) { newPoints[it].copyOf() }
        rebuildBuffers()
    }

    fun rotate(dx: Float, dy: Float) {
        rotationY += dx * 0.5f
        rotationX = (rotationX + dy * 0.5f).coerceIn(-85f, 85f)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.96f, 0.97f, 0.99f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        program = createProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
        mvpHandle = GLES20.glGetUniformLocation(program, "uMvp")
        colorHandle = GLES20.glGetUniformLocation(program, "uColor")
        pointSizeHandle = GLES20.glGetUniformLocation(program, "uPointSize")
        rebuildBuffers()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val ratio = width.toFloat() / height.coerceAtLeast(1)
        Matrix.frustumM(projection, 0, -ratio, ratio, -1f, 1f, 2f, 20f)
        Matrix.setLookAtM(view, 0, 0f, 0.2f, 5.5f, 0f, 0.2f, 0f, 0f, 1f, 0f)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(program)
        Matrix.setIdentityM(model, 0)
        Matrix.rotateM(model, 0, rotationX, 1f, 0f, 0f)
        Matrix.rotateM(model, 0, rotationY, 0f, 1f, 0f)
        Matrix.multiplyMM(vp, 0, projection, 0, view, 0)
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0)
        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvp, 0)
        GLES20.glEnableVertexAttribArray(positionHandle)

        // Limb connection lines.
        GLES20.glUniform4f(colorHandle, 0.20f, 0.25f, 0.32f, 1f)
        GLES20.glUniform1f(pointSizeHandle, 1f)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 0, connectionBuffer)
        GLES20.glLineWidth(4f)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, CONNECTIONS.size)

        // Exactly nine sensor markers.
        GLES20.glUniform4f(colorHandle, 0.05f, 0.35f, 0.80f, 1f)
        GLES20.glUniform1f(pointSizeHandle, 18f)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 0, pointBuffer)
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, 9)

        GLES20.glDisableVertexAttribArray(positionHandle)
    }

    private fun rebuildBuffers() {
        val pointValues = FloatArray(9 * 3)
        for (i in 0 until 9) for (axis in 0..2) pointValues[i * 3 + axis] = points[i][axis]
        pointBuffer = floatBuffer(pointValues)

        val connectionValues = FloatArray(CONNECTIONS.size * 3)
        for (i in CONNECTIONS.indices) {
            val point = points[CONNECTIONS[i]]
            connectionValues[i * 3] = point[0]
            connectionValues[i * 3 + 1] = point[1]
            connectionValues[i * 3 + 2] = point[2]
        }
        connectionBuffer = floatBuffer(connectionValues)
    }

    private fun createProgram(vertexSource: String, fragmentSource: String): Int {
        val vertex = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fragment = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, vertex)
        GLES20.glAttachShader(p, fragment)
        GLES20.glLinkProgram(p)
        val status = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(p)
            GLES20.glDeleteProgram(p)
            error("OpenGL program link failed: $log")
        }
        GLES20.glDeleteShader(vertex)
        GLES20.glDeleteShader(fragment)
        return p
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            error("OpenGL shader compile failed: $log")
        }
        return shader
    }

    private fun floatBuffer(values: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(values.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(values)
                position(0)
            }

    private fun defaultPoints(): Array<FloatArray> = arrayOf(
        floatArrayOf(0f, 0.55f, 0f),
        floatArrayOf(-0.48f, 0.35f, 0f),
        floatArrayOf(-0.66f, -0.07f, 0f),
        floatArrayOf(0.48f, 0.35f, 0f),
        floatArrayOf(0.66f, -0.07f, 0f),
        floatArrayOf(-0.18f, -0.28f, 0f),
        floatArrayOf(-0.20f, -0.70f, 0f),
        floatArrayOf(0.18f, -0.28f, 0f),
        floatArrayOf(0.20f, -0.70f, 0f)
    )
}
