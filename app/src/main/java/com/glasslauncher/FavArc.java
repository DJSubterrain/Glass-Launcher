package com.glasslauncher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * The favourites arc: the shortcuts grow out of the handle's arrow and sit on an arc above it. Icons fade the
 * further they are from the middle of the arc; a swipe left or right turns the arc like a dial, and it goes
 * round: after the last shortcut the list carries on from the first.
 * The same view also draws the picture on the settings page ({@link #preview}).
 */
final class FavArc extends FrameLayout {
    static final String K_SPACING = "farc_spacing";     // % of the default gap between icons
    static final String K_ANGLE = "farc_angle";         // degrees the arc covers in all
    static final String K_RADIUS = "farc_radius";       // dp

    private final FavEvents events;
    private final float d;
    private final int slop;
    private final List<IconView> cells = new ArrayList<>();
    private final List<String> keys = new ArrayList<>();

    private boolean open;
    private boolean preview;
    private float reveal;                  // 0 = everything still inside the arrow, 1 = fully out
    private float pos;                     // which shortcut sits at the middle of the arc (can be between two)
    private float originX;
    private float originY;
    private float radius;
    private float stepRad;
    private float edge;                    // the arc is faded out completely this far (radians) from the middle
    private int cellW;
    private int cellH;
    private int px;
    private float scale = 1f;
    private ValueAnimator revealAnim;
    private ValueAnimator spin;

    private float downX;
    private float lastX;
    private boolean dragging;
    private VelocityTracker velocity;

    private final Paint guide = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path chev = new Path();
    private final RectF oval = new RectF();

    FavArc(Context c, FavEvents events) {
        super(c);
        this.events = events;
        d = c.getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setVisibility(GONE);
        setClickable(false);
        guide.setStyle(Paint.Style.STROKE);
        guide.setStrokeCap(Paint.Cap.ROUND);
    }

    boolean isOpen() {
        return open && !preview;
    }

    /** Works out the size of the arc from the settings. {@code y} is how far down its middle is (limits the radius). */
    private void geometry(Context c, LPrefs.Look look, float s, float y) {
        android.content.SharedPreferences pr = LPrefs.get(c);
        scale = s;
        px = Math.round(FavStyle.iconDp(c, FavStyle.ARC) * d * s);
        boolean labels = FavStyle.labels(c, FavStyle.ARC);
        int sp = Math.max(5, Math.round(FavStyle.labelSp(c, FavStyle.ARC, look) * s));
        cellH = px + Math.round((labels ? 10 + 3 * sp * 1.3f : 14) * d);
        cellW = px + Math.round((labels ? 26 : 14) * d * s);
        float spacing = LPrefs.clamp(pr.getInt(K_SPACING, 100), 50, 220) / 100f;
        float angle = LPrefs.clamp(pr.getInt(K_ANGLE, 164), 60, 180);
        edge = (float) Math.toRadians(angle / 2f);
        radius = LPrefs.clamp(pr.getInt(K_RADIUS, 180), 100, 300) * d * s;
        if (!preview) {
            radius = Math.min(radius, Math.max(y - 24 * d, 90 * d));
        }
        stepRad = Math.max(0.1f, cellW * 1.08f * spacing / radius);
    }

    /** Pad above the icon inside a cell, so the arc runs through the middle of the icons rather than of the names. */
    private float iconCentre() {
        return Math.round((FavStyle.labels(getContext(), FavStyle.ARC) ? 6 : 10) * d) + px / 2f;
    }

    private void buildCells(LPrefs.Look look, List<String> list) {
        Context c = getContext();
        removeAllViews();
        cells.clear();
        keys.clear();
        keys.addAll(list);
        boolean labels = FavStyle.labels(c, FavStyle.ARC);
        int sp = Math.max(5, Math.round(FavStyle.labelSp(c, FavStyle.ARC, look) * scale));
        boolean bold = FavStyle.bold(c, FavStyle.ARC, look);
        int col = FavStyle.labelColour(c, FavStyle.ARC, look);
        for (int i = 0; i < keys.size(); i++) {
            final String k = keys.get(i);
            String name = Favourites.label(c, k);
            final IconView v = new IconView(c, labels, sp, bold, col, name, Favourites.icon(c, k, px, look), px);
            v.stacked(name);
            v.setPivotX(cellW / 2f);
            v.setPivotY(iconCentre());
            if (!preview) {
                v.setOnClickListener(x2 -> events.onRun(k, v));
            } else {
                v.setClickable(false);
            }
            addView(v, new LayoutParams(cellW, cellH, android.view.Gravity.TOP | android.view.Gravity.LEFT));
            cells.add(v);
        }
    }

    /** Opens the arc so it grows out of (x, y), the middle of the handle's arrow. */
    void open(LPrefs.Look look, float x, float y) {
        if (open) {
            return;
        }
        Context c = getContext();
        cancelAnims();
        preview = false;
        originX = x;
        originY = y;
        geometry(c, look, 1f, y);
        buildCells(look, Favourites.compact(c));
        pos = 0f;
        setBackgroundColor(0);
        setWillNotDraw(true);
        open = true;
        reveal = 0f;
        setVisibility(VISIBLE);
        layoutCells();
        revealAnim = ValueAnimator.ofFloat(0f, 1f);
        revealAnim.setDuration(340);
        revealAnim.setInterpolator(new DecelerateInterpolator(1.6f));
        revealAnim.addUpdateListener(a -> {
            reveal = (float) a.getAnimatedValue();
            layoutCells();
        });
        revealAnim.start();
        events.onOpenChanged(true);
    }

    /**
     * Fills this view with a picture of the arc as the settings describe it, drawn at {@code s} times its real size.
     * The view must be {@code w} by {@code h} pixels; the arrow sits at the bottom middle.
     */
    void preview(LPrefs.Look look, List<String> sample, int w, int h, float s) {
        Context c = getContext();
        cancelAnims();
        preview = true;
        open = true;
        reveal = 1f;
        originX = w / 2f;
        originY = h - 16 * d;
        geometry(c, look, s, h);
        buildCells(look, sample);
        pos = 0f;
        setBackgroundColor(0);
        setWillNotDraw(false);
        setVisibility(VISIBLE);
        layoutCells();
        invalidate();
    }

    /** The width and height a preview needs to hold the arc at {@code s} times its size (call after {@link #previewSize}'s inputs are set). */
    static int[] previewSize(Context c, LPrefs.Look look, float s) {
        float d = c.getResources().getDisplayMetrics().density;
        android.content.SharedPreferences pr = LPrefs.get(c);
        float angle = LPrefs.clamp(pr.getInt(K_ANGLE, 164), 60, 180);
        float r = LPrefs.clamp(pr.getInt(K_RADIUS, 180), 100, 300) * d * s;
        int icon = Math.round(FavStyle.iconDp(c, FavStyle.ARC) * d * s);
        int w = Math.round(2 * r * (float) Math.sin(Math.toRadians(angle / 2f)) + icon * 1.8f);
        int h = Math.round(r + icon * 1.7f + 30 * d);
        return new int[]{w, h};
    }

    /** Disappears at once: the app that was chosen is about to take over the screen. */
    void closeNow() {
        if (!open || preview) {
            return;
        }
        open = false;
        cancelAnims();
        setVisibility(GONE);
        removeAllViews();
        cells.clear();
        events.onOpenChanged(false);
    }

    /** A short fade, for a tap beside the arc. */
    void dismiss() {
        if (!open || preview) {
            return;
        }
        cancelAnims();
        revealAnim = ValueAnimator.ofFloat(reveal, 0f);
        revealAnim.setDuration(140);
        revealAnim.addUpdateListener(a -> {
            reveal = (float) a.getAnimatedValue();
            layoutCells();
        });
        revealAnim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                closeNow();
            }
        });
        revealAnim.start();
    }

    private void cancelAnims() {
        if (revealAnim != null) {
            revealAnim.removeAllListeners();
            revealAnim.cancel();
            revealAnim = null;
        }
        if (spin != null) {
            spin.cancel();
            spin = null;
        }
    }

    /** Puts every icon where it belongs for the current turn of the arc and how far it has grown out. */
    private void layoutCells() {
        int n = cells.size();
        float dim = Math.min(1f, reveal);
        if (!preview) {
            setBackgroundColor(((int) (dim * 56) << 24));
        }
        float centreY = iconCentre();
        for (int i = 0; i < n; i++) {
            View v = cells.get(i);
            // the list goes round: each shortcut sits at its nearest place to the middle of the arc
            float off = i - pos;
            off -= n * (float) Math.floor(off / n + 0.5f);
            float a = off * stepRad;
            float away = Math.min(1f, Math.abs(a) / edge);
            float fade = (float) Math.cos(away * Math.PI / 2);
            fade = fade <= 0.02f ? 0f : fade;
            // icons nearer the middle leave the arrow first
            float p = Math.max(0f, Math.min(1f, (reveal - 0.28f * away) / 0.72f));
            float tx = originX + (float) Math.sin(a) * radius;
            float ty = originY - (float) Math.cos(a) * radius;
            float x = originX + (tx - originX) * p;
            float y = originY + (ty - originY) * p;
            v.setTranslationX(x - cellW / 2f);
            v.setTranslationY(y - centreY);
            float sc = p * (1f - 0.28f * away);
            v.setScaleX(sc);
            v.setScaleY(sc);
            v.setAlpha(p * fade);
            v.setVisibility(p * fade > 0.01f ? VISIBLE : INVISIBLE);
        }
    }

    /** The settings picture: two faint lines along the top and bottom of the band the icons ride in, and the arrow. */
    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (!preview) {
            return;
        }
        float half = px / 2f + 5 * d * scale;
        float deg = (float) Math.toDegrees(edge);
        guide.setColor(0x66FFFFFF);
        guide.setStrokeWidth(Math.max(1f, 1.5f * d));
        for (int k = 0; k < 2; k++) {
            float r = k == 0 ? radius + half : radius - half;
            if (r <= 0) {
                continue;
            }
            oval.set(originX - r, originY - r, originX + r, originY + r);
            c.drawArc(oval, -90f - deg, deg * 2f, false, guide);
        }
        guide.setColor(0xDDFFFFFF);
        guide.setStrokeWidth(Math.max(1.5f, 2.4f * d));
        float w = 9 * d;
        float h = 5 * d;
        chev.reset();
        chev.moveTo(originX - w, originY + h);
        chev.lineTo(originX, originY - h);
        chev.lineTo(originX + w, originY + h);
        c.drawPath(chev, guide);
    }

    // ---------------------------------------------------------------- touch

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        if (!open || preview) {
            return false;
        }
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                lastX = downX;
                dragging = false;
                if (spin != null) {
                    spin.cancel();
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.abs(e.getX() - downX) > slop && cells.size() > 1) {
                    startDrag(e);
                    return true;
                }
                break;
            default:
                break;
        }
        return false;
    }

    private void startDrag(MotionEvent e) {
        dragging = true;
        lastX = e.getX();
        velocity = VelocityTracker.obtain();
        velocity.addMovement(e);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!open || preview) {
            return false;
        }
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                lastX = downX;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.abs(e.getX() - downX) > slop && cells.size() > 1) {
                    startDrag(e);
                }
                if (dragging) {
                    velocity.addMovement(e);
                    float dx = e.getX() - lastX;
                    lastX = e.getX();
                    pos -= dx / (radius * stepRad);
                    layoutCells();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    velocity.addMovement(e);
                    velocity.computeCurrentVelocity(1000);
                    float vx = velocity.getXVelocity();
                    velocity.recycle();
                    velocity = null;
                    dragging = false;
                    settle(pos - vx / (radius * stepRad) * 0.16f);
                } else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                    dismiss();                                  // a tap on the empty space around the arc
                }
                return true;
            default:
                return true;
        }
    }

    /** Eases to the nearest shortcut, so one always rests in the middle of the arc. */
    private void settle(float target) {
        final int n = cells.size();
        if (n == 0) {
            return;
        }
        final float to = Math.round(target);
        final float from = pos;
        if (spin != null) {
            spin.cancel();
        }
        spin = ValueAnimator.ofFloat(0f, 1f);
        spin.setDuration(Math.round(160 + 90 * Math.min(4f, Math.abs(to - from))));
        spin.setInterpolator(new DecelerateInterpolator(1.8f));
        spin.addUpdateListener(a -> {
            pos = from + (to - from) * (float) a.getAnimatedValue();
            layoutCells();
        });
        spin.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                // keep the number small: going round and round never grows it
                pos = ((pos % n) + n) % n;
                layoutCells();
            }
        });
        spin.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelAnims();
        if (velocity != null) {
            velocity.recycle();
            velocity = null;
        }
        super.onDetachedFromWindow();
    }
}
