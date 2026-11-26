package com.glasslauncher;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Saves a small picture of the app in front every few seconds, so Recent apps can show what each app last looked like.
 * It only runs while "Show what each app last looked like" is on in Glass Launcher, only on Android 11 and later, and it
 * never reads text or other content from the screen: it only learns which app is in front and takes a screenshot.
 */
public class PreviewService extends AccessibilityService {
    private static final long FIRST_MS = 2000;
    private static final long EVERY_MS = 6000;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Map<String, Boolean> launchable = new HashMap<>();
    private volatile String current;
    private long blockedUntil;

    private final Runnable loop = new Runnable() {
        @Override
        public void run() {
            if (current == null) {
                return;
            }
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            boolean awake = pm != null && pm.isInteractive();
            if (awake) {
                capture();
            }
            h.postDelayed(this, awake ? EVERY_MS : 30000);
        }
    };

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || event.getPackageName() == null) {
            return;
        }
        String pkg = event.getPackageName().toString();
        if (pkg.equals(getPackageName())) {
            current = null;                                 // we are on the home screen
            h.removeCallbacks(loop);
        } else if (pkg.equals("com.android.systemui")) {
            blockedUntil = SystemClock.uptimeMillis() + 3000;   // the shade or the system's own recents is over the app
        } else if (isLaunchable(pkg)) {
            boolean changed = !pkg.equals(current);
            current = pkg;
            if (changed) {
                h.removeCallbacks(loop);
                h.postDelayed(loop, FIRST_MS);
            }
        }
        // anything else (keyboards, permission boxes, share sheets) leaves the app in front as it was
    }

    private boolean isLaunchable(String pkg) {
        Boolean b = launchable.get(pkg);
        if (b == null) {
            b = getPackageManager().getLaunchIntentForPackage(pkg) != null;
            launchable.put(pkg, b);
        }
        return b;
    }

    private void capture() {
        if (Build.VERSION.SDK_INT < 30 || current == null || SystemClock.uptimeMillis() < blockedUntil) {
            return;
        }
        android.content.SharedPreferences p = LPrefs.get(this);
        if (!p.getBoolean(LPrefs.K_REC_ON, false) || !p.getBoolean(LPrefs.K_REC_SHOT, false)) {
            return;
        }
        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        if (km != null && km.isKeyguardLocked()) {
            return;
        }
        final String want = current;
        // Ask the usage log what is really in front, and wait until the app has finished opening: a picture taken while it was
        // still opening (or just after you went home) would be of the home screen
        io.execute(() -> {
            String[] fg = RecentApps.foreground(this);
            if (fg == null || !fg[0].equals(want)) {
                if (fg != null && fg[0].equals(getPackageName())) {
                    current = null;
                }
                return;
            }
            long age;
            try {
                age = Long.parseLong(fg[1]);
            } catch (NumberFormatException e) {
                return;
            }
            if (age < 1500) {
                return;                                     // the next round will get it
            }
            h.post(() -> shoot(want));
        });
    }

    private void shoot(final String pkg) {
        if (!pkg.equals(current)) {
            return;
        }
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, io, new TakeScreenshotCallback() {
                @Override
                public void onSuccess(ScreenshotResult r) {
                    HardwareBuffer hb = r.getHardwareBuffer();
                    try {
                        Bitmap bmp = Bitmap.wrapHardwareBuffer(hb, r.getColorSpace());
                        if (bmp != null && pkg.equals(current)) {
                            int bar = 0;
                            int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
                            if (id > 0) {
                                bar = getResources().getDimensionPixelSize(id);
                            }
                            Previews.save(PreviewService.this, pkg, bmp, bar);
                        }
                    } finally {
                        hb.close();
                    }
                }

                @Override
                public void onFailure(int errorCode) {
                    // too soon after the last one, or a window that cannot be captured: try again next time
                }
            });
        } catch (RuntimeException e) {
            DebugLog.add(this, "PreviewService.capture", e);
        }
    }

    @Override
    public void onInterrupt() { }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        h.removeCallbacks(loop);
        current = null;
        io.shutdown();
        return super.onUnbind(intent);
    }
}
