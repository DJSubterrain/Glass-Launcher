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

    TiltSource(Context c, Runnable onChange) {
        context = c;
        changed = onChange;
    }

    boolean isListening() {
        return listening;
    }

    private boolean fused;                  // true when the gyroscope-based rotation sensor is used (smooth), false for the accelerometer alone

    void start() {
        if (listening) {
            return;
        }
        try {
            if (sensors == null) {
                sensors = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
            }
            if (sensors == null) {
                return;
            }
            haveAngles = false;
            haveYaw = false;
            Sensor rot = sensors.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
            Sensor acc = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (rot != null) {
                // one smooth sensor drives everything, so there are no two sensors disagreeing about where the phone is
                fused = true;
                sensors.registerListener(this, rot, SensorManager.SENSOR_DELAY_GAME);
                listening = true;
            } else if (acc != null) {
                fused = false;
                sensors.registerListener(this, acc, SensorManager.SENSOR_DELAY_GAME);
                listening = true;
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

    private static float wrap(float a) {
        return a - 360f * Math.round(a / 360f);
    }

    private float yawS;
    private float yawB;
    private boolean haveYaw;
    private final float[] rot = new float[9];

    @Override
    public void onSensorChanged(SensorEvent e) {
        final float range = 60f;     // degrees of tilt for the full movement: wide, so the picture does not stop moving while the phone is still turning
        float roll;
        float pitch;
        float turn = 0f;
        if (e.sensor.getType() == Sensor.TYPE_GAME_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rot, e.values);
            // the third row is the way up in the phone's own axes: the same numbers the accelerometer gives (divided by gravity)
            roll = (float) Math.toDegrees(Math.atan2(-rot[6], Math.sqrt(rot[7] * rot[7] + rot[8] * rot[8])));
            pitch = (float) Math.toDegrees(Math.atan2(rot[8], rot[7]));
            // the way the screen faces on the horizontal plane; undefined when the phone lies flat, so then it is left alone
            float east = rot[2];
            float north = rot[5];
            if (Math.hypot(east, north) > 0.35) {
                float yaw = (float) Math.toDegrees(Math.atan2(east, north));
                if (!haveYaw) {
                    yawS = yaw;
                    yawB = yaw;
                    haveYaw = true;
                }
                yawS += 0.15f * wrap(yaw - yawS);
                yawB += 0.004f * wrap(yawS - yawB);
            }
            turn = haveYaw ? -wrap(yawS - yawB) : 0f;    // the right edge moving away counts as positive
        } else {
            float ax = e.values[0];
            float ay = e.values[1];
            float az = e.values[2];
            roll = (float) Math.toDegrees(Math.atan2(-ax, Math.sqrt(ay * ay + az * az)));
            pitch = (float) Math.toDegrees(Math.atan2(az, ay));
        }
        if (!haveAngles) {
            rollS = roll;
            rollB = roll;
            pitchS = pitch;
            pitchB = pitch;
            haveAngles = true;
        }
        rollS += 0.15f * (roll - rollS);
        pitchS += 0.15f * (pitch - pitchS);
        rollB += 0.004f * (rollS - rollB);
        pitchB += 0.004f * (pitchS - pitchB);
        // sideways follows turning the phone about its upright axis when that can be sensed (rolling it like a steering wheel is
        // left out then, as the two fight each other); otherwise it follows the roll
        float side = fused ? turn : (rollS - rollB);
        float tx = Math.max(-1f, Math.min(1f, side / range)) * sign;
        float ty = Math.max(-1f, Math.min(1f, (pitchS - pitchB) / range)) * sign;
        x += 0.3f * (tx - x);
        y += 0.3f * (ty - y);
        changed.run();
    }

    @Override
    public void onAccuracyChanged(Sensor s, int accuracy) { }
}
