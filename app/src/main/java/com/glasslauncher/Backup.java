package com.glasslauncher;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.DocumentsContract;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Saving the whole launcher setup to a file, and putting it back. */
final class Backup {
    private Backup() { }

    static final String PREFIX = "Pinnacle_Launcher_Backup_";
    private static final int JOB_ID = 4711;
    private static final String FORMAT = "GlassLauncher";

    /** Settings that belong to this phone, not to the setup, so they are not saved in a backup. */
    private static boolean skip(String key) {
        return key.equals(LPrefs.K_REV) || key.equals(LPrefs.K_BACKUP_URI) || key.equals(LPrefs.K_BACKUP_AUTO)
                || key.equals(LPrefs.K_BACKUP_STATUS) || key.equals(LPrefs.K_FIRST_ASKED)
                || key.equals(LPrefs.K_PENDING_WIDGETS);
    }

    static String fileName() {
        return PREFIX + new SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(new Date()) + ".json";
    }

    // ---------------------------------------------------------------- making a backup

    static byte[] snapshot(Context c) throws Exception {
        SharedPreferences p = LPrefs.get(c);
        JSONObject prefs = new JSONObject();
        for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
            String k = e.getKey();
            Object v = e.getValue();
            if (skip(k) || v == null) {
                continue;
            }
            JSONObject o = new JSONObject();
            if (v instanceof Boolean) {
                o.put("t", "b");
                o.put("v", v);
            } else if (v instanceof Integer) {
                o.put("t", "i");
                o.put("v", v);
            } else if (v instanceof Long) {
                o.put("t", "l");
                o.put("v", v);
            } else if (v instanceof Float) {
                o.put("t", "f");
                o.put("v", ((Float) v).doubleValue());
            } else if (v instanceof String) {
                o.put("t", "s");
                o.put("v", k.equals(LPrefs.K_LAYOUT) ? portableLayout(c) : v);
            } else if (v instanceof Set) {
                o.put("t", "set");
                o.put("v", new JSONArray((Set<?>) v));
            } else {
                continue;
            }
            prefs.put(k, o);
        }
        JSONObject root = new JSONObject();
        root.put("app", FORMAT);
        root.put("version", 1);
        root.put("created", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()));
        root.put("prefs", prefs);
        root.put("icons", iconPictures(c));
        return root.toString(1).getBytes("UTF-8");
    }

    /** Pictures chosen as app icons (small PNG files), so a restore brings them back as well. */
    private static JSONObject iconPictures(Context c) throws Exception {
        JSONObject out = new JSONObject();
        java.io.File[] files = new java.io.File(c.getFilesDir(), "icons").listFiles();
        if (files != null) {
            for (java.io.File f : files) {
                if (f.isFile() && f.length() < 2L * 1024 * 1024) {
                    java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
                    try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
                        byte[] chunk = new byte[16 * 1024];
                        int n;
                        while ((n = in.read(chunk)) > 0) {
                            b.write(chunk, 0, n);
                        }
                    }
                    out.put(f.getName(), android.util.Base64.encodeToString(b.toByteArray(), android.util.Base64.NO_WRAP));
                }
            }
        }
        return out;
    }

    private static void restorePictures(Context c, JSONObject icons) {
        java.io.File dir = new java.io.File(c.getFilesDir(), "icons");
        java.io.File[] old = dir.listFiles();
        if (old != null) {
            for (java.io.File f : old) {
                f.delete();
            }
        }
        if (icons == null || icons.length() == 0) {
            return;
        }
        dir.mkdirs();
        JSONArray names = icons.names();
        for (int i = 0; names != null && i < names.length(); i++) {
            try {
                String name = names.getString(i);
                if (name.contains("/") || name.contains("\\") || name.startsWith(".")) {
                    continue;
                }
                byte[] data = android.util.Base64.decode(icons.getString(name), android.util.Base64.DEFAULT);
                try (java.io.FileOutputStream out = new java.io.FileOutputStream(new java.io.File(dir, name))) {
                    out.write(data);
                }
            } catch (Exception ignored) {
                // one bad picture does not stop the restore
            }
        }
    }

    /** The layout with each widget turned into a marker: a widget's id means nothing on another phone. */
    private static String portableLayout(Context c) throws Exception {
        AppWidgetManager mgr = AppWidgetManager.getInstance(c);
        JSONArray out = new JSONArray();
        for (Item it : Store.load(c)) {
            if (it.isWidget()) {
                AppWidgetProviderInfo info = mgr.getAppWidgetInfo(it.widgetId);
                if (info == null) {
                    continue;
                }
                ComponentName pc = info.provider;
                Item ph = new Item();
                ph.id = it.id;
                ph.type = Item.PLACEHOLDER;
                ph.pkg = pc.getPackageName();
                ph.cls = pc.getClassName();
                ph.name = NovaImport.widgetName(c, pc);
                ph.container = it.container;
                ph.page = it.page;
                ph.x = it.x;
                ph.y = it.y;
                ph.spanX = it.spanX;
                ph.spanY = it.spanY;
                out.put(ph.toJson());
            } else {
                out.put(it.toJson());
            }
        }
        return out.toString();
    }

    /** Writes a backup into the chosen location. Returns the file name. */
    static String exportNow(Context c) throws Exception {
        Uri tree = location(c);
        if (tree == null) {
            throw new IllegalStateException("Choose a backup location first.");
        }
        byte[] data = snapshot(c);
        String name = fileName();
        Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        Uri file = DocumentsContract.createDocument(c.getContentResolver(), parent, "application/json", name);
        if (file == null) {
            throw new IllegalStateException("The location would not let me create a file. Choose it again.");
        }
        try (OutputStream out = c.getContentResolver().openOutputStream(file)) {
            if (out == null) {
                throw new IllegalStateException("The location would not let me write the file.");
            }
            out.write(data);
        }
        LPrefs.get(c).edit().putString(LPrefs.K_BACKUP_STATUS,
                "Last backup: " + new SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(new Date())
                        + "  (" + name + ")").apply();
        return name;
    }

    // ---------------------------------------------------------------- putting one back

    /** Replaces the whole setup with the one in the backup. Throws if the file is not a Pinnacle Launcher backup. */
    static void restore(Context c, InputStream in) throws Exception {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] chunk = new byte[16 * 1024];
        int n;
        while ((n = in.read(chunk)) > 0) {
            buf.write(chunk, 0, n);
        }
        JSONObject root = new JSONObject(buf.toString("UTF-8"));
        if (!FORMAT.equals(root.optString("app"))) {
            throw new IllegalStateException("That file is not a Pinnacle Launcher backup.");
        }
        JSONObject prefs = root.getJSONObject("prefs");
        SharedPreferences p = LPrefs.get(c);
        SharedPreferences.Editor ed = p.edit();
        wipe(p, ed);
        JSONArray names = prefs.names();
        for (int i = 0; names != null && i < names.length(); i++) {
            String k = names.getString(i);
            JSONObject o = prefs.getJSONObject(k);
            String t = o.getString("t");
            switch (t) {
                case "b":
                    ed.putBoolean(k, o.getBoolean("v"));
                    break;
                case "i":
                    ed.putInt(k, o.getInt("v"));
                    break;
                case "l":
                    ed.putLong(k, o.getLong("v"));
                    break;
                case "f":
                    ed.putFloat(k, (float) o.getDouble("v"));
                    break;
                case "s":
                    ed.putString(k, o.getString("v"));
                    break;
                case "set": {
                    JSONArray a = o.getJSONArray("v");
                    java.util.HashSet<String> set = new java.util.HashSet<>();
                    for (int j = 0; j < a.length(); j++) {
                        set.add(a.getString(j));
                    }
                    ed.putStringSet(k, set);
                    break;
                }
                default:
                    break;
            }
        }
        ed.putBoolean(LPrefs.K_SEEDED, true).putBoolean(LPrefs.K_FIRST_ASKED, true);
        ed.commit();
        restorePictures(c, root.optJSONObject("icons"));
        refresh(c);
    }

    /** Back to a freshly installed launcher (the backup location and schedule are kept). */
    static void reset(Context c) {
        SharedPreferences p = LPrefs.get(c);
        SharedPreferences.Editor ed = p.edit();
        wipe(p, ed);
        ed.putBoolean(LPrefs.K_FIRST_ASKED, true);
        ed.commit();
        refresh(c);
    }

    private static void wipe(SharedPreferences p, SharedPreferences.Editor ed) {
        List<String> keep = new ArrayList<>();
        keep.add(LPrefs.K_BACKUP_URI);
        keep.add(LPrefs.K_BACKUP_AUTO);
        keep.add(LPrefs.K_BACKUP_STATUS);
        keep.add(LPrefs.K_REV);
        for (String k : new ArrayList<>(p.getAll().keySet())) {
            if (!keep.contains(k)) {
                ed.remove(k);
            }
        }
    }

    static void refresh(Context c) {
        IconPack.forget();
        Icons.clear();
        LPrefs.bump(c);
    }

    // ---------------------------------------------------------------- the backup location

    static Uri location(Context c) {
        String s = LPrefs.get(c).getString(LPrefs.K_BACKUP_URI, null);
        return s == null ? null : Uri.parse(s);
    }

    static void setLocation(Context c, Uri tree) {
        LPrefs.get(c).edit().putString(LPrefs.K_BACKUP_URI, tree.toString()).apply();
    }

    /** A readable form of the location, such as "Internal storage/Backups/Glass". */
    static String locationLabel(Context c) {
        Uri t = location(c);
        if (t == null) {
            return "Not chosen yet";
        }
        try {
            String id = DocumentsContract.getTreeDocumentId(t);
            int colon = id.indexOf(':');
            String vol = colon < 0 ? id : id.substring(0, colon);
            String path = colon < 0 ? "" : id.substring(colon + 1);
            String where;
            String auth = t.getAuthority() == null ? "" : t.getAuthority();
            if (auth.contains("externalstorage")) {
                where = "primary".equals(vol) ? "Internal storage" : vol;
            } else if (auth.contains("google")) {
                where = "Google Drive";
            } else if (auth.contains("dropbox")) {
                where = "Dropbox";
            } else if (auth.contains("skydrive") || auth.contains("onedrive")) {
                where = "OneDrive";
            } else if (auth.contains("downloads")) {
                where = "Downloads";
            } else {
                where = auth;
            }
            return path.isEmpty() ? where : where + "/" + path;
        } catch (RuntimeException e) {
            return t.toString();
        }
    }

    // ---------------------------------------------------------------- automatic backups

    /** Sets up (or cancels) the repeating backup to match the settings. */
    static void schedule(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) {
            return;
        }
        js.cancel(JOB_ID);
        int mode = LPrefs.get(c).getInt(LPrefs.K_BACKUP_AUTO, 0);
        if (mode == 0 || location(c) == null) {
            return;
        }
        long every = (mode == 1 ? 24L : 24L * 7L) * 60L * 60L * 1000L;
        js.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(c, BackupJob.class))
                .setPeriodic(every)
                .setPersisted(true)
                .build());
    }
}
