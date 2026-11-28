package com.glasslauncher;

import android.animation.ValueAnimator;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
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
    private float crackle;         // 0..1, how often a discharge runs along the ripples
    private float crackleVis = 0.35f; // 0..1, how strong (opaque) it is
    private final Random rnd = new Random();
    private final ArrayList<Spark> sparks = new ArrayList<>();
    private final Path sparkPath = new Path();
    private final Paint sparkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint water = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix unit = new Matrix();
    private LinearGradient lightShade;
    private long lastFrame;
    private long lastInval;
    private final Paint fx = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] pt = new float[2];
    private float fromNow;               // where the filled arc starts and how long it is, in ring degrees
    private float sweepNow;
    private boolean cometCw;            // comets run clockwise instead of counter-clockwise
    private int anim;                    // the chosen animation: 0 ripples ... 4 embers, 5 = a different one each charge
    private int activeAnim;              // the one actually showing
    private boolean wasConfigured;
    private int cycle;                   // how many times the animation clock has wrapped round
    private Bitmap cache;
    private Canvas cacheCanvas;
    private int cacheW;
    private int cacheH;
    private int cacheLevel = -1;
    private int cacheGen = -1;
    private int configGen;
    private final float[] bx = new float[48];
    private final float[] by = new float[48];
    private final float[] bnode = new float[48];
    private float lensPx;                // the camera hole's radius, px
    private float boltChance = 0.25f;    // 0..1
    private float boltVis = 0.6f;        // 0..1
    private final ArrayList<Bolt> bolts = new ArrayList<>();
    private final Path boltPath = new Path();

    /** A thin bolt of lightning from the camera hole out through the ripples, bent by each one it crosses. */
    private static final class Bolt {
        float theta;                     // direction, radians
        float distDp;                    // how far past the ring it reaches, dp
        float[] walk = new float[48];    // the way it wanders sideways, dp
        float[] flick = new float[48];
        long jitTime;
        long born;
        long life;
        float[] kSign = new float[3];    // how each ripple bends it
        float[] kAmp = new float[3];
        float[] kBranch = new float[3];  // a fork at the crossing: angle in radians, 0 for none
    }

    /** A faint electric discharge that runs along one of the ripples: a bright head with a fading tail that crawls round the wave. */
    private static final class Spark {
        int wave;
        float phaseAtBirth;
        float dir;          // +1 or -1 round the wave
        float a0;           // where it starts, degrees
        float speed;        // degrees per millisecond
        float len;          // length of the tail, degrees
        float[] jit = new float[48];
        long jitTime;
        long born;
        long life;
        float branchAt;     // 0..1 along the tail, or -1 for none
        float branchAng;    // degrees off the wave
        float branchLen;    // dp
    }
    private ValueAnimator pulser;
    private SweepGradient shader;
    private int shaderLevel = -1;
    private int shaderStyle = -1;
    private BlurMaskFilter wideBlur;
    private BlurMaskFilter tightBlur;
    private int shaderCx = Integer.MIN_VALUE;

    // the ripples stop the moment the screen goes off (an overlay window can otherwise keep animating for nothing)
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            updatePulser();
        }
    };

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
        configGen++;
        cometCw = p.getInt(LPrefs.K_RING_COMET_DIR, 0) == 1;
        anim = LPrefs.clamp(p.getInt(LPrefs.K_RING_ANIM, 0), 0, 5);
        activeAnim = anim < 5 ? anim : (wasConfigured ? activeAnim : rnd.nextInt(5));
        wasConfigured = true;
        lensPx = lens;
        boltChance = LPrefs.clamp(p.getInt(LPrefs.K_RING_BOLT, 25), 0, 100) / 100f;
        boltVis = LPrefs.clamp(p.getInt(LPrefs.K_RING_BOLT_VIS, 60), 0, 100) / 100f;
        crackleVis = LPrefs.clamp(p.getInt(LPrefs.K_RING_CRACKLE_VIS, 35), 0, 100) / 100f;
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
        if (isCharging && !charging && anim == 5) {
            activeAnim = rnd.nextInt(5);
        }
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
        boolean was = charging;
        charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || (plug != 0 && status != BatteryManager.BATTERY_STATUS_FULL && level < 100);
        if (charging && !was && anim == 5) {
            activeAnim = rnd.nextInt(5);        // a different animation each time it starts charging
        }
        updatePulser();
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        read(getContext().registerReceiver(battery, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)));
        IntentFilter sf = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        sf.addAction(Intent.ACTION_SCREEN_ON);
        getContext().registerReceiver(screen, sf);
        updatePulser();
    }

    @Override
    protected void onDetachedFromWindow() {
        try {
            getContext().unregisterReceiver(battery);
        } catch (RuntimeException ignored) {
            // not registered
        }
        try {
            getContext().unregisterReceiver(screen);
        } catch (RuntimeException ignored) {
            // not registered
        }
        stopPulser();
        if (cache != null) {
            cache.recycle();
            cache = null;
            cacheCanvas = null;
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View v, int vis) {
        super.onVisibilityChanged(v, vis);
        updatePulser();
    }

    /** In battery saver, or with the screen off, the ripples stand still (the ring itself still shows). */
    private boolean powerSave() {
        android.os.PowerManager pm = (android.os.PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
        return pm != null && (pm.isPowerSaveMode() || !pm.isInteractive());
    }

    private void updatePulser() {
        if (charging && pulse && !powerSave() && isAttachedToWindow() && getVisibility() == VISIBLE && getWindowVisibility() == VISIBLE) {
            if (pulser == null) {
                pulser = ValueAnimator.ofFloat(0f, 1f);
                pulser.setDuration(Math.round(2800 / pulseSpeed));
                pulser.setRepeatCount(ValueAnimator.INFINITE);
                pulser.setInterpolator(new android.view.animation.LinearInterpolator());
                pulser.addUpdateListener(a -> {
                    float nv = (float) a.getAnimatedValue();
                    if (nv < t) {
                        cycle++;
                    }
                    t = nv;
                    // about 30 frames a second is plenty for slow ripples and halves the work on a 120 Hz screen
                    long now = SystemClock.uptimeMillis();
                    if (now - lastInval >= 30) {
                        lastInval = now;
                        invalidate();
                    }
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
        bolts.clear();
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

    /** The track, the glow and the line of the ring (everything that does not move). */
    private void drawStatic(Canvas c, float cx, float cy) {
        fromNow = 0f;
        sweepNow = 0f;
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
            fromNow = from;
            sweepNow = sweep;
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
    }

    @Override
    protected void onDraw(Canvas c) {
        if (radius <= 0f || wideBlur == null) {
            return;
        }
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        // the ring itself (track, glow and line) only changes with the battery level or a setting, so it is drawn once into a
        // bitmap and just copied on every frame of the ripple animation
        if (cache == null || cacheW != w || cacheH != h || cacheLevel != level || cacheGen != configGen) {
            if (cache == null || cache.getWidth() != w || cache.getHeight() != h) {
                if (cache != null) {
                    cache.recycle();
                }
                cache = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                cacheCanvas = new Canvas(cache);
            } else {
                cache.eraseColor(0);
            }
            drawStatic(cacheCanvas, w / 2f, h / 2f);
            cacheW = w;
            cacheH = h;
            cacheLevel = level;
            cacheGen = configGen;
        }
        c.drawBitmap(cache, 0f, 0f, null);
        float cx = w / 2f;
        float cy = h / 2f;
        box.set(cx - radius, cy - radius, cx + radius, cy + radius);

        if (charging && pulse && activeAnim != 0) {
            int head = colourAt(level / 100f);
            switch (activeAnim) {
                case 1:
                    drawComet(c, cx, cy, head);
                    break;
                case 2:
                    drawBreath(c, cx, cy, head);
                    break;
                case 3:
                    drawFlow(c, cx, cy, head);
                    break;
                default:
                    drawEmbers(c, cx, cy, head);
                    break;
            }
            sparks.clear();
            bolts.clear();
        } else if (charging && pulse) {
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
            if (boltChance > 0f && boltVis > 0f) {
                drawBolts(c, cx, cy);
            } else {
                bolts.clear();
            }
        } else if (!sparks.isEmpty() || !bolts.isEmpty()) {
            sparks.clear();
            bolts.clear();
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

    /** Now and then a thin, faint discharge crawls along one of the waves, following its circle, with a few forks. */
    private void drawSparks(Canvas c, float cx, float cy, int head) {
        long now = SystemClock.uptimeMillis();
        float dt = lastFrame == 0 ? 16f : Math.min(100f, now - lastFrame);
        lastFrame = now;
        if (crackleVis <= 0f) {
            sparks.clear();
            return;
        }
        // the chance of a new one: about one every second or so at the default setting. They only start on the middle ripple (the one
        // that is part-way out, not the new one at the ring or the faded one at the edge), at a random spot and in a random direction
        if (sparks.size() < 3 && rnd.nextFloat() < (3.5f * crackle) * dt / 1000f) {
            int mid = -1;
            for (int k = 0; k < 3; k++) {
                float pk = (t + k / 3f) % 1f;
                if (pk >= 0.28f && pk <= 0.58f) {
                    mid = k;
                    break;
                }
            }
            if (mid >= 0) {
                Spark s = new Spark();
                s.wave = mid;
                s.phaseAtBirth = (t + mid / 3f) % 1f;
                s.dir = rnd.nextBoolean() ? 1f : -1f;
                s.a0 = rnd.nextFloat() * 360f;
                s.speed = 0.16f + rnd.nextFloat() * 0.22f;
                s.len = 45f + rnd.nextFloat() * 70f;
                s.born = now;
                s.life = 380 + rnd.nextInt(380);
                s.branchAt = rnd.nextFloat() < 0.6f ? 0.25f + rnd.nextFloat() * 0.6f : -1f;
                s.branchAng = (rnd.nextBoolean() ? 1f : -1f) * (25f + rnd.nextFloat() * 25f);
                s.branchLen = 3f + rnd.nextFloat() * 5f;
                sparks.add(s);
            }
        }
        sparkPaint.setStyle(Paint.Style.STROKE);
        sparkPaint.setStrokeJoin(Paint.Join.ROUND);
        sparkPaint.setStrokeCap(Paint.Cap.ROUND);
        int whiteish = Color.rgb((Color.red(head) + 765) / 4, (Color.green(head) + 765) / 4, (Color.blue(head) + 765) / 4);
        for (int i = sparks.size() - 1; i >= 0; i--) {
            Spark s = sparks.get(i);
            float age = (now - s.born) / (float) s.life;
            float p = (t + s.wave / 3f) % 1f;
            if (age >= 1f || p < s.phaseAtBirth - 0.001f) {
                sparks.remove(i);
                continue;
            }
            // the shape re-rolls every few frames, so the line shimmers like a real discharge
            if (now - s.jitTime > 45) {
                s.jitTime = now;
                for (int j = 0; j < s.jit.length; j++) {
                    s.jit[j] = (rnd.nextFloat() * 2f - 1f) * 1.7f;
                }
            }
            float env = (float) Math.sin(Math.PI * Math.min(1f, age)) * (1f - p) * crackleVis;
            float rr = radius + thick / 2f + p * reach;
            float headA = s.a0 + s.dir * s.speed * (now - s.born);
            int n = Math.min(s.jit.length, Math.max(6, Math.round(s.len / 2.5f)));
            float step = s.len / (n - 1f);
            // the glow under the whole length
            sparkPath.reset();
            float[] xs = bx;
            float[] ys = by;
            for (int j = 0; j < n; j++) {
                double a = Math.toRadians(headA - s.dir * step * j);
                float amp = (j == 0 || j == n - 1) ? 0.3f : 1f;
                float r2 = rr + s.jit[j] * amp * d * 0.6f;
                xs[j] = cx + (float) Math.cos(a) * r2;
                ys[j] = cy + (float) Math.sin(a) * r2;
                if (j == 0) {
                    sparkPath.moveTo(xs[j], ys[j]);
                } else {
                    sparkPath.lineTo(xs[j], ys[j]);
                }
            }
            // its own glow: a soft wide halo and a tighter one, in the colour of the ring
            sparkPaint.setColor(head);
            sparkPaint.setMaskFilter(wideBlur);
            sparkPaint.setAlpha(Math.round(110 * env));
            sparkPaint.setStrokeWidth(4.5f * d);
            c.drawPath(sparkPath, sparkPaint);
            sparkPaint.setMaskFilter(tightBlur);
            sparkPaint.setAlpha(Math.round(150 * env));
            sparkPaint.setStrokeWidth(2.2f * d);
            c.drawPath(sparkPath, sparkPaint);
            // the thin bright line, strongest at the head and fading away behind it
            sparkPaint.setMaskFilter(null);
            sparkPaint.setColor(whiteish);
            sparkPaint.setStrokeWidth(Math.max(0.8f, 0.8f * d));
            for (int j = 0; j < n - 1; j++) {
                float f = 1f - j / (n - 1f);
                sparkPaint.setAlpha(Math.round(255 * env * f * f));
                c.drawLine(xs[j], ys[j], xs[j + 1], ys[j + 1], sparkPaint);
            }
            // a small fork off the tail, now and then
            if (s.branchAt >= 0f) {
                int bj = Math.min(n - 2, Math.round(s.branchAt * (n - 1)));
                double a = Math.toRadians(headA - s.dir * step * bj + s.branchAng * 0.0);
                float bx = xs[bj];
                float by = ys[bj];
                double out = Math.atan2(by - cy, bx - cx) + Math.toRadians(s.branchAng);
                float f = 1f - bj / (n - 1f);
                float mx = bx + (float) Math.cos(out) * s.branchLen * d * 0.5f;
                float my = by + (float) Math.sin(out) * s.branchLen * d * 0.5f;
                float ex = mx + (float) Math.cos(out + 0.7) * s.branchLen * d * 0.5f;
                float ey = my + (float) Math.sin(out + 0.7) * s.branchLen * d * 0.5f;
                sparkPaint.setAlpha(Math.round(200 * env * f));
                sparkPaint.setStrokeWidth(Math.max(0.7f, 0.65f * d));
                c.drawLine(bx, by, mx, my, sparkPaint);
                c.drawLine(mx, my, ex, ey, sparkPaint);
            }
        }
    }

    /**
     * Now and then a thin bolt of lightning leaps from the camera hole to a random distance. The ripples act like slightly
     * conductive rings: each one it crosses kicks it sideways (and sometimes forks it), and because the ripples keep moving out,
     * the kinks slide along the bolt while it lasts. It fades away towards its tip: white-hot at the camera, pale blue further out.
     */
    private void drawBolts(Canvas c, float cx, float cy) {
        long now = SystemClock.uptimeMillis();
        float dt = lastFrame == 0 ? 16f : Math.min(100f, now - lastFrame);
        if (crackle <= 0f) {
            lastFrame = now;       // the discharge code keeps this up to date otherwise
        }
        if (bolts.size() < 2 && rnd.nextFloat() < (2.4f * boltChance) * dt / 1000f) {
            Bolt b = new Bolt();
            b.theta = rnd.nextFloat() * (float) (2 * Math.PI);
            // anywhere from just beyond the ring to the full reach of the ripples
            b.distDp = (0.25f + 0.75f * rnd.nextFloat()) * (reach / d);
            float w = 0f;
            for (int j = 0; j < b.walk.length; j++) {
                w = w * 0.72f + (rnd.nextFloat() * 2f - 1f) * 1.1f;
                b.walk[j] = w;
            }
            for (int k = 0; k < 3; k++) {
                b.kSign[k] = rnd.nextBoolean() ? 1f : -1f;
                b.kAmp[k] = 2f + rnd.nextFloat() * 4.5f;
                b.kBranch[k] = rnd.nextFloat() < 0.45f ? (rnd.nextBoolean() ? 1f : -1f) * (0.5f + rnd.nextFloat() * 0.5f) : 0f;
            }
            b.born = now;
            b.life = 140 + rnd.nextInt(180);
            bolts.add(b);
        }
        sparkPaint.setStyle(Paint.Style.STROKE);
        sparkPaint.setStrokeJoin(Paint.Join.ROUND);
        sparkPaint.setStrokeCap(Paint.Cap.ROUND);
        float outer = radius + thick / 2f;
        for (int i = bolts.size() - 1; i >= 0; i--) {
            Bolt b = bolts.get(i);
            float age = (now - b.born) / (float) b.life;
            if (age >= 1f) {
                bolts.remove(i);
                continue;
            }
            if (now - b.jitTime > 40) {
                b.jitTime = now;
                for (int j = 0; j < b.flick.length; j++) {
                    b.flick[j] = (rnd.nextFloat() * 2f - 1f) * 0.8f;
                }
            }
            // a quick flash with a flicker, like the real thing
            float env = (float) Math.sin(Math.PI * age) * (rnd.nextFloat() < 0.18f ? 0.55f : 1f) * boltVis;
            float r0 = Math.max(lensPx * 0.96f, 2f * d);
            float r1 = outer + b.distDp * d;
            int n = Math.min(b.walk.length, Math.max(8, Math.round((r1 - r0) / (2.4f * d)) + 1));
            float ux = (float) Math.cos(b.theta);
            float uy = (float) Math.sin(b.theta);
            float vx = -uy;
            float vy = ux;
            float[] wr = new float[3];
            for (int k = 0; k < 3; k++) {
                wr[k] = outer + ((t + k / 3f) % 1f) * reach;
            }
            float[] xs = bx;
            float[] ys = by;
            float[] node = bnode;
            java.util.Arrays.fill(node, 0, n, 0f);
            for (int j = 0; j < n; j++) {
                float r = r0 + (r1 - r0) * j / (n - 1f);
                float lat = (b.walk[j] * 0.8f + b.flick[j] * 0.5f) * d;
                for (int k = 0; k < 3; k++) {
                    float x = (r - wr[k]) / (5.5f * d);
                    float g = (float) Math.exp(-x * x);
                    lat += b.kSign[k] * b.kAmp[k] * d * g;
                    node[j] = Math.max(node[j], g);
                }
                lat *= Math.min(1f, j / 3f);           // it leaves the camera cleanly
                xs[j] = cx + ux * r + vx * lat;
                ys[j] = cy + uy * r + vy * lat;
            }
            int blue = 0xFF8FD0FF;
            float core = Math.max(1f, 0.7f * d);
            // the glow, in chunks so it also dies away with distance
            int chunk = 5;
            for (int j0 = 0; j0 < n - 1; j0 += chunk) {
                int j1 = Math.min(n - 1, j0 + chunk);
                boltPath.reset();
                boltPath.moveTo(xs[j0], ys[j0]);
                for (int j = j0 + 1; j <= j1; j++) {
                    boltPath.lineTo(xs[j], ys[j]);
                }
                float f = 1f - ((j0 + j1) / 2f) / (n - 1f);
                sparkPaint.setColor(blue);
                sparkPaint.setMaskFilter(tightBlur);
                sparkPaint.setAlpha(Math.round(130 * env * f));
                sparkPaint.setStrokeWidth(2.6f * d);
                c.drawPath(boltPath, sparkPaint);
            }
            // the thin line itself, fading to nothing at the tip
            sparkPaint.setMaskFilter(null);
            sparkPaint.setStrokeWidth(core);
            for (int j = 0; j < n - 1; j++) {
                float f = 1f - j / (n - 1f);
                float mix = 1f - f;                       // 0 = white at the root, 1 = blue at the tip
                int col = Color.rgb(Math.round(255 + (Color.red(blue) - 255) * mix),
                        Math.round(255 + (Color.green(blue) - 255) * mix),
                        Math.round(255 + (Color.blue(blue) - 255) * mix));
                sparkPaint.setColor(col);
                sparkPaint.setAlpha(Math.min(255, Math.round(255 * env * (float) Math.pow(f, 1.15) * (0.85f + 0.4f * node[j]))));
                c.drawLine(xs[j], ys[j], xs[j + 1], ys[j + 1], sparkPaint);
            }
            // forks where it crosses a ripple
            for (int k = 0; k < 3; k++) {
                if (b.kBranch[k] == 0f || wr[k] > r1 - 2 * d || wr[k] < r0 + 2 * d) {
                    continue;
                }
                int j = Math.max(1, Math.min(n - 2, Math.round((wr[k] - r0) / (r1 - r0) * (n - 1))));
                float f = 1f - j / (n - 1f);
                double ang = b.theta + b.kBranch[k];
                float len = (3.5f + 4f * b.kAmp[k] / 6.5f) * d;
                float mx = xs[j] + (float) Math.cos(ang) * len * 0.55f;
                float my = ys[j] + (float) Math.sin(ang) * len * 0.55f;
                float ex = mx + (float) Math.cos(ang + b.kBranch[k] * 0.5f) * len * 0.5f;
                float ey = my + (float) Math.sin(ang + b.kBranch[k] * 0.5f) * len * 0.5f;
                sparkPaint.setColor(0xFFD8EEFF);
                sparkPaint.setAlpha(Math.round(200 * env * f));
                sparkPaint.setStrokeWidth(Math.max(1f, 0.55f * d));
                c.drawLine(xs[j], ys[j], mx, my, sparkPaint);
                c.drawLine(mx, my, ex, ey, sparkPaint);
            }
        }
    }

    // ------------------------------------------------------------------ the other charging animations

    /** A point on the ring path: ringDeg runs from the start of the ring, counter-clockwise. */
    private float[] ringPoint(float cx, float cy, float r, float ringDeg) {
        double a = Math.toRadians(270f - ringDeg + startDeg);
        pt[0] = cx + (float) Math.cos(a) * r;
        pt[1] = cy + (float) Math.sin(a) * r;
        return pt;
    }

    /** Draws an arc along the ring, with angles measured like the ring itself (from its start, counter-clockwise). */
    private void ringArc(Canvas c, float cx, float cy, Paint p, float fromDeg, float sweepDeg) {
        c.save();
        c.scale(-1f, 1f, cx, cy);
        c.rotate(-90f - startDeg, cx, cy);
        c.drawArc(box, fromDeg, sweepDeg, false, p);
        c.restore();
    }

    private static int mix(int a, int b, float k) {
        k = Math.max(0f, Math.min(1f, k));
        return Color.rgb(Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * k),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * k),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k));
    }

    private static float rand01(int a, int b) {
        int h = a * 0x9E3779B1 ^ (b * 0x85EBCA6B + 0x27D4EB2F);
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        h *= 0x297A2D39;
        h ^= h >>> 15;
        return (h & 0xFFFFFF) / 16777216f;
    }

    /** Two comets chase each other round the ring, each with a long fading tail. */
    private void drawComet(Canvas c, float cx, float cy, int head) {
        fx.setStyle(Paint.Style.STROKE);
        fx.setStrokeCap(Paint.Cap.ROUND);
        fx.setShader(null);
        fx.setMaskFilter(null);
        final int segs = 14;
        final float tail = 120f;
        for (int m = 0; m < 2; m++) {
            float hd = cometCw ? (360f - t * 360f + m * 180f) % 360f : (t * 360f + m * 180f) % 360f;
            for (int i = segs - 1; i >= 0; i--) {
                float f = i / (float) segs;
                // the tail trails behind the head, whichever way it runs
                float a0 = cometCw ? hd + i * tail / segs : hd - (i + 1) * tail / segs;
                float k = (1f - f) * (1f - f);
                fx.setColor(mix(head, 0xFFFFFFFF, 0.75f * (1f - f)));
                fx.setAlpha(Math.round(235 * k));
                fx.setStrokeWidth(thick * (0.55f + 0.85f * (1f - f)));
                ringArc(c, cx, cy, fx, a0, tail / segs + 0.8f);
            }
            float[] h = ringPoint(cx, cy, radius, hd);
            fx.setStyle(Paint.Style.FILL);
            fx.setMaskFilter(tightBlur);
            fx.setColor(head);
            fx.setAlpha(Math.round(170 * (0.5f + 0.5f * glowAmt)));
            c.drawCircle(h[0], h[1], thick * 1.9f, fx);
            fx.setMaskFilter(null);
            fx.setColor(0xFFFFFFFF);
            fx.setAlpha(240);
            c.drawCircle(h[0], h[1], thick * 0.62f, fx);
            fx.setStyle(Paint.Style.STROKE);
        }
    }

    /** The whole ring swells and fades like a slow breath, with a halo that grows round it. */
    private void drawBreath(Canvas c, float cx, float cy, int head) {
        float s = 0.5f - 0.5f * (float) Math.cos(2 * Math.PI * t);
        fx.setStyle(Paint.Style.STROKE);
        fx.setStrokeCap(Paint.Cap.ROUND);
        fx.setShader(null);
        fx.setMaskFilter(wideBlur);
        fx.setColor(head);
        fx.setAlpha(Math.round((30 + 120 * s) * (0.5f + 0.5f * glowAmt)));
        fx.setStrokeWidth(thick * (2.2f + 3.2f * s));
        c.drawCircle(cx, cy, radius + thick * 0.4f, fx);
        fx.setMaskFilter(null);
        if (sweepNow > 0f) {
            fx.setColor(0xFFFFFFFF);
            fx.setAlpha(Math.round(110 * s));
            fx.setStrokeWidth(thick * 0.8f);
            ringArc(c, cx, cy, fx, fromNow, sweepNow);
        }
    }

    /** Energy flowing along the filled part of the ring into its tip, where it pulses. */
    private void drawFlow(Canvas c, float cx, float cy, int head) {
        if (sweepNow <= 0f) {
            return;
        }
        fx.setStyle(Paint.Style.STROKE);
        fx.setStrokeCap(Paint.Cap.ROUND);
        fx.setShader(null);
        fx.setMaskFilter(null);
        float half = Math.min(sweepNow * 0.5f, 38f);
        for (int b = 0; b < 2; b++) {
            float u = (t * 1f + b * 0.5f) % 1f;
            float centre = fromNow + u * sweepNow;
            final int segs = 9;
            for (int i = 0; i < segs; i++) {
                float a0 = centre - half + (2f * half) * i / segs;
                float a1 = a0 + (2f * half) / segs;
                float lo = Math.max(a0, fromNow);
                float hi = Math.min(a1, fromNow + sweepNow);
                if (hi <= lo) {
                    continue;
                }
                float k = 1f - Math.abs((i + 0.5f) / segs * 2f - 1f);
                fx.setColor(mix(head, 0xFFFFFFFF, 0.8f));
                fx.setAlpha(Math.round(250 * k * k));
                fx.setStrokeWidth(thick * 1.0f);
                ringArc(c, cx, cy, fx, lo, hi - lo + 0.4f);
            }
        }
        // the tip of the charge pulses
        float pulseK = 0.5f + 0.5f * (float) Math.sin(2 * Math.PI * t * 2f);
        float[] tip = ringPoint(cx, cy, radius, fromNow + sweepNow);
        fx.setStyle(Paint.Style.FILL);
        fx.setMaskFilter(tightBlur);
        fx.setColor(head);
        fx.setAlpha(Math.round(190 * pulseK));
        c.drawCircle(tip[0], tip[1], thick * (1.3f + 1.0f * pulseK), fx);
        fx.setMaskFilter(null);
        fx.setColor(0xFFFFFFFF);
        fx.setAlpha(Math.round(120 + 110 * pulseK));
        c.drawCircle(tip[0], tip[1], thick * (0.45f + 0.2f * pulseK), fx);
        fx.setStyle(Paint.Style.STROKE);
    }

    /** Glowing specks drift off the ring and fade, each one rising from a new random spot every time. */
    private void drawEmbers(Canvas c, float cx, float cy, int head) {
        fx.setStyle(Paint.Style.FILL);
        fx.setShader(null);
        fx.setMaskFilter(null);
        final int n = 11;
        for (int i = 0; i < n; i++) {
            float q = (t + i / (float) n) % 1f;
            // the spot it leaves from is picked again each time it is reborn
            int life = cycle + (t + i / (float) n >= 1f ? 1 : 0);
            float deg = rand01(i * 31 + 7, life) * 360f + (float) Math.sin(q * 5f + i) * 5f;
            float dist = radius + thick * 0.5f + q * reach * (0.6f + 0.4f * rand01(i + 3, life));
            double a = Math.toRadians(deg);
            float x = cx + (float) Math.cos(a) * dist;
            float y = cy + (float) Math.sin(a) * dist;
            float fade = (1f - q) * (1f - q);
            float sz = (1.5f + 1.6f * rand01(i + 11, life)) * d * (1f - 0.55f * q);
            fx.setColor(mix(head, 0xFFFFFFFF, 0.5f));
            fx.setAlpha(Math.round(60 * fade));
            c.drawCircle(x, y, sz * 2.1f, fx);
            fx.setAlpha(Math.round(230 * fade));
            c.drawCircle(x, y, sz, fx);
        }
        fx.setStyle(Paint.Style.STROKE);
    }
}
