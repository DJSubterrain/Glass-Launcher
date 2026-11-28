package com.glasslauncher;

import android.content.Context;
import android.content.SharedPreferences;

/** Ready-made looks. Choosing one sets the glass colours, opacity, buttons and icon style in one go. */
final class Themes {
    private Themes() { }

    static final class Theme {
        final String id;
        final String name;
        final String blurb;
        final int previewA;       // colours of the preview tile
        final int previewB;
        final boolean dark;
        final int accent;
        final int tint;           // dock and general glass
        final int dockAlpha;
        final int drawerTint;
        final int drawerAlpha;
        final int trayTint;
        final int trayAlpha;
        final int buttons;        // 0 rounded rectangle, 1 pill
        final boolean glassIcons;
        final int shape;          // see LPrefs.SHAPES
        final int setBg;
        final int setTint;
        final int setAlpha;
        boolean ios;              // light frosted panels and folders
        boolean glassPack;        // the launcher's own themed glass icons (Android 13+)
        int fallback;             // what to do with apps that have no single-colour icon (see LPrefs.FALLBACKS)

        Theme ios(int fallbackMode) {
            this.ios = true;
            this.glassPack = true;
            this.fallback = fallbackMode;
            return this;
        }

        Theme(String id, String name, String blurb, int previewA, int previewB, boolean dark, int accent, int tint,
              int dockAlpha, int drawerTint, int drawerAlpha, int trayTint, int trayAlpha, int buttons,
              boolean glassIcons, int shape, int setBg, int setTint, int setAlpha) {
            this.id = id;
            this.name = name;
            this.blurb = blurb;
            this.previewA = previewA;
            this.previewB = previewB;
            this.dark = dark;
            this.accent = accent;
            this.tint = tint;
            this.dockAlpha = dockAlpha;
            this.drawerTint = drawerTint;
            this.drawerAlpha = drawerAlpha;
            this.trayTint = trayTint;
            this.trayAlpha = trayAlpha;
            this.buttons = buttons;
            this.glassIcons = glassIcons;
            this.shape = shape;
            this.setBg = setBg;
            this.setTint = setTint;
            this.setAlpha = setAlpha;
        }
    }

    static final Theme[] ALL = {
            new Theme("liquid", "Liquid Glass", "A fluid, modern look with beautiful glass effects.",
                    0xFFE49BA0, 0xFF4D8DF7, false, 0xFF4D8DF7, 0xFF9AA6BD, 38, 0xFF9AA6BD, 18,
                    0xFF141824, 78, 0, true, 3, 0xFF10182C, 0xFFB8C4E0, 24),
            new Theme("classic", "Classic", "Clean and timeless.",
                    0xFF29B6F6, 0xFF3F51B5, false, 0xFF4285F4, 0xFF3A3F4B, 70, 0xFF202228, 88,
                    0xFF1B1D23, 96, 0, false, 0, 0xFF121317, 0xFF2A2C33, 70),
            new Theme("frosted", "Frosted", "Soft and elegant.",
                    0xFFF4F6FA, 0xFFB8C0D4, false, 0xFF7B8CDE, 0xFFE6EAF2, 45, 0xFFE6EAF2, 30,
                    0xFF3A4152, 70, 1, true, 2, 0xFF2A3042, 0xFFE6EAF2, 20),
            new Theme("darkglass", "Dark Glass", "Bold and immersive.",
                    0xFF0B1A2E, 0xFF000000, true, 0xFF4FB3E8, 0xFF0B0D12, 55, 0xFF0B0D12, 40,
                    0xFF07080C, 94, 0, true, 3, 0xFF05070C, 0xFF1A1F2E, 60),
            new Theme("aurora", "Aurora", "Colourful and vibrant.",
                    0xFFFF6FB5, 0xFF6B7BFF, false, 0xFFB86BFF, 0xFF6B4FC7, 40, 0xFF3A2A75, 40,
                    0xFF241A4A, 85, 1, true, 3, 0xFF1A1236, 0xFFC9A8FF, 22),
            new Theme("ioslike", "iOS-Like", "Light frosted glass icons, folders and panels, with white and grey symbols.",
                    0xFF2BB5A8, 0xFF1B3FA6, false, 0xFF0A84FF, 0xFFE8EEF5, 30, 0xFFDCE6F0, 22,
                    0xFF3A4A5E, 62, 1, false, 3, 0xFF0C6B86, 0xFFFFFFFF, 22).ios(3),
    };

    static Theme find(String id) {
        for (Theme t : ALL) {
            if (t.id.equals(id)) {
                return t;
            }
        }
        return null;
    }

    static String current(Context c) {
        return LPrefs.get(c).getString(LPrefs.K_THEME, "");
    }

    /** Sets every look setting to the theme's (the layout, icons placed and gestures are not touched). */
    static void apply(Context c, Theme t) {
        SharedPreferences.Editor e = LPrefs.get(c).edit();
        e.putString(LPrefs.K_THEME, t.id);
        e.putBoolean(LPrefs.K_DARK, t.dark);
        e.putInt(LPrefs.K_DARK_MODE, t.dark ? 1 : 0);
        e.putBoolean(LPrefs.K_ACCENT_WALL, false);
        e.putInt(LPrefs.K_ACCENT, t.accent);
        e.putInt(LPrefs.K_TINT, t.tint);
        e.putInt(LPrefs.K_DOCK_STYLE, 1);
        e.putInt(LPrefs.K_DOCK_ALPHA, t.dockAlpha);
        e.putInt(LPrefs.K_DRAWER_TINT, t.drawerTint);
        e.putInt(LPrefs.K_DRAWER_ALPHA, t.drawerAlpha);
        e.putInt(LPrefs.K_TRAY_TINT, t.trayTint);
        e.putInt(LPrefs.K_TRAY_ALPHA, t.trayAlpha);
        e.putInt(LPrefs.K_BUTTON_STYLE, t.buttons);
        boolean themedOk = android.os.Build.VERSION.SDK_INT >= 33;
        e.putBoolean(LPrefs.K_ICON_GLASS, t.glassIcons || (t.glassPack && !themedOk));
        e.putBoolean(LPrefs.K_IOS_STYLE, t.ios);
        e.putInt(LPrefs.K_ICON_MODE, 0);          // a glass style replaces the dark and light icon styles
        SharedPreferences cur = LPrefs.get(c);
        if (t.glassPack && themedOk) {
            e.putString(LPrefs.K_PACK_HOME, Skin.GLASS_PACK);
            e.putString(LPrefs.K_PACK_DRAWER, Skin.GLASS_PACK);
            e.putInt(LPrefs.K_ICON_FALLBACK, t.fallback);
            e.putInt(LPrefs.K_ICON_GLYPH, 0);
            e.putBoolean(LPrefs.K_ICON_TINT_ON, false);
        } else {
            if (Skin.ownPack(cur.getString(LPrefs.K_PACK_HOME, ""))) {
                e.putString(LPrefs.K_PACK_HOME, "");
            }
            if (Skin.ownPack(cur.getString(LPrefs.K_PACK_DRAWER, ""))) {
                e.putString(LPrefs.K_PACK_DRAWER, "");
            }
        }
        e.putInt(LPrefs.K_SHAPE, t.shape);
        e.putInt(LPrefs.K_SET_BG, t.setBg);
        e.putInt(LPrefs.K_SET_TINT, t.setTint);
        e.putInt(LPrefs.K_SET_ALPHA, t.setAlpha);
        e.apply();
        Icons.clear();
        LPrefs.bump(c);
    }
}
