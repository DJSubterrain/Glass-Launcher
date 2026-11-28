package com.glasslauncher;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

/**
 * How far the phone is tilted sideways (x) and forwards or back (y), each from -1 to 1. The angle the phone is held at
 * counts as straight, and that neutral angle slowly follows how it is held.
 */
final class TiltSource implements SensorEventListener {
    float x;
    float y;
    float sign = 1f;                 // -1 reverses both directions

    private final Context context;
    private final Runnable changed;
    private SensorManager sensors;
    private boolean listening;
    private boolean haveAngles;
    private float rollS;
    private float pitchS;
    private float rollB;
    private float pitchB;
    private boolean haveYaw;
    private float yawS;                  // the way the screen faces, in degrees (smoothed), and the slowly following neutral
    private float yawB;
    private float turn;                  // how far the phone is turned from neutral, in degrees
    private float tilted;                // how far it is rolled sideways from neutral, in degrees
    private final float[] rot = new float[9];

    private static float wrap(float a) {
        return a - 360f * Math.round(a / 360f);
    }

    TiltSource(Context c, Runnable onChange) {
        context = c;
        changed = onChange;
    }

    boolean isListening() {
        return listening;
    }

    void start() {
        if (listening) {
            return;
        }
        try {
            if (sensors == null) {
                sensors = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
            }
            Sensor acc = sensors == null ? null : sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (acc != null) {
                haveAngles = false;
                haveYaw = false;
                sensors.registerListener(this, acc, SensorManager.SENSOR_DELAY_GAME);
                listening = true;
                // turning the phone about its upright axis cannot be felt through gravity: the gyroscope-based sensor can
                Sensor rot = sensors.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
                if (rot != null) {
                    sensors.registerListener(this, rot, SensorManager.SENSOR_DELAY_GAME);
                }
            }
        } catch (RuntimeException e) {
            listening = false;
        }
    }

    void stop() {
        if (sensors != null) {
            try {
                sensors.unregisterListener(this);
            } catch (RuntimeException ignored) {
                // nothing was registered
            }
        }
        boolean was = listening;
        listening = false;
        x = 0f;
        y = 0f;
        if (was) {
            changed.run();
        }
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        if (e.sensor.getType() == Sensor.TYPE_GAME_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rot, e.values);
            // where the screen faces on the compass-less horizontal plane; undefined when the phone lies flat, so then it is left alone
            float east = rot[2];
            float north = rot[5];
            if (Math.hypot(east, north) > 0.35) {
                float yaw = (float) Math.toDegrees(Math.atan2(east, north));
                if (!haveYaw) {
                    yawS = yaw;
                    yawB = yaw;
                    haveYaw = true;
                }
                yawS += 0.2f * wrap(yaw - yawS);
                yawB += 0.004f * wrap(yawS - yawB);
                turn = -wrap(yawS - yawB);        // the right edge moving away counts the same way as the right edge dropping
                float tx = Math.max(-1f, Math.min(1f, (tilted + turn * 0.7f) / 14f)) * sign;
                x += 0.35f * (tx - x);
                changed.run();
            }
            return;
        }
        float ax = e.values[0];
        float ay = e.values[1];
        float az = e.values[2];
        float roll = (float) Math.toDegrees(Math.atan2(-ax, Math.sqrt(ay * ay + az * az)));
        float pitch = (float) Math.toDegrees(Math.atan2(az, ay));
        if (!haveAngles) {
            rollS = roll;
            rollB = roll;
            pitchS = pitch;
            pitchB = pitch;
            haveAngles = true;
        }
        rollS += 0.2f * (roll - rollS);
        pitchS += 0.2f * (pitch - pitchS);
        rollB += 0.004f * (rollS - rollB);
        pitchB += 0.004f * (pitchS - pitchB);
        final float range = 60f;     // degrees of tilt for the full movement: wide, so the picture does not stop moving while the phone is still turning
        tilted = rollS - rollB;
        float tx = Math.max(-1f, Math.min(1f, (tilted + (haveYaw ? turn * 0.7f : 0f)) / range)) * sign;
        float ty = Math.max(-1f, Math.min(1f, (pitchS - pitchB) / range)) * sign;
        x += 0.35f * (tx - x);
        y += 0.35f * (ty - y);
        changed.run();
    }

    @Override
    public void onAccuracyChanged(Sensor s, int accuracy) { }
}
