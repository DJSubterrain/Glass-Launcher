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
        zoom = LPrefs.clamp(pr.getInt(LPrefs.K_PAR_ZOOM, 115), 100, 200) / 100f;
        tiltSign = pr.getBoolean(LPrefs.K_TILT_INV, false) ? -1f : 1f;
        updateSensor();
        final boolean wantBase = par > 0f || tilt > 0f;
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

    private float tilt;                   // how much the picture follows the tilt of the phone, 0 to 1
    private float zoom = 1.15f;           // how much larger than the screen the picture is drawn, which is the room it has to move in
    private float tiltSign = 1f;
    private float rollS, pitchS, rollB, pitchB;     // smoothed angles, and the slowly following "neutral" angles
    private boolean haveAngles;
    private float outX, outY;             // the current movement, -1 to 1
    private android.hardware.SensorManager sensors;
    private boolean listening;

    private final android.hardware.SensorEventListener sensorListener = new android.hardware.SensorEventListener() {
        @Override
        public void onSensorChanged(android.hardware.SensorEvent e) {
            float ax = e.values[0];
            float ay = e.values[1];
            float az = e.values[2];
            float roll = (float) Math.toDegrees(Math.atan2(-ax, Math.sqrt(ay * ay + az * az)));
            float pitch = (float) Math.toDegrees(Math.atan2(az, ay));
            if (!haveAngles) {
                rollS = rollB = roll;
                pitchS = pitchB = pitch;
                haveAngles = true;
            }
            rollS += 0.2f * (roll - rollS);
            pitchS += 0.2f * (pitch - pitchS);
            // the neutral position follows how the phone is held, slowly, so any comfortable angle counts as "straight"
            rollB += 0.004f * (rollS - rollB);
            pitchB += 0.004f * (pitchS - pitchB);
            final float range = 14f;      // degrees of tilt for the full movement
            float tx = Math.max(-1f, Math.min(1f, (rollS - rollB) / range)) * tiltSign;
            float ty = Math.max(-1f, Math.min(1f, (pitchS - pitchB) / range)) * tiltSign;
            outX += 0.35f * (tx - outX);
            outY += 0.35f * (ty - outY);
            invalidate();
        }

        @Override
        public void onAccuracyChanged(android.hardware.Sensor s, int accuracy) { }
    };

    /** Listens to the phone's motion only while tilt parallax is on and the home screen is in front. */
    private void updateSensor() {
        boolean want = tilt > 0f && isAttachedToWindow() && hasWindowFocus();
        if (want == listening) {
            return;
        }
        try {
            if (want) {
                if (sensors == null) {
                    sensors = (android.hardware.SensorManager) getContext().getSystemService(Context.SENSOR_SERVICE);
                }
                android.hardware.Sensor acc = sensors == null ? null : sensors.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER);
                if (acc != null) {
                    haveAngles = false;
                    sensors.registerListener(sensorListener, acc, android.hardware.SensorManager.SENSOR_DELAY_GAME);
                    listening = true;
                }
            } else {
                if (sensors != null) {
                    sensors.unregisterListener(sensorListener);
                }
                listening = false;
                outX = 0f;
                outY = 0f;
                invalidate();
            }
        } catch (RuntimeException e) {
            listening = false;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateSensor();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (sensors != null) {
            sensors.unregisterListener(sensorListener);
        }
        listening = false;
        super.onDetachedFromWindow();
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        updateSensor();
    }

    /** Draws a picture covering the screen, enlarged by the zoom, then slid by the swipe and the tilt within the room that gives. */
    private void drawLayer(Canvas cv, Bitmap b, int alpha, float swipe, int w, int h) {
        float cover = Math.max(w / (float) b.getWidth(), h / (float) b.getHeight());
        float scale = cover * ((par > 0f || tilt > 0f) ? zoom : 1f);
        float slackX = Math.max(0f, (b.getWidth() * scale - w) / 2f);
        float slackY = Math.max(0f, (b.getHeight() * scale - h) / 2f);
        float dx = Math.max(-slackX, Math.min(slackX, slackX * (swipe * par + outX * tilt)));
        float dy = Math.max(-slackY, Math.min(slackY, slackY * outY * tilt));
        m.setScale(scale, scale);
        m.postTranslate(w / 2f + dx - b.getWidth() * scale / 2f, h / 2f + dy - b.getHeight() * scale / 2f);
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
        if (base != null && (par > 0f || tilt > 0f)) {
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
