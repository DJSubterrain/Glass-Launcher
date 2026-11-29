package com.glasslauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.WindowInsets;
import android.view.WindowManager;

/**
 * Draws the battery ring over every app, not only the home screen. It lives in the accessibility service, because
 * that is the one kind of window Android lets a launcher draw above other apps without any extra permission.
 */
final class RingOverlay implements SharedPreferences.OnSharedPreferenceChangeListener {
    private final Context ctx;
    private final WindowManager wm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private BatteryRing ring;
    private final Runnable apply = this::update;
    private int lastX = Integer.MIN_VALUE;
    private int lastY;
    private int lastSize;

    RingOverlay(Context accessibilityContext) {
        ctx = accessibilityContext;
        wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
    }

    void start() {
        LPrefs.get(ctx).registerOnSharedPreferenceChangeListener(this);
        schedule();
    }

    void stop() {
        LPrefs.get(ctx).unregisterOnSharedPreferenceChangeListener(this);
        handler.removeCallbacks(apply);
        remove();
    }

    /** The screen turned (the camera hole moves with it). */
    void configurationChanged() {
        schedule();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        if (key == null || key.startsWith("ring_") || LPrefs.K_REV.equals(key)) {
            schedule();
        }
    }

    private void schedule() {
        handler.removeCallbacks(apply);
        handler.postDelayed(apply, 150);
    }

    private void remove() {
        if (ring != null) {
            try {
                wm.removeView(ring);
            } catch (RuntimeException ignored) {
                // already gone
            }
            ring = null;
            lastX = Integer.MIN_VALUE;
        }
    }

    private void update() {
        SharedPreferences p = LPrefs.get(ctx);
        if (!p.getBoolean(LPrefs.K_RING_ON, true) || !p.getBoolean(LPrefs.K_RING_ALL, false)) {
            remove();
            return;
        }
        try {
            DisplayCutout cutout = null;
            int w;
            int top = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                android.view.WindowMetrics cur = wm.getCurrentWindowMetrics();
                WindowInsets ins = cur.getWindowInsets();
                cutout = ins.getDisplayCutout();
                top = ins.getInsets(WindowInsets.Type.statusBars()).top;
                w = cur.getBounds().width();
            } else {
                w = ctx.getResources().getDisplayMetrics().widthPixels;
            }
            float[] spot = BatteryRing.locate(ctx, cutout, w, top);
            int size = BatteryRing.sizeFor(ctx, spot[2]);
            if (ring == null) {
                ring = new BatteryRing(ctx);
                ring.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            }
            ring.configure(spot[2]);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(size, size,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.LEFT;
            lp.x = Math.round(spot[0] - size / 2f);
            lp.y = Math.round(spot[1] - size / 2f);
            if (Build.VERSION.SDK_INT >= 30) {
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            } else if (Build.VERSION.SDK_INT >= 28) {
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }
            lp.setTitle("Pinnacle Launcher battery ring");
            if (ring.getParent() == null) {
                wm.addView(ring, lp);
            } else if (lp.x != lastX || lp.y != lastY || size != lastSize) {
                wm.updateViewLayout(ring, lp);      // only when it actually moved or changed size
            }
            lastX = lp.x;
            lastY = lp.y;
            lastSize = size;
        } catch (RuntimeException e) {
            remove();
        }
    }
}
