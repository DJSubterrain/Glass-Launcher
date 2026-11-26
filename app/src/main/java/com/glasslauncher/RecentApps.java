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

    /** Android's own recent-task list, read with "dumpsys" once the DUMP permission has been granted over adb. Null if it cannot be read. */
    static String rawDump(Context c) {
        if (c.checkSelfPermission("android.permission.DUMP") != PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        java.lang.Process pr = null;
        try {
            ProcessBuilder pb = new ProcessBuilder("dumpsys", "activity", "recents");
            pb.redirectErrorStream(true);
            pr = pb.start();
            StringBuilder sb = new StringBuilder();
            try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(pr.getInputStream()))) {
                char[] buf = new char[8192];
                int n;
                while ((n = r.read(buf)) > 0 && sb.length() < 600000) {
                    sb.append(buf, 0, n);
                }
            }
            String all = sb.toString();
            try (java.io.FileWriter fw = new java.io.FileWriter(new java.io.File(c.getFilesDir(), "recents_dump.txt"))) {
                fw.write(all.length() > 200000 ? all.substring(0, 200000) : all);
            } catch (Exception ignored) {
                // only kept so it can be looked at
            }
            return all;
        } catch (Exception e) {
            return null;
        } finally {
            if (pr != null) {
                pr.destroy();
            }
        }
    }

    private static final java.util.regex.Pattern P_PKG = java.util.regex.Pattern.compile("\\bA=\\d+:([A-Za-z0-9_.]+)");
    private static final java.util.regex.Pattern P_REAL = java.util.regex.Pattern.compile("realActivity=([A-Za-z0-9_.]+)/");
    private static final java.util.regex.Pattern P_CMP = java.util.regex.Pattern.compile("cmp=([A-Za-z0-9_.]+)/");
    private static final java.util.regex.Pattern P_USER = java.util.regex.Pattern.compile("\\bU=(\\d+)");
    private static final java.util.regex.Pattern P_TYPE = java.util.regex.Pattern.compile("\\btype=(\\w+)");
    private static final java.util.regex.Pattern P_IDLE = java.util.regex.Pattern.compile("inactive for (\\d+)s");

    private static final java.util.regex.Pattern P_COMP = java.util.regex.Pattern.compile("mActivityComponent=([A-Za-z0-9_.]+)/");
    private static final java.util.regex.Pattern P_INFO = java.util.regex.Pattern.compile("realActivity=\\{([A-Za-z0-9_.]+)/");

    /** The tasks in the system's recents, newest first, as {package, time}; null if the list could not be read at all. */
    private static List<Map.Entry<String, Long>> systemTasks(Context c, Map<String, Long> logTimes) {
        String out = rawDump(c);
        if (out == null) {
            return null;
        }
        boolean blocks = out.contains("Recent #");
        if (!blocks && !out.contains("RecentTaskInfo #")) {
            return out.contains("RECENT TASKS") && !out.contains("Permission Denial")
                    ? new ArrayList<Map.Entry<String, Long>>() : null;
        }
        long now = System.currentTimeMillis();
        List<Map.Entry<String, Long>> res = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        if (blocks) {
            String[] parts = out.split("Recent #");
            for (int i = 1; i < parts.length; i++) {
                String b = parts[i];
                int visible = b.indexOf("Visible recent tasks");
                if (visible > 0) {
                    b = b.substring(0, visible);
                }
                int nl = b.indexOf('\n');
                String head = nl > 0 ? b.substring(0, nl) : b;
                java.util.regex.Matcher t = P_TYPE.matcher(head);
                if (t.find() && !"standard".equals(t.group(1))) {
                    continue;                       // the home screen and the system's own recents screen
                }
                java.util.regex.Matcher u = P_USER.matcher(b);
                if (u.find() && !"0".equals(u.group(1))) {
                    continue;                       // another profile
                }
                if (b.contains("Activities=[]")) {
                    continue;                       // nothing of it is open any more
                }
                String pkg = null;
                java.util.regex.Matcher m = P_COMP.matcher(b);
                if (m.find()) {
                    pkg = m.group(1);
                } else if ((m = P_REAL.matcher(b)).find()) {
                    pkg = m.group(1);
                } else if ((m = P_PKG.matcher(head)).find()) {
                    pkg = m.group(1);
                } else if ((m = P_CMP.matcher(b)).find()) {
                    pkg = m.group(1);
                }
                if (pkg == null || !seen.add(pkg)) {
                    continue;
                }
                long ts;
                java.util.regex.Matcher idle = P_IDLE.matcher(b);
                if (idle.find()) {
                    ts = now - Long.parseLong(idle.group(1)) * 1000L;
                } else {
                    Long l = logTimes.get(pkg);
                    ts = l == null ? 0L : l;
                }
                res.add(new java.util.AbstractMap.SimpleEntry<>(pkg, ts));
            }
        } else {
            // only the "visible recent tasks" part came back: it is in the same order, newest first
            java.util.regex.Matcher m = P_INFO.matcher(out);
            while (m.find()) {
                String pkg = m.group(1);
                if (seen.add(pkg)) {
                    Long l = logTimes.get(pkg);
                    res.add(new java.util.AbstractMap.SimpleEntry<>(pkg, l == null ? 0L : l));
                }
            }
        }
        return res;
    }

    /** True when the last list came from Android's own recents rather than the usage log. */
    static volatile boolean fromSystem;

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
            List<Map.Entry<String, Long>> sys = systemTasks(c, last);
            fromSystem = sys != null;
            exact = sawDestroyed || sys != null;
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
            if (sys != null) {
                order = sys;                        // Android's own list, already newest first
            }
            for (Map.Entry<String, Long> en : order) {
                String pkg = en.getKey();
                if (out.size() >= max) {
                    break;
                }
                if (pkg.equals(c.getPackageName()) || pkg.equals("com.android.systemui")) {
                    continue;
                }
                if (sys == null && (!alive.contains(pkg) || en.getValue() < cutoff)) {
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
            String sysInfo;
            if (c.checkSelfPermission("android.permission.DUMP") != PackageManager.PERMISSION_GRANTED) {
                sysInfo = "DUMP permission: not granted, so Android's own recents list is not used.\n\n";
            } else {
                String raw = rawDump(c);
                List<Map.Entry<String, Long>> st = systemTasks(c, new HashMap<String, Long>());
                StringBuilder sb2 = new StringBuilder("DUMP permission: granted. Android's recents list: ");
                sb2.append(st == null ? "could not be read" : st.size() + " apps");
                if (st != null) {
                    for (Map.Entry<String, Long> en : st) {
                        sb2.append("\n  ").append(en.getKey());
                    }
                }
                if ((st == null || st.isEmpty()) && raw != null) {
                    sb2.append("\n\nReceived ").append(raw.length()).append(" characters. The start of it:\n")
                            .append(raw.substring(0, Math.min(raw.length(), 1500)));
                }
                sysInfo = sb2.append("\n\n").toString();
            }
            return sysInfo + "Last 24 hours: " + total + " events, " + res + " screens opened, " + stop + " stopped, " + destroyed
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
