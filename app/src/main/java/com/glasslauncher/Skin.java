package com.glasslauncher;

import android.content.Context;
import android.content.SharedPreferences;

/** The look shared by everything drawn in glass: dark mode, the accent colour and the icon finish. */
final class Skin {
    private Skin() { }

    static final int DEFAULT_ACCENT = 0xFF4D8DF7;

    /** Preset accent colours: the first stop of each gradient circle. */
    static final int[] ACCENTS = {0xFF3D8BFF, 0xFF7B61FF, 0xFFE040C8, 0xFFFF7A45, 0xFFC8D628};
    static final int[] ACCENTS_END = {0xFF29D3FF, 0xFFB584FF, 0xFFFF5C8A, 0xFFFFB347, 0xFF4CD964};

    private static SharedPreferences p(Context c) {
        return LPrefs.get(c);
    }

    static boolean dark(Context c) {
        return p(c).getBoolean(LPrefs.K_DARK, false);
    }

    static int accent(Context c) {
        return p(c).getInt(LPrefs.K_ACCENT, DEFAULT_ACCENT) | 0xFF000000;
    }

    static boolean glassIcons(Context c) {
        return p(c).getBoolean(LPrefs.K_ICON_GLASS, false);
    }

    /** Blends colour a towards colour b (t = 0 is a, 1 is b); the result is opaque. */
    static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** A glass tint, deepened when dark mode is on. */
    static int tint(Context c, int base) {
        return dark(c) ? mix(base, 0xFF04050A, 0.72f) : base | 0xFF000000;
    }

    /** A glass opacity (percent), raised a little when dark mode is on so the glass reads as darker. */
    static int alpha(Context c, int pct) {
        return dark(c) ? Math.min(100, Math.round(pct + (100 - pct) * 0.38f)) : pct;
    }

    /** Pop-up panels (search, widgets, hidden apps, colour chooser). */
    static GlassDrawable panel(Context c, float density, float radiusPx) {
        return dark(c) ? new GlassDrawable(0xFF06070B, 95, radiusPx, false, density)
                : new GlassDrawable(0xFF12141A, 92, radiusPx, false, density);
    }

    /** The panel an open folder sits on. */
    static GlassDrawable folderPanel(Context c, float density, float radiusPx) {
        return dark(c) ? new GlassDrawable(0xFF07080C, 90, radiusPx, false, density)
                : new GlassDrawable(0xFF3A4254, 66, radiusPx, false, density);
    }
}
