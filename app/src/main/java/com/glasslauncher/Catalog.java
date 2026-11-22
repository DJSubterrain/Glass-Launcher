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

    static List<AppInfo> load(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<AppInfo> out = new ArrayList<>();
        for (ResolveInfo r : pm.queryIntentActivities(main, 0)) {
            ComponentName cn = new ComponentName(r.activityInfo.packageName, r.activityInfo.name);
            CharSequence label = r.loadLabel(pm);
            out.add(new AppInfo(label == null ? cn.getPackageName() : label.toString(), cn));
        }
        Collections.sort(out, (a, b) -> a.label.toLowerCase(Locale.getDefault())
                .compareTo(b.label.toLowerCase(Locale.getDefault())));
        return out;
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
        try {
            PackageManager pm = c.getPackageManager();
            return pm.getActivityInfo(new ComponentName(pkg, cls), 0).loadLabel(pm).toString();
        } catch (Exception e) {
            return pkg;
        }
    }
}
