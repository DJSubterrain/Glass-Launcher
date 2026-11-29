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
        if (BuildConfig.PLAY) {
            Toast.makeText(c, Strings.tr(c, "Android does not let this edition do that."), Toast.LENGTH_SHORT).show();
            return false;
        }
        askToEnable(c, what);
        return false;
    }

    static void lockScreen(Context c) {
        String m = LPrefs.get(c).getString(LPrefs.K_LOCK_METHOD, "auto");
        boolean admin = BuildConfig.PLAY || "admin".equals(m) || ("auto".equals(m) && !enabled() && LockAdmin.active(c));
        if (admin) {
            if (!LockAdmin.lock(c)) {
                askToEnableAdmin(c);
            }
            return;
        }
        global(c, AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, "lock the screen");
    }

    private static void askToEnableAdmin(Context c) {
        try {
            new AlertDialog.Builder(c)
                    .setTitle(Strings.tr(c, "Turn on screen lock"))
                    .setMessage(Strings.tr(c, "Allow the device admin so the launcher can lock the screen. It can only lock "
                            + "the screen: it cannot wipe the phone or read anything. After this kind of lock Android asks "
                            + "for your PIN, pattern or password, not your fingerprint."))
                    .setPositiveButton(Strings.tr(c, "Continue"), (d, w) -> {
                        LPrefs.get(c).edit().putString(LPrefs.K_LOCK_METHOD, "admin").apply();
                        c.startActivity(LockAdmin.enableIntent(c).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    })
                    .setNegativeButton(Strings.tr(c, "Not now"), null)
                    .show();
        } catch (RuntimeException e) {
            Toast.makeText(c, "Turn on the device admin in Gestures settings.", Toast.LENGTH_LONG).show();
        }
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
            if (BuildConfig.PLAY) {
                Toast.makeText(c, Strings.tr(c, "Android does not let this edition do that."), Toast.LENGTH_SHORT).show();
            } else {
                askToEnable(c, "open the notification tray");
            }
        }
    }

    static void quickSettings(Context c) {
        if (GestureService.instance == null) {
            // without the service, try the direct way (the same permission as the notification tray)
            try {
                Object bar = c.getSystemService("statusbar");
                Class.forName("android.app.StatusBarManager").getMethod("expandSettingsPanel").invoke(bar);
                return;
            } catch (Exception e) {
                // fall through to the explanation below
            }
        }
        global(c, AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS, "open quick settings");
    }

    static void powerMenu(Context c) {
        global(c, AccessibilityService.GLOBAL_ACTION_POWER_DIALOG, "show the power menu");
    }

    static void screenshot(Context c) {
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            global(c, AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT, "take a screenshot");
        }
    }

    static void assistant(Context c) {
        try {
            c.startActivity(new Intent(Intent.ACTION_ASSIST).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            try {
                c.startActivity(new Intent(Intent.ACTION_VOICE_COMMAND).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (RuntimeException e2) {
                Toast.makeText(c, "No assistant app found.", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private static void askToEnable(Context c, String what) {
        try {
            AlertDialog.Builder b = new AlertDialog.Builder(c);
            if ("lock the screen".equals(what)) {
                b.setNeutralButton(Strings.tr(c, "Use device admin instead"), (d, w) -> askToEnableAdmin(c));
            }
            b
                    .setTitle("Turn on gestures")
                    .setMessage("Android only lets a launcher " + what + " through an accessibility service. "
                            + "Pinnacle Launcher's service does not read your screen. If Android says the setting is "
                            + "restricted, open Pinnacle Launcher's app info, tap ⋮ and choose Allow restricted "
                            + "settings. Then turn the service on under Installed apps → Pinnacle Launcher.")
                    .setPositiveButton("Open settings", (d, w) ->
                            c.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)))
                    .setNegativeButton("Not now", null)
                    .show();
        } catch (RuntimeException e) {
            Toast.makeText(c, "Turn on Pinnacle Launcher in Accessibility settings.", Toast.LENGTH_LONG).show();
        }
    }
}
