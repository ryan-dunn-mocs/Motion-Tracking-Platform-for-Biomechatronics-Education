package com.example.step_1_render_skeleton;

import android.app.Activity;
import android.opengl.GLSurfaceView;
import android.opengl.GLES20;
import android.opengl.Matrix;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.widget.*;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

import android.os.Handler;
import android.os.Looper;

public class SkeletonActivity extends Activity {

    private static final int JOINT_COUNT = 16;

    private GLSurfaceView glView;
    private SkeletonGLView skeletonView;

    private Handler animationHandler =
            new Handler(Looper.getMainLooper());

    private boolean animationRunning = false;

    private float animationTime = 0.0f;
    private boolean manualMode = false;
    private boolean simulatedMode = false;
    private TextView imuStatus;
    private Button calibrateButton;
    private float[][] mountingCorrection;
    private static final int[] PARENT = {-1,0,1,0,3,-1,5,-1,7};
    private static final float[] REST = {0,-20,0,20,0,0,0,0,0};
    private static final float[] SIDE = {1,-1,1,1,1,-1,1,1,1};
    private int selectedSegment = 0;
    private final float[][] angles = new float[9][3];
    private final SeekBar[] sliders = new SeekBar[3];
    private final TextView[] labels = new TextView[3];
    private boolean loadingControls = false;
    private static final String[] SEGMENTS = {"Chest", "Left upper arm", "Left forearm",
            "Right upper arm", "Right forearm", "Left thigh", "Left lower leg",
            "Right thigh", "Right lower leg"};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        skeletonView = new SkeletonGLView(this);
        glView = skeletonView;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(glView, new LinearLayout.LayoutParams(0, -1, 2f));
        ScrollView scroll = new ScrollView(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(12 * getResources().getDisplayMetrics().density);
        panel.setPadding(pad, pad, pad, pad);
        scroll.addView(panel);
        root.addView(scroll, new LinearLayout.LayoutParams(0, -1, 1f));
        Spinner mode = new Spinner(this);
        ArrayAdapter<String> modes = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
                new String[]{"Auto Animation", "Manual Control", "Simulated IMU Data"});
        modes.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        mode.setAdapter(modes);
        panel.addView(mode);
        imuStatus = new TextView(this);
        calibrateButton = new Button(this);
        calibrateButton.setText("Calibrate simulated sensors");
        panel.addView(calibrateButton);
        panel.addView(imuStatus);
        calibrateButton.setVisibility(View.GONE);
        calibrateButton.setOnClickListener(v -> {
            float[][] neutral = new float[9][3];
            float[][] raw = syntheticAbsolute(neutral);
            float[][] reference = absoluteFrames(neutral);
            mountingCorrection = new float[9][];
            for (int i = 0; i < 9; i++)
                mountingCorrection[i] = multiply(transpose(raw[i]), reference[i]);
            animationTime = 0f;
        });
        imuStatus.setVisibility(View.GONE);
        final LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        panel.addView(controls);
        TextView hint = new TextView(this);
        hint.setText("Simulated local joint angles (degrees)");
        controls.addView(hint);
        Spinner selector = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, SEGMENTS);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        selector.setAdapter(adapter);
        controls.addView(selector);
        for (int i = 0; i < 3; i++) {
            final int axis = i;
            labels[i] = new TextView(this);
            controls.addView(labels[i]);
            sliders[i] = new SeekBar(this);
            sliders[i].setMax(360);
            controls.addView(sliders[i]);
            sliders[i].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    if (loadingControls) return;
                    angles[selectedSegment][axis] = progress + MIN[selectedSegment][axis];
                    labels[axis].setText(axisName(selectedSegment, axis) + ": " + (int) angles[selectedSegment][axis] + "°");
                    if (manualMode) updateSkeleton(createManualPose());
                }
                public void onStartTrackingTouch(SeekBar bar) {}
                public void onStopTrackingTouch(SeekBar bar) {}
            });
        }
        selector.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedSegment = position;
                refreshControls();
            }
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        Button reset = new Button(this);
        reset.setText("Reset all orientations");
        controls.addView(reset);
        reset.setOnClickListener(v -> {
            for (float[] a : angles) java.util.Arrays.fill(a, 0f);
            refreshControls();
            if (manualMode) updateSkeleton(createManualPose());
        });
        refreshControls();
        controls.setVisibility(View.GONE);
        mode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                manualMode = position == 1;
                simulatedMode = position == 2;
                controls.setVisibility(manualMode ? View.VISIBLE : View.GONE);
                imuStatus.setVisibility(simulatedMode ? View.VISIBLE : View.GONE);
                calibrateButton.setVisibility(simulatedMode ? View.VISIBLE : View.GONE);
                if (manualMode) updateSkeleton(createManualPose());
            }
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        setContentView(root);


    }

    public void updateSkeleton(float[][] newPositions) {
        if (skeletonView != null) {
            skeletonView.updateSkeleton(newPositions);
        }
    }

    private final Runnable animationRunnable = new Runnable() {

        @Override
        public void run() {

            if (!animationRunning) {
                return;
            }

            if (!manualMode) {
                animationTime += 0.08f;
                if (simulatedMode) {
                    if (mountingCorrection == null) {
                        updateSkeleton(createJointPose(new float[9][3]));
                        imuStatus.setText("SIMULATED — not Bluetooth data\nNeutral pose\nPress Calibrate simulated sensors to begin.");
                    } else {
                        float[][] raw = syntheticAbsolute(simulateImuReadings(animationTime));
                        float[][] readings = recoverLocalAngles(raw);
                        updateSkeleton(processImuReadings(readings));
                        imuStatus.setText("SIMULATED — not Bluetooth data\nCalibrated: 9 / 9\nMounting offsets corrected\n" +
                                formatReadings(readings));
                    }
                } else updateSkeleton(createPose(animationTime));
            }

            animationHandler.postDelayed(this, 33);
        }
    };

    // Illustrative limits for the demo, not clinical range-of-motion values.
    // X = flexion, Y = axial rotation, Z = sideways movement.
    private static final int[][] MIN = {
            {-40,-45,-30}, {-40,-80,-20}, {0,-80,0},
            {-40,-80,-20}, {0,-80,0}, {-30,-40,-20}, {0,0,0},
            {-30,-40,-20}, {0,0,0}
    };
    private static final int[][] MAX = {
            {60,45,30}, {150,80,150}, {145,80,0},
            {150,80,150}, {145,80,0}, {120,40,45}, {135,0,0},
            {120,40,45}, {135,0,0}
    };

    private String axisName(int segment, int axis) {
        if (axis == 0) return "Flexion";
        if (axis == 1) return (segment == 2 || segment == 4) ? "Forearm twist" : "Twist";
        return "Sideways movement";
    }

    private void refreshControls() {
        loadingControls = true;
        for (int i = 0; i < 3; i++) {
            int min = MIN[selectedSegment][i];
            int max = MAX[selectedSegment][i];
            int value = Math.max(min, Math.min(max, (int) angles[selectedSegment][i]));
            angles[selectedSegment][i] = value;
            sliders[i].setMax(max - min);
            sliders[i].setProgress(value - min);
            sliders[i].setEnabled(max != min);
            labels[i].setText(axisName(selectedSegment, i) + ": " + value + "°" + (max == min ? " (locked)" : ""));
        }
        loadingControls = false;
    }

    private static float[] identity() {
        float[] m = new float[16];
        Matrix.setIdentityM(m, 0);
        return m;
    }

    // Compose child rotation in its parent's coordinate frame.
    // +Z is forward; positive flexion raises arms/thighs forward.
    private float[] segmentFrame(float[] parent, int segment, float restZ, float side, float[][] poseAngles) {
        float[] local = identity();
        float x = Math.max(MIN[segment][0], Math.min(MAX[segment][0], poseAngles[segment][0]));
        float y = Math.max(MIN[segment][1], Math.min(MAX[segment][1], poseAngles[segment][1]));
        float z = Math.max(MIN[segment][2], Math.min(MAX[segment][2], poseAngles[segment][2]));
        Matrix.rotateM(local, 0, restZ + side * z, 0, 0, 1);
        boolean knee = segment == 6 || segment == 8;
        boolean elbow = segment == 2 || segment == 4;
        // Upper segment twist sets the plane of the downstream hinge.
        if (!elbow && !knee) Matrix.rotateM(local, 0, y, 0, 1, 0);
        Matrix.rotateM(local, 0, knee ? x : -x, 1, 0, 0);
        // Forearm twist is around its own long axis, so the line stays put.
        if (elbow) Matrix.rotateM(local, 0, y, 0, 1, 0);
        float[] result = new float[16];
        Matrix.multiplyMM(result, 0, parent, 0, local, 0);
        return result;
    }

    private static float[] endpointInFrame(float[] parent, float[] frame, float x, float y, float z) {
        float[] out = new float[4];
        Matrix.multiplyMV(out, 0, frame, 0, new float[]{x,y,z,0}, 0);
        return new float[]{parent[0]+out[0], parent[1]+out[1], parent[2]+out[2]};
    }

    private float[][] createManualPose() {
        return createJointPose(angles);
    }

    // Synthetic reference joint angles in degrees, used to generate absolute sensor frames.
    // These are not raw WIT Euler angles or absolute sensor orientations.
    private static float[][] simulateImuReadings(float time) {
        float wave = (float)Math.sin(time);
        float[][] r = new float[9][3];
        r[0][0] = 5f * wave;
        r[1][0] = 30f * wave;
        r[3][0] = -30f * wave;
        r[2][0] = 35f + 15f * wave;
        r[4][0] = 35f - 15f * wave;
        r[5][0] = -25f * wave;
        r[7][0] = 25f * wave;
        r[6][0] = 10f + 45f * Math.max(0f, wave);
        r[8][0] = 10f + 45f * Math.max(0f, -wave);
        float slow = (float)Math.sin(time * 0.55f);
        float sway = (float)Math.cos(time * 0.7f);
        r[0][1] = 12f * slow;
        r[0][2] = 8f * sway;
        r[1][1] = 25f * slow;
        r[3][1] = -25f * slow;
        r[1][2] = 25f + 15f * sway;
        r[3][2] = 25f - 15f * sway;
        r[2][1] = 35f * sway;
        r[4][1] = -35f * sway;
        r[5][1] = 10f * slow;
        r[7][1] = -10f * slow;
        r[5][2] = 10f + 8f * sway;
        r[7][2] = 10f - 8f * sway;
        return r;
    }

    // Entry point for calibrated local joint angles. Raw sensor conversion
    // (mounting offsets, axis conventions, parent-relative rotations) is future work.
    private float[][] processImuReadings(float[][] readings) {
        if (readings == null || readings.length != SEGMENTS.length)
            throw new IllegalArgumentException("Expected nine segments");
        float[][] bounded = new float[9][3];
        for (int i = 0; i < 9; i++) {
            if (readings[i] == null || readings[i].length != 3)
                throw new IllegalArgumentException("Expected three angles per segment");
            for (int j = 0; j < 3; j++) {
                float v = readings[i][j];
                if (Float.isNaN(v) || Float.isInfinite(v))
                    throw new IllegalArgumentException("Invalid angle");
                bounded[i][j] = Math.max(MIN[i][j], Math.min(MAX[i][j], v));
            }
        }
        return createJointPose(bounded);
    }

    private static float[] multiply(float[] a, float[] b) {
        float[] out = new float[16];
        Matrix.multiplyMM(out, 0, a, 0, b, 0);
        return out;
    }

    private static float[] transpose(float[] a) {
        float[] out = new float[16];
        Matrix.transposeM(out, 0, a, 0);
        return out;
    }

    private float[][] absoluteFrames(float[][] local) {
        float[][] frames = new float[9][];
        for (int i = 0; i < 9; i++) {
            float[] parent = PARENT[i] < 0 ? identity() : frames[PARENT[i]];
            frames[i] = segmentFrame(parent, i, REST[i], SIDE[i], local);
        }
        return frames;
    }

    // Synthetic sensor-to-segment mounting rotations; not WIT protocol data.
    private float[][] syntheticAbsolute(float[][] local) {
        float[][] frames = absoluteFrames(local);
        for (int i = 0; i < 9; i++) {
            float[] offset = identity();
            Matrix.rotateM(offset, 0, 12 + 3 * i, 0, 1, 0);
            Matrix.rotateM(offset, 0, -8 + 2 * i, 1, 0, 0);
            frames[i] = multiply(frames[i], offset);
        }
        return frames;
    }

    // Recover the same local rotation convention used by segmentFrame.
    // Android matrices are column-major. Upper segments use Rz * Ry * Rx;
    // elbows use Rx * Ry and knees use Rx only.
    private float[][] recoverLocalAngles(float[][] raw) {
        float[][] corrected = new float[9][];
        float[][] local = new float[9][3];
        for (int i = 0; i < 9; i++) {
            corrected[i] = multiply(raw[i], mountingCorrection[i]);
            float[] parent = PARENT[i] < 0 ? identity() : corrected[PARENT[i]];
            float[] relative = multiply(transpose(parent), corrected[i]);
            float[] undoRest = identity();
            Matrix.rotateM(undoRest, 0, -REST[i], 0, 0, 1);
            float[] m = multiply(undoRest, relative);
            if (i == 6 || i == 8) {
                local[i][0] = degrees(Math.atan2(m[6], m[5]));
            } else if (i == 2 || i == 4) {
                local[i][0] = -degrees(Math.atan2(-m[9], m[5]));
                local[i][1] = degrees(Math.atan2(m[8], m[0]));
            } else {
                double y = Math.asin(Math.max(-1.0, Math.min(1.0, -m[2])));
                double x, z;
                if (Math.abs(Math.cos(y)) > 1e-5) {
                    x = Math.atan2(m[6], m[10]);
                    z = Math.atan2(m[1], m[0]);
                } else {
                    // At gimbal lock, X and Z cannot be uniquely separated.
                    x = 0;
                    z = Math.atan2(-m[4], m[5]);
                }
                local[i][0] = -degrees(x);
                local[i][1] = degrees(y);
                local[i][2] = degrees(z) / SIDE[i];
            }
        }
        return local;
    }

    private static float degrees(double radians) {
        return (float)Math.toDegrees(radians);
    }

    private String formatReadings(float[][] readings) {
        StringBuilder out = new StringBuilder("\nRecovered local joint angles (degrees)\n");
        for (int i = 0; i < SEGMENTS.length; i++) {
            out.append("\n").append(SEGMENTS[i]).append("\n");
            for (int axis = 0; axis < 3; axis++) {
                if (axis > 0) out.append("  |  ");
                out.append(axis == 0 ? "F: " : axis == 1 ? "T: " : "S: ");
                if (MIN[i][axis] == MAX[i][axis]) out.append("Locked");
                else out.append(Math.round(readings[i][axis])).append("°");
            }
            out.append("\n");
        }
        out.append("\nF = Flexion, T = Twist, S = Sideways\n");
        out.append("Displayed angles are before visualization limits.");
        return out.toString();
    }

    private float[][] createJointPose(float[][] poseAngles) {
        float[][] p = new float[JOINT_COUNT][3];
        float[] base = identity();
        float[] chest = segmentFrame(base, 0, 0, 1, poseAngles);
        p[3] = new float[]{0,0,0}; // No pelvis IMU: fixed root.
        p[2] = endpointInFrame(p[3], chest, 0, 1.2f, 0);
        p[1] = endpointInFrame(p[2], chest, 0, .4f, 0);
        p[0] = endpointInFrame(p[1], chest, 0, .4f, 0);
        p[4] = endpointInFrame(p[2], chest, -.55f, 0, 0);
        p[6] = endpointInFrame(p[2], chest, .55f, 0, 0);
        p[12] = new float[]{-.28f,0,0};
        p[13] = new float[]{.28f,0,0};
        float[] leftArm = segmentFrame(chest, 1, -20, -1, poseAngles);
        float[] rightArm = segmentFrame(chest, 3, 20, 1, poseAngles);
        p[10] = endpointInFrame(p[4], leftArm, 0, -.65f, 0);
        p[11] = endpointInFrame(p[6], rightArm, 0, -.65f, 0);
        p[5] = endpointInFrame(p[10], segmentFrame(leftArm, 2, 0, 1, poseAngles), 0, -.60f, 0);
        p[7] = endpointInFrame(p[11], segmentFrame(rightArm, 4, 0, 1, poseAngles), 0, -.60f, 0);
        float[] leftThigh = segmentFrame(base, 5, 0, -1, poseAngles);
        float[] rightThigh = segmentFrame(base, 7, 0, 1, poseAngles);
        p[14] = endpointInFrame(p[12], leftThigh, 0, -.85f, 0);
        p[15] = endpointInFrame(p[13], rightThigh, 0, -.85f, 0);
        p[8] = endpointInFrame(p[14], segmentFrame(leftThigh, 6, 0, 1, poseAngles), 0, -.85f, 0);
        p[9] = endpointInFrame(p[15], segmentFrame(rightThigh, 8, 0, 1, poseAngles), 0, -.85f, 0);
        return p;
    }

    // Generate a demonstration pose using fixed-length body segments.
    // Replace these simulated angles with calibrated IMU orientations later.
    private static float[][] createPose(float time) {
        float swing = (float) Math.sin(time);
        float[][] p = new float[JOINT_COUNT][3];

        p[0] = new float[]{0f, 2.0f, 0f}; // Head
        p[1] = new float[]{0f, 1.6f, 0f}; // Neck
        p[2] = new float[]{0f, 1.2f, 0f}; // Chest
        p[3] = new float[]{0f, 0f, 0f};   // Pelvis
        p[4] = new float[]{-0.55f, 1.2f, 0f}; // Left shoulder
        p[6] = new float[]{0.55f, 1.2f, 0f};  // Right shoulder
        p[12] = new float[]{-0.28f, 0f, 0f};  // Left hip
        p[13] = new float[]{0.28f, 0f, 0f};   // Right hip

        // Arms: shoulder -> elbow -> hand.
        p[10] = endpoint(p[4], 0.65f, -20f, 35f * swing);
        p[5] = endpoint(p[10], 0.60f, -20f, 35f * swing + 35f);
        p[11] = endpoint(p[6], 0.65f, 20f, -35f * swing);
        p[7] = endpoint(p[11], 0.60f, 20f, -35f * swing + 35f);

        // Legs: hip -> knee -> foot.
        p[14] = endpoint(p[12], 0.85f, -5f, -25f * swing);
        p[8] = endpoint(p[14], 0.85f, -5f, -25f * swing - 20f);
        p[15] = endpoint(p[13], 0.85f, 5f, 25f * swing);
        p[9] = endpoint(p[15], 0.85f, 5f, 25f * swing - 20f);
        return p;
    }

    // Calculate a child joint from a parent, length and two demo angles.
    private static float[] endpoint(float[] parent, float length,
                                    float sideDegrees, float forwardDegrees) {
        double side = Math.toRadians(sideDegrees);
        double forward = Math.toRadians(forwardDegrees);
        return new float[]{
                parent[0] + length * (float) Math.sin(side),
                parent[1] - length * (float) (Math.cos(side) * Math.cos(forward)),
                parent[2] + length * (float) (Math.cos(side) * Math.sin(forward))
        };
    }

    @Override
    protected void onPause() {
        animationRunning = false;
        animationHandler.removeCallbacks(animationRunnable);
        super.onPause();
        if (glView != null) glView.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (glView != null) glView.onResume();
        animationRunning = true;
        animationHandler.removeCallbacks(animationRunnable);
        if (manualMode) updateSkeleton(createManualPose());
        animationHandler.post(animationRunnable);
    }

    private static class SkeletonGLView extends GLSurfaceView {

        private final SkeletonRenderer renderer;

        private float previousX;
        private float previousY;

        public SkeletonGLView(Activity context) {
            super(context);

            setEGLContextClientVersion(2);

            renderer = new SkeletonRenderer();

            setRenderer(renderer);

            setRenderMode(
                    GLSurfaceView.RENDERMODE_CONTINUOUSLY
            );
        }

        public void updateSkeleton(final float[][] positions) {

            if (positions == null || positions.length != JOINT_COUNT) {
                throw new IllegalArgumentException(
                        "Skeleton must contain exactly " + JOINT_COUNT + " joints."
                );
            }

            final float[][] copy = new float[JOINT_COUNT][3];

            for (int i = 0; i < JOINT_COUNT; i++) {

                if (positions[i] == null ||
                        positions[i].length != 3) {
                    throw new IllegalArgumentException(
                            "Each joint needs X, Y and Z."
                    );
                }

                for (int j = 0; j < 3; j++) {

                    float value = positions[i][j];

                    if (Float.isNaN(value) ||
                            Float.isInfinite(value)) {
                        throw new IllegalArgumentException(
                                "Coordinates must be finite."
                        );
                    }

                    copy[i][j] = value;
                }
            }

            queueEvent(new Runnable() {
                @Override
                public void run() {
                    renderer.updateSkeleton(copy);
                }
            });
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {

            float x = event.getX();
            float y = event.getY();

            switch (event.getAction()) {

                case MotionEvent.ACTION_DOWN:
                    previousX = x;
                    previousY = y;
                    return true;

                case MotionEvent.ACTION_MOVE:

                    final float dx = x - previousX;
                    final float dy = y - previousY;

                    previousX = x;
                    previousY = y;

                    queueEvent(new Runnable() {
                        @Override
                        public void run() {
                            renderer.rotate(dx, dy);
                        }
                    });

                    return true;

                case MotionEvent.ACTION_UP:
                    return true;
            }

            return true;
        }
    }

    private static class SkeletonRenderer
            implements GLSurfaceView.Renderer {

        private int program;

        private int positionHandle;
        private int colorHandle;
        private int mvpHandle;
        private int pointSizeHandle;

        private FloatBuffer jointBuffer;
        private FloatBuffer boneBuffer;
        private FloatBuffer sensorBuffer;

        // Each pair identifies the endpoints of a sensor-bearing segment.
        // Chest, left/right upper arms, forearms, thighs and lower legs.
        private final int[][] sensorSegments = {
                {2, 3},
                {4, 10}, {10, 5},
                {6, 11}, {11, 7},
                {12, 14}, {14, 8},
                {13, 15}, {15, 9}
        };

        private final float[] projectionMatrix = new float[16];
        private final float[] viewMatrix = new float[16];
        private final float[] modelMatrix = new float[16];
        private final float[] mvpMatrix = new float[16];

        private float rotationX = 0;
        private float rotationY = 0;

        private final float[][] joints = createPose(0f);

        private final int[][] bones = {
                {0, 1}, {1, 2}, {2, 3}, // Torso
                {2, 4}, {4, 10}, {10, 5}, // Left arm
                {2, 6}, {6, 11}, {11, 7}, // Right arm
                {3, 12}, {12, 14}, {14, 8}, // Left leg
                {3, 13}, {13, 15}, {15, 9} // Right leg
        };

        private final String vertexShader =
                "uniform mat4 uMVPMatrix;" +
                        "uniform float uPointSize;" +
                        "attribute vec4 aPosition;" +
                        "void main() {" +
                        "gl_Position = uMVPMatrix * aPosition;" +
                        "gl_PointSize = uPointSize;" +
                        "}";

        private final String fragmentShader =
                "precision mediump float;" +
                        "uniform vec4 uColor;" +
                        "void main() {" +
                        "gl_FragColor = uColor;" +
                        "}";

        @Override
        public void onSurfaceCreated(
                GL10 gl, EGLConfig config) {

            GLES20.glClearColor(
                    0.06f, 0.07f, 0.10f, 1.0f
            );

            GLES20.glEnable(GLES20.GL_DEPTH_TEST);

            program = createProgram(
                    vertexShader,
                    fragmentShader
            );

            positionHandle =
                    GLES20.glGetAttribLocation(
                            program, "aPosition"
                    );

            colorHandle =
                    GLES20.glGetUniformLocation(
                            program, "uColor"
                    );

            mvpHandle =
                    GLES20.glGetUniformLocation(
                            program, "uMVPMatrix"
                    );

            pointSizeHandle =
                    GLES20.glGetUniformLocation(
                            program, "uPointSize"
                    );

            createBuffers();

            Matrix.setLookAtM(
                    viewMatrix,
                    0,
                    0, 0, 5,
                    0, 0, 0,
                    0, 1, 0
            );
        }

        public void updateSkeleton(float[][] newPositions) {

            for (int i = 0; i < joints.length; i++) {
                System.arraycopy(
                        newPositions[i],
                        0,
                        joints[i],
                        0,
                        3
                );
            }

            // Buffers may not exist during startup.
            if (jointBuffer == null || boneBuffer == null || sensorBuffer == null) {
                return;
            }

            updateBuffers();
        }

        private void updateBuffers() {

            if (jointBuffer == null || boneBuffer == null || sensorBuffer == null) {
                return;
            }

            jointBuffer.position(0);

            for (int i = 0; i < joints.length; i++) {
                jointBuffer.put(joints[i]);
            }

            jointBuffer.position(0);

            boneBuffer.position(0);

            for (int[] bone : bones) {
                for (int jointID : bone) {
                    boneBuffer.put(joints[jointID]);
                }
            }

            boneBuffer.position(0);
            updateSensorBuffer();
        }

        // Recalculate marker positions from the current skeletal pose.
        private void updateSensorBuffer() {
            sensorBuffer.position(0);
            for (int[] segment : sensorSegments) {
                float[] start = joints[segment[0]];
                float[] end = joints[segment[1]];
                for (int axis = 0; axis < 3; axis++) {
                    sensorBuffer.put((start[axis] + end[axis]) * 0.5f);
                }
            }
            sensorBuffer.position(0);
        }

        private void createBuffers() {

            float[] boneVertices =
                    new float[bones.length * 2 * 3];

            int index = 0;

            for (int[] bone : bones) {
                for (int jointID : bone) {
                    for (int axis = 0; axis < 3; axis++) {
                        boneVertices[index++] =
                                joints[jointID][axis];
                    }
                }
            }

            boneBuffer = createFloatBuffer(boneVertices);

            float[] jointVertices =
                    new float[joints.length * 3];

            index = 0;

            for (float[] joint : joints) {
                for (float coordinate : joint) {
                    jointVertices[index++] = coordinate;
                }
            }

            jointBuffer = createFloatBuffer(jointVertices);
            sensorBuffer = createFloatBuffer(new float[sensorSegments.length * 3]);
            updateSensorBuffer();
        }

        private FloatBuffer createFloatBuffer(float[] values) {

            ByteBuffer bb = ByteBuffer.allocateDirect(
                    values.length * 4
            );

            bb.order(ByteOrder.nativeOrder());

            FloatBuffer buffer = bb.asFloatBuffer();

            buffer.put(values);
            buffer.position(0);

            return buffer;
        }

        @Override
        public void onSurfaceChanged(
                GL10 gl, int width, int height) {

            GLES20.glViewport(0, 0, width, height);

            if (width <= 0 || height <= 0) return;

            float ratio = (float) width / (float) height;

            Matrix.frustumM(
                    projectionMatrix,
                    0,
                    -ratio,
                    ratio,
                    -1,
                    1,
                    2,
                    20
            );
        }

        @Override
        public void onDrawFrame(GL10 gl) {

            GLES20.glClear(
                    GLES20.GL_COLOR_BUFFER_BIT |
                            GLES20.GL_DEPTH_BUFFER_BIT
            );

            if (program == 0 ||
                    jointBuffer == null ||
                    boneBuffer == null || sensorBuffer == null) {
                return;
            }

            GLES20.glUseProgram(program);

            Matrix.setIdentityM(modelMatrix, 0);

            Matrix.rotateM(
                    modelMatrix, 0,
                    rotationX, 1, 0, 0
            );

            Matrix.rotateM(
                    modelMatrix, 0,
                    rotationY, 0, 1, 0
            );

            float[] temp = new float[16];

            Matrix.multiplyMM(
                    temp, 0,
                    viewMatrix, 0,
                    modelMatrix, 0
            );

            Matrix.multiplyMM(
                    mvpMatrix, 0,
                    projectionMatrix, 0,
                    temp, 0
            );

            GLES20.glUniformMatrix4fv(
                    mvpHandle,
                    1,
                    false,
                    mvpMatrix,
                    0
            );

            GLES20.glEnableVertexAttribArray(
                    positionHandle
            );

            // Draw bones.

            GLES20.glUniform4f(
                    colorHandle,
                    0.85f, 0.85f, 0.90f, 1.0f
            );

            GLES20.glUniform1f(
                    pointSizeHandle, 1.0f
            );

            GLES20.glLineWidth(2.0f);

            GLES20.glVertexAttribPointer(
                    positionHandle,
                    3,
                    GLES20.GL_FLOAT,
                    false,
                    0,
                    boneBuffer
            );

            GLES20.glDrawArrays(
                    GLES20.GL_LINES,
                    0,
                    bones.length * 2
            );

            // Draw joints.

            GLES20.glUniform4f(
                    colorHandle,
                    0.1f, 0.7f, 1.0f, 1.0f
            );

            GLES20.glUniform1f(
                    pointSizeHandle, 18.0f
            );

            GLES20.glVertexAttribPointer(
                    positionHandle,
                    3,
                    GLES20.GL_FLOAT,
                    false,
                    0,
                    jointBuffer
            );

            GLES20.glDrawArrays(
                    GLES20.GL_POINTS,
                    0,
                    joints.length
            );

            // Draw orange sensor markers over the skeleton for visibility.
            // These are screen-facing points, not physical 3D sensor meshes.
            GLES20.glDisable(GLES20.GL_DEPTH_TEST);
            GLES20.glUniform4f(colorHandle, 1.0f, 0.60f, 0.10f, 1.0f);
            GLES20.glUniform1f(pointSizeHandle, 26.0f);
            GLES20.glVertexAttribPointer(positionHandle, 3,
                    GLES20.GL_FLOAT, false, 0, sensorBuffer);
            GLES20.glDrawArrays(GLES20.GL_POINTS, 0, sensorSegments.length);
            GLES20.glEnable(GLES20.GL_DEPTH_TEST);

            GLES20.glDisableVertexAttribArray(
                    positionHandle
            );
        }
        public void rotate(float dx, float dy) {

            rotationY += dx * 0.5f;
            rotationX += dy * 0.5f;
        }

        private int createProgram(
                String vertexSource,
                String fragmentSource) {

            int vertex = loadShader(
                    GLES20.GL_VERTEX_SHADER,
                    vertexSource
            );

            int fragment = loadShader(
                    GLES20.GL_FRAGMENT_SHADER,
                    fragmentSource
            );

            int program = GLES20.glCreateProgram();

            GLES20.glAttachShader(program, vertex);
            GLES20.glAttachShader(program, fragment);

            GLES20.glLinkProgram(program);

            int[] status = new int[1];

            GLES20.glGetProgramiv(
                    program,
                    GLES20.GL_LINK_STATUS,
                    status,
                    0
            );

            if (status[0] == 0) {

                String error =
                        GLES20.glGetProgramInfoLog(program);

                GLES20.glDeleteProgram(program);
                GLES20.glDeleteShader(vertex);
                GLES20.glDeleteShader(fragment);

                throw new RuntimeException(
                        "Program linking failed: " + error
                );
            }

            GLES20.glDeleteShader(vertex);
            GLES20.glDeleteShader(fragment);

            return program;
        }

        private int loadShader(int type, String source) {

            int shader = GLES20.glCreateShader(type);

            GLES20.glShaderSource(shader, source);

            GLES20.glCompileShader(shader);

            int[] status = new int[1];

            GLES20.glGetShaderiv(
                    shader,
                    GLES20.GL_COMPILE_STATUS,
                    status,
                    0
            );

            if (status[0] == 0) {

                String error =
                        GLES20.glGetShaderInfoLog(shader);

                GLES20.glDeleteShader(shader);

                throw new RuntimeException(
                        "Shader compilation failed: " + error
                );
            }

            return shader;
        }
    }
}
