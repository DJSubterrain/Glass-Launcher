package com.glasslauncher;

import android.content.Context;
import android.os.Build;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * A small log kept on the phone (never sent anywhere): crashes and errors the launcher caught. It can be copied or shared
 * from Settings > About so a problem can be looked at. Turned off with "Record crashes and errors".
 */
final class DebugLog {
    private DebugLog() { }

    private static final int MAX = 64 * 1024;

    private static File file(Context c) {
        return new File(c.getApplicationContext().getFilesDir(), "debug.log");
    }

    private static boolean on(Context c) {
        return LPrefs.get(c).getBoolean(LPrefs.K_LOG, true);
    }

    static synchronized void add(Context c, String where, Throwable t) {
        if (!on(c)) {
            return;
        }
        try {
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            pw.println("== " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()) + "  " + where);
            if (t != null) {
                t.printStackTrace(pw);
            }
            pw.flush();
            File f = file(c);
            if (f.length() > MAX) {
                f.delete();                  // old entries make way for new ones
            }
            try (FileOutputStream out = new FileOutputStream(f, true)) {
                out.write(sw.toString().getBytes("UTF-8"));
            }
        } catch (Exception ignored) {
            // logging must never cause a problem of its own
        }
    }

    static synchronized String read(Context c) {
        File f = file(c);
        StringBuilder sb = new StringBuilder();
        String ver = "";
        try {
            ver = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception ignored) {
            // leave blank
        }
        sb.append("Pinnacle Launcher ").append(ver).append("\n").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(", Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n\n");
        if (!f.exists() || f.length() == 0) {
            sb.append("(nothing recorded)");
            return sb.toString();
        }
        try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
            byte[] all = new byte[(int) f.length()];
            int n = in.read(all);
            sb.append(new String(all, 0, Math.max(0, n), "UTF-8"));
        } catch (Exception e) {
            sb.append("(could not read the log)");
        }
        return sb.toString();
    }

    static synchronized void clear(Context c) {
        file(c).delete();
    }

    /** Records an uncaught crash, then lets Android handle it as usual. */
    static void install(final Context app) {
        final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, e) -> {
            add(app, "CRASH on " + thread.getName(), e);
            if (old != null) {
                old.uncaughtException(thread, e);
            }
        });
    }
}
