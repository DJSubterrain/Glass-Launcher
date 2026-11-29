package com.glasslauncher;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Reads a Nova Launcher backup (.novabackup) and sets this launcher up the same way. */
final class NovaImport {
    private NovaImport() { }

    private static final int DESKTOP = -100;
    private static final int DOCK = -101;

    static String run(Context c, Uri uri) throws Exception {
        File dbFile = new File(c.getCacheDir(), "nova-import.db");
        String xml = null;
        boolean haveDb = false;
        try (InputStream in = c.getContentResolver().openInputStream(uri);
             ZipInputStream zip = new ZipInputStream(in)) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                String n = e.getName();
                if (n.endsWith("nova.db")) {
                    try (FileOutputStream out = new FileOutputStream(dbFile)) {
                        copy(zip, out);
                    }
                    haveDb = true;
                } else if (n.endsWith("nova.xml")) {
                    java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
                    copy(zip, b);
                    xml = b.toString("UTF-8");
                }
            }
        }
        if (!haveDb) {
            throw new IllegalStateException("That file is not a Nova backup (no nova.db inside).");
        }
        Map<String, String> pr = xml == null ? new HashMap<String, String>() : parsePrefs(xml);
        StringBuilder report = new StringBuilder();
        SQLiteDatabase db = SQLiteDatabase.openDatabase(dbFile.getPath(), null, SQLiteDatabase.OPEN_READONLY);
        try {
            SharedPreferences.Editor ed = LPrefs.get(c).edit();
            applySettings(c, pr, ed, report);
            importGestures(c, pr, ed, report);
            Look look = new Look(pr);
            importLayout(c, db, look, ed, report);
            importDrawer(c, db, report);
            ed.putBoolean(LPrefs.K_SEEDED, true);
            ed.apply();
        } finally {
            db.close();
            //noinspection ResultOfMethodCallIgnored
            dbFile.delete();
        }
        LPrefs.bump(c);
        return report.toString().trim();
    }

    private static final class Look {
        final int cols;
        final int rows;
        final int dock;

        Look(Map<String, String> pr) {
            cols = LPrefs.clamp(num(pr.get("desktop_grid_cols"), 5), 3, 10);
            rows = LPrefs.clamp(num(pr.get("desktop_grid_rows"), 6), 3, 14);
            dock = LPrefs.clamp(num(pr.get("dock_grid_cols"), 5), 3, 6);
        }
    }

    // ---------------------------------------------------------------- settings

    private static void applySettings(Context c, Map<String, String> pr, SharedPreferences.Editor ed, StringBuilder rep) {
        Look l = new Look(pr);
        ed.putInt(LPrefs.K_COLS, l.cols).putInt(LPrefs.K_ROWS, l.rows).putInt(LPrefs.K_DOCK, l.dock);
        ed.putInt(LPrefs.K_DRAWER_COLS, LPrefs.clamp(num(pr.get("drawer_app_grid_cols"), 4), 3, 6));
        ed.putInt(LPrefs.K_DRAWER_ROWS, LPrefs.clamp(num(pr.get("drawer_app_grid_rows"), 5), 3, 8));
        String[] d = specs(pr.get("desktop_cellspecs"));
        if (d != null) {
            ed.putInt(LPrefs.K_ICON, LPrefs.clamp(Math.round(fl(d[0], 1f) * 100), 40, 200));
            ed.putBoolean(LPrefs.K_LABELS, Boolean.parseBoolean(d[1]));
            ed.putInt(LPrefs.K_LABEL_SP, LPrefs.clamp(Math.round(fl(d[2], 11f)), 8, 16));
        }
        String[] dk = specs(pr.get("dock_cellspecs"));
        if (dk != null) {
            ed.putInt(LPrefs.K_ICON_DOCK, LPrefs.clamp(Math.round(fl(dk[0], 1f) * 100), 40, 200));
        }
        String[] w = specs(pr.get("drawer_cellspecs"));
        if (w != null) {
            ed.putBoolean(LPrefs.K_LABELS_DRAWER, Boolean.parseBoolean(w[1]));
            ed.putInt(LPrefs.K_LABEL_SP_DRAWER, LPrefs.clamp(Math.round(fl(w[2], 12f)), 8, 18));
        }
        if (pr.containsKey("dock_enable")) {
            ed.putBoolean(LPrefs.K_DOCK_SHOW, Boolean.parseBoolean(pr.get("dock_enable")));
        }
        String reshape = pr.get("adaptive_icon_reshape");
        String shape = pr.get("adaptive_icon_shape");
        int s = 0;
        if (reshape != null && !"OFF".equals(reshape) && shape != null) {
            s = "CIRCLE".equals(shape) ? 1 : "SQUIRCLE".equals(shape) ? 2 : "ROUNDED_SQUARE".equals(shape) ? 3
                    : "SQUARE".equals(shape) ? 4 : 0;
        }
        ed.putInt(LPrefs.K_SHAPE, s);
        String pack = pr.get("theme_icon_pack");
        if (pack != null) {
            String[] f = pack.split(":");
            if (f.length >= 3 && IconPack.list(c).containsKey(f[2])) {
                ed.putString(LPrefs.K_PACK_HOME, f[2]).putString(LPrefs.K_PACK_DRAWER, f[2]);
                ed.putInt(LPrefs.K_ICON_MODE, 3);
                rep.append("Icon pack: ").append(f[0]).append("\n");
            } else if (f.length >= 3) {
                rep.append("Icon pack ").append(f[0]).append(" is not installed, so system icons are used.\n");
            }
        }
        rep.append("Grid: ").append(l.cols).append(" x ").append(l.rows).append(", dock ").append(l.dock).append("\n");
    }

    // ---------------------------------------------------------------- gestures

    /** Nova key, then the Pinnacle Launcher gesture id. A gesture missing from the backup is left as it is. */
    private static final String[][] GESTURE_KEYS = {
            {"gesture_swipe_up", "swipe_up"},
            {"gesture_swipe_down", "swipe_down"},
            {"gesture_swipe_left", "swipe_left"},
            {"gesture_swipe_right", "swipe_right"},
            {"gesture_double_tap", "double_tap"},
            {"gesture_double_tap_swipe_up", "dt_up"},
            {"gesture_double_tap_swipe_down", "dt_down"},
            {"gesture_two_finger_scroll_up", "two_up"},
            {"gesture_two_finger_scroll_down", "two_down"},
            {"gesture_pinch", "pinch_in"},
            {"gesture_pinch_out", "pinch_out"},
            {"gesture_rotate_ccw", "rot_ccw"},
            {"gesture_rotate_cw", "rot_cw"},
            {"home_button_intent", "home"},
    };

    private static void importGestures(Context c, Map<String, String> pr, SharedPreferences.Editor ed, StringBuilder rep) {
        int done = 0;
        List<String> skipped = new ArrayList<>();
        for (String[] k : GESTURE_KEYS) {
            String raw = pr.get(k[0]);
            if (raw == null || raw.trim().isEmpty()) {
                continue;
            }
            String act = gestureAction(c, raw);
            if (act == null) {
                int i = raw.indexOf("$#");
                skipped.add((i > 0 ? raw.substring(0, i) : raw) + " (" + k[1] + ")");
                continue;
            }
            ed.putString(GestureMap.key(k[1]), act);
            done++;
        }
        if (done > 0) {
            rep.append("Gestures: ").append(done).append(" brought over.\n");
        }
        for (String s : skipped) {
            rep.append("Gesture action not available here, left as it was: ").append(s).append("\n");
        }
    }

    /** Turns one of Nova's gesture actions into a Pinnacle Launcher action, or null if there is no match. */
    private static String gestureAction(Context c, String raw) {
        int i = raw.indexOf("$#");
        String label = i > 0 ? raw.substring(0, i) : "";
        String uri = i >= 0 ? raw.substring(i + 1) : raw;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("S\\.LAUNCHER_ACTION=([A-Z_]+)").matcher(uri);
        if (m.find()) {
            switch (m.group(1)) {
                case "APP_DRAWER":
                    return "nova:drawer";
                case "EXPAND_STATUS_BAR":
                    return "nova:notifications";
                case "EXPAND_QUICK_SETTINGS":
                case "EXPAND_SETTINGS_PANEL":
                    return "nova:quick";
                case "SHOW_RECENT_APPS":
                    return "nova:recents";
                case "SCREEN_OFF":
                    return "nova:lock";
                case "APP_SEARCH":
                case "SEARCH":
                    return "nova:search";
                case "SHOW_PREVIEWS":
                    return "nova:previews";
                case "ASSISTANT":
                case "VOICE_SEARCH":
                    return "nova:assistant";
                case "TOGGLE_STATUS_BAR":
                    return "nova:statusbar";
                case "TOGGLE_DOCK":
                    return "nova:dock";
                case "DEFAULT_PAGE":
                    return "nova:defpage";
                default:
                    return null;
            }
        }
        if (uri.contains("preferences.SettingsActivity")) {
            return "nova:settings";
        }
        if (uri.contains("com.teslacoilsw.launcher")) {
            return null;
        }
        try {
            android.content.Intent in = android.content.Intent.parseUri(uri, 0);
            ComponentName cn = in.getComponent();
            if (cn != null && android.content.Intent.ACTION_MAIN.equals(in.getAction())
                    && Catalog.exists(c, cn.getPackageName(), cn.getClassName())) {
                return "app:" + cn.getPackageName() + "/" + cn.getClassName();
            }
            if (in.getAction() != null || cn != null) {
                return "short:" + (label.isEmpty() ? "Shortcut" : label.replace('\n', ' ')) + "\n" + in.toUri(0);
            }
        } catch (Exception ignored) {
            // not something we can open
        }
        return null;
    }

    // ---------------------------------------------------------------- home screen and dock

    private static void importLayout(Context c, SQLiteDatabase db, Look look, SharedPreferences.Editor ed, StringBuilder rep) {
        List<Item> items = new ArrayList<>();
        int pages = 1;
        int apps = 0;
        int missing = 0;
        int dockPages = 1;
        List<String> widgets = new ArrayList<>();
        long id = LPrefs.get(c).getLong(LPrefs.K_NEXT_ID, 1);
        Cursor q = db.rawQuery("select title,intent,container,screen,cellX,cellY,spanX,spanY,itemType,appWidgetProvider "
                + "from favorites where container in (" + DESKTOP + "," + DOCK + ") order by container,screen,cellY,cellX", null);
        try {
            while (q.moveToNext()) {
                int container = q.getInt(2);
                int screen = q.getInt(3);
                int type = q.getInt(8);
                if (type == 4) {
                    String prov = q.getString(9);
                    ComponentName pc = prov == null || prov.contains("#custom-widget") ? null : splitComponent(prov);
                    if (container == DESKTOP && pc != null) {
                        Item ph = new Item();
                        ph.id = id++;
                        ph.type = Item.PLACEHOLDER;
                        ph.pkg = pc.getPackageName();
                        ph.cls = pc.getClassName().startsWith(".") ? ph.pkg + pc.getClassName() : pc.getClassName();
                        ph.name = widgetName(c, pc);
                        ph.container = Item.HOME;
                        ph.page = screen;
                        ph.spanX = LPrefs.clamp((int) Math.round(q.getDouble(6)), 1, look.cols);
                        ph.spanY = LPrefs.clamp((int) Math.round(q.getDouble(7)), 1, look.rows);
                        ph.x = LPrefs.clamp((int) Math.round(q.getDouble(4)), 0, look.cols - ph.spanX);
                        ph.y = LPrefs.clamp((int) Math.round(q.getDouble(5)), 0, look.rows - ph.spanY);
                        items.add(ph);
                        widgets.add(ph.name);
                        pages = Math.max(pages, screen + 1);
                    }
                    continue;
                }
                if (type != 0) {
                    continue;
                }
                ComponentName cn = component(q.getString(1));
                if (cn != null) {
                    cn = Catalog.launchable(c, cn.getPackageName(), cn.getClassName());
                }
                if (cn == null) {
                    missing++;
                    continue;
                }
                Item it = new Item();
                it.id = id++;
                it.pkg = cn.getPackageName();
                it.cls = cn.getClassName();
                if (container == DOCK) {
                    it.container = Item.DOCK;
                    it.page = LPrefs.clamp(screen, 0, 4);
                    dockPages = Math.max(dockPages, it.page + 1);
                    it.x = LPrefs.clamp((int) Math.round(q.getDouble(4)), 0, look.dock - 1);
                    it.y = 0;
                } else {
                    it.container = Item.HOME;
                    it.page = screen;
                    it.x = LPrefs.clamp((int) Math.round(q.getDouble(4)), 0, look.cols - 1);
                    it.y = LPrefs.clamp((int) Math.round(q.getDouble(5)), 0, look.rows - 1);
                    pages = Math.max(pages, screen + 1);
                }
                items.add(it);
                apps++;
            }
        } finally {
            q.close();
        }
        // anything that landed on the same spot moves to the nearest free one
        List<Item> placed = new ArrayList<>();
        for (Item it : items) {
            int cols = it.container == Item.DOCK ? look.dock : look.cols;
            int rows = it.container == Item.DOCK ? 1 : look.rows;
            int[] f = Store.nearestFree(placed, it.container, it.page, it.x, it.y, it.spanX, it.spanY, cols, rows, null);
            if (f != null) {
                it.x = f[0];
                it.y = f[1];
                placed.add(it);
            }
        }
        ed.putLong(LPrefs.K_NEXT_ID, id);
        ed.putInt(LPrefs.K_PAGES, pages);
        ed.putInt(LPrefs.K_DOCK_PAGES, dockPages);
        Store.save(c, placed);
        rep.append("Home screen: ").append(apps).append(" apps on ").append(pages).append(" pages (plus the dock)\n");
        if (missing > 0) {
            rep.append(missing).append(" apps from Nova are not installed here and were skipped.\n");
        }
        if (dockPages > 1) {
            rep.append("The dock has ").append(dockPages).append(" pages, like in Nova.\n");
        }
        if (!widgets.isEmpty()) {
            rep.append(widgets.size()).append(" widgets are marked where they were: tap a marker to choose the widget "
                    + "(Android does not let a backup restore them).\n");
        }
    }

    // ---------------------------------------------------------------- app drawer tabs and groups

    private static void importDrawer(Context c, SQLiteDatabase db, StringBuilder rep) {
        Cats cats = new Cats();
        List<long[]> order = new ArrayList<>();   // {tabOrder, id}
        Map<Long, String> names = new HashMap<>();
        Map<Long, Boolean> hide = new HashMap<>();
        java.util.Set<Long> folderGroup = new java.util.HashSet<>();
        Cursor g = db.rawQuery("select _id,title,groupType,tabOrder,hideApps from drawer_groups", null);
        try {
            while (g.moveToNext()) {
                String type = g.getString(2);
                if ("TAB_APPS".equals(type)) {
                    continue;
                }
                long gid = g.getLong(0);
                names.put(gid, g.getString(1));
                hide.put(gid, g.getInt(4) != 0);
                if ("FOLDER_APP_GROUP".equals(type)) {
                    folderGroup.add(gid);
                }
                // tabs first (by their order), then the groups that were folders in Nova's drawer
                long rank = "TAB_APP_GROUP".equals(type) ? g.getInt(3) : 1000 + gid;
                order.add(new long[]{rank, gid});
            }
        } finally {
            g.close();
        }
        java.util.Collections.sort(order, (a, b) -> Long.compare(a[0], b[0]));
        int groups = 0;
        int assigned = 0;
        for (long[] o : order) {
            long gid = o[1];
            String name = names.get(gid);
            if (name == null || name.trim().isEmpty()) {
                continue;
            }
            boolean existed = cats.names.contains(name);
            cats.add(name);   // a name used twice (a tab and a folder) becomes one category
            if (!existed && folderGroup.contains(gid)) {
                cats.folders.add(name);
            }
            Cursor a = db.rawQuery("select component from appgroups where groupId=" + gid, null);
            int n = 0;
            try {
                while (a.moveToNext()) {
                    String comp = a.getString(0);
                    if (comp == null) {
                        continue;
                    }
                    int hash = comp.indexOf('#');
                    ComponentName cn = splitComponent(hash >= 0 ? comp.substring(0, hash) : comp);
                    if (cn == null) {
                        continue;
                    }
                    cn = Catalog.launchable(c, cn.getPackageName(), cn.getClassName());
                    if (cn != null) {
                        cats.set(cn, name, Boolean.TRUE.equals(hide.get(gid)));
                        n++;
                    }
                }
            } finally {
                a.close();
            }
            if (n > 0) {
                groups++;
                assigned += n;
            } else {
                cats.names.remove(name);
                cats.folders.remove(name);
            }
        }
        cats.save(c);
        rep.append("App drawer: ").append(groups).append(" tabs and folders with ").append(assigned).append(" apps in them\n");
    }

    // ---------------------------------------------------------------- helpers

    /** The component in a saved intent such as "#Intent;...;component=pkg/.Cls;end". */
    static ComponentName component(String intent) {
        if (intent == null) {
            return null;
        }
        int i = intent.indexOf("component=");
        if (i < 0) {
            return null;
        }
        int e = intent.indexOf(';', i);
        return splitComponent(e < 0 ? intent.substring(i + 10) : intent.substring(i + 10, e));
    }

    /** A readable name for a widget provider, even when it is not installed here. */
    static String widgetName(Context c, ComponentName cn) {
        android.content.pm.PackageManager pm = c.getPackageManager();
        try {
            CharSequence l = pm.getReceiverInfo(cn, 0).loadLabel(pm);
            String app = pm.getApplicationLabel(pm.getApplicationInfo(cn.getPackageName(), 0)).toString();
            if (l != null && l.length() > 0 && !l.toString().equals(app)) {
                return app + " " + l;
            }
            return app;
        } catch (Exception e) {
            String n = cn.getClassName();
            n = n.substring(n.lastIndexOf('.') + 1).replace("WidgetProvider", "").replace("Widget", "")
                    .replace("Receiver", "").replace("Provider", "");
            String pkg = cn.getPackageName();
            String last = pkg.substring(pkg.lastIndexOf('.') + 1);
            return (last + " " + n).trim();
        }
    }

    private static ComponentName splitComponent(String s) {
        int slash = s.indexOf('/');
        if (slash <= 0) {
            return null;
        }
        String pkg = s.substring(0, slash);
        String cls = s.substring(slash + 1);
        if (cls.startsWith(".")) {
            cls = pkg + cls;
        }
        return new ComponentName(pkg, cls);
    }

    private static String[] specs(String s) {
        if (s == null) {
            return null;
        }
        String[] f = s.split(":");
        return f.length >= 3 ? f : null;
    }

    private static int num(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    private static float fl(String s, float def) {
        try {
            return Float.parseFloat(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    private static void copy(InputStream in, java.io.OutputStream out) throws java.io.IOException {
        byte[] buf = new byte[32 * 1024];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
    }

    /** nova.xml is a standard SharedPreferences dump: <int/boolean/long name= value=>, <string name=>text</string>. */
    private static Map<String, String> parsePrefs(String xml) throws Exception {
        Map<String, String> out = new HashMap<>();
        XmlPullParser p = XmlPullParserFactory.newInstance().newPullParser();
        p.setInput(new StringReader(xml));
        int ev = p.getEventType();
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG && p.getAttributeValue(null, "name") != null) {
                String name = p.getAttributeValue(null, "name");
                String value = p.getAttributeValue(null, "value");
                if ("string".equals(p.getName())) {
                    value = p.nextText();
                }
                if (value != null) {
                    out.put(name, value);
                }
            }
            ev = p.next();
        }
        return out;
    }
}
