package com.glasslauncher;

import android.content.ComponentName;
import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The app drawer's categories (tabs) and which app is in which. */
final class Cats {
    /** One app's category, and whether it is taken out of the main Apps list. */
    static final class Assign {
        String cat;
        boolean hidden;
    }

    final List<String> names = new ArrayList<>();
    /** Categories that show as a folder in the Apps list instead of a tab. */
    final java.util.Set<String> folders = new java.util.HashSet<>();
    final Map<String, Assign> assign = new HashMap<>();

    static Cats load(Context c) {
        Cats k = new Cats();
        try {
            JSONObject o = new JSONObject(LPrefs.get(c).getString(LPrefs.K_CATS, "{}"));
            JSONArray n = o.optJSONArray("names");
            if (n != null) {
                for (int i = 0; i < n.length(); i++) {
                    k.names.add(n.getString(i));
                }
            }
            JSONArray fo = o.optJSONArray("folders");
            if (fo != null) {
                for (int i = 0; i < fo.length(); i++) {
                    if (k.names.contains(fo.getString(i))) {
                        k.folders.add(fo.getString(i));
                    }
                }
            }
            JSONObject a = o.optJSONObject("assign");
            if (a != null) {
                java.util.Iterator<String> it = a.keys();
                while (it.hasNext()) {
                    String key = it.next();
                    JSONObject v = a.getJSONObject(key);
                    Assign as = new Assign();
                    as.cat = v.optString("c");
                    as.hidden = v.optBoolean("h");
                    if (k.names.contains(as.cat)) {
                        k.assign.put(key, as);
                    }
                }
            }
        } catch (Exception e) {
            k.names.clear();
            k.assign.clear();
        }
        return k;
    }

    void save(Context c) {
        try {
            JSONObject o = new JSONObject();
            o.put("names", new JSONArray(names));
            o.put("folders", new JSONArray(folders));
            JSONObject a = new JSONObject();
            for (Map.Entry<String, Assign> e : assign.entrySet()) {
                JSONObject v = new JSONObject();
                v.put("c", e.getValue().cat);
                v.put("h", e.getValue().hidden);
                a.put(e.getKey(), v);
            }
            o.put("assign", a);
            LPrefs.get(c).edit().putString(LPrefs.K_CATS, o.toString()).apply();
        } catch (Exception ignored) {
            // keep the last saved version
        }
    }

    static String key(ComponentName cn) {
        return cn.flattenToString();
    }

    Assign of(ComponentName cn) {
        return assign.get(key(cn));
    }

    boolean add(String name) {
        name = name.trim();
        if (name.isEmpty() || names.contains(name) || name.equalsIgnoreCase("apps")) {
            return false;
        }
        names.add(name);
        return true;
    }

    boolean isFolder(String name) {
        return folders.contains(name);
    }

    /** Category names that are tabs along the top. */
    List<String> tabs() {
        List<String> t = new ArrayList<>(names);
        t.removeAll(folders);
        return t;
    }

    /** Category names that are folders in the Apps list, alphabetically. */
    List<String> folderList() {
        List<String> f = new ArrayList<>();
        for (String n : names) {
            if (folders.contains(n)) {
                f.add(n);
            }
        }
        java.util.Collections.sort(f, String::compareToIgnoreCase);
        return f;
    }

    void rename(String old, String now) {
        now = now.trim();
        if (now.isEmpty() || names.contains(now) || !names.contains(old)) {
            return;
        }
        names.set(names.indexOf(old), now);
        if (folders.remove(old)) {
            folders.add(now);
        }
        for (Assign a : assign.values()) {
            if (old.equals(a.cat)) {
                a.cat = now;
            }
        }
    }

    void delete(String name) {
        names.remove(name);
        folders.remove(name);
        java.util.Iterator<Assign> it = assign.values().iterator();
        while (it.hasNext()) {
            if (name.equals(it.next().cat)) {
                it.remove();
            }
        }
    }

    void set(ComponentName cn, String cat, boolean hidden) {
        if (cat == null) {
            assign.remove(key(cn));
            return;
        }
        Assign a = new Assign();
        a.cat = cat;
        a.hidden = hidden;
        assign.put(key(cn), a);
    }
}
