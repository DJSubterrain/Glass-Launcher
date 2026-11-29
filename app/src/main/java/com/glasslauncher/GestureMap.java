package com.glasslauncher;

import android.content.Context;

/**
 * The gesture list and the actions a gesture can run, in the same shape as Nova Launcher's.
 * An action is stored as text: "none", "nova:&lt;id&gt;" (a built-in action), "nova:jump:&lt;page&gt;",
 * "app:&lt;package&gt;/&lt;class&gt;" or "short:&lt;name&gt;\n&lt;intent&gt;" (a shortcut).
 */
final class GestureMap {
    private GestureMap() { }

    /** id, title, default action. */
    static final String[][] GESTURES = {
            {"swipe_up", "Swipe up", "nova:drawer"},
            {"swipe_down", "Swipe down", "nova:notifications"},
            {"swipe_left", "Swipe left", "none"},
            {"swipe_right", "Swipe right", "none"},
            {"double_tap", "Double tap", "nova:lock"},
            {"dt_up", "Double tap + swipe up", "none"},
            {"dt_down", "Double tap + swipe down", "none"},
            {"two_up", "Two finger swipe up", "nova:settings"},
            {"two_down", "Two finger swipe down", "none"},
            {"pinch_in", "Pinch in", "nova:previews"},
            {"pinch_out", "Pinch out", "nova:recents"},
            {"rot_ccw", "Two finger rotation (counterclockwise)", "none"},
            {"rot_cw", "Two finger rotation (clockwise)", "none"},
            {"home", "Home button", "none"},
    };

    /** id, label, symbol shown in the picker. */
    static final String[][] ACTIONS = {
            {"drawer", "App drawer", "\u283F"},
            {"notifications", "Expand notifications", "\uD83D\uDD14"},
            {"quick", "Expand quick settings", "\u2630"},
            {"recents", "Recent apps", "\u25AD"},
            {"lock", "Screen lock", "\uD83D\uDD12"},
            {"search", "Drawer search", "\uD83D\uDD0D"},
            {"assistant", "Assistant", "\uD83C\uDFA4"},
            {"statusbar", "Toggle notification bar", "\u25AC"},
            {"dock", "Toggle dock", "\u2022\u2022\u2022"},
            {"defpage", "Default page", "\uD83C\uDFE0"},
            {"jump", "Jump to page", "\u2192"},
            {"previews", "Desktop previews", "\u25A6"},
            {"settings", "Pinnacle Launcher settings", "\u2699"},
            {"power", "Power menu", "\u23FB"},
            {"screenshot", "Take screenshot", "\uD83D\uDCF7"},
            {"favs", "Favourites tray", "\u2605"},
    };

    /** False for the actions only an accessibility service can do, in the Play edition (which has none). */
    static boolean available(String id) {
        return !(BuildConfig.PLAY && ("recents".equals(id) || "power".equals(id) || "screenshot".equals(id)));
    }

    static String key(String id) {
        return "gesture_" + id;
    }

    static String fallback(String id) {
        for (String[] g : GESTURES) {
            if (g[0].equals(id)) {
                return valid(g[2]) ? g[2] : "none";
            }
        }
        return "none";
    }

    static String get(Context c, String id) {
        String a = LPrefs.get(c).getString(key(id), null);
        if (a == null) {
            return fallback(id);
        }
        if (!valid(a)) {
            // The action belongs to a feature that has since been removed: back to None, for good.
            LPrefs.get(c).edit().putString(key(id), "none").apply();
            return "none";
        }
        return a;
    }

    /** True when the stored action is one this version can still run. */
    static boolean valid(String a) {
        if (a.equals("none") || a.startsWith("app:") || a.startsWith("short:")) {
            return true;
        }
        if (a.startsWith("nova:jump:")) {
            return true;
        }
        if (a.startsWith("nova:")) {
            String id = a.substring(5);
            for (String[] x : ACTIONS) {
                if (x[0].equals(id)) {
                    return available(id);
                }
            }
        }
        return false;
    }

    static void set(Context c, String id, String action) {
        LPrefs.get(c).edit().putString(key(id), action).apply();
    }

    static String labelOfAction(String id) {
        for (String[] a : ACTIONS) {
            if (a[0].equals(id)) {
                return a[1];
            }
        }
        return id;
    }

    /** What to show under a gesture's name. */
    static String label(Context c, String action) {
        if (action == null || "none".equals(action)) {
            return "None";
        }
        if (action.startsWith("nova:jump:")) {
            return "Jump to page " + action.substring(10);
        }
        if (action.startsWith("nova:")) {
            return labelOfAction(action.substring(5));
        }
        if (action.startsWith("app:")) {
            String s = action.substring(4);
            int i = s.indexOf('/');
            return i > 0 ? Catalog.labelOf(c, s.substring(0, i), s.substring(i + 1)) : s;
        }
        if (action.startsWith("short:")) {
            String s = action.substring(6);
            int i = s.indexOf('\n');
            return i > 0 ? s.substring(0, i) : "Shortcut";
        }
        return "None";
    }
}
