package com.glasslauncher;

import android.accessibilityservice.AccessibilityService;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.widget.Toast;

/** The actions behind the desktop gestures. */
final class Gestures {
    private Gestures() { }

    static boolean enabled() {
        return GestureService.instance != null;
    }

    private static boolean global(Context c, int action, String what) {
        GestureService s = GestureService.instance;
        if (s != null) {
            return s.performGlobalAction(action);
        }
        askToEnable(c, what);
        return false;
    }

    static void lockScreen(Context c) {
        global(c, AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, "lock the screen");
    }

    static void recents(Context c) {
        global(c, AccessibilityService.GLOBAL_ACTION_RECENTS, "show recent apps");
    }

    static void notifications(Context c) {
        GestureService s = GestureService.instance;
        if (s != null) {
            s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS);
            return;
        }
        // without the service, try the older direct way
        try {
            Object bar = c.getSystemService("statusbar");
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(bar);
        } catch (Exception e) {
            askToEnable(c, "open the notification tray");
        }
    }

    private static void askToEnable(Context c, String what) {
        try {
            new AlertDialog.Builder(c)
                    .setTitle("Turn on gestures")
                    .setMessage("Android only lets a launcher " + what + " through an accessibility service. "
                            + "Glass Launcher's service does not read your screen. If Android says the setting is "
                            + "restricted, open Glass Launcher's app info, tap ⋮ and choose Allow restricted "
                            + "settings. Then turn the service on under Installed apps → Glass Launcher.")
                    .setPositiveButton("Open settings", (d, w) ->
                            c.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)))
                    .setNegativeButton("Not now", null)
                    .show();
        } catch (RuntimeException e) {
            Toast.makeText(c, "Turn on Glass Launcher in Accessibility settings.", Toast.LENGTH_LONG).show();
        }
    }
}
