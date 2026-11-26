package com.glasslauncher;

import android.app.ActivityManager;
import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Process;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The apps used lately, newest first. Android keeps the real recents list to itself, so this is built from the usage log
 * (which needs the "usage access" switch in Settings) and is closed with killBackgroundProcesses, which any app may call.
 */
final class RecentApps {
    private RecentApps() { }

    static final class Entry {
        final String pkg;
        final ComponentName cn;
        final String label;
        final long last;
        /** What the app last looked like, if previews are on and one has been saved. Read off the main thread. */
        android.graphics.Bitmap shot;

        Entry(String pkg, ComponentName cn, String label, long last) {
            this.pkg = pkg;
            this.cn = cn;
            this.label = label;
            this.last = last;
        }
    }

    static boolean hasAccess(Context c) {
        try {
            AppOpsManager ops = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
            int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** What the list was last closed at, per package: an app is shown again only once it has been used after that. */
    private static Map<String, Long> closedAt(Context c) {
        Map<String, Long> out = new HashMap<>();
        try {
            JSONObject o = new JSONObject(LPrefs.get(c).getString(LPrefs.K_REC_CLOSED, "{}"));
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                out.put(k, o.optLong(k, 0L));
            }
        } catch (Exception ignored) {
            // an unreadable record just means nothing is hidden
        }
        return out;
    }

    private static void saveClosed(Context c, Map<String, Long> m) {
        try {
            JSONObject o = new JSONObject();
            long keep = System.currentTimeMillis() - 2L * 24 * 3600 * 1000;
            for (Map.Entry<String, Long> e : m.entrySet()) {
                if (e.getValue() > keep) {
                    o.put(e.getKey(), e.getValue());
                }
            }
            LPrefs.get(c).edit().putString(LPrefs.K_REC_CLOSED, o.toString()).apply();
        } catch (Exception ignored) {
            // forgetting one closed app is harmless
        }
    }

    /** True when the last read of the usage log included "activity destroyed" events, so the list could drop apps that were closed. */
    static volatile boolean exact;

    private static final int EV_RESUMED = 1;
    private static final int EV_STOPPED = 23;
    private static final int EV_DESTROYED = 24;
    private static final int EV_SHUTDOWN = 26;
    private static final int EV_STARTUP = 27;

    /**
     * The apps that still have a screen open somewhere in the background, newest first, at most {@code max}. Android does not tell
     * a launcher which apps are running, so this follows the usage log: an app counts as open from the moment one of its screens is
     * shown until its log says that screen was destroyed (swiped away in the system's own recents, or finished). A restart of the
     * phone clears everything. Empty if there is no usage access or nothing is open.
     */
    static List<Entry> load(Context c, int max) {
        List<Entry> out = new ArrayList<>();
        if (!hasAccess(c)) {
            return out;
        }
        try {
            if (LPrefs.get(c).getInt("rec_shot_ver", 0) < 2) {
                Previews.clear(c);                  // 0.25.0 sometimes saved a picture of the home screen under an app's name
                LPrefs.get(c).edit().putInt("rec_shot_ver", 2).apply();
            }
            UsageStatsManager usm = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
            long now = System.currentTimeMillis();
            UsageEvents ev = usm.queryEvents(now - 3L * 24 * 3600 * 1000, now);
            Map<String, Long> last = new HashMap<>();             // package -> when one of its screens last came to the front
            java.util.Set<String> open = new java.util.HashSet<>();   // "package/screen" of screens not yet destroyed
            boolean sawDestroyed = false;
            UsageEvents.Event e = new UsageEvents.Event();
            while (ev != null && ev.hasNextEvent()) {
                ev.getNextEvent(e);
                int t = e.getEventType();
                String pkg = e.getPackageName();
                if (t == EV_STARTUP || t == EV_SHUTDOWN) {
                    open.clear();
                    last.clear();
                    continue;
                }
                if (pkg == null) {
                    continue;
                }
                String key = pkg + "/" + e.getClassName();
                if (t == EV_RESUMED) {
                    open.add(key);
                    Long old = last.get(pkg);
                    if (old == null || e.getTimeStamp() > old) {
                        last.put(pkg, e.getTimeStamp());
                    }
                } else if (t == EV_STOPPED || t == 2) {
                    open.add(key);
                } else if (t == EV_DESTROYED) {
                    sawDestroyed = true;
                    open.remove(key);
                }
            }
            exact = sawDestroyed;
            java.util.Set<String> alive = new java.util.HashSet<>();
            for (String k : open) {
                alive.add(k.substring(0, k.indexOf('/')));
            }
            // without "destroyed" events nothing can be told apart from an app closed long ago, so only recent use counts
            long cutoff = sawDestroyed ? 0L : now - 12L * 3600 * 1000;
            boolean shots = LPrefs.get(c).getBoolean(LPrefs.K_REC_SHOT, false);
            Map<String, Long> closed = closedAt(c);
            PackageManager pm = c.getPackageManager();
            List<Map.Entry<String, Long>> order = new ArrayList<>(last.entrySet());
            Collections.sort(order, (a, b) -> Long.compare(b.getValue(), a.getValue()));
            for (Map.Entry<String, Long> en : order) {
                String pkg = en.getKey();
                if (out.size() >= max) {
                    break;
                }
                if (pkg.equals(c.getPackageName()) || pkg.equals("com.android.systemui")) {
                    continue;
                }
                if (!alive.contains(pkg) || en.getValue() < cutoff) {
                    continue;
                }
                Long closedTime = closed.get(pkg);
                if (closedTime != null && en.getValue() <= closedTime) {
                    continue;
                }
                Intent probe = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg);
                List<ResolveInfo> ri = pm.queryIntentActivities(probe, 0);
                if (ri == null || ri.isEmpty()) {
                    continue;                       // not something with an icon in a launcher (a service, a keyboard...)
                }
                ComponentName cn = new ComponentName(pkg, ri.get(0).activityInfo.name);
                Entry ne = new Entry(pkg, cn, String.valueOf(ri.get(0).loadLabel(pm)), en.getValue());
                if (shots) {
                    ne.shot = Previews.load(c, pkg);
                }
                out.add(ne);
            }
        } catch (RuntimeException ex) {
            DebugLog.add(c, "RecentApps.load", ex);
        }
        return out;
    }

    /**
     * The app in front right now according to the usage log, and when it came to the front: {package, millis}, or null if none
     * can be told (screen off, or no usage access). Used to make sure a screenshot really is of that app.
     */
    static String[] foreground(Context c) {
        if (!hasAccess(c)) {
            return null;
        }
        try {
            UsageStatsManager usm = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
            long now = System.currentTimeMillis();
            UsageEvents ev = usm.queryEvents(now - 20000L, now);
            String fg = null;
            long since = 0;
            UsageEvents.Event e = new UsageEvents.Event();
            while (ev != null && ev.hasNextEvent()) {
                ev.getNextEvent(e);
                int t = e.getEventType();
                if (t == EV_RESUMED) {
                    fg = e.getPackageName();
                    since = e.getTimeStamp();
                } else if ((t == 2 || t == EV_STOPPED) && e.getPackageName() != null && e.getPackageName().equals(fg)) {
                    fg = null;
                }
            }
            if (fg == null) {
                return null;
            }
            return new String[]{fg, String.valueOf(now - since)};
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** What the usage log shows over the last day, for the settings page: how many of each kind of event the phone reports. */
    static String diagnose(Context c) {
        if (!hasAccess(c)) {
            return "Usage access is not allowed yet.";
        }
        try {
            UsageStatsManager usm = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
            long now = System.currentTimeMillis();
            UsageEvents ev = usm.queryEvents(now - 24L * 3600 * 1000, now);
            int total = 0;
            int res = 0;
            int stop = 0;
            int destroyed = 0;
            UsageEvents.Event e = new UsageEvents.Event();
            while (ev != null && ev.hasNextEvent()) {
                ev.getNextEvent(e);
                total++;
                int t = e.getEventType();
                if (t == EV_RESUMED) {
                    res++;
                } else if (t == EV_STOPPED) {
                    stop++;
                } else if (t == EV_DESTROYED) {
                    destroyed++;
                }
            }
            return "Last 24 hours: " + total + " events, " + res + " screens opened, " + stop + " stopped, " + destroyed
                    + " destroyed. " + (destroyed > 0 ? "Closed apps can be told apart from open ones."
                    : "Your phone does not report closed screens to the launcher, so the list shows recently used apps.");
        } catch (RuntimeException ex) {
            return "Could not read the usage log: " + ex.getMessage();
        }
    }

    /** Stops the app's background processes and hides it from the list until it is used again. */
    static void close(Context c, String pkg) {
        try {
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            am.killBackgroundProcesses(pkg);
        } catch (RuntimeException ex) {
            DebugLog.add(c, "RecentApps.close " + pkg, ex);
        }
        Previews.delete(c, pkg);
        Map<String, Long> m = closedAt(c);
        m.put(pkg, System.currentTimeMillis());
        saveClosed(c, m);
    }

    static String ago(long then) {
        long mins = Math.max(0, (System.currentTimeMillis() - then) / 60000L);
        if (mins < 1) {
            return "Just now";
        }
        if (mins < 60) {
            return mins + " min ago";
        }
        long hrs = mins / 60;
        return hrs + (hrs == 1 ? " hr ago" : " hrs ago");
    }
}
