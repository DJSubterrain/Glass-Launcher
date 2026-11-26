package com.glasslauncher;

import android.animation.ValueAnimator;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.os.BatteryManager;
import android.view.DisplayCutout;
import android.view.View;

import java.util.List;

/**
 * A glowing battery gauge drawn round the front camera. It starts at the top and runs counter-clockwise, the colour
 * going from red through orange and yellow to green along the ring, so the colour at the end of the glow shows the
 * charge and a full battery is the whole ring. While charging, ripples spread outward from the ring like a drop
 * landing in water.
 */
final class BatteryRing extends View {
    private static final int[] COLOURS = {0xFFFF3B30, 0xFFFF9500, 0xFFFFD60A, 0xFF30D158};
    private static final float[] STOPS = {0f, 0.34f, 0.67f, 1f};
    /** How far the charging ripples travel beyond the ring, in dp. */
    private static final float RIPPLE_DP = 26f;

    private final float d;
    private final Paint core = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wave = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private int level = 100;
    private boolean charging;
    private float radius;          // centre line of the ring, px
    private float thick;           // px
    private float glowAmt;         // 0..1
    private boolean pulse = true;
    private boolean showTrack = true;
    private boolean demo;            // a preview in the settings: shows the level it is given, not the real battery
    private int style;             // 0 spectrum along the ring, 1 one colour that follows the charge
    private float t;               // ripple phase 0..1
    private ValueAnimator pulser;
    private SweepGradient shader;
    private BlurMaskFilter wideBlur;
    private BlurMaskFilter tightBlur;
    private int shaderCx = Integer.MIN_VALUE;

    private final BroadcastReceiver battery = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            read(i);
        }
    };

    BatteryRing(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        setLayerType(LAYER_TYPE_SOFTWARE, null);          // the soft glow uses a blur
        setWillNotDraw(false);
        core.setStyle(Paint.Style.STROKE);
        core.setStrokeCap(Paint.Cap.ROUND);
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeCap(Paint.Cap.ROUND);
        track.setStyle(Paint.Style.STROKE);
        wave.setStyle(Paint.Style.STROKE);
    }

    // ------------------------------------------------------------------ where the camera is

    /** The centre of the ring and the radius of the camera hole, in screen pixels: {x, y, lensRadius}. */
    static float[] locate(Context c, DisplayCutout cutout, int screenW, int topInset) {
        float d = c.getResources().getDisplayMetrics().density;
        android.content.SharedPreferences p = LPrefs.get(c);
        float cx = screenW / 2f;
        float cy = Math.max(topInset / 2f, 12 * d);
        float lens = 7 * d;
        if (cutout != null) {
            List<Rect> rects = cutout.getBoundingRects();
            Rect best = null;
            for (Rect r : rects) {
                if (best == null || r.centerY() < best.centerY()) {
                    best = r;
                }
            }
            if (best != null) {
                cx = best.exactCenterX();
                cy = best.exactCenterY();
                lens = Math.max(best.width(), best.height()) / 2f;
            }
        }
        int own = LPrefs.clamp(p.getInt(LPrefs.K_RING_LENS, 20), 0, 60);     // Android's cut-out box is usually bigger than the hole
        if (own > 0) {
            lens = own * d;
        }
        cx += LPrefs.clamp(p.getInt(LPrefs.K_RING_DX, 0), -60, 60) * d;
        cy += LPrefs.clamp(p.getInt(LPrefs.K_RING_DY, 0), -60, 60) * d;
        return new float[]{cx, cy, lens};
    }

    /** The side of the square this view needs for a camera hole of the given radius. */
    static int sizeFor(Context c, float lens) {
        float d = c.getResources().getDisplayMetrics().density;
        android.content.SharedPreferences p = LPrefs.get(c);
        float gap = LPrefs.clamp(p.getInt(LPrefs.K_RING_GAP, 0), -10, 40) * d;
        float th = LPrefs.clamp(p.getInt(LPrefs.K_RING_THICK, 4), 1, 10) * d;
        float r = lens + gap + th / 2f;
        return Math.round(2 * (r + th * 3.2f + RIPPLE_DP * d + 6 * d));
    }

    /** Reads the settings and the size of the camera hole. */
    void configure(float lens) {
        android.content.SharedPreferences p = LPrefs.get(getContext());
        float gap = LPrefs.clamp(p.getInt(LPrefs.K_RING_GAP, 0), -10, 40) * d;
        thick = LPrefs.clamp(p.getInt(LPrefs.K_RING_THICK, 4), 1, 10) * d;
        glowAmt = LPrefs.clamp(p.getInt(LPrefs.K_RING_GLOW, 60), 0, 100) / 100f;
        pulse = p.getBoolean(LPrefs.K_RING_PULSE, true);
        showTrack = p.getBoolean(LPrefs.K_RING_TRACK, true);
        style = LPrefs.clamp(p.getInt(LPrefs.K_RING_STYLE, 0), 0, 1);
        radius = lens + gap + thick / 2f;
        shader = null;
        wideBlur = new BlurMaskFilter(Math.max(1f, thick * (1.2f + 2.4f * glowAmt)), BlurMaskFilter.Blur.NORMAL);
        tightBlur = new BlurMaskFilter(Math.max(1f, thick * 0.9f), BlurMaskFilter.Blur.NORMAL);
        updatePulser();
        invalidate();
    }

    // ------------------------------------------------------------------ battery

    /** Shows a made-up charge instead of the real battery (the preview in the settings). */
    void setDemo(int lv, boolean isCharging) {
        demo = true;
        level = Math.max(0, Math.min(100, lv));
        charging = isCharging;
        updatePulser();
        invalidate();
    }

    private void read(Intent i) {
        if (i == null || demo) {
            return;
        }
        int lv = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        int plug = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        if (lv >= 0 && sc > 0) {
            level = Math.max(0, Math.min(100, Math.round(lv * 100f / sc)));
        }
        charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || (plug != 0 && status != BatteryManager.BATTERY_STATUS_FULL && level < 100);
        updatePulser();
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        read(getContext().registerReceiver(battery, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)));
        updatePulser();
    }

    @Override
    protected void onDetachedFromWindow() {
        try {
            getContext().unregisterReceiver(battery);
        } catch (RuntimeException ignored) {
            // not registered
        }
        stopPulser();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View v, int vis) {
        super.onVisibilityChanged(v, vis);
        updatePulser();
    }

    private void updatePulser() {
        if (charging && pulse && isAttachedToWindow() && getVisibility() == VISIBLE && getWindowVisibility() == VISIBLE) {
            if (pulser == null) {
                pulser = ValueAnimator.ofFloat(0f, 1f);
                pulser.setDuration(2800);
                pulser.setRepeatCount(ValueAnimator.INFINITE);
                pulser.setInterpolator(new android.view.animation.LinearInterpolator());
                pulser.addUpdateListener(a -> {
                    t = (float) a.getAnimatedValue();
                    invalidate();
                });
                pulser.start();
            }
        } else {
            stopPulser();
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int vis) {
        super.onWindowVisibilityChanged(vis);
        updatePulser();
    }

    private void stopPulser() {
        if (pulser != null) {
            pulser.cancel();
            pulser = null;
        }
        t = 0f;
    }

    // ------------------------------------------------------------------ drawing

    /** The colour at a position along the ring (0 = the start at the top, 1 = all the way round). */
    static int colourAt(float f) {
        f = Math.max(0f, Math.min(1f, f));
        for (int i = 1; i < STOPS.length; i++) {
            if (f <= STOPS[i]) {
                float k = (f - STOPS[i - 1]) / (STOPS[i] - STOPS[i - 1]);
                return Color.rgb(
                        Math.round(Color.red(COLOURS[i - 1]) * (1 - k) + Color.red(COLOURS[i]) * k),
                        Math.round(Color.green(COLOURS[i - 1]) * (1 - k) + Color.green(COLOURS[i]) * k),
                        Math.round(Color.blue(COLOURS[i - 1]) * (1 - k) + Color.blue(COLOURS[i]) * k));
            }
        }
        return COLOURS[COLOURS.length - 1];
    }

    @Override
    protected void onDraw(Canvas c) {
        if (radius <= 0f || wideBlur == null) {
            return;
        }
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        box.set(cx - radius, cy - radius, cx + radius, cy + radius);

        if (showTrack) {
            track.setStrokeWidth(Math.max(1f, thick * 0.55f));
            track.setColor(0x38FFFFFF);
            c.drawOval(box, track);
        }

        if (level > 0) {
            float frac = level / 100f;
            if (style == 1) {
                // one colour for the whole arc, deeper at the start and brightest at the end; it moves red to green with the charge
                int head = colourAt(frac);
                int deep = Color.rgb(Math.round(Color.red(head) * 0.62f), Math.round(Color.green(head) * 0.62f),
                        Math.round(Color.blue(head) * 0.62f));
                shader = new SweepGradient(cx, cy, new int[]{deep, head, head}, new float[]{0f, Math.max(0.02f, frac), 1f});
                shaderCx = Integer.MIN_VALUE;
            } else if (shader == null || shaderCx != Math.round(cx)) {
                shader = new SweepGradient(cx, cy, COLOURS, STOPS);
                shaderCx = Math.round(cx);
            }
            float sweep = 360f * level / 100f;
            c.save();
            c.scale(-1f, 1f, cx, cy);                 // counter-clockwise
            c.rotate(-90f, cx, cy);                   // starting at the top
            if (glowAmt > 0f) {
                // two wide, soft passes under the bright line make the glow
                glow.setShader(shader);
                glow.setStrokeWidth(thick * 3.4f);
                glow.setMaskFilter(wideBlur);
                glow.setAlpha(Math.round(150 * glowAmt));
                c.drawArc(box, 0f, sweep, false, glow);
                glow.setStrokeWidth(thick * 1.9f);
                glow.setMaskFilter(tightBlur);
                glow.setAlpha(Math.round(190 * glowAmt));
                c.drawArc(box, 0f, sweep, false, glow);
            }
            core.setShader(shader);
            core.setStrokeWidth(thick);
            core.setAlpha(255);
            c.drawArc(box, 0f, sweep, false, core);
            c.restore();
        }

        if (charging && pulse) {
            int head = colourAt(level / 100f);
            for (int k = 0; k < 3; k++) {
                float p = (t + k / 3f) % 1f;
                float grow = p * RIPPLE_DP * d;
                float fade = (1f - p) * (1f - p);
                wave.setColor(head);
                wave.setAlpha(Math.round(170 * fade * (0.55f + 0.45f * glowAmt)));
                wave.setStrokeWidth(Math.max(1f, thick * (0.9f - 0.55f * p)));
                c.drawCircle(cx, cy, radius + thick / 2f + grow, wave);
            }
        }
    }
}
