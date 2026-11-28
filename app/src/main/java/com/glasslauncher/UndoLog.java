package com.glasslauncher;

import android.content.SharedPreferences;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Remembers what each change on the settings pages replaced, so the Undo button can put it back. Settings changed
 * together (a theme being applied) or one after another on the same control (a slider being dragged) count as one change.
 */
final class UndoLog {
    private UndoLog() { }

    private static final int MAX = 40;
    private static final long SAME_BURST_MS = 150;
    private static final long SAME_KEY_MS = 1500;

    private static final class Entry {
        final Map<String, Object> old = new LinkedHashMap<>();   // key -> value before (null = it was not set)
        long last;
        String lastKey;
    }

    private static final ArrayList<Entry> STACK = new ArrayList<>();
    private static Map<String, Object> snap = new HashMap<>();

    /** Takes the settings as they are now as the starting point, without making them undoable. */
    static void sync(SharedPreferences p) {
        snap = new HashMap<>(p.getAll());
    }

    /** Called when a setting was written. */
    static void onChanged(SharedPreferences p, String key) {
        if (key == null) {
            sync(p);
            return;
        }
        Object now = p.getAll().get(key);
        Object before = snap.get(key);
        if (LPrefs.K_REV.equals(key) || (before == null ? now == null : before.equals(now))) {
            put(key, now);
            return;
        }
        long t = SystemClock.uptimeMillis();
        Entry top = STACK.isEmpty() ? null : STACK.get(STACK.size() - 1);
        if (top != null && (t - top.last < SAME_BURST_MS || (key.equals(top.lastKey) && t - top.last < SAME_KEY_MS))) {
            if (!top.old.containsKey(key)) {
                top.old.put(key, before);
            }
        } else {
            top = new Entry();
            top.old.put(key, before);
            STACK.add(top);
            if (STACK.size() > MAX) {
                STACK.remove(0);
            }
        }
        top.last = t;
        top.lastKey = key;
        put(key, now);
    }

    private static void put(String key, Object v) {
        if (v == null) {
            snap.remove(key);
        } else {
            snap.put(key, v);
        }
    }

    static boolean canUndo() {
        return !STACK.isEmpty();
    }

    /** Puts back what the last change replaced. Returns false when there is nothing to undo. */
    @SuppressWarnings("unchecked")
    static boolean undo(SharedPreferences p) {
        if (STACK.isEmpty()) {
            return false;
        }
        Entry e = STACK.remove(STACK.size() - 1);
        SharedPreferences.Editor ed = p.edit();
        for (Map.Entry<String, Object> kv : e.old.entrySet()) {
            String k = kv.getKey();
            Object v = kv.getValue();
            put(k, v);           // so the change listener sees nothing new
            if (v == null) {
                ed.remove(k);
            } else if (v instanceof Boolean) {
                ed.putBoolean(k, (Boolean) v);
            } else if (v instanceof Integer) {
                ed.putInt(k, (Integer) v);
            } else if (v instanceof Long) {
                ed.putLong(k, (Long) v);
            } else if (v instanceof Float) {
                ed.putFloat(k, (Float) v);
            } else if (v instanceof String) {
                ed.putString(k, (String) v);
            } else if (v instanceof Set) {
                ed.putStringSet(k, (Set<String>) v);
            }
        }
        ed.apply();
        return true;
    }
}
