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

    /** Reads a picture the person chose, shrinks it to a screen-sized JPEG and keeps it for the page. */
    static boolean save(Context c, int page, Uri uri) {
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
            File f = file(c, page);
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
        final int mine = ++gen;
        if (!enabled) {
            pics = new Bitmap[0];
            invalidate();
            return;
        }
        final Context c = getContext();
        new Thread(() -> {
            android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
            Bitmap[] loaded = new Bitmap[pages];
            for (int i = 0; i < pages; i++) {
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
                    invalidate();
                }
            });
        }).start();
    }

    @Override
    protected void onDraw(Canvas cv) {
        if (!on || ws == null || pics.length == 0 || getWidth() == 0) {
            return;
        }
        int w = getWidth();
        int h = getHeight();
        float p = ws.getScrollX() / (float) w;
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
            // the picture is drawn a little larger than the screen so it has room to drift
            float scale = Math.max(w * (1f + 0.3f * par) / b.getWidth(), h * (1f + 0.3f * par) / b.getHeight());
            float dx = (k - p) * 0.15f * par * w;
            m.setScale(scale, scale);
            m.postTranslate(w / 2f + dx - b.getWidth() * scale / 2f, h / 2f - b.getHeight() * scale / 2f);
            paint.setAlpha(Math.round(255 * Math.min(1f, a)));
            cv.drawBitmap(b, m, paint);
        }
    }
}
