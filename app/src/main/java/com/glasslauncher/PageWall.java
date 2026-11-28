package com.glasslauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * A different picture behind each desktop page. The pictures fade into each other as you swipe, and with parallax on they also
 * drift a little more slowly than the icons. Pages without a picture show the normal wallpaper.
 */
final class PageWall extends View {
    private Workspace ws;
    private Bitmap[] pics = new Bitmap[0];
    private Bitmap base;                  // the picture drawn behind everything when parallax is on, so that it can move
    private String loadedSig = "";
    private boolean on;
    private float par;
    private int gen;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Matrix m = new Matrix();
    private final Handler ui = new Handler(Looper.getMainLooper());

    PageWall(Context c) {
        super(c);
        setWillNotDraw(false);
    }

    void attach(Workspace w) {
        ws = w;
    }

    static File file(Context c, int page) {
        return new File(new File(c.getFilesDir(), "pagewalls"), "page" + page + ".jpg");
    }

    static boolean has(Context c, int page) {
        return file(c, page).exists();
    }

    static void remove(Context c, int page) {
        //noinspection ResultOfMethodCallIgnored
        file(c, page).delete();
    }

    static File baseFile(Context c) {
        return new File(new File(c.getFilesDir(), "pagewalls"), "base.jpg");
    }

    static boolean save(Context c, int page, Uri uri) {
        return saveTo(c, file(c, page), uri);
    }

    /**
     * When the person picks a new wallpaper in Android's own chooser, a parallax picture chosen earlier in the launcher would
     * keep covering it, so it is forgotten. The wallpaper's id is remembered between visits to tell that it changed.
     */
    static void forgetOldPictureIfWallpaperChanged(Context c) {
        try {
            int id = android.app.WallpaperManager.getInstance(c).getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM);
            android.content.SharedPreferences st = c.getSharedPreferences("wallstate", Context.MODE_PRIVATE);
            int last = st.getInt("system_id", Integer.MIN_VALUE);
            if (last != id) {
                android.util.Log.i("GlassWall", "wallpaper id changed " + last + " -> " + id + ", parallax picture "
                        + (last != Integer.MIN_VALUE && baseFile(c).exists() ? "deleted" : "kept"));
                if (last != Integer.MIN_VALUE) {
                    //noinspection ResultOfMethodCallIgnored
                    baseFile(c).delete();
                }
                st.edit().putInt("system_id", id).apply();
            }
        } catch (RuntimeException ignored) {
            // the id cannot be read: leave things as they are
        }
    }

    /** Remembers the phone's current wallpaper id as the one the launcher has dealt with (after the launcher itself set a wallpaper). */
    static void noteWallpaper(Context c) {
        try {
            int id = android.app.WallpaperManager.getInstance(c).getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM);
            c.getSharedPreferences("wallstate", Context.MODE_PRIVATE).edit().putInt("system_id", id).apply();
        } catch (RuntimeException ignored) {
            // the id cannot be read
        }
    }

    /** Writes what the launcher is drawing and why to logcat (tag GlassWall), for tracking down wallpaper problems. */
    static void logState(Context c, String why, String sig, boolean wantBase, Bitmap base) {
        try {
            android.app.WallpaperManager wm = android.app.WallpaperManager.getInstance(c);
            String colour = "none";
            if (base != null && base.getWidth() > 0 && base.getHeight() > 0) {
                colour = String.format("%08x/%08x/%08x", base.getPixel(base.getWidth() / 4, base.getHeight() / 4),
                        base.getPixel(base.getWidth() / 2, base.getHeight() / 2), base.getPixel(base.getWidth() * 3 / 4, base.getHeight() * 3 / 4));
            }
            android.util.Log.i("GlassWall", why + ": sig=" + sig + " wantBase=" + wantBase
                    + " baseFile=" + baseFile(c).exists()
                    + " systemId=" + wm.getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM)
                    + " lockId=" + wm.getWallpaperId(android.app.WallpaperManager.FLAG_LOCK)
                    + " live=" + (wm.getWallpaperInfo() != null ? wm.getWallpaperInfo().getComponent() : "no")
                    + " base=" + (base == null ? "null" : base.getWidth() + "x" + base.getHeight())
                    + " pixels(q/mid/3q)=" + colour);
        } catch (RuntimeException e) {
            android.util.Log.w("GlassWall", why + ": could not log", e);
        }
    }

    /** The current wallpaper as a picture, when Android lets the launcher read it (null for live wallpapers or when refused). */
    static Bitmap systemWallpaper(Context c) {
        try {
            android.app.WallpaperManager wm = android.app.WallpaperManager.getInstance(c);
            if (wm.getWallpaperInfo() != null) {
                return null;
            }
            android.graphics.drawable.Drawable d = wm.getDrawable();
            if (!(d instanceof android.graphics.drawable.BitmapDrawable)) {
                return null;
            }
            Bitmap b = ((android.graphics.drawable.BitmapDrawable) d).getBitmap();
            int big = Math.max(b.getWidth(), b.getHeight());
            if (big > 2600) {
                float k = 2600f / big;
                b = Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * k), Math.round(b.getHeight() * k), true);
            }
            return b;
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
    }

    /** Reads a picture the person chose, shrinks it to a screen-sized JPEG and keeps it. */
    static boolean saveTo(Context c, File f, Uri uri) {
        try {
            android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
            int target = Math.max(dm.widthPixels, dm.heightPixels);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, o);
            }
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= target) {
                sample *= 2;
            }
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            Bitmap src;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                src = BitmapFactory.decodeStream(in, null, o2);
            }
            if (src == null) {
                return false;
            }
            //noinspection ResultOfMethodCallIgnored
            f.getParentFile().mkdirs();
            try (FileOutputStream out = new FileOutputStream(f)) {
                src.compress(Bitmap.CompressFormat.JPEG, 88, out);
            }
            src.recycle();
            return true;
        } catch (Exception | OutOfMemoryError e) {
            return false;
        }
    }

    /** Applies the settings and reads the pictures (off the main thread). */
    void configure(final boolean enabled, int parallaxPct, final int pages) {
        on = enabled;
        par = LPrefs.clamp(parallaxPct, 0, 100) / 100f;
        android.content.SharedPreferences pr = LPrefs.get(getContext());
        tilt = LPrefs.clamp(pr.getInt(LPrefs.K_TILT, 0), 0, 100) / 100f;
        tiltV = LPrefs.tiltV(pr) / 100f;
        zoom = LPrefs.clamp(pr.getInt(LPrefs.K_PAR_ZOOM, 115), 100, 200) / 100f;
        tiltSrc.sign = pr.getBoolean(LPrefs.K_TILT_INV, false) ? -1f : 1f;
        updateSensor();
        forgetOldPictureIfWallpaperChanged(getContext());
        final boolean wantBase = par > 0f || tilt > 0f || tiltV > 0f;
        StringBuilder sg = new StringBuilder();
        sg.append(enabled).append('|').append(wantBase).append('|').append(pages);
        final Context c = getContext();
        if (wantBase) {
            sg.append('|').append(baseFile(c).lastModified());
            try {
                sg.append('|').append(android.app.WallpaperManager.getInstance(c).getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM));
            } catch (RuntimeException e) {
                sg.append("|?");
            }
        }
        if (enabled) {
            for (int i = 0; i < pages; i++) {
                sg.append('|').append(file(c, i).lastModified());
            }
        }
        final String sig = sg.toString();
        if (sig.equals(loadedSig)) {
            invalidate();           // nothing about the pictures changed: only the parallax amount might have
            return;
        }
        final int mine = ++gen;
        if (!enabled && !wantBase) {
            pics = new Bitmap[0];
            base = null;
            loadedSig = sig;
            invalidate();
            return;
        }
        new Thread(() -> {
            Bitmap newBase = null;
            if (wantBase) {
                File bf = baseFile(c);
                if (bf.exists()) {
                    try {
                        newBase = BitmapFactory.decodeFile(bf.getPath());
                    } catch (RuntimeException | OutOfMemoryError e) {
                        newBase = null;
                    }
                }
                if (newBase == null) {
                    newBase = systemWallpaper(c);
                }
            }
            final Bitmap baseOut = newBase;
            logState(c, "configure", sig, wantBase, baseOut);
            android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
            Bitmap[] loaded = new Bitmap[enabled ? pages : 0];
            for (int i = 0; i < loaded.length; i++) {
                File f = file(c, i);
                if (!f.exists()) {
                    continue;
                }
                try {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    BitmapFactory.decodeFile(f.getPath(), o);
                    int sample = 1;
                    while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= Math.max(dm.widthPixels, dm.heightPixels)) {
                        sample *= 2;
                    }
                    BitmapFactory.Options o2 = new BitmapFactory.Options();
                    o2.inSampleSize = sample;
                    loaded[i] = BitmapFactory.decodeFile(f.getPath(), o2);
                } catch (RuntimeException | OutOfMemoryError e) {
                    loaded[i] = null;
                }
            }
            ui.post(() -> {
                if (mine == gen) {
                    pics = loaded;
                    base = baseOut;
                    loadedSig = sig;
                    invalidate();
                }
            });
        }).start();
    }

    // ------------------------------------------------------------ tilting the phone

    private float tiltV;                  // the same for the up-and-down movement
    private float tilt;                   // how much the picture follows the tilt of the phone, 0 to 1
    private float zoom = 1.15f;           // how much larger than the screen the picture is drawn, which is the room it has to move in
    private final TiltSource tiltSrc = new TiltSource(getContext(), this::invalidate);

    /** Listens to the phone's motion only while tilt parallax is on and the home screen is in front. */
    private void updateSensor() {
        if ((tilt > 0f || tiltV > 0f) && isAttachedToWindow() && hasWindowFocus()) {
            tiltSrc.start();
        } else {
            tiltSrc.stop();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateSensor();
    }

    @Override
    protected void onDetachedFromWindow() {
        tiltSrc.stop();
        super.onDetachedFromWindow();
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        updateSensor();
    }

    /** How much of the picture's spare room a full tilt (60 degrees) uses at 100%. 0.43 over 60 degrees moves the picture as much per degree as 0.1 over 14 did. */
    static final float TILT_SCALE = 0.43f;

    /**
     * Places a picture so that it covers a w by h area, enlarged by the zoom, then slid sideways by shiftX and up or down by
     * shiftY (each -1 to 1 of the room the zoom and the picture's shape leave).
     */
    static void place(Matrix m, Bitmap b, int w, int h, float zoom, float shiftX, float shiftY) {
        float cover = Math.max(w / (float) b.getWidth(), h / (float) b.getHeight());
        float scale = cover * zoom;
        float slackX = Math.max(0f, (b.getWidth() * scale - w) / 2f);
        float slackY = Math.max(0f, (b.getHeight() * scale - h) / 2f);
        float dx = Math.max(-slackX, Math.min(slackX, slackX * shiftX));
        float dy = Math.max(-slackY, Math.min(slackY, slackY * shiftY));
        m.setScale(scale, scale);
        m.postTranslate(w / 2f + dx - b.getWidth() * scale / 2f, h / 2f + dy - b.getHeight() * scale / 2f);
    }

    private void drawLayer(Canvas cv, Bitmap b, int alpha, float swipe, int w, int h) {
        place(m, b, w, h, (par > 0f || tilt > 0f || tiltV > 0f) ? zoom : 1f, swipe * par + tiltSrc.x * tilt * TILT_SCALE, tiltSrc.y * tiltV * TILT_SCALE);
        paint.setAlpha(alpha);
        cv.drawBitmap(b, m, paint);
    }

    @Override
    protected void onDraw(Canvas cv) {
        if (ws == null || getWidth() == 0) {
            return;
        }
        int w = getWidth();
        int h = getHeight();
        float p = ws.getScrollX() / (float) w;
        if (base != null && (par > 0f || tilt > 0f || tiltV > 0f)) {
            int pages = Math.max(1, ws.getPageCount());
            float f = pages > 1 ? Math.max(0f, Math.min(1f, p / (pages - 1))) : 0.5f;
            drawLayer(cv, base, 255, (0.5f - f) * 2f, w, h);
        }
        if (!on || pics.length == 0) {
            return;
        }
        int n = pics.length;
        int k0 = (int) Math.floor(p);
        for (int k = k0; k <= k0 + 1; k++) {
            float a = 1f - Math.abs(p - k);
            if (a <= 0.01f) {
                continue;
            }
            Bitmap b = pics[((k % n) + n) % n];
            if (b == null) {
                continue;
            }
            drawLayer(cv, b, Math.round(255 * Math.min(1f, a)), k - p, w, h);
        }
    }
}
