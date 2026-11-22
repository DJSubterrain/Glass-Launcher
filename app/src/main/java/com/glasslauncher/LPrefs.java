package com.glasslauncher;

import android.content.Context;
import android.content.SharedPreferences;

/** Settings, kept in one place with their defaults. */
final class LPrefs {
    private LPrefs() { }

    static final String FILE = "glasslauncher";
    static final String K_ROWS = "rows";
    static final String K_COLS = "cols";
    static final String K_DOCK = "dock";
    static final String K_ICON = "icon_pct";
    static final String K_LABEL_SP = "label_sp";
    static final String K_LABELS = "labels";
    static final String K_LABEL_COL = "label_col";
    static final String K_SHAPE = "shape";
    static final String K_TINT = "tint";
    static final String K_DOCK_ALPHA = "dock_alpha";
    static final String K_DRAWER_ALPHA = "drawer_alpha";
    static final String K_BLUR = "blur";
    static final String K_REV = "rev";
    static final String K_LAYOUT = "layout";
    static final String K_NEXT_ID = "next_id";
    static final String K_PAGES = "pages";
    static final String K_SEEDED = "seeded";

    static final String[] SHAPES = {"Original (as the app made it)", "Circle", "Squircle", "Rounded square", "Square"};

    static SharedPreferences get(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** Tells the home screen to redraw itself with the current settings. */
    static void bump(Context c) {
        SharedPreferences p = get(c);
        p.edit().putInt(K_REV, p.getInt(K_REV, 0) + 1).apply();
    }

    /** A snapshot of the settings. */
    static final class Look {
        int rows;
        int cols;
        int dock;
        int iconPct;
        int labelSp;
        boolean labels;
        int labelCol;
        int shape;
        int tint;
        int dockAlpha;
        int drawerAlpha;
        boolean blur;
        int rev;

        static Look load(Context c) {
            SharedPreferences p = get(c);
            Look l = new Look();
            l.rows = clamp(p.getInt(K_ROWS, 6), 3, 8);
            l.cols = clamp(p.getInt(K_COLS, 5), 3, 6);
            l.dock = clamp(p.getInt(K_DOCK, 5), 3, 6);
            l.iconPct = clamp(p.getInt(K_ICON, 100), 50, 140);
            l.labelSp = clamp(p.getInt(K_LABEL_SP, 11), 8, 16);
            l.labels = p.getBoolean(K_LABELS, true);
            l.labelCol = p.getInt(K_LABEL_COL, 0xFFFFFFFF) | 0xFF000000;
            l.shape = clamp(p.getInt(K_SHAPE, 0), 0, SHAPES.length - 1);
            l.tint = p.getInt(K_TINT, 0xFF8E939C) | 0xFF000000;
            l.dockAlpha = clamp(p.getInt(K_DOCK_ALPHA, 40), 0, 100);
            l.drawerAlpha = clamp(p.getInt(K_DRAWER_ALPHA, 55), 0, 100);
            l.blur = p.getBoolean(K_BLUR, true);
            l.rev = p.getInt(K_REV, 0);
            return l;
        }
    }
}
