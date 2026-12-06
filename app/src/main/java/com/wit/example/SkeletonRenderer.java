package com.wit.example;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.os.SystemClock;
import android.util.Log;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Draws one box per sensor and rotates it using the sensor's angleX/Y/Z
 * (roll/pitch/yaw). Replays the loaded CSV in real time and loops.
 * Each sensor's first sample is treated as the "rest" pose, so every bone
 * starts upright and only shows movement relative to that pose.
 */
public class SkeletonRenderer implements GLSurfaceView.Renderer {

    private static final String TAG = "SkeletonRenderer";

    private static class Sample {
        long t;
        float roll, pitch, yaw;
    }

    private static class Bone {
        final String key;          // device name before the "(" in the CSV
        final float ox, oy, oz;    // where the bone is attached
        final float length;
        final boolean hangsDown;
        final float[] color;
        List<Sample> samples;
        int idx = 0;
        final float[] r0t = new float[16];

        Bone(String key, float ox, float oy, float oz, float length,
             boolean hangsDown, float[] color) {
            this.key = key;
            this.ox = ox;
            this.oy = oy;
            this.oz = oz;
            this.length = length;
            this.hangsDown = hangsDown;
            this.color = color;
        }
    }

    private final List<Bone> bones = new ArrayList<>();
    private long tMin = 0;
    private long spanMs = 1;
    private long startMs = 0;
    private long lastElapsed = 0;

    // sensor frame (Z up) -> OpenGL frame (Y up)
    private final float[] C = new float[]{
            1f, 0f, 0f, 0f,
            0f, 0f, -1f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f};
    private final float[] Ct = new float[16];
    private final float[] restDown = new float[16];

    // scratch matrices (reused every frame)
    private final float[] ex = new float[16], ey = new float[16],
            ez = new float[16], eyx = new float[16];
    private final float[] rt = new float[16], m1 = new float[16],
            m2 = new float[16], delta = new float[16], rot = new float[16],
            model = new float[16], mvp = new float[16];
    private final float[] proj = new float[16], view = new float[16],
            vp = new float[16];

    // GL objects (created on the GL thread)
    private int program, aPos, aNormal, uMvp, uRot, uColor;
    private FloatBuffer vertexBuffer;
    private ShortBuffer indexBuffer;

    public SkeletonRenderer(List<SecondActivity.SensorData> rows) {
        Matrix.transposeM(Ct, 0, C, 0);
        Matrix.setRotateM(restDown, 0, 180f, 0f, 0f, 1f);

        // ---- EDIT HERE to add more sensors ----
        // key = device name before the "(" , e.g. WTBody(F5:51:...) -> WTBody
        bones.add(new Bone("WTBody", 0f, 0f, 0f, 1.3f, false,
                new float[]{0.20f, 0.80f, 0.75f, 1f}));
        bones.add(new Bone("WTRearRightUpper", -0.3f, 0f, 0f, 1.0f, true,
                new float[]{0.95f, 0.55f, 0.25f, 1f}));
        bones.add(new Bone("WTRearLeftUpper", 0.3f, 0f, 0f, 1.0f, true,
                new float[]{0.55f, 0.50f, 0.95f, 1f}));

        Map<String, List<Sample>> byKey = new HashMap<>();
        long min = Long.MAX_VALUE;
        long max = Long.MIN_VALUE;

        for (SecondActivity.SensorData d : rows) {
            String key = cleanKey(d.deviceName);
            Sample s = new Sample();
            s.t = d.time;
            s.roll = num(d.angleX);
            s.pitch = num(d.angleY);
            s.yaw = num(d.angleZ);

            List<Sample> list = byKey.get(key);
            if (list == null) {
                list = new ArrayList<>();
                byKey.put(key, list);
            }
            list.add(s);

            if (s.t < min) min = s.t;
            if (s.t > max) max = s.t;
        }

        Log.d(TAG, "Device names found in CSV: " + byKey.keySet());

        tMin = min;
        spanMs = Math.max(1L, max - min);

        for (Bone b : bones) {
            List<Sample> list = byKey.get(b.key);
            if (list == null || list.isEmpty()) {
                Log.w(TAG, "No data for " + b.key);
                continue;
            }
            Collections.sort(list, (p, q) -> Long.compare(p.t, q.t));
            b.samples = list;

            Sample first = list.get(0);
            float[] r0 = new float[16];
            eulerToMatrix(first.roll, first.pitch, first.yaw, r0);
            Matrix.transposeM(b.r0t, 0, r0, 0);
        }
    }

    private static String cleanKey(String name) {
        if (name == null) return "";
        String n = name.replace("\"", "").trim();
        int p = n.indexOf('(');
        return p >= 0 ? n.substring(0, p) : n;
    }

    private static float num(String s) {
        if (s == null) return 0f;
        try {
            return Float.parseFloat(s.replace("\"", "").trim());
        } catch (NumberFormatException e) {
            return 0f;
        }
    }

    // WIT convention: roll about X, pitch about Y, yaw about Z -> Rz * Ry * Rx
    private void eulerToMatrix(float roll, float pitch, float yaw, float[] out) {
        Matrix.setRotateM(ex, 0, roll, 1f, 0f, 0f);
        Matrix.setRotateM(ey, 0, pitch, 0f, 1f, 0f);
        Matrix.setRotateM(ez, 0, yaw, 0f, 0f, 1f);
        Matrix.multiplyMM(eyx, 0, ey, 0, ex, 0);
        Matrix.multiplyMM(out, 0, ez, 0, eyx, 0);
    }

    // ------------------------------------------------------------------
    // GL
    // ------------------------------------------------------------------

    private static final String VERTEX_SHADER =
            "uniform mat4 uMvp;\n"
                    + "uniform mat4 uRot;\n"
                    + "attribute vec4 aPos;\n"
                    + "attribute vec3 aNormal;\n"
                    + "varying float vLight;\n"
                    + "void main() {\n"
                    + "  vec3 n = normalize((uRot * vec4(aNormal, 0.0)).xyz);\n"
                    + "  vec3 l = normalize(vec3(0.4, 0.8, 0.6));\n"
                    + "  vLight = 0.35 + 0.65 * max(dot(n, l), 0.0);\n"
                    + "  gl_Position = uMvp * aPos;\n"
                    + "}\n";

    private static final String FRAGMENT_SHADER =
            "precision mediump float;\n"
                    + "uniform vec4 uColor;\n"
                    + "varying float vLight;\n"
                    + "void main() {\n"
                    + "  gl_FragColor = vec4(uColor.rgb * vLight, 1.0);\n"
                    + "}\n";

    private static int compile(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) {
            Log.e(TAG, "Shader error: " + GLES20.glGetShaderInfoLog(s));
        }
        return s;
    }

    private void buildGeometry() {
        float hw = 0.09f;
        // 4 corners (x,y,z each) + face normal
        float[][] faces = {
                {hw, 0, -hw, hw, 1, -hw, hw, 1, hw, hw, 0, hw, 1, 0, 0},
                {-hw, 0, hw, -hw, 1, hw, -hw, 1, -hw, -hw, 0, -hw, -1, 0, 0},
                {-hw, 1, -hw, -hw, 1, hw, hw, 1, hw, hw, 1, -hw, 0, 1, 0},
                {-hw, 0, hw, -hw, 0, -hw, hw, 0, -hw, hw, 0, hw, 0, -1, 0},
                {-hw, 0, hw, hw, 0, hw, hw, 1, hw, -hw, 1, hw, 0, 0, 1},
                {hw, 0, -hw, -hw, 0, -hw, -hw, 1, -hw, hw, 1, -hw, 0, 0, -1},
        };

        float[] verts = new float[24 * 6];
        short[] idx = new short[36];

        for (int f = 0; f < 6; f++) {
            for (int v = 0; v < 4; v++) {
                int o = (f * 4 + v) * 6;
                verts[o] = faces[f][v * 3];
                verts[o + 1] = faces[f][v * 3 + 1];
                verts[o + 2] = faces[f][v * 3 + 2];
                verts[o + 3] = faces[f][12];
                verts[o + 4] = faces[f][13];
                verts[o + 5] = faces[f][14];
            }
            short base = (short) (f * 4);
            int i = f * 6;
            idx[i] = base;
            idx[i + 1] = (short) (base + 1);
            idx[i + 2] = (short) (base + 2);
            idx[i + 3] = base;
            idx[i + 4] = (short) (base + 2);
            idx[i + 5] = (short) (base + 3);
        }

        vertexBuffer = ByteBuffer.allocateDirect(verts.length * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
        vertexBuffer.put(verts).position(0);

        indexBuffer = ByteBuffer.allocateDirect(idx.length * 2)
                .order(ByteOrder.nativeOrder()).asShortBuffer();
        indexBuffer.put(idx).position(0);
    }

    @Override
    public void onSurfaceCreated(GL10 unused, EGLConfig config) {
        GLES20.glClearColor(0.05f, 0.07f, 0.10f, 1f);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);

        program = GLES20.glCreateProgram();
        GLES20.glAttachShader(program, compile(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER));
        GLES20.glAttachShader(program, compile(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER));
        GLES20.glLinkProgram(program);

        aPos = GLES20.glGetAttribLocation(program, "aPos");
        aNormal = GLES20.glGetAttribLocation(program, "aNormal");
        uMvp = GLES20.glGetUniformLocation(program, "uMvp");
        uRot = GLES20.glGetUniformLocation(program, "uRot");
        uColor = GLES20.glGetUniformLocation(program, "uColor");

        buildGeometry();

        Matrix.setLookAtM(view, 0, 2.5f, 1.5f, 4.5f, 0f, 0.1f, 0f, 0f, 1f, 0f);
    }

    @Override
    public void onSurfaceChanged(GL10 unused, int width, int height) {
        GLES20.glViewport(0, 0, width, height);
        Matrix.perspectiveM(proj, 0, 45f, (float) width / Math.max(1, height), 0.5f, 20f);
    }

    @Override
    public void onDrawFrame(GL10 unused) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);

        // ---- playback clock ----
        long now = SystemClock.uptimeMillis();
        if (startMs == 0) startMs = now;
        long loopMs = spanMs + 1000;               // 1 s pause, then loop
        long elapsed = (now - startMs) % loopMs;
        if (elapsed < lastElapsed) {
            for (Bone b : bones) b.idx = 0;
        }
        lastElapsed = elapsed;
        long target = tMin + Math.min(elapsed, spanMs);

        Matrix.multiplyMM(vp, 0, proj, 0, view, 0);

        for (Bone b : bones) {
            if (b.samples == null) continue;

            while (b.idx + 1 < b.samples.size()
                    && b.samples.get(b.idx + 1).t <= target) {
                b.idx++;
            }
            Sample s = b.samples.get(b.idx);

            // rotation relative to the first sample, expressed in GL axes
            eulerToMatrix(s.roll, s.pitch, s.yaw, rt);
            Matrix.multiplyMM(m1, 0, rt, 0, b.r0t, 0);
            Matrix.multiplyMM(m2, 0, C, 0, m1, 0);
            Matrix.multiplyMM(delta, 0, m2, 0, Ct, 0);

            if (b.hangsDown) {
                Matrix.multiplyMM(rot, 0, delta, 0, restDown, 0);
            } else {
                System.arraycopy(delta, 0, rot, 0, 16);
            }

            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, b.ox, b.oy, b.oz);
            Matrix.multiplyMM(m1, 0, model, 0, rot, 0);
            Matrix.scaleM(m1, 0, 1f, b.length, 1f);
            Matrix.multiplyMM(mvp, 0, vp, 0, m1, 0);

            drawBox(b.color);
        }
    }

    private void drawBox(float[] color) {
        GLES20.glUseProgram(program);
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvp, 0);
        GLES20.glUniformMatrix4fv(uRot, 1, false, rot, 0);
        GLES20.glUniform4fv(uColor, 1, color, 0);

        vertexBuffer.position(0);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 24, vertexBuffer);
        GLES20.glEnableVertexAttribArray(aPos);

        vertexBuffer.position(3);
        GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, 24, vertexBuffer);
        GLES20.glEnableVertexAttribArray(aNormal);

        GLES20.glDrawElements(GLES20.GL_TRIANGLES, 36, GLES20.GL_UNSIGNED_SHORT, indexBuffer);
    }
}