package com.glasslauncher;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.FileOutputStream;

/** The small pictures of what each app last looked like, kept in the launcher's private storage. */
final class Previews {
    private Previews() { }

    /** Width the saved pictures are scaled to, in pixels. */
    private static final int WIDTH = 540;

    private static File dir(Context c) {
        File d = new File(c.getApplicationContext().getFilesDir(), "previews");
        if (!d.isDirectory()) {
            //noinspection ResultOfMethodCallIgnored
            d.mkdirs();
        }
        return d;
    }

    private static File file(Context c, String pkg) {
        return new File(dir(c), pkg.replaceAll("[^A-Za-z0-9._]", "_") + ".jpg");
    }

    static Bitmap load(Context c, String pkg) {
        try {
            File f = file(c, pkg);
            return f.isFile() ? BitmapFactory.decodeFile(f.getAbsolutePath()) : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    static void delete(Context c, String pkg) {
        try {
            //noinspection ResultOfMethodCallIgnored
            file(c, pkg).delete();
        } catch (RuntimeException ignored) {
            // nothing to delete
        }
    }

    static int clear(Context c) {
        int n = 0;
        File[] all = dir(c).listFiles();
        if (all != null) {
            for (File f : all) {
                if (f.delete()) {
                    n++;
                }
            }
        }
        return n;
    }

    /** Saves a screenshot for the app, scaled down with the status bar cut off. Returns false if it looked blank (a protected screen). */
    static boolean save(Context c, String pkg, Bitmap full, int cropTop) {
        Bitmap sw = null;
        Bitmap scaled = null;
        try {
            sw = full.copy(Bitmap.Config.ARGB_8888, false);
            if (sw == null) {
                return false;
            }
            int top = Math.max(0, Math.min(cropTop, sw.getHeight() / 4));
            int w = sw.getWidth();
            int h = sw.getHeight() - top;
            if (blank(sw, top)) {
                return false;                   // apps that hide their screen from screenshots come out black
            }
            int tw = Math.min(WIDTH, w);
            int th = Math.max(1, Math.round(h * (tw / (float) w)));
            Bitmap cut = Bitmap.createBitmap(sw, 0, top, w, h);
            scaled = Bitmap.createScaledBitmap(cut, tw, th, true);
            if (cut != sw && cut != scaled) {
                cut.recycle();
            }
            File f = file(c, pkg);
            File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                scaled.compress(Bitmap.CompressFormat.JPEG, 72, out);
            }
            return tmp.renameTo(f);
        } catch (Exception e) {
            DebugLog.add(c, "Previews.save " + pkg, e);
            return false;
        } finally {
            if (scaled != null) {
                scaled.recycle();
            }
            if (sw != null) {
                sw.recycle();
            }
        }
    }

    private static boolean blank(Bitmap b, int top) {
        int w = b.getWidth();
        int h = b.getHeight() - top;
        for (int yi = 1; yi < 21; yi++) {
            for (int xi = 1; xi < 21; xi++) {
                int px = b.getPixel(xi * w / 22, top + yi * h / 22);
                if ((px & 0xFFFFFF) > 0x030303) {
                    return false;
                }
            }
        }
        return true;
    }

    /** True if the previews switch (the accessibility service) is on in Android's settings. */
    static boolean serviceOn(Context c) {
        try {
            String s = android.provider.Settings.Secure.getString(c.getContentResolver(),
                    android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (s == null) {
                return false;
            }
            ComponentName cn = new ComponentName(c, PreviewService.class);
            return s.contains(cn.flattenToString()) || s.contains(cn.flattenToShortString());
        } catch (RuntimeException e) {
            return false;
        }
    }
}
