package com.glasslauncher;

import android.animation.ValueAnimator;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.os.BatteryManager;
import android.os.SystemClock;
import android.view.DisplayCutout;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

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
    private static final float RIPPLE_DP = 26f;   // how far a ripple reaches by default
    private float reach = RIPPLE_DP;               // px, from the setting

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
    private float startDeg;        // where the ring starts: 0 = straight above the camera, positive moves it clockwise
    private float pulseSpeed = 1f; // ripple speed, 1 = normal
    private int rippleStyle;       // 0 water, 1 plain rings
    private float crackle;         // 0..1, how often small sparks flicker along the ripples
    private final Random rnd = new Random();
    private final ArrayList<Spark> sparks = new ArrayList<>();
    private final Path sparkPath = new Path();
    private final Paint sparkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint water = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix unit = new Matrix();
    private LinearGradient lightShade;
    private long lastFrame;

    /** A short, faint, jagged flicker of energy riding on one of the ripples. */
    private static final class Spark {
        int wave;
        float phaseAtBirth;
        float a0;
        float span;
        float[] jit = new float[7];
        long born;
        long life;
        float flicker;
    }
    private ValueAnimator pulser;
    private SweepGradient shader;
    private int shaderLevel = -1;
    private int shaderStyle = -1;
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
        return Math.round(2 * (r + th * 3.2f + LPrefs.clamp(p.getInt(LPrefs.K_RING_PULSE_REACH, (int) RIPPLE_DP), 8, 90) * d + 6 * d));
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
        startDeg = LPrefs.clamp(p.getInt(LPrefs.K_RING_START, 0), -180, 180);
        rippleStyle = LPrefs.clamp(p.getInt(LPrefs.K_RING_RIPPLE_STYLE, 0), 0, 1);
        crackle = LPrefs.clamp(p.getInt(LPrefs.K_RING_CRACKLE, 35), 0, 100) / 100f;
        reach = LPrefs.clamp(p.getInt(LPrefs.K_RING_PULSE_REACH, (int) RIPPLE_DP), 8, 90) * d;
        pulseSpeed = LPrefs.clamp(p.getInt(LPrefs.K_RING_PULSE_SPEED, 100), 25, 300) / 100f;
        if (pulser != null) {
            pulser.setDuration(Math.round(2800 / pulseSpeed));
        }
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
                pulser.setDuration(Math.round(2800 / pulseSpeed));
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
        sparks.clear();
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

    /**
     * A sweep gradient is a full circle, so what lies either side of its seam matters: the blurred glow and
     * the round start cap reach past the ends of the arc. Colours are therefore squeezed into the arc itself, the
     * stretch just before the start is the start colour and the stretch just after the end is the end colour,
     * so the ring stops cleanly at the battery level with no line or stray blob. A (nearly) full ring blends the
     * last few degrees back to the start colour instead of leaving a hard red/green seam.
     */
    private static SweepGradient buildShader(float cx, float cy, float frac, int style) {
        // the arc's own colour points, as (position, colour)
        java.util.ArrayList<Float> pos = new java.util.ArrayList<>();
        java.util.ArrayList<Integer> col = new java.util.ArrayList<>();
        boolean full = frac >= 0.999f;
        float sc = frac > 0.88f ? 0.88f : 1f;          // a full ring blends back to red over its last few degrees
        if (style == 1) {
            int head = colourAt(frac);
            int deep = Color.rgb(Math.round(Color.red(head) * 0.62f), Math.round(Color.green(head) * 0.62f),
                    Math.round(Color.blue(head) * 0.62f));
            pos.add(0f); col.add(deep);
            pos.add(Math.max(0.01f, Math.min(frac, 0.88f))); col.add(head);
        } else {
            for (int i = 0; i < STOPS.length; i++) {
                float p = STOPS[i] * sc;
                if (p < frac - 0.002f) {
                    pos.add(p); col.add(COLOURS[i]);
                }
            }
            if (!full) {
                pos.add(frac); col.add(colourAt(Math.min(1f, frac / sc)));
            } else {
                pos.add(sc); col.add(COLOURS[COLOURS.length - 1]);
            }
        }
        int startCol = col.get(0);
        int endCol = col.get(col.size() - 1);
        float last = pos.get(pos.size() - 1);
        if (!full && last < frac) {                     // hold the end colour right to the end of the arc
            pos.add(frac); col.add(endCol);
        }
        if (!full && frac < 0.75f) {
            // the stretch after the end keeps the end colour, the stretch before the start keeps the start colour
            float m = frac + (1f - frac) / 2f;
            pos.add(m); col.add(endCol);
            pos.add(m + 0.0005f); col.add(startCol);
        }
        pos.add(1f); col.add(startCol);
        int k = pos.size();
        int[] c2 = new int[k];
        float[] s2 = new float[k];
        for (int i = 0; i < k; i++) {
            c2[i] = col.get(i);
            s2[i] = i == k - 1 ? 1f : Math.min(0.9999f, i == 0 ? Math.max(0f, pos.get(i)) : Math.max(pos.get(i), s2[i - 1] + 0.0001f));
        }
        s2[0] = 0f;
        return new SweepGradient(cx, cy, c2, s2);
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
            if (shader == null || shaderCx != Math.round(cx) || shaderLevel != level || shaderStyle != style) {
                shader = buildShader(cx, cy, frac, style);
                shaderCx = Math.round(cx);
                shaderLevel = level;
                shaderStyle = style;
            }
            // the round caps stick out half a line-width past each end of the arc, so the arc itself is shortened by that
            // much at both ends: the glowing line then starts exactly at the start point and stops exactly at the level
            float capDeg = (float) Math.toDegrees((thick / 2f) / radius);
            float sweep = 360f * level / 100f;
            float from = 0f;
            if (level < 100) {
                from = capDeg;
                sweep = Math.max(0.1f, sweep - 2f * capDeg);
            }
            c.save();
            c.scale(-1f, 1f, cx, cy);                 // counter-clockwise
            c.rotate(-90f - startDeg, cx, cy);        // starting at the top (or where the setting says)
            if (glowAmt > 0f) {
                // two wide, soft passes under the bright line make the glow; none of it falls inside the ring
                c.save();
                android.graphics.Path inner = new android.graphics.Path();
                inner.addCircle(cx, cy, Math.max(0f, radius - thick / 2f), android.graphics.Path.Direction.CW);
                c.clipOutPath(inner);
                glow.setShader(shader);
                glow.setStrokeWidth(thick * 3.4f);
                glow.setMaskFilter(wideBlur);
                glow.setAlpha(Math.round(150 * glowAmt));
                c.drawArc(box, from, sweep, false, glow);
                glow.setStrokeWidth(thick * 1.9f);
                glow.setMaskFilter(tightBlur);
                glow.setAlpha(Math.round(190 * glowAmt));
                c.drawArc(box, from, sweep, false, glow);
                c.restore();
            }
            core.setShader(shader);
            core.setStrokeWidth(thick);
            core.setAlpha(255);
            c.drawArc(box, from, sweep, false, core);
            c.restore();
        }

        if (charging && pulse) {
            int head = colourAt(level / 100f);
            if (rippleStyle == 0 && lightShade == null) {
                // light from the top left, shade at the bottom right: scaled onto each wave
                lightShade = new LinearGradient(-1f, -1f, 1f, 1f,
                        new int[]{0xE6FFFFFF, 0x00FFFFFF, 0x00000000, 0x66000000},
                        new float[]{0f, 0.42f, 0.58f, 1f}, Shader.TileMode.CLAMP);
            }
            for (int k = 0; k < 3; k++) {
                float p = (t + k / 3f) % 1f;
                float rr = radius + thick / 2f + p * reach;
                float fade = (1f - p) * (1f - p);
                if (rippleStyle == 0) {
                    drawWater(c, cx, cy, rr, p, fade, head);
                } else {
                    wave.setColor(head);
                    wave.setAlpha(Math.round(170 * fade * (0.55f + 0.45f * glowAmt)));
                    wave.setStrokeWidth(Math.max(1f, thick * (0.9f - 0.55f * p)));
                    c.drawCircle(cx, cy, rr, wave);
                }
            }
            if (crackle > 0f) {
                drawSparks(c, cx, cy, head);
            }
        } else if (!sparks.isEmpty()) {
            sparks.clear();
        }
    }

    /** A wave that looks like water: a tinted body, a crest lit from the top left and a shaded trough on the far side. */
    private void drawWater(Canvas c, float cx, float cy, float rr, float p, float fade, int head) {
        float w = Math.max(1.6f * d, thick * (1.5f - 0.7f * p));
        water.setStyle(Paint.Style.STROKE);
        // the tinted body of the wave
        water.setShader(null);
        water.setColor(head);
        water.setAlpha(Math.round(70 * fade * (0.6f + 0.4f * glowAmt)));
        water.setStrokeWidth(w * 2.2f);
        c.drawCircle(cx, cy, rr, water);
        // lit crest and shaded trough
        unit.reset();
        unit.postScale(rr, rr);
        unit.postTranslate(cx, cy);
        lightShade.setLocalMatrix(unit);
        water.setShader(lightShade);
        water.setAlpha(Math.round(255 * fade));
        water.setStrokeWidth(w);
        c.drawCircle(cx, cy, rr, water);
        // a hair-thin bright edge on the outside, like light catching the surface
        water.setShader(null);
        water.setColor(0xFFFFFFFF);
        water.setAlpha(Math.round(55 * fade));
        water.setStrokeWidth(Math.max(1f, d * 0.9f));
        c.drawCircle(cx, cy, rr + w * 0.55f, water);
    }

    /** Now and then a short jagged flicker of energy rides along one of the waves; faint, quick and random. */
    private void drawSparks(Canvas c, float cx, float cy, int head) {
        long now = SystemClock.uptimeMillis();
        float dt = lastFrame == 0 ? 16f : Math.min(100f, now - lastFrame);
        lastFrame = now;
        // roughly one spark a second at the default setting
        if (sparks.size() < 3 && rnd.nextFloat() < (2.8f * crackle) * dt / 1000f) {
            Spark s = new Spark();
            s.wave = rnd.nextInt(3);
            s.phaseAtBirth = (t + s.wave / 3f) % 1f;
            if (s.phaseAtBirth > 0.08f && s.phaseAtBirth < 0.7f) {
                s.a0 = rnd.nextFloat() * 360f;
                s.span = 12f + rnd.nextFloat() * 16f;
                for (int i = 0; i < s.jit.length; i++) {
                    s.jit[i] = (i % 2 == 0 ? 1f : -1f) * (0.8f + rnd.nextFloat() * 2.2f);
                }
                s.born = now;
                s.life = 150 + rnd.nextInt(130);
                s.flicker = 0.7f + rnd.nextFloat() * 0.3f;
                sparks.add(s);
            }
        }
        sparkPaint.setStyle(Paint.Style.STROKE);
        sparkPaint.setStrokeJoin(Paint.Join.ROUND);
        sparkPaint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = sparks.size() - 1; i >= 0; i--) {
            Spark s = sparks.get(i);
            float age = (now - s.born) / (float) s.life;
            float p = (t + s.wave / 3f) % 1f;
            if (age >= 1f || p < s.phaseAtBirth - 0.001f) {
                sparks.remove(i);
                continue;
            }
            float env = (float) Math.sin(Math.PI * age) * s.flicker * (1f - p) * (rnd.nextFloat() < 0.2f ? 0.5f : 1f);
            float rr = radius + thick / 2f + p * reach;
            sparkPath.reset();
            int n = s.jit.length;
            for (int j = 0; j < n; j++) {
                double a = Math.toRadians(s.a0 + s.span * j / (n - 1f));
                float r2 = rr + s.jit[j] * d;
                float x = cx + (float) Math.cos(a) * r2;
                float y = cy + (float) Math.sin(a) * r2;
                if (j == 0) {
                    sparkPath.moveTo(x, y);
                } else {
                    sparkPath.lineTo(x, y);
                }
            }
            sparkPaint.setMaskFilter(tightBlur);
            sparkPaint.setColor(head);
            sparkPaint.setAlpha(Math.round(120 * env));
            sparkPaint.setStrokeWidth(2.6f * d);
            c.drawPath(sparkPath, sparkPaint);
            sparkPaint.setMaskFilter(null);
            sparkPaint.setColor(0xFFFFFFFF);
            sparkPaint.setAlpha(Math.round(170 * env));
            sparkPaint.setStrokeWidth(Math.max(1f, 0.9f * d));
            c.drawPath(sparkPath, sparkPaint);
        }
    }
}
