package com.glasslauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;

/**
 * The settings preview for parallax: a small phone screen showing the wallpaper picture and a few icons. It moves with the real
 * tilt of the phone, with a finger dragged over it, and slowly sways by itself to show the swipe effect, using the sliders as they
 * are set.
 */
final class ParallaxPreview extends View {
    private final float d;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix m = new Matrix();
    private final Path clip = new Path();
    private final RectF frame = new RectF();
    private final TiltSource tilt;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Bitmap pic;
    private boolean usingSample;
    private float dragX;       // a finger dragged over the preview stands in for tilting the phone
    private float dragY;
    private float downX;
    private float downY;
    private boolean dragging;
    private final long born = System.currentTimeMillis();

    ParallaxPreview(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        tilt = new TiltSource(c, this::invalidate);
        loadPicture();
    }

    /** The parallax picture, your current wallpaper if Android lets the launcher read it, or a sample picture. */
    private void loadPicture() {
        final Context c = getContext();
        new Thread(() -> {
            Bitmap b = null;
            try {
                if (PageWall.baseFile(c).exists()) {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inSampleSize = 2;
                    b = BitmapFactory.decodeFile(PageWall.baseFile(c).getPath(), o);
                }
            } catch (RuntimeException | OutOfMemoryError e) {
                b = null;
            }
            if (b == null) {
                b = PageWall.systemWallpaper(c);
            }
            final boolean sample = b == null;
            if (sample) {
                b = samplePicture();
            }
            final Bitmap out = b;
            ui.post(() -> {
                pic = out;
                usingSample = sample;
                invalidate();
            });
        }).start();
    }

    /** A colourful picture with plenty of detail, so that the movement is easy to see. */
    private static Bitmap samplePicture() {
        int s = 900;
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, s, s, new int[]{0xFF5B3F8C, 0xFF1F6F8F, 0xFF2D8F6A}, null, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, s, s, p);
        p.setShader(null);
        for (int i = 0; i < 9; i++) {
            p.setColor(0x22FFFFFF);
            cv.drawCircle(s * (0.1f + 0.1f * i), s * (0.5f + 0.35f * (float) Math.sin(i * 1.3)), s * (0.05f + 0.02f * (i % 3)), p);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(s * 0.006f);
        p.setColor(0x55FFFFFF);
        for (int i = 1; i < 10; i++) {
            cv.drawLine(s * i / 10f, 0, s * i / 10f, s, p);
            cv.drawLine(0, s * i / 10f, s, s * i / 10f, p);
        }
        return b;
    }

    boolean sampleShown() {
        return usingSample;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        syncSensor();
    }

    @Override
    protected void onDetachedFromWindow() {
        tilt.stop();
        super.onDetachedFromWindow();
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        syncSensor();
    }

    private void syncSensor() {
        if (isAttachedToWindow() && hasWindowFocus()) {
            tilt.sign = LPrefs.get(getContext()).getBoolean(LPrefs.K_TILT_INV, false) ? -1f : 1f;
            tilt.start();
        } else {
            tilt.stop();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX() - dragX * frame.width() / 2f;
                downY = e.getY() - dragY * frame.height() / 2f;
                dragging = true;
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                dragX = Math.max(-1f, Math.min(1f, (e.getX() - downX) / (frame.width() / 2f)));
                dragY = Math.max(-1f, Math.min(1f, (e.getY() - downY) / (frame.height() / 2f)));
                invalidate();
                return true;
            default:
                dragging = false;
                invalidate();
                return true;
        }
    }

    @Override
    protected void onDraw(Canvas cv) {
        int vw = getWidth();
        int vh = getHeight();
        // a phone-shaped screen in the middle
        float fh = vh - 8 * d;
        float fw = Math.min(vw - 8 * d, fh * 0.5f);
        frame.set((vw - fw) / 2f, (vh - fh) / 2f, (vw + fw) / 2f, (vh + fh) / 2f);
        clip.reset();
        clip.addRoundRect(frame, 20 * d, 20 * d, Path.Direction.CW);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x33000000);
        cv.drawPath(clip, paint);
        if (pic != null) {
            android.content.SharedPreferences pr = LPrefs.get(getContext());
            float tiltAmt = LPrefs.clamp(pr.getInt(LPrefs.K_TILT, 0), 0, 100) / 100f;
            float tiltAmtV = LPrefs.tiltV(pr) / 100f;
            float swipeAmt = LPrefs.clamp(pr.getInt(LPrefs.K_PARALLAX, 0), 0, 100) / 100f;
            float zoom = LPrefs.clamp(pr.getInt(LPrefs.K_PAR_ZOOM, 115), 100, 200) / 100f;
            float sign = pr.getBoolean(LPrefs.K_TILT_INV, false) ? -1f : 1f;
            tilt.sign = sign;
            // the finger drag counts as a tilt too (the same way round as the real one)
            float tx = Math.max(-1f, Math.min(1f, tilt.x + dragX * 0.33f * sign));
            float ty = Math.max(-1f, Math.min(1f, tilt.y + dragY * 0.33f * sign));
            // the swipe effect sways slowly by itself, as if going from page to page and back
            float sway = swipeAmt > 0f ? (float) Math.sin((System.currentTimeMillis() - born) / 1600.0) : 0f;
            cv.save();
            cv.clipPath(clip);
            cv.translate(frame.left, frame.top);
            PageWall.place(m, pic, Math.round(frame.width()), Math.round(frame.height()),
                    (swipeAmt > 0f || tiltAmt > 0f || tiltAmtV > 0f) ? zoom : 1f, sway * swipeAmt + tx * tiltAmt * PageWall.TILT_SCALE, ty * tiltAmtV * PageWall.TILT_SCALE);
            paint.setAlpha(255);
            cv.drawBitmap(pic, m, paint);
            // a few icons that stay put, so the picture is seen moving behind them
            float cell = frame.width() / 4f;
            paint.setColor(0x55FFFFFF);
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 3; c++) {
                    float cx = cell * (c + 0.9f) + cell * 0.1f;
                    float cy = frame.height() * 0.12f + r * cell * 1.15f;
                    cv.drawRoundRect(cx - cell * 0.3f, cy, cx + cell * 0.3f, cy + cell * 0.6f, cell * 0.16f, cell * 0.16f, paint);
                }
            }
            cv.restore();
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2 * d);
            paint.setColor(0x99FFFFFF);
            cv.drawPath(clip, paint);
            if (swipeAmt > 0f) {
                postInvalidateOnAnimation();
            }
        }
    }
}
