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

    /** Forget the remembered labels (an app was installed, updated or removed). */
    static void invalidate() {
        LABELS.clear();
    }

    static List<AppInfo> load(Context c) {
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
                }
            }
            out.add(new AppInfo(name, cn));
        }
        Collections.sort(out, (a, b) -> a.lower.compareTo(b.lower));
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
