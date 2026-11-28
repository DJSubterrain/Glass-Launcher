package com.glasslauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;

/**
 * The launcher's own vibration feedback. Each event (favourites opening, the drawer opening, the notification
 * tray, the desktop menu) can be switched on or off and has its own pattern, strength and pulse length.
 */
final class Haptics {
    private Haptics() { }

    static final String FAV = "fav";
    static final String DRAWER = "drawer";
    static final String NOTIF = "notif";
    static final String MENU = "menu";

    /** event id, title shown in settings. */
    static final String[][] EVENTS = {
            {FAV, "Opening the favourites"},
            {DRAWER, "Opening the app drawer"},
            {NOTIF, "Opening the notification tray"},
            {MENU, "Opening the launcher menu (long press)"},
    };

    static final String[] PATTERN_NAMES = {
            "Short burst", "Double tap", "Triple tap", "Long buzz", "Heartbeat", "Rising", "Tick",
    };

    /**
     * Each pattern is a list of pulses: {gap before, length, strength}. Gap and length are multiples of the
     * chosen pulse length, strength is a fraction of the chosen strength.
     */
    private static final float[][][] PATTERNS = {
            {{0f, 1f, 1f}},
            {{0f, 1f, 1f}, {1.5f, 1f, 1f}},
            {{0f, 1f, 1f}, {1.5f, 1f, 1f}, {1.5f, 1f, 1f}},
            {{0f, 5f, 1f}},
            {{0f, 1f, 1f}, {1f, 1f, 0.55f}},
            {{0f, 1f, 0.3f}, {0f, 1f, 0.6f}, {0f, 1f, 1f}},
            {{0f, 0.5f, 1f}},
    };

    static String keyOn(String ev) {
        return "haptic_" + ev + "_on";
    }

    static String keyPattern(String ev) {
        return "haptic_" + ev + "_pattern";
    }

    static String keyStrength(String ev) {
        return "haptic_" + ev + "_strength";
    }

    static String keyMs(String ev) {
        return "haptic_" + ev + "_ms";
    }

    static final int DEF_STRENGTH = 80;
    static final int DEF_MS = 30;

    /** Plays the event's feedback if the person has it switched on. */
    static void play(Context c, String ev) {
        SharedPreferences p = LPrefs.get(c);
        if (!p.getBoolean(keyOn(ev), true)) {
            return;
        }
        test(c, ev);
    }

    /** Plays the event's feedback with its saved settings, on or off (for the Play buttons). */
    static void test(Context c, String ev) {
        SharedPreferences p = LPrefs.get(c);
        play(c, p.getInt(keyPattern(ev), 0), p.getInt(keyStrength(ev), DEF_STRENGTH), p.getInt(keyMs(ev), DEF_MS));
    }

    static void play(Context c, int pattern, int strengthPct, int pulseMs) {
        try {
            Vibrator v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null || !v.hasVibrator()) {
                return;
            }
            float[][] pat = PATTERNS[LPrefs.clamp(pattern, 0, PATTERNS.length - 1)];
            float strength = LPrefs.clamp(strengthPct, 5, 100) / 100f;
            int ms = LPrefs.clamp(pulseMs, 5, 200);
            boolean amp = v.hasAmplitudeControl();
            java.util.ArrayList<Long> tl = new java.util.ArrayList<>();
            java.util.ArrayList<Integer> al = new java.util.ArrayList<>();
            for (float[] pulse : pat) {
                long gap = Math.round(pulse[0] * ms);
                if (gap > 0) {
                    tl.add(gap);                                  // motor off
                    al.add(0);
                }
                float s = Math.max(0.05f, Math.min(1f, strength * pulse[2]));
                tl.add(Math.max(1L, Math.round(pulse[1] * ms)));
                al.add(amp ? Math.max(1, Math.round(255 * s)) : VibrationEffect.DEFAULT_AMPLITUDE);
            }
            long[] times = new long[tl.size()];
            int[] amps = new int[tl.size()];
            for (int i = 0; i < times.length; i++) {
                times[i] = tl.get(i);
                amps[i] = al.get(i);
            }
            VibrationEffect fx = VibrationEffect.createWaveform(times, amps, -1);
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
            v.vibrate(fx, attrs);
        } catch (RuntimeException e) {
            // no vibration motor or the system refused: nothing to do
        }
    }
}
