package com.glasslauncher;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Saves and loads what is on the home screen. */
final class Store {
    private Store() { }

    static List<Item> load(Context c) {
        List<Item> out = new ArrayList<>();
        String s = LPrefs.get(c).getString(LPrefs.K_LAYOUT, "[]");
        try {
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length(); i++) {
                out.add(Item.fromJson(a.getJSONObject(i)));
            }
        } catch (Exception e) {
            // a damaged layout is treated as empty rather than crashing the home screen
            out.clear();
        }
        return out;
    }

    static void save(Context c, List<Item> items) {
        try {
            JSONArray a = new JSONArray();
            for (Item i : items) {
                a.put(i.toJson());
            }
            LPrefs.get(c).edit().putString(LPrefs.K_LAYOUT, a.toString()).apply();
        } catch (Exception e) {
            // keep the last saved layout
        }
    }

    static long nextId(Context c) {
        SharedPreferences p = LPrefs.get(c);
        long id = p.getLong(LPrefs.K_NEXT_ID, 1);
        p.edit().putLong(LPrefs.K_NEXT_ID, id + 1).apply();
        return id;
    }

    static int pages(Context c) {
        return Math.max(1, LPrefs.get(c).getInt(LPrefs.K_PAGES, 1));
    }

    static void setPages(Context c, int n) {
        LPrefs.get(c).edit().putInt(LPrefs.K_PAGES, Math.max(1, n)).apply();
    }

    /** True if the area is free on that page (or dock), ignoring one item. */
    static boolean fits(List<Item> items, int container, int page, int x, int y, int sx, int sy,
                        int cols, int rows, Item ignore) {
        if (x < 0 || y < 0 || x + sx > cols || y + sy > rows) {
            return false;
        }
        for (Item i : items) {
            if (i == ignore || i.container != container) {
                continue;
            }
            if (i.page != page) {
                continue;      // home pages and dock pages are separate: only the same page counts
            }
            if (x < i.x + i.spanX && i.x < x + sx && y < i.y + i.spanY && i.y < y + sy) {
                return false;
            }
        }
        return true;
    }

    /** The free spot nearest to (x, y), or null if the page has no room. */
    static int[] nearestFree(List<Item> items, int container, int page, int x, int y, int sx, int sy,
                             int cols, int rows, Item ignore) {
        int[] best = null;
        int bestD = Integer.MAX_VALUE;
        for (int yy = 0; yy + sy <= rows; yy++) {
            for (int xx = 0; xx + sx <= cols; xx++) {
                if (fits(items, container, page, xx, yy, sx, sy, cols, rows, ignore)) {
                    int d = (xx - x) * (xx - x) + (yy - y) * (yy - y);
                    if (d < bestD) {
                        bestD = d;
                        best = new int[]{xx, yy};
                    }
                }
            }
        }
        return best;
    }
}
