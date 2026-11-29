package com.glasslauncher;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/**
 * The favourites tray's shortcuts. Each slot holds one text key: "app:package/class" for an app,
 * "sys:android.settings.X" for a system settings screen, or "nova:id" for one of the launcher's own actions.
 * An empty slot is an empty string.
 */
final class Favourites {
    private Favourites() { }

    /** key, name, symbol. */
    static final String[][] SHORTCUTS = {
            {"sys:android.settings.SETTINGS", "Settings", "⚙"},
            {"sys:android.settings.WIFI_SETTINGS", "Wi-Fi", "📶"},
            {"sys:android.settings.BLUETOOTH_SETTINGS", "Bluetooth", "ᛒ"},
            {"sys:android.settings.DISPLAY_SETTINGS", "Display", "☀"},
            {"sys:android.settings.SOUND_SETTINGS", "Sound", "🔊"},
            {"sys:android.settings.BATTERY_SAVER_SETTINGS", "Battery saver", "🔋"},
            {"sys:android.settings.LOCATION_SOURCE_SETTINGS", "Location", "📍"},
            {"sys:android.settings.AIRPLANE_MODE_SETTINGS", "Airplane mode", "✈"},
            {"sys:android.settings.DATA_USAGE_SETTINGS", "Data usage", "⇅"},
            {"sys:android.settings.INTERNAL_STORAGE_SETTINGS", "Storage", "▤"},
            {"nova:notifications", "Notifications", "🔔"},
            {"nova:quick", "Quick settings", "☰"},
            {"nova:recents", "Recent apps", "▭"},
            {"nova:screenshot", "Screenshot", "📷"},
            {"nova:lock", "Lock screen", "🔒"},
            {"nova:power", "Power menu", "⏻"},
            {"nova:search", "Search apps", "🔍"},
            {"nova:settings", "Pinnacle Launcher settings", "★"},
    };

    /** False for a launcher action this edition cannot run (see GestureMap.available). */
    static boolean offered(String key) {
        return !key.startsWith("nova:") || GestureMap.available(key.substring(5));
    }

    static String[] shortcut(String key) {
        for (String[] s : SHORTCUTS) {
            if (s[0].equals(key)) {
                return s;
            }
        }
        return null;
    }

    static boolean isApp(String key) {
        return key != null && key.startsWith("app:");
    }

    static ComponentName component(String key) {
        if (!isApp(key)) {
            return null;
        }
        String s = key.substring(4);
        int i = s.indexOf('/');
        return i > 0 ? new ComponentName(s.substring(0, i), s.substring(i + 1)) : null;
    }

    static String keyOf(ComponentName cn) {
        return "app:" + cn.flattenToString();
    }

    /** The saved slots, always at least {@code slots} long (empty ones are ""). */
    static List<String> load(Context c, int slots) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(LPrefs.get(c).getString(LPrefs.K_FAVS, "[]"));
            for (int i = 0; i < a.length(); i++) {
                out.add(a.optString(i, ""));
            }
        } catch (Exception ignored) {
            out.clear();
        }
        while (out.size() < slots) {
            out.add("");
        }
        return out;
    }

    static void save(Context c, List<String> slots) {
        int last = slots.size();
        while (last > 0 && slots.get(last - 1).isEmpty()) {
            last--;
        }
        JSONArray a = new JSONArray();
        for (int i = 0; i < last; i++) {
            a.put(slots.get(i));
        }
        LPrefs.get(c).edit().putString(LPrefs.K_FAVS, a.toString()).apply();
    }

    /** The shortcuts packed together with no gaps (saved back when that changed anything). */
    static List<String> compact(Context c) {
        List<String> all = load(c, 0);
        List<String> out = new ArrayList<>();
        for (String s : all) {
            if (!s.isEmpty()) {
                out.add(s);
            }
        }
        if (out.size() != all.size()) {
            save(c, out);
        }
        return out;
    }

    static void set(Context c, int slot, String key) {
        List<String> l = load(c, slot + 1);
        l.set(slot, key);
        save(c, l);
    }

    static boolean isEmpty(Context c) {
        for (String s : load(c, 0)) {
            if (!s.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** The name shown under a shortcut ("" when its app has gone). */
    static String label(Context c, String key) {
        ComponentName cn = component(key);
        if (cn != null) {
            return Catalog.labelOf(c, cn.getPackageName(), cn.getClassName());
        }
        String[] s = shortcut(key);
        return s == null ? "" : s[1];
    }

    /** The icon for a shortcut: the app's own icon, or a glass disc with a symbol. */
    static Bitmap icon(Context c, String key, int px, LPrefs.Look look) {
        ComponentName cn = component(key);
        if (cn != null) {
            return Icons.get(c, cn, px, look.shape, look.packHome);
        }
        String[] s = shortcut(key);
        return disc(c, s == null ? "?" : s[2], px);
    }

    private static final android.util.LruCache<String, Bitmap> DISCS = new android.util.LruCache<>(48);

    /** The round glass icon for a shortcut that is not an app; drawn once and kept, as the lists ask for it over and over. */
    static Bitmap disc(Context c, String glyph, int px) {
        String k = glyph + "|" + px + "|" + Skin.accent(c);
        Bitmap hit = DISCS.get(k);
        if (hit == null) {
            hit = drawDisc(c, glyph, px);
            DISCS.put(k, hit);
        }
        return hit;
    }

    private static Bitmap drawDisc(Context c, String glyph, int px) {
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        int accent = Skin.accent(c) | 0xFF000000;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float r = px / 2f - px * 0.04f;
        p.setShader(new RadialGradient(px * 0.38f, px * 0.3f, px * 0.75f,
                new int[]{Skin.mix(accent, 0xFFFFFFFF, 0.35f), accent, Skin.mix(accent, 0xFF000000, 0.35f)},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        cv.drawCircle(px / 2f, px / 2f, r, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, px * 0.02f));
        p.setColor(0x66FFFFFF);
        cv.drawCircle(px / 2f, px / 2f, r, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(px * 0.46f);
        p.setShadowLayer(px * 0.03f, 0, px * 0.02f, 0x66000000);
        float y = px / 2f - (p.descent() + p.ascent()) / 2f;
        cv.drawText(glyph, px / 2f, y, p);
        return b;
    }
}
