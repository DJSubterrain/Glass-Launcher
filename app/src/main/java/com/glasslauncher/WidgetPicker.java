package com.glasslauncher;

import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A list of the widgets that can be added. */
final class WidgetPicker {
    interface Listener {
        void picked(AppWidgetProviderInfo info);
    }

    private WidgetPicker() { }

    static void show(Context c, Listener l) {
        show(c, "Add a widget", l);
    }

    /** The installed widget with this provider, or null. */
    static AppWidgetProviderInfo find(Context c, String pkg, String cls) {
        for (AppWidgetProviderInfo i : AppWidgetManager.getInstance(c).getInstalledProviders()) {
            if (i.provider.getPackageName().equals(pkg) && i.provider.getClassName().equals(cls)) {
                return i;
            }
        }
        return null;
    }

    static void show(Context c, String title, Listener l) {
        final AppWidgetManager mgr = AppWidgetManager.getInstance(c);
        final List<AppWidgetProviderInfo> infos = new ArrayList<>(mgr.getInstalledProviders());
        final android.content.pm.PackageManager pm = c.getPackageManager();
        Collections.sort(infos, (a, b) -> name(c, a).compareToIgnoreCase(name(c, b)));
        String[] names = new String[infos.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = name(c, infos.get(i));
        }
        new AlertDialog.Builder(c)
                .setTitle(title)
                .setItems(names, (d, which) -> l.picked(infos.get(which)))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static String name(Context c, AppWidgetProviderInfo info) {
        String app;
        try {
            android.content.pm.PackageManager pm = c.getPackageManager();
            app = pm.getApplicationLabel(pm.getApplicationInfo(info.provider.getPackageName(), 0)).toString();
        } catch (Exception e) {
            app = info.provider.getPackageName();
        }
        String w = info.loadLabel(c.getPackageManager());
        return w == null || w.equalsIgnoreCase(app) ? app : app + " – " + w;
    }
}
