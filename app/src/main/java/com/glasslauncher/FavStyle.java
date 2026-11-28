package com.glasslauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;

/** The three ways the favourites can be shown, and the look settings each one keeps for itself. */
final class FavStyle {
    private FavStyle() { }

    static final int TRAY = 0;
    static final int ARC = 1;
    static final int PANEL = 2;

    static final String[] NAMES = {"Favourites tray", "Favourites arc", "Favourites panel"};
    private static final String[] PREFIX = {"ftray", "farc", "fpan"};

    static int current(Context c) {
        return LPrefs.clamp(LPrefs.get(c).getInt(LPrefs.K_FAV_STYLE, TRAY), 0, 2);
    }

    static String key(int style, String what) {
        return PREFIX[style] + "_" + what;
    }

    static boolean labels(Context c, int style) {
        SharedPreferences p = LPrefs.get(c);
        return style == TRAY ? p.getBoolean(LPrefs.K_FAV_LABELS, true) : p.getBoolean(key(style, "labels"), true);
    }

    /** Icon size in dp for the arc and the panel. */
    static int iconDp(Context c, int style) {
        return LPrefs.clamp(LPrefs.get(c).getInt(key(style, "size"), style == ARC ? 52 : 46), 28, 96);
    }

    static int labelSp(Context c, int style, LPrefs.Look look) {
        return LPrefs.clamp(LPrefs.get(c).getInt(key(style, "label_sp"), look.labelSp), 8, 20);
    }

    static boolean bold(Context c, int style, LPrefs.Look look) {
        return LPrefs.get(c).getBoolean(key(style, "bold"), look.bold);
    }

    static int labelColour(Context c, int style, LPrefs.Look look) {
        return LPrefs.get(c).getInt(key(style, "col"), look.labelCol);
    }

    /** One shortcut as an icon (with its name under it when the style shows names). */
    static IconView cell(Context c, String favKey, LPrefs.Look look, int style, int px) {
        String name = Favourites.label(c, favKey);
        Bitmap icon = Favourites.icon(c, favKey, px, look);
        return new IconView(c, labels(c, style), labelSp(c, style, look), bold(c, style, look),
                labelColour(c, style, look), name, icon, px);
    }

    /** Height of a cell made by {@link #cell}. */
    static int cellHeight(Context c, int style, int px, LPrefs.Look look) {
        float d = c.getResources().getDisplayMetrics().density;
        return px + Math.round(((labels(c, style) ? 10 + labelSp(c, style, look) * 1.35f : 14)) * d);
    }
}
