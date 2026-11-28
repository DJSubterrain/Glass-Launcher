package com.glasslauncher;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

/**
 * Per-app changes made from the app menu: hidden from the drawer, a different name, a different icon.
 * Everything lives in the normal settings, so backups carry it along (a picture chosen as an icon is kept in
 * the launcher's own files and is not part of a backup).
 */
final class Tweaks {
    private Tweaks() { }

    static final String K_HIDDEN = "hidden_apps";

    private static String flat(ComponentName cn) {
        return cn.flattenToString();
    }

    // ---------------------------------------------------------------- hidden

    static Set<String> hidden(Context c) {
        return new HashSet<>(LPrefs.get(c).getStringSet(K_HIDDEN, new HashSet<String>()));
    }

    static boolean isHidden(Set<String> hidden, ComponentName cn) {
        return hidden.contains(flat(cn));
    }

    static void setHidden(Context c, ComponentName cn, boolean on) {
        Set<String> s = hidden(c);
        if (on) {
            s.add(flat(cn));
        } else {
            s.remove(flat(cn));
        }
        LPrefs.get(c).edit().putStringSet(K_HIDDEN, s).apply();
    }

    static void setHiddenAll(Context c, Set<String> all) {
        LPrefs.get(c).edit().putStringSet(K_HIDDEN, new HashSet<>(all)).apply();
    }

    // ---------------------------------------------------------------- names

    static String name(Context c, ComponentName cn) {
        String n = LPrefs.get(c).getString("name_" + flat(cn), null);
        return n == null || n.trim().isEmpty() ? null : n;
    }

    static void setName(Context c, ComponentName cn, String name) {
        SharedPreferences.Editor e = LPrefs.get(c).edit();
        if (name == null || name.trim().isEmpty()) {
            e.remove("name_" + flat(cn));
        } else {
            e.putString("name_" + flat(cn), name.trim());
        }
        e.apply();
    }

    // ---------------------------------------------------------------- icons

    /** null = the normal icon; "app" = the app's own icon; "pack:pkg|drawable"; "file:name". */
    static String icon(Context c, ComponentName cn) {
        return LPrefs.get(c).getString("icon_" + flat(cn), null);
    }

    static void setIcon(Context c, ComponentName cn, String choice) {
        SharedPreferences.Editor e = LPrefs.get(c).edit();
        String old = icon(c, cn);
        if (old != null && old.startsWith("file:") && (choice == null || !choice.equals(old))) {
            //noinspection ResultOfMethodCallIgnored
            new File(new File(c.getFilesDir(), "icons"), old.substring(5)).delete();
        }
        if (choice == null) {
            e.remove("icon_" + flat(cn));
        } else {
            e.putString("icon_" + flat(cn), choice);
        }
        e.apply();
    }

    // ---------------------------------------------------------------- tint

    /** "RRGGBB@strength" (strength 1 to 100), or null when the icon is not tinted. */
    static String tint(Context c, ComponentName cn) {
        return LPrefs.get(c).getString("tint_" + flat(cn), null);
    }

    static void setTint(Context c, ComponentName cn, int colour, int strengthPct) {
        LPrefs.get(c).edit().putString("tint_" + flat(cn),
                String.format("%06X@%d", colour & 0xFFFFFF, LPrefs.clamp(strengthPct, 1, 100))).apply();
    }

    static void clearTint(Context c, ComponentName cn) {
        LPrefs.get(c).edit().remove("tint_" + flat(cn)).apply();
    }

    /** The colour of a tint string (opaque), or 0 when it cannot be read. */
    static int tintColour(String t) {
        try {
            return 0xFF000000 | Integer.parseInt(t.substring(0, t.indexOf('@')), 16);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    static int tintStrength(String t) {
        try {
            return LPrefs.clamp(Integer.parseInt(t.substring(t.indexOf('@') + 1)), 1, 100);
        } catch (RuntimeException e) {
            return 50;
        }
    }

    static Bitmap picture(Context c, String name) {
        try {
            return BitmapFactory.decodeFile(new File(new File(c.getFilesDir(), "icons"), name).getPath());
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Reads a picture the person chose, makes it a square, and keeps it. Returns the file name, or null. */
    static String savePicture(Context c, Uri uri) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, o);
            }
            int sample = 1;
            while (o.outWidth / (sample * 2) >= 384 && o.outHeight / (sample * 2) >= 384) {
                sample *= 2;
            }
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            Bitmap src;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                src = BitmapFactory.decodeStream(in, null, o2);
            }
            if (src == null) {
                return null;
            }
            int s = Math.min(src.getWidth(), src.getHeight());
            Bitmap sq = Bitmap.createBitmap(src, (src.getWidth() - s) / 2, (src.getHeight() - s) / 2, s, s);
            Bitmap out = Bitmap.createScaledBitmap(sq, 192, 192, true);
            File dir = new File(c.getFilesDir(), "icons");
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            String name = "p" + System.currentTimeMillis() + ".png";
            try (FileOutputStream f = new FileOutputStream(new File(dir, name))) {
                out.compress(Bitmap.CompressFormat.PNG, 100, f);
            }
            return name;
        } catch (Exception e) {
            return null;
        }
    }
}
