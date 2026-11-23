package com.glasslauncher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** The list of installed apps. */
final class Catalog {
    private Catalog() { }

    /** App labels as the system gave them: reading each from its package is the slow part of loading the list. */
    private static final java.util.Map<String, String> LABELS = new java.util.concurrent.ConcurrentHashMap<>();
    private static boolean restored;

    private static java.io.File cacheFile(Context c) {
        return new java.io.File(c.getApplicationContext().getFilesDir(), "labels.cache");
    }

    /** Reads the labels remembered by the last run, so a cold start (after boot, say) need not read every app's name again. */
    private static synchronized void restore(Context c) {
        if (restored) {
            return;
        }
        restored = true;
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(
                new java.io.FileInputStream(cacheFile(c)), "UTF-8"))) {
            String head = r.readLine();
            if (head == null || !head.equals(Locale.getDefault().toLanguageTag())) {
                return;         // another language: the names may differ
            }
            String line;
            while ((line = r.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab > 0) {
                    LABELS.put(line.substring(0, tab), line.substring(tab + 1));
                }
            }
        } catch (java.io.IOException | RuntimeException ignored) {
            LABELS.clear();
        }
    }

    private static synchronized void save(Context c) {
        try (java.io.Writer w = new java.io.OutputStreamWriter(new java.io.FileOutputStream(cacheFile(c)), "UTF-8")) {
            w.write(Locale.getDefault().toLanguageTag());
            w.write('\n');
            for (java.util.Map.Entry<String, String> e : LABELS.entrySet()) {
                w.write(e.getKey());
                w.write('\t');
                w.write(e.getValue().replace('\n', ' ').replace('\t', ' '));
                w.write('\n');
            }
        } catch (java.io.IOException ignored) {
            // the names are simply read again next time
        }
    }

    /** Forget the remembered labels (an app was installed, updated or removed). */
    static void invalidate() {
        LABELS.clear();
        restored = true;
    }

    /**
     * Reads every app's name afresh on a background thread and, if any differs from what was remembered (an app was
     * updated while the launcher was not running), remembers the new ones and calls {@code changed}.
     */
    static void verify(final Context c, final Runnable changed) {
        final Context app = c.getApplicationContext();
        Thread t = new Thread(() -> {
            PackageManager pm = app.getPackageManager();
            Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            boolean differs = false;
            java.util.Map<String, String> fresh = new java.util.HashMap<>();
            for (ResolveInfo r : pm.queryIntentActivities(main, 0)) {
                String key = new ComponentName(r.activityInfo.packageName, r.activityInfo.name).flattenToShortString();
                CharSequence l = r.loadLabel(pm);
                String name = l == null ? r.activityInfo.packageName : l.toString();
                fresh.put(key, name);
                if (!name.equals(LABELS.get(key))) {
                    differs = true;
                }
            }
            if (differs) {
                LABELS.putAll(fresh);
                save(app);
                changed.run();
            }
        }, "labels-verify");
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    static List<AppInfo> load(Context c) {
        restore(c);
        boolean fresh = false;
        PackageManager pm = c.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<AppInfo> out = new ArrayList<>();
        for (ResolveInfo r : pm.queryIntentActivities(main, 0)) {
            ComponentName cn = new ComponentName(r.activityInfo.packageName, r.activityInfo.name);
            String custom = Tweaks.name(c, cn);
            String name = custom;
            if (name == null) {
                String key = cn.flattenToShortString();
                name = LABELS.get(key);
                if (name == null) {
                    CharSequence label = r.loadLabel(pm);
                    name = label == null ? cn.getPackageName() : label.toString();
                    LABELS.put(key, name);
                    fresh = true;
                }
            }
            out.add(new AppInfo(name, cn));
        }
        Collections.sort(out, (a, b) -> a.lower.compareTo(b.lower));
        if (fresh) {
            final Context app = c.getApplicationContext();
            new Thread(() -> save(app), "labels-save").start();
        }
        return out;
    }

    /** The launcher activity to use for pkg/cls: itself if launchable, else the package's first one, else null. */
    static ComponentName launchable(Context c, String pkg, String cls) {
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg);
        ComponentName first = null;
        for (ResolveInfo r : c.getPackageManager().queryIntentActivities(q, 0)) {
            if (r.activityInfo.name.equals(cls)) {
                return new ComponentName(pkg, cls);
            }
            if (first == null) {
                first = new ComponentName(r.activityInfo.packageName, r.activityInfo.name);
            }
        }
        return first;
    }

    static boolean exists(Context c, String pkg, String cls) {
        try {
            c.getPackageManager().getActivityInfo(new ComponentName(pkg, cls), 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    static String labelOf(Context c, String pkg, String cls) {
        String custom = Tweaks.name(c, new ComponentName(pkg, cls));
        if (custom != null) {
            return custom;
        }
        return originalLabel(c, pkg, cls);
    }

    /** The name the app gives itself, ignoring any rename. */
    static String originalLabel(Context c, String pkg, String cls) {
        try {
            PackageManager pm = c.getPackageManager();
            return pm.getActivityInfo(new ComponentName(pkg, cls), 0).loadLabel(pm).toString();
        } catch (Exception e) {
            return pkg;
        }
    }
}
