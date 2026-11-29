package com.glasslauncher;

import android.app.WallpaperManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import java.util.Calendar;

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

    /** 0 off, 1 on, 2 follow the system, 3 on a schedule. Older versions only had an on/off switch. */
    static int darkMode(Context c) {
        SharedPreferences p = p(c);
        return p.getInt(LPrefs.K_DARK_MODE, p.getBoolean(LPrefs.K_DARK, false) ? 1 : 0);
    }

    static boolean dark(Context c) {
        SharedPreferences p = p(c);
        int forced = Profiles.darkOverride(c);          // a profile (Night Mode, say) can force light or dark
        if (forced == 1) {
            return false;
        }
        if (forced == 2) {
            return true;
        }
        switch (darkMode(c)) {
            case 1:
                return true;
            case 2:
                return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                        == Configuration.UI_MODE_NIGHT_YES;
            case 3: {
                int from = p.getInt(LPrefs.K_DARK_FROM, 20 * 60);
                int to = p.getInt(LPrefs.K_DARK_TO, 7 * 60);
                Calendar now = Calendar.getInstance();
                int m = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
                return from == to ? false : from < to ? (m >= from && m < to) : (m >= from || m < to);
            }
            default:
                return false;
        }
    }

    /** Milliseconds until the schedule next changes between light and dark, or 0 if it does not apply. */
    static long millisToSwitch(Context c) {
        if (darkMode(c) != 3) {
            return 0;
        }
        SharedPreferences p = p(c);
        int from = p.getInt(LPrefs.K_DARK_FROM, 20 * 60);
        int to = p.getInt(LPrefs.K_DARK_TO, 7 * 60);
        if (from == to) {
            return 0;
        }
        Calendar now = Calendar.getInstance();
        long nowMin = now.get(Calendar.HOUR_OF_DAY) * 60L + now.get(Calendar.MINUTE);
        long best = Long.MAX_VALUE;
        for (int t : new int[]{from, to}) {
            long d = ((t - nowMin) % 1440 + 1440) % 1440;
            if (d == 0) {
                d = 1440;
            }
            best = Math.min(best, d);
        }
        return best * 60000L - now.get(Calendar.SECOND) * 1000L + 1000L;
    }

    // ---- accent colour, optionally taken from the wallpaper

    private static int wallCache;
    private static boolean wallKnown;

    /** The wallpaper changed: pick its colours again next time they are asked for. */
    static synchronized void wallpaperChanged() {
        wallKnown = false;
    }

    private static synchronized int wallAccent(Context c) {
        if (!wallKnown) {
            wallCache = 0;
            try {
                android.app.WallpaperColors wc = WallpaperManager.getInstance(c.getApplicationContext())
                        .getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
                if (wc != null) {
                    float[] hsv = new float[3];
                    Color.colorToHSV(wc.getPrimaryColor().toArgb(), hsv);
                    hsv[1] = Math.max(hsv[1], 0.40f);      // keep it lively and readable on glass
                    hsv[2] = Math.max(hsv[2], 0.75f);
                    wallCache = Color.HSVToColor(hsv);
                }
            } catch (RuntimeException ignored) {
                wallCache = 0;
            }
            wallKnown = true;
        }
        return wallCache;
    }

    static int accent(Context c) {
        SharedPreferences p = p(c);
        if (Build.VERSION.SDK_INT >= 27 && p.getBoolean(LPrefs.K_ACCENT_WALL, false)) {
            int w = wallAccent(c);
            if (w != 0) {
                return w | 0xFF000000;
            }
        }
        return p.getInt(LPrefs.K_ACCENT, DEFAULT_ACCENT) | 0xFF000000;
    }

    /** The id that stands for the launcher's own glass icons in the icon pack choice. */
    static final String GLASS_PACK = "glass:themed";
    /** The launcher's own clearer, more see-through glass icons (like iOS 26's "Clear" look). */
    static final String CLEAR_PACK = "glass:clear";

    /** True for either of the launcher's own icon sets, which are drawn here and not read from an icon pack app. */
    static boolean ownPack(String pack) {
        return GLASS_PACK.equals(pack) || CLEAR_PACK.equals(pack);
    }

    /** Themed icons everywhere that uses the system's icons. */
    static boolean themedIcons(Context c) {
        return Build.VERSION.SDK_INT >= 33 && iconMode(c) == 0 && p(c).getBoolean(LPrefs.K_ICON_THEMED, false);
    }

    /** Whether icons for a place whose icon pack choice is {@code pack} are drawn as themed glass icons. */
    static boolean themedIcons(Context c, String pack) {
        if (Build.VERSION.SDK_INT < 33) {
            return false;
        }
        if (ownPack(pack)) {
            return true;
        }
        return (pack == null || pack.isEmpty()) && themedIcons(c);
    }

    /** Part of an icon's cache key: anything here that changes makes icons be drawn again. */
    static String iconKey(Context c, String pack) {
        if (!themedIcons(c, pack)) {
            return "";
        }
        int g = p(c).getInt(LPrefs.K_ICON_GLYPH, 0);
        String tint = "";
        if (p(c).getBoolean(LPrefs.K_ICON_TINT_ON, false)) {
            tint = "|c" + Integer.toHexString(p(c).getInt(LPrefs.K_ICON_TINT, 0xFF2F6BFF))
                    + "@" + p(c).getInt(LPrefs.K_ICON_TINT_AMT, 45);
        }
        return "|f" + themedFallback(c, pack) + "|t" + g + (g == 1 ? Integer.toHexString(accent(c)) : "") + tint;
    }

    /** What to do with an app that has no single-colour icon: 0 keep it, 1 small icon on glass, 2 silhouette on glass. */
    static int themedFallback(Context c, String pack) {
        return themedIcons(c, pack) ? LPrefs.clamp(p(c).getInt(LPrefs.K_ICON_FALLBACK, 0), 0, 3) : 0;
    }

    static boolean glassIcons(Context c) {
        return iconMode(c) == 0 && p(c).getBoolean(LPrefs.K_ICON_GLASS, false);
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

    /** The light, frosted look of iOS 26 for panels and folders (instead of near-black glass). */
    static boolean ios(Context c) {
        return p(c).getBoolean(LPrefs.K_IOS_STYLE, false);
    }

    /** A panel in the colour and opacity the person chose under Background colours. */
    private static GlassDrawable chosen(Context c, float density, float radiusPx, String colKey, String alphaKey, int defAlpha) {
        SharedPreferences sp = p(c);
        return new GlassDrawable(sp.getInt(colKey, 0) | 0xFF000000, LPrefs.clamp(sp.getInt(alphaKey, defAlpha), 0, 100),
                radiusPx, false, density);
    }

    /** Icon style: 0 Glass, 1 dark mode icons, 2 light mode icons, 3 icon pack. */
    static int iconMode(Context c) {
        int raw = LPrefs.clamp(p(c).getInt(LPrefs.K_ICON_MODE, 0), 0, 4);
        return raw == 4 ? (dark(c) ? 1 : 2) : raw;       // 4: dark icons while the launcher is dark, light icons otherwise
    }

    /** The icon style as chosen (0 to 4), where 4 is "dark at night, light by day". */
    static int iconStyleChoice(Context c) {
        return LPrefs.clamp(p(c).getInt(LPrefs.K_ICON_MODE, 0), 0, 4);
    }

    /** 1 or 2 when the dark or light tile style is on, otherwise 0. */
    static int tileMode(Context c) {
        int m = iconMode(c);
        return m == 1 || m == 2 ? m : 0;
    }

    /**
     * The icon pack that really applies to a place: any pack under the Icon pack style, only the launcher's own glass sets
     * under Glass, and none under the dark and light styles.
     */
    static String effectivePack(Context c, String pack) {
        int m = iconMode(c);
        if (m == 3 || pack == null) {
            return pack == null ? "" : pack;
        }
        return m == 0 && ownPack(pack) ? pack : "";
    }

    static boolean icon3d(Context c) {
        return p(c).getBoolean(LPrefs.K_ICON_3D, false);
    }

    /** The name of one of a mode's settings: what = "bg", "bga", "ov" or "ova". */
    static String modeKey(int mode, String what) {
        return "im_" + (mode == 1 ? "d" : "l") + "_" + what;
    }

    static int modeBg(Context c, int mode) {
        return p(c).getInt(modeKey(mode, "bg"), mode == 1 ? 0xFF1C1F26 : 0xFFF1F0EC) | 0xFF000000;
    }

    static int modeBgAlpha(Context c, int mode) {
        return LPrefs.clamp(p(c).getInt(modeKey(mode, "bga"), mode == 1 ? 92 : 95), 0, 100);
    }

    static int modeOverlay(Context c, int mode) {
        return p(c).getInt(modeKey(mode, "ov"), mode == 1 ? 0xFF9DB8FF : 0xFF55627F) | 0xFF000000;
    }

    static int modeOverlayAmount(Context c, int mode) {
        return LPrefs.clamp(p(c).getInt(modeKey(mode, "ova"), 35), 0, 100);
    }

    /** Part of an icon's cache key for the dark, light and 3D styles. */
    static String styleKey(Context c) {
        int m = tileMode(c);
        StringBuilder sb = new StringBuilder("|v2s").append(m);
        if (m != 0) {
            sb.append('|').append(Integer.toHexString(modeBg(c, m))).append('@').append(modeBgAlpha(c, m))
                    .append('|').append(Integer.toHexString(modeOverlay(c, m))).append('@').append(modeOverlayAmount(c, m));
        }
        if (icon3d(c)) {
            sb.append("|3d").append(p(c).getBoolean(LPrefs.K_ICON_3D_INV, false) ? "i" : "n")
                    .append(LPrefs.clamp(p(c).getInt(LPrefs.K_ICON_3D_AMT, 60), 10, 100));
        }
        return sb.toString();
    }

    /** Pop-up panels (search, widgets, hidden apps, colour chooser). */
    static GlassDrawable panel(Context c, float density, float radiusPx) {
        if (p(c).contains(LPrefs.K_BG_POP)) {
            return chosen(c, density, radiusPx, LPrefs.K_BG_POP, LPrefs.K_BG_POP_A, 92);
        }
        if (ios(c)) {
            return dark(c) ? new GlassDrawable(0xFF1C2430, 78, radiusPx, false, density)
                    : new GlassDrawable(0xFF5E7389, 66, radiusPx, false, density);
        }
        return dark(c) ? new GlassDrawable(0xFF06070B, 95, radiusPx, false, density)
                : new GlassDrawable(0xFF12141A, 92, radiusPx, false, density);
    }

    /** The favourites tray: the panel look, but dense enough that icons and names on the desktop behind it do not show through. */
    static GlassDrawable trayPanel(Context c, float density, float radiusPx) {
        if (p(c).contains(LPrefs.K_BG_FAV)) {
            return chosen(c, density, radiusPx, LPrefs.K_BG_FAV, LPrefs.K_BG_FAV_A, 94);
        }
        if (ios(c)) {
            return dark(c) ? new GlassDrawable(0xFF1C2430, 90, radiusPx, false, density)
                    : new GlassDrawable(0xFF5E7389, 86, radiusPx, false, density);
        }
        return dark(c) ? new GlassDrawable(0xFF06070B, 96, radiusPx, false, density)
                : new GlassDrawable(0xFF12141A, 94, radiusPx, false, density);
    }

    /** The panel an open folder sits on. */
    static GlassDrawable folderPanel(Context c, float density, float radiusPx) {
        if (p(c).contains(LPrefs.K_BG_FOLDER)) {
            return chosen(c, density, radiusPx, LPrefs.K_BG_FOLDER, LPrefs.K_BG_FOLDER_A, 66);
        }
        if (ios(c)) {
            return dark(c) ? new GlassDrawable(0xFF1C2430, 62, radiusPx, false, density)
                    : new GlassDrawable(0xFF8DA3B8, 52, radiusPx, false, density);
        }
        return dark(c) ? new GlassDrawable(0xFF07080C, 90, radiusPx, false, density)
                : new GlassDrawable(0xFF3A4254, 66, radiusPx, false, density);
    }
}
