package com.glasslauncher;

import android.content.ComponentName;
import android.content.Context;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Counts how often each app is opened from the launcher, to pin the most used at the top of the drawer. */
final class Usage {
    private Usage() { }

    static void bump(Context c, ComponentName cn) {
        try {
            JSONObject o = new JSONObject(LPrefs.get(c).getString(LPrefs.K_USAGE, "{}"));
            String k = cn.flattenToString();
            o.put(k, o.optInt(k, 0) + 1);
            LPrefs.get(c).edit().putString(LPrefs.K_USAGE, o.toString()).apply();
        } catch (Exception ignored) {
            // losing one count does not matter
        }
    }

    /** The most used apps among the given ones, most used first, at most {@code n}. */
    static List<AppInfo> top(Context c, List<AppInfo> from, int n) {
        final JSONObject o;
        try {
            o = new JSONObject(LPrefs.get(c).getString(LPrefs.K_USAGE, "{}"));
        } catch (Exception e) {
            return new ArrayList<>();
        }
        List<AppInfo> used = new ArrayList<>();
        for (AppInfo a : from) {
            if (o.optInt(a.cn.flattenToString(), 0) > 0) {
                used.add(a);
            }
        }
        Collections.sort(used, (a, b) -> o.optInt(b.cn.flattenToString(), 0) - o.optInt(a.cn.flattenToString(), 0));
        return new ArrayList<>(used.subList(0, Math.min(n, used.size())));
    }
}
