package com.glasslauncher;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.util.LruCache;

/** Loads app icons and cuts them to the chosen shape. */
final class Icons {
    private Icons() { }

    /** Limited by memory used (not by count): big icons on a dense screen add up quickly. */
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(
            (int) Math.min(48L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 8)) {
        @Override
        protected int sizeOf(String key, Bitmap b) {
            return b.getByteCount();
        }
    };

    static void clear() {
        CACHE.evictAll();
    }

    // ---------------------------------------------------------------- icons kept on storage between runs

    /** Drawn icons are also saved as small pictures, so a cold start (after a reboot) reads them instead of drawing them all again. */
    private static java.io.File diskDir;
    private static java.util.Map<String, Long> stamps;
    private static final java.util.concurrent.ExecutorService WRITER = java.util.concurrent.Executors.newSingleThreadExecutor();

    private static synchronized java.io.File dir(Context c) {
        if (diskDir == null) {
            long ver = 0;
            try {
                ver = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).getLongVersionCode();
            } catch (Exception ignored) {
                // an unversioned folder is still fine
            }
            java.io.File root = c.getApplicationContext().getCacheDir();
            diskDir = new java.io.File(root, "icons-" + ver);
            //noinspection ResultOfMethodCallIgnored
            diskDir.mkdirs();
            final java.io.File keep = diskDir;
            WRITER.execute(() -> prune(root, keep));
        }
        return diskDir;
    }

    /** Removes the pictures of older versions and, if the folder has grown large, the oldest of the rest. */
    private static void prune(java.io.File root, java.io.File keep) {
        try {
            java.io.File[] all = root.listFiles();
            if (all != null) {
                for (java.io.File f : all) {
                    if (f.isDirectory() && f.getName().startsWith("icons-") && !f.equals(keep)) {
                        java.io.File[] in = f.listFiles();
                        if (in != null) {
                            for (java.io.File x : in) {
                                //noinspection ResultOfMethodCallIgnored
                                x.delete();
                            }
                        }
                        //noinspection ResultOfMethodCallIgnored
                        f.delete();
                    }
                }
            }
            java.io.File[] mine = keep.listFiles();
            if (mine == null) {
                return;
            }
            long total = 0;
            for (java.io.File f : mine) {
                total += f.length();
            }
            if (total > 30L * 1024 * 1024) {
                java.util.Arrays.sort(mine, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
                for (java.io.File f : mine) {
                    if (total <= 20L * 1024 * 1024) {
                        break;
                    }
                    total -= f.length();
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
        } catch (RuntimeException ignored) {
            // the folder is only a speed-up
        }
    }

    /** When each package was last installed or updated, so an updated app's icon is drawn again. */
    private static synchronized long stamp(Context c, String pkg) {
        if (pkg == null || pkg.isEmpty() || Skin.ownPack(pkg)) {
            return 0;
        }
        if (stamps == null) {
            java.util.Map<String, Long> m = new java.util.HashMap<>();
            try {
                for (android.content.pm.PackageInfo i : c.getPackageManager().getInstalledPackages(0)) {
                    m.put(i.packageName, i.lastUpdateTime);
                }
            } catch (RuntimeException ignored) {
                // no stamps: the pictures are then never trusted across an app update, only within a run
            }
            stamps = m;
        }
        Long t = stamps.get(pkg);
        return t == null ? 0 : t;
    }

    /** Forget when packages changed (call when an app is installed, updated or removed). */
    static synchronized void forgetStamps() {
        stamps = null;
    }

    private static java.io.File diskFile(Context c, String key, ComponentName cn, String pack) {
        String full = key + "|u" + stamp(c, cn.getPackageName()) + "|p" + stamp(c, pack);
        return new java.io.File(dir(c), Integer.toHexString(full.hashCode()) + Integer.toHexString(full.length()) + ".png");
    }

    private static Bitmap diskGet(Context c, String key, ComponentName cn, String pack) {
        try {
            java.io.File f = diskFile(c, key, cn, pack);
            if (!f.exists()) {
                return null;
            }
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap b = android.graphics.BitmapFactory.decodeFile(f.getPath(), o);
            if (b != null) {
                //noinspection ResultOfMethodCallIgnored
                f.setLastModified(System.currentTimeMillis());
            }
            return b;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static void diskPut(final Context c, String key, ComponentName cn, String pack, final Bitmap b) {
        final java.io.File f = diskFile(c, key, cn, pack);
        WRITER.execute(() -> {
            java.io.File tmp = new java.io.File(f.getPath() + ".tmp");
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(tmp)) {
                if (b.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    out.flush();
                    //noinspection ResultOfMethodCallIgnored
                    tmp.renameTo(f);
                } else {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                }
            } catch (java.io.IOException | RuntimeException e) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        });
    }

    static Bitmap get(Context c, ComponentName cn, int px, int shape, String pack) {
        Bitmap base = getBase(c, cn, px, shape, pack);
        String tint = Tweaks.tint(c, cn);
        if (tint == null) {
            return base;
        }
        String key = "tint|" + cn.flattenToShortString() + "|" + px + "|" + shape + "|" + pack + "|" + tint;
        Bitmap out = CACHE.get(key);
        if (out == null) {
            out = tinted(base, Tweaks.tintColour(tint), Tweaks.tintStrength(tint));
            CACHE.put(key, out);
        }
        return out;
    }

    /** A copy of the icon with a colour blended over it (the icon's shape stays as it is). */
    static Bitmap tinted(Bitmap src, int colour, int strengthPct) {
        Bitmap out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        int a = Math.round(255 * strengthPct / 100f);
        p.setColorFilter(new android.graphics.PorterDuffColorFilter((colour & 0xFFFFFF) | (a << 24),
                android.graphics.PorterDuff.Mode.SRC_ATOP));
        new Canvas(out).drawBitmap(src, 0, 0, p);
        return out;
    }

    private static Bitmap getBase(Context c, ComponentName cn, int px, int shape, String pack) {
        if (Skin.tileMode(c) != 0 || Skin.icon3d(c)) {
            String ov = Tweaks.icon(c, cn);
            String key = "style|" + cn.flattenToShortString() + "|" + px + "|" + shape + "|" + pack + "|" + (ov == null ? "" : ov);
            Bitmap b = CACHE.get(key);
            if (b == null) {
                String dk = key + Skin.styleKey(c) + Skin.iconKey(c, pack) + (Skin.glassIcons(c) ? "|g" : "");
                b = diskGet(c, dk, cn, pack);
                if (b == null) {
                    b = styled(c, cn, px, shape, pack);
                    diskPut(c, dk, cn, pack, b);
                }
                CACHE.put(key, b);
            }
            return b;
        }
        if (shape == 0 || !Skin.glassIcons(c)) {
            return plain(c, cn, px, shape, pack);
        }
        String ov = Tweaks.icon(c, cn);
        String key = "glass|" + cn.flattenToShortString() + "|" + px + "|" + shape + "|" + pack + "|" + (ov == null ? "" : ov);
        Bitmap b = CACHE.get(key);
        if (b == null) {
            String dk = key + Skin.iconKey(c, pack);
            b = diskGet(c, dk, cn, pack);
            if (b == null) {
                b = glassFinish(plain(c, cn, px, shape, pack), shape);
                diskPut(c, dk, cn, pack, b);
            }
            CACHE.put(key, b);
        }
        return b;
    }

    /** An icon drawn straight from the current settings, with no cache (the pictures on the settings page). */
    static Bitmap preview(Context c, ComponentName cn, int px, int shape) {
        return styled(c, cn, px, shape, Skin.effectivePack(c, LPrefs.get(c).getString(LPrefs.K_PACK_HOME, "")));
    }

    /** The dark, light and 3D icon styles. */
    private static Bitmap styled(Context c, ComponentName cn, int px, int shape, String pack) {
        int mode = Skin.tileMode(c);
        boolean d3 = Skin.icon3d(c);
        boolean packOk = pack == null || pack.isEmpty() || Skin.ownPack(pack);
        Bitmap b = null;
        boolean modeDone = false;
        if (mode != 0 && packOk && Tweaks.icon(c, cn) == null) {
            b = modeTile(c, cn, px, shape, mode, d3);
            modeDone = b != null;
        }
        if (b == null) {
            b = shape != 0 && Skin.glassIcons(c) ? glassFinish(plain(c, cn, px, shape, pack), shape)
                    : plain(c, cn, px, shape, pack);
        }
        if (d3 && !modeDone) {
            b = relief(c, b);
        }
        return b;
    }

    /**
     * A tile in the chosen background colour with the app's artwork on it in greys, tinted with the overlay colour:
     * the dark and light icon styles. With 3D on, the artwork is given depth first, while it still has its colours.
     */
    private static Bitmap modeTile(Context c, ComponentName cn, int px, int shape, int mode, boolean d3) {
        Drawable d;
        try {
            d = c.getPackageManager().getActivityIcon(cn);
        } catch (Exception e) {
            d = c.getPackageManager().getDefaultActivityIcon();
        }
        boolean dark = mode == 1;
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        // the tile follows the icon shape chosen in the settings; "Original" takes the shape the phone gives its icons
        Path path;
        if (shape != 0) {
            path = shapePath(shape, px);
        } else if (d instanceof AdaptiveIconDrawable) {
            path = new Path(((AdaptiveIconDrawable) d).getIconMask());
            android.graphics.Matrix fit = new android.graphics.Matrix();
            fit.setScale(px / 100f, px / 100f);
            path.transform(fit);
        } else {
            path = shapePath(3, px);
        }
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor((Skin.modeBg(c, mode) & 0xFFFFFF) | (Math.round(Skin.modeBgAlpha(c, mode) * 2.55f) << 24));
        cv.drawPath(path, fill);

        // the artwork on its own layer
        Bitmap art = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas ac = new Canvas(art);
        boolean drawn = false;
        if (d instanceof AdaptiveIconDrawable) {
            Drawable fg = ((AdaptiveIconDrawable) d).getForeground();
            if (fg != null) {
                float cov = sample(fg)[0];
                if (cov > 0.02f && cov < 0.85f) {
                    int o = Math.round(px * 0.25f);
                    fg.setBounds(-o, -o, px + o, px + o);
                    fg.draw(ac);
                    drawn = true;
                }
            }
        }
        if (!drawn) {
            Bitmap small = render(d, Math.round(px * 0.64f), 3);
            float off = (px - small.getWidth()) / 2f;
            ac.drawBitmap(small, off, off, null);
        }
        if (d3) {
            art = relief(c, art);
        }
        // greys, then the overlay colour over them
        boolean flip = dark == isDark(art);
        android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
        if (flip) {
            cm.set(new float[]{-1, 0, 0, 0, 255, 0, -1, 0, 0, 255, 0, 0, -1, 0, 255, 0, 0, 0, 1, 0});
            android.graphics.ColorMatrix g = new android.graphics.ColorMatrix();
            g.setSaturation(0f);
            cm.postConcat(g);
        } else {
            cm.setSaturation(0f);
        }
        cm.postConcat(dark
                ? new android.graphics.ColorMatrix(new float[]{0.55f, 0, 0, 0, 105, 0, 0.55f, 0, 0, 105, 0, 0, 0.55f, 0, 108, 0, 0, 0, 1, 0})
                : new android.graphics.ColorMatrix(new float[]{0.5f, 0, 0, 0, 20, 0, 0.5f, 0, 0, 20, 0, 0, 0.5f, 0, 20, 0, 0, 0, 1, 0}));
        int ov = Skin.modeOverlay(c, mode);
        float amt = Skin.modeOverlayAmount(c, mode) / 100f;
        float r = (1 - amt) + amt * ((ov >> 16) & 255) / 255f;
        float gr = (1 - amt) + amt * ((ov >> 8) & 255) / 255f;
        float bl = (1 - amt) + amt * (ov & 255) / 255f;
        cm.postConcat(new android.graphics.ColorMatrix(new float[]{r, 0, 0, 0, 0, 0, gr, 0, 0, 0, 0, 0, bl, 0, 0, 0, 0, 0, 1, 0}));

        cv.save();
        cv.clipPath(path);
        // a soft shadow under the artwork gives it a little lift
        Paint blur = new Paint(Paint.ANTI_ALIAS_FLAG);
        blur.setMaskFilter(new android.graphics.BlurMaskFilter(Math.max(1f, px * 0.025f), android.graphics.BlurMaskFilter.Blur.NORMAL));
        int[] off = new int[2];
        Bitmap shadow = art.extractAlpha(blur, off);
        Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
        sp.setColor(dark ? 0x66000000 : 0x33000000);
        cv.drawBitmap(shadow, off[0], off[1] + px * 0.02f, sp);
        shadow.recycle();
        Paint ap = new Paint(Paint.ANTI_ALIAS_FLAG);
        ap.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
        cv.drawBitmap(art, 0, 0, ap);
        cv.restore();
        art.recycle();
        return glassFinish(bmp, path);
    }

    /**
     * Gives a picture a 3D look. Every pixel's brightness is taken as its height: by default the darker colours sit at the
     * back and the lighter ones stand in front, getting lighter with height, and "Inverse" turns that round. Slopes between
     * heights are lit from the top left so the layers look raised.
     */
    static Bitmap relief(Context c, Bitmap src) {
        android.content.SharedPreferences sp = LPrefs.get(c);
        return reliefWith(src, sp.getBoolean(LPrefs.K_ICON_3D_INV, false),
                LPrefs.clamp(sp.getInt(LPrefs.K_ICON_3D_AMT, 60), 10, 100));
    }

    static Bitmap reliefWith(Bitmap src, boolean inverse, int amt) {
        int w = src.getWidth();
        int h = src.getHeight();
        int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);
        float[] ht = new float[w * h];
        for (int i = 0; i < px.length; i++) {
            int a = px[i] >>> 24;
            float lum = (0.299f * ((px[i] >> 16) & 255) + 0.587f * ((px[i] >> 8) & 255) + 0.114f * (px[i] & 255)) / 255f;
            ht[i] = (a / 255f) * (inverse ? 1f - lum : lum);
        }
        int rad = Math.max(1, Math.round(w * 0.012f));
        float[] tmp = new float[w * h];
        for (int pass = 0; pass < 2; pass++) {
            // a box blur, across then down, to turn steps into slopes
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    float sum = 0;
                    int n = 0;
                    for (int k = -rad; k <= rad; k++) {
                        int xx = x + k;
                        if (xx >= 0 && xx < w) {
                            sum += ht[y * w + xx];
                            n++;
                        }
                    }
                    tmp[y * w + x] = sum / n;
                }
            }
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    float sum = 0;
                    int n = 0;
                    for (int k = -rad; k <= rad; k++) {
                        int yy = y + k;
                        if (yy >= 0 && yy < h) {
                            sum += tmp[yy * w + x];
                            n++;
                        }
                    }
                    ht[y * w + x] = sum / n;
                }
            }
        }
        float k = (1.6f + amt / 100f * 2.4f) * rad / 2f;
        float grade = 0.12f + amt / 100f * 0.22f;
        int[] out = new int[px.length];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                int a = px[i] >>> 24;
                if (a == 0) {
                    continue;
                }
                float gx = ht[y * w + Math.min(w - 1, x + 1)] - ht[y * w + Math.max(0, x - 1)];
                float gy = ht[Math.min(h - 1, y + 1) * w + x] - ht[Math.max(0, y - 1) * w + x];
                float shade = Math.max(-0.55f, Math.min(0.55f, (0.5f * gx + 0.5f * gy) * k * 2f));
                float scale = (1f - grade * 0.5f + grade * ht[i]) * (1f + shade);
                float lift = shade > 0.2f ? (shade - 0.2f) * 140f : 0f;
                int r = Math.max(0, Math.min(255, Math.round(((px[i] >> 16) & 255) * scale + lift)));
                int g = Math.max(0, Math.min(255, Math.round(((px[i] >> 8) & 255) * scale + lift)));
                int b = Math.max(0, Math.min(255, Math.round((px[i] & 255) * scale + lift)));
                out[i] = (a << 24) | (r << 16) | (g << 8) | b;
            }
        }
        Bitmap res = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        res.setPixels(out, 0, w, 0, 0, w, h);
        return res;
    }

    /**
     * The app's single-colour icon: from the icon itself, or failing that from the system's launcher service
     * (the route the stock launcher uses). Null if the app has none, or before Android 13.
     */
    static Drawable monochrome(Context c, ComponentName cn, Drawable d) {
        if (android.os.Build.VERSION.SDK_INT < 33) {
            return null;
        }
        if (d instanceof AdaptiveIconDrawable) {
            Drawable m = ((AdaptiveIconDrawable) d).getMonochrome();
            if (m != null) {
                return m;
            }
        }
        try {
            android.content.pm.LauncherApps la = (android.content.pm.LauncherApps)
                    c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            if (la != null) {
                android.content.pm.LauncherActivityInfo info = la.resolveActivity(
                        new android.content.Intent().setComponent(cn), android.os.Process.myUserHandle());
                if (info != null) {
                    Drawable ic = info.getIcon(0);
                    if (ic instanceof AdaptiveIconDrawable) {
                        return ((AdaptiveIconDrawable) ic).getMonochrome();
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // no single-colour icon from here either
        }
        return null;
    }

    /**
     * The "themed" look: a clear, frosted glass tile with a double light rim, and the app's single-colour (monochrome)
     * icon on it. Returns null for an app that has no monochrome icon.
     */
    private static Bitmap themed(Context c, ComponentName cn, Drawable d, int px, int shape, boolean clear) {
        Drawable mono = monochrome(c, cn, d);
        if (mono == null) {
            return null;
        }
        float cov = coverage(mono);
        if (cov > 0.70f || cov < 0.01f) {
            return null;        // a solid block or an empty layer is no symbol: use the fallback instead
        }
        return tile(c, px, shape, mono.mutate(), null, false, false, clear);
    }

    /**
     * For an app with no single-colour icon, if the person asked for one to be made: either a white silhouette of its
     * icon's foreground, or its own icon shrunk onto the glass tile. Null when the setting is off.
     */
    private static Bitmap fallbackTile(Context c, Drawable d, int px, int shape, String pack) {
        int mode = Skin.themedFallback(c, pack);
        final boolean clear = Skin.CLEAR_PACK.equals(pack);
        if (mode == 0) {
            return null;
        }
        if (mode >= 2 && d instanceof AdaptiveIconDrawable) {
            Drawable fg = ((AdaptiveIconDrawable) d).getForeground();
            if (fg != null) {
                float[] st = sample(fg);        // [coverage, dark?] from one drawing
                float cov = st[0];
                if (mode == 2 && cov > 0.04f && cov < 0.70f) {
                    return tile(c, px, shape, fg.mutate(), null, false, false, clear);
                }
                if (mode == 3 && cov > 0.04f && cov < 0.85f) {
                    // the logo itself, in shades of grey (colours flipped first if it is mostly dark)
                    return tile(c, px, shape, fg.mutate(), null, true, st[1] > 0f, clear);
                }
            }
        }
        Bitmap small = render(d, Math.round(px * 0.64f), shape == 0 ? 3 : shape);
        return tile(c, px, shape, null, small, mode == 3, mode == 3 && isDark(small), clear);
    }

    /** One drawing of an icon layer, measured twice: how much of it is drawn on, and whether it is mostly dark. */
    private static float[] sample(Drawable fg) {
        int n = 48;
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        fg.setBounds(-n / 4, -n / 4, n + n / 4, n + n / 4);   // the visible part of a layer is its middle two thirds
        fg.draw(cv);
        int on = 0;
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                if ((b.getPixel(x, y) >>> 24) > 48) {
                    on++;
                }
            }
        }
        float[] out = {on / (float) (n * n), isDark(b) ? 1f : 0f};
        b.recycle();
        return out;
    }

    private static boolean isDark(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        int step = Math.max(1, Math.min(w, h) / 48);
        double sum = 0, darkSum = 0;
        int count = 0;
        for (int y = 0; y < h; y += step) {
            for (int x = 0; x < w; x += step) {
                int px = b.getPixel(x, y);
                int a = px >>> 24;
                if (a > 48) {
                    double l = (0.299 * ((px >> 16) & 255) + 0.587 * ((px >> 8) & 255) + 0.114 * (px & 255)) / 255.0;
                    sum += l * a;
                    if (l < 0.40) {
                        darkSum += a;
                    }
                    count += a;
                }
            }
        }
        // mostly dark overall, or with a large dark part (a light badge round a dark logo still counts)
        return count > 0 && (sum / count < 0.38 || darkSum / count >= 0.30);
    }

    /** Colours turned to greys (darker colours darker greys), kept light enough to read on frosted glass. */
    private static android.graphics.ColorFilter greyFilter(boolean invert) {
        android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
        if (invert) {
            cm.set(new float[]{
                    -1, 0, 0, 0, 255,
                    0, -1, 0, 0, 255,
                    0, 0, -1, 0, 255,
                    0, 0, 0, 1, 0});
            android.graphics.ColorMatrix sat = new android.graphics.ColorMatrix();
            sat.setSaturation(0f);
            cm.postConcat(sat);
        } else {
            cm.setSaturation(0f);
        }
        cm.postConcat(new android.graphics.ColorMatrix(new float[]{
                0.55f, 0, 0, 0, 105,
                0, 0.55f, 0, 0, 105,
                0, 0, 0.55f, 0, 108,
                0, 0, 0, 1f, 0}));
        return new android.graphics.ColorMatrixColorFilter(cm);
    }

    /** The share (0 to 1) of an adaptive icon's visible foreground that is drawn on: small for a logo, 1 for a solid block. */
    private static float coverage(Drawable fg) {
        return sample(fg)[0];
    }

    /** The frosted body of a glass tile (call with the canvas clipped to the tile's outline). */
    static void frost(Canvas cv, float s, Path path) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new android.graphics.LinearGradient(0, 0, 0, s,
                new int[]{0x70FFFFFF, 0x3CFFFFFF, 0x30FFFFFF}, new float[]{0f, 0.55f, 1f}, android.graphics.Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, s, s, p);
        // diffused light at the top left
        p.setShader(new android.graphics.RadialGradient(s * 0.30f, s * 0.20f, s * 0.85f,
                new int[]{0x60FFFFFF, 0x18FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.5f, 1f}, android.graphics.Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, s, s, p);
        // a cool soft shade at the bottom right
        p.setShader(new android.graphics.RadialGradient(s * 0.85f, s * 0.95f, s * 0.75f,
                new int[]{0x2A304060, 0x00304060}, null, android.graphics.Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, s, s, p);
        p.setShader(null);
        // a blurred glow just inside the edge
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeWidth(s * 0.16f);
        glow.setColor(0x2CFFFFFF);
        glow.setMaskFilter(new android.graphics.BlurMaskFilter(Math.max(1f, s * 0.07f), android.graphics.BlurMaskFilter.Blur.NORMAL));
        cv.drawPath(path, glow);
    }

    /** The body of a "clear" tile: much more see-through than the frosted one, lit softly from the top left. */
    static void frostClear(Canvas cv, float s, Path path) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new android.graphics.LinearGradient(0, 0, 0, s,
                new int[]{0x32FFFFFF, 0x16FFFFFF, 0x1CFFFFFF}, new float[]{0f, 0.5f, 1f}, android.graphics.Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, s, s, p);
        p.setShader(new android.graphics.RadialGradient(s * 0.28f, s * 0.18f, s * 0.80f,
                new int[]{0x3CFFFFFF, 0x0CFFFFFF, 0x00FFFFFF}, new float[]{0f, 0.5f, 1f}, android.graphics.Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, s, s, p);
        // smoky: a little darker towards the bottom, so the tile reads on light and dark wallpapers
        p.setShader(new android.graphics.LinearGradient(0, s * 0.35f, 0, s,
                new int[]{0x00000000, 0x24101820}, null, android.graphics.Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, s, s, p);
        p.setShader(null);
        // light gathering just inside the edge, as on a thick pane of clear glass
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeWidth(s * 0.14f);
        glow.setColor(0x30FFFFFF);
        glow.setMaskFilter(new android.graphics.BlurMaskFilter(Math.max(1f, s * 0.06f), android.graphics.BlurMaskFilter.Blur.NORMAL));
        cv.drawPath(path, glow);
    }

    /** One crisp, bright edge that fades round the tile, and a faint line inside it. */
    static void drawRimsClear(Canvas cv, Path path, int px) {
        float w = Math.max(1.4f, px * 0.022f);
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setScale((px - w) / px, (px - w) / px, px / 2f, px / 2f);
        Path outer = new Path();
        path.transform(m, outer);
        Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(w);
        rim.setShader(new android.graphics.LinearGradient(0, 0, px, px,
                new int[]{0xE6FFFFFF, 0x38FFFFFF, 0x38FFFFFF, 0xB8FFFFFF}, new float[]{0f, 0.38f, 0.62f, 1f},
                android.graphics.Shader.TileMode.CLAMP));
        cv.drawPath(outer, rim);
        float k = 1f - 0.08f;
        android.graphics.Matrix m2 = new android.graphics.Matrix();
        m2.setScale(k, k, px / 2f, px / 2f);
        Path inner = new Path();
        outer.transform(m2, inner);
        rim.setStrokeWidth(Math.max(1f, w * 0.5f));
        rim.setShader(new android.graphics.LinearGradient(0, 0, px, px,
                new int[]{0x50FFFFFF, 0x08FFFFFF, 0x08FFFFFF, 0x40FFFFFF}, new float[]{0f, 0.38f, 0.62f, 1f},
                android.graphics.Shader.TileMode.CLAMP));
        cv.drawPath(inner, rim);
    }

    /** The double rim of a glass tile: bright at opposite corners, then a fainter line just inside it. */
    static void drawRims(Canvas cv, Path path, int px) {
        float w = Math.max(1.5f, px * 0.028f);
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setScale((px - w) / px, (px - w) / px, px / 2f, px / 2f);
        Path outer = new Path();
        path.transform(m, outer);
        Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(w);
        rim.setShader(new android.graphics.LinearGradient(0, 0, px, px,
                new int[]{0xF2FFFFFF, 0x40FFFFFF, 0x40FFFFFF, 0xE0FFFFFF}, new float[]{0f, 0.35f, 0.65f, 1f},
                android.graphics.Shader.TileMode.CLAMP));
        cv.drawPath(outer, rim);
        float k = 1f - 0.11f;
        android.graphics.Matrix m2 = new android.graphics.Matrix();
        m2.setScale(k, k, px / 2f, px / 2f);
        Path inner = new Path();
        outer.transform(m2, inner);
        rim.setStrokeWidth(Math.max(1f, w * 0.6f));
        rim.setShader(new android.graphics.LinearGradient(0, 0, px, px,
                new int[]{0x70FFFFFF, 0x10FFFFFF, 0x10FFFFFF, 0x60FFFFFF}, new float[]{0f, 0.35f, 0.65f, 1f},
                android.graphics.Shader.TileMode.CLAMP));
        cv.drawPath(inner, rim);
    }

    /** The empty frosted tile (body, tint and rims) is the same for every icon, so it is made once per size and look. */
    private static final LruCache<String, Bitmap> BASES = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap b) {
            return b.getByteCount();
        }
    };

    private static Bitmap tileBase(Context c, int px, int sh, boolean clear) {
        android.content.SharedPreferences tp = LPrefs.get(c);
        boolean tinted = tp.getBoolean(LPrefs.K_ICON_TINT_ON, false);
        int tc = tp.getInt(LPrefs.K_ICON_TINT, 0xFF2F6BFF) & 0xFFFFFF;
        int amt = LPrefs.clamp(tp.getInt(LPrefs.K_ICON_TINT_AMT, 45), 0, 100);
        String key = px + "|" + sh + (clear ? "|clear" : "") + (tinted ? "|" + tc + "@" + amt : "");
        Bitmap base = BASES.get(key);
        if (base != null) {
            return base;
        }
        base = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(base);
        Path path = shapePath(sh, px);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        cv.save();
        cv.clipPath(path);
        if (clear) {
            frostClear(cv, px, path);
        } else {
            frost(cv, px, path);
        }
        if (tinted) {
            p.setShader(new android.graphics.LinearGradient(0, 0, px, px,
                    new int[]{(Math.round(amt / 100f * 200) << 24) | tc, (Math.round(amt / 100f * 120) << 24) | tc},
                    null, android.graphics.Shader.TileMode.CLAMP));
            cv.drawRect(0, 0, px, px, p);
        }
        cv.restore();
        if (clear) {
            drawRimsClear(cv, path, px);
        } else {
            drawRims(cv, path, px);
        }
        BASES.put(key, base);
        return base;
    }

    /** The glass tile with either a tinted glyph or a small coloured icon on it. */
    private static Bitmap tile(Context c, int px, int shape, Drawable glyph, Bitmap colourIcon, boolean grey, boolean invert,
                               boolean clear) {
        int sh = shape == 0 ? 3 : shape;
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        cv.drawBitmap(tileBase(c, px, sh, clear), 0, 0, null);
        Path path = shapePath(sh, px);
        // the glyph, with a faint shadow under it
        int o = Math.round(px * 0.25f);
        int mode = LPrefs.get(c).getInt(LPrefs.K_ICON_GLYPH, 0);
        int colour = mode == 1 ? Skin.accent(c) : mode == 2 ? 0xFF1B1E26 : 0xFFFFFFFF;
        cv.save();
        cv.clipPath(path);      // nothing may spill outside the tile
        if (glyph != null) {
            glyph.setBounds(-o, -o + Math.round(px * 0.012f), px + o, px + o + Math.round(px * 0.012f));
            glyph.setTint(clear ? 0x22000000 : 0x33000000);
            glyph.draw(cv);
            glyph.setBounds(-o, -o, px + o, px + o);
            if (grey) {
                glyph.setTintList(null);
                glyph.setColorFilter(greyFilter(invert));
                glyph.draw(cv);
            } else if (mode == 0) {
                // white, a touch cooler and dimmer towards the bottom, like the stock glass icons
                Bitmap layer = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
                Canvas lc = new Canvas(layer);
                glyph.setTint(0xFFFFFFFF);
                glyph.draw(lc);
                Paint gp = new Paint(Paint.ANTI_ALIAS_FLAG);
                gp.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
                gp.setShader(new android.graphics.LinearGradient(0, px * 0.2f, 0, px * 0.9f,
                        0xFFFFFFFF, clear ? 0xFFDCE3EA : 0xFFD3E0EC, android.graphics.Shader.TileMode.CLAMP));
                lc.drawRect(0, 0, px, px, gp);
                Paint lp = null;
                if (clear) {
                    lp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    lp.setAlpha(238);           // a little see-through, like glass
                }
                cv.drawBitmap(layer, 0, 0, lp);
                layer.recycle();
            } else {
                glyph.setTint(colour);
                glyph.draw(cv);
            }
        }
        if (colourIcon != null) {
            float off = (px - colourIcon.getWidth()) / 2f;
            Paint gp = null;
            if (grey) {
                gp = new Paint(Paint.ANTI_ALIAS_FLAG);
                gp.setColorFilter(greyFilter(invert));
            }
            cv.drawBitmap(colourIcon, off, off, gp);
        }
        cv.restore();
        return bmp;
    }

    /** A light diagonal sheen over the icon and a rim that catches the light at opposite corners. */
    private static Bitmap glassFinish(Bitmap src, int shape) {
        return glassFinish(src, shapePath(shape, src.getWidth()));
    }

    private static Bitmap glassFinish(Bitmap src, Path path) {
        Bitmap b = src.copy(Bitmap.Config.ARGB_8888, true);
        int s = b.getWidth();
        Canvas cv = new Canvas(b);
        cv.save();
        cv.clipPath(path);
        Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        sheen.setShader(new android.graphics.LinearGradient(0, 0, s, s,
                new int[]{0x59FFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x38FFFFFF}, new float[]{0f, 0.45f, 0.7f, 1f},
                android.graphics.Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, s, s, sheen);
        cv.restore();
        float w = Math.max(1.5f, s * 0.04f);
        float k = (s - w) / s;
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setScale(k, k, s / 2f, s / 2f);
        Path inner = new Path();
        path.transform(m, inner);
        Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(w);
        rim.setShader(new android.graphics.LinearGradient(0, 0, s, s,
                new int[]{0xEEFFFFFF, 0x22FFFFFF, 0x22FFFFFF, 0xCCFFFFFF}, new float[]{0f, 0.35f, 0.65f, 1f},
                android.graphics.Shader.TileMode.CLAMP));
        cv.drawPath(inner, rim);
        return b;
    }

    private static Bitmap plain(Context c, ComponentName cn, int px, int shape, String pack) {
        String ov = Tweaks.icon(c, cn);
        String key = cn.flattenToShortString() + "|" + px + "|" + shape + "|" + pack + "|" + (ov == null ? "" : ov)
                + Skin.iconKey(c, pack);
        Bitmap b = CACHE.get(key);
        if (b != null) {
            return b;
        }
        boolean fileOverride = ov != null && ov.startsWith("file:");
        if (!fileOverride) {
            b = diskGet(c, key, cn, pack);
            if (b != null) {
                CACHE.put(key, b);
                return b;
            }
        }
        if (ov != null) {
            b = override(c, ov, cn, px, shape);
            if (b != null) {
                CACHE.put(key, b);
                return b;
            }
        }
        Drawable d;
        try {
            d = c.getPackageManager().getActivityIcon(cn);
        } catch (Exception e) {
            d = c.getPackageManager().getDefaultActivityIcon();
        }
        IconPack ip = IconPack.get(c, pack);
        if (ip != null) {
            try {
                b = ip.icon(cn, px);
                if (b == null || blank(b) || featureless(b)) {
                    b = ip.fallback(d, px);
                }
            } catch (RuntimeException e) {
                b = null;
            }
            if (b != null && (blank(b) || featureless(b))) {
                b = null;     // the pack gave an empty tile: use the app's own icon
            }
        }
        if (b == null && Skin.themedIcons(c, pack)) {
            b = themed(c, cn, d, px, shape, Skin.CLEAR_PACK.equals(pack));      // null when the app has no monochrome icon: it keeps its own
            if (b == null) {
                b = fallbackTile(c, d, px, shape, pack);   // unless the person asked for one to be made
            }
        }
        if (b == null) {
            b = render(d, px, shape);
            if (blank(b)) {
                b = render(c.getPackageManager().getDefaultActivityIcon(), px, shape);
            }
        }
        CACHE.put(key, b);
        if (!fileOverride) {
            diskPut(c, key, cn, pack, b);
        }
        return b;
    }

    /** An icon the person chose by hand, or null if it can no longer be loaded (the normal icon is used then). */
    private static Bitmap override(Context c, String ov, ComponentName cn, int px, int shape) {
        try {
            if ("app".equals(ov)) {
                return render(c.getPackageManager().getActivityIcon(cn), px, shape);
            }
            if (ov.startsWith("pack:")) {
                int bar = ov.indexOf('|');
                IconPack ip = bar > 5 ? IconPack.get(c, ov.substring(5, bar)) : null;
                return ip == null ? null : ip.named(ov.substring(bar + 1), px);
            }
            if (ov.startsWith("file:")) {
                Bitmap pic = Tweaks.picture(c, ov.substring(5));
                return pic == null ? null : render(new android.graphics.drawable.BitmapDrawable(c.getResources(), pic), px, shape);
            }
        } catch (Exception e) {
            // fall through to the normal icon
        }
        return null;
    }

    /**
     * True for an empty tile: nothing in the middle of the bitmap stands out from its surroundings
     * (a smooth gradient or a flat colour), so there is no drawing on it.
     */
    static boolean featureless(Bitmap b) {
        int w = b.getWidth();
        int h = b.getHeight();
        int n = 20;
        int[] prev = null;
        int maxJump = 0;
        int[][] grid = new int[n][n];
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                int x = Math.round(w * (0.2f + 0.6f * i / (n - 1)));
                int y = Math.round(h * (0.2f + 0.6f * j / (n - 1)));
                grid[j][i] = b.getPixel(Math.min(w - 1, x), Math.min(h - 1, y));
            }
        }
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                if (i + 1 < n) {
                    maxJump = Math.max(maxJump, diff(grid[j][i], grid[j][i + 1]));
                }
                if (j + 1 < n) {
                    maxJump = Math.max(maxJump, diff(grid[j][i], grid[j + 1][i]));
                }
            }
        }
        return maxJump < 40;
    }

    private static int diff(int a, int b) {
        return Math.abs((a >>> 24) - (b >>> 24)) + Math.abs(((a >> 16) & 255) - ((b >> 16) & 255))
                + Math.abs(((a >> 8) & 255) - ((b >> 8) & 255)) + Math.abs((a & 255) - (b & 255));
    }

    /** True if almost nothing in the bitmap can be seen (fully see-through). */
    static boolean blank(Bitmap b) {
        int w = b.getWidth();
        int h = b.getHeight();
        int seen = 0;
        int step = Math.max(1, Math.min(w, h) / 24);
        int total = 0;
        for (int y = 0; y < h; y += step) {
            for (int x = 0; x < w; x += step) {
                total++;
                if ((b.getPixel(x, y) >>> 24) > 30) {
                    seen++;
                }
            }
        }
        return total > 0 && seen * 100 < total;     // under 1% of sampled points visible
    }

    /** The icon's outline for a shape, filling a square of the given size. */
    static Path shapePath(int shape, float s) {
        Path p = new Path();
        switch (shape) {
            case 1:
                p.addOval(new RectF(0, 0, s, s), Path.Direction.CW);
                break;
            case 2: {
                // a squircle: |x|^4 + |y|^4 = 1
                int n = 72;
                for (int i = 0; i <= n; i++) {
                    double t = 2 * Math.PI * i / n;
                    double cs = Math.cos(t);
                    double sn = Math.sin(t);
                    float x = (float) (Math.signum(cs) * Math.sqrt(Math.abs(cs)));
                    float y = (float) (Math.signum(sn) * Math.sqrt(Math.abs(sn)));
                    float px = s / 2f + x * s / 2f;
                    float py = s / 2f + y * s / 2f;
                    if (i == 0) {
                        p.moveTo(px, py);
                    } else {
                        p.lineTo(px, py);
                    }
                }
                p.close();
                break;
            }
            case 3:
                p.addRoundRect(new RectF(0, 0, s, s), s * 0.22f, s * 0.22f, Path.Direction.CW);
                break;
            case 5: {
                // "Trapezoid": a square with slanted sides, the top pushed right and the bottom pushed left, corners softened
                float k = s * 0.2f;
                Path q = new Path();
                q.moveTo(k, 0);
                q.lineTo(s, 0);
                q.lineTo(s - k, s);
                q.lineTo(0, s);
                q.close();
                Paint soft = new Paint(Paint.ANTI_ALIAS_FLAG);
                soft.setPathEffect(new android.graphics.CornerPathEffect(s * 0.09f));
                soft.getFillPath(q, p);
                break;
            }
            default:
                p.addRect(new RectF(0, 0, s, s), Path.Direction.CW);
                break;
        }
        return p;
    }

    private static Bitmap render(Drawable d, int px, int shape) {
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        if (shape == 0) {
            d.setBounds(0, 0, px, px);
            d.draw(cv);
            return bmp;
        }
        if (d instanceof AdaptiveIconDrawable) {
            AdaptiveIconDrawable a = (AdaptiveIconDrawable) d;
            int o = Math.round(px * 0.25f);   // the layers are 108dp, of which 72dp shows
            Drawable bg = a.getBackground();
            Drawable fg = a.getForeground();
            if (bg != null) {
                bg.setBounds(-o, -o, px + o, px + o);
                bg.draw(cv);
            }
            if (fg != null) {
                fg.setBounds(-o, -o, px + o, px + o);
                fg.draw(cv);
            }
        } else {
            Paint back = new Paint(Paint.ANTI_ALIAS_FLAG);
            back.setColor(0xFFF1F1F1);
            cv.drawRect(0, 0, px, px, back);
            int in = Math.round(px * 0.16f);
            d.setBounds(in, in, px - in, px - in);
            d.draw(cv);
        }
        Bitmap mask = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(0xFF000000);
        new Canvas(mask).drawPath(shapePath(shape, px), fill);
        Paint dstIn = new Paint(Paint.ANTI_ALIAS_FLAG);
        dstIn.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        cv.drawBitmap(mask, 0, 0, dstIn);
        mask.recycle();
        return bmp;
    }
}
