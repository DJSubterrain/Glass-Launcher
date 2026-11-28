package com.glasslauncher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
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
 * further they are from the middle of the arc; a swipe left or right turns the arc like a dial.
 */
final class FavArc extends FrameLayout {
    private final FavEvents events;
    private final float d;
    private final int slop;
    private final List<IconView> cells = new ArrayList<>();
    private final List<String> keys = new ArrayList<>();

    private boolean open;
    private float reveal;                  // 0 = everything still inside the arrow, 1 = fully out
    private float pos;                     // which shortcut sits at the middle of the arc (can be between two)
    private float originX;
    private float originY;
    private float radius;
    private float stepRad;
    private int cellW;
    private int cellH;
    private ValueAnimator revealAnim;
    private ValueAnimator spin;

    private float downX;
    private float lastX;
    private boolean dragging;
    private VelocityTracker velocity;

    /** The arc is faded out completely this far (in radians) from the middle. */
    private static final float EDGE = (float) Math.toRadians(82);

    FavArc(Context c, FavEvents events) {
        super(c);
        this.events = events;
        d = c.getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setVisibility(GONE);
        setClickable(false);
    }

    boolean isOpen() {
        return open;
    }

    /** Opens the arc so it grows out of (x, y), the middle of the handle's arrow. */
    void open(LPrefs.Look look, float x, float y) {
        if (open) {
            return;
        }
        Context c = getContext();
        cancelAnims();
        removeAllViews();
        cells.clear();
        keys.clear();
        keys.addAll(Favourites.compact(c));
        originX = x;
        originY = y;
        int w = getWidth() > 0 ? getWidth() : c.getResources().getDisplayMetrics().widthPixels;
        int px = Math.round(FavStyle.iconDp(c, FavStyle.ARC) * d);
        boolean labels = FavStyle.labels(c, FavStyle.ARC);
        cellH = FavStyle.cellHeight(c, FavStyle.ARC, px, look);
        cellW = px + Math.round((labels ? 26 : 14) * d);
        radius = Math.min(w * 0.44f, Math.max(y - 40 * d, 120 * d));
        radius = Math.min(radius, 230 * d);
        stepRad = Math.max(cellW * 1.08f / radius, 0.26f);
        for (int i = 0; i < keys.size(); i++) {
            final String k = keys.get(i);
            final IconView v = FavStyle.cell(c, k, look, FavStyle.ARC, px);
            v.setOnClickListener(x2 -> events.onRun(k, v));
            addView(v, new LayoutParams(cellW, cellH, android.view.Gravity.TOP | android.view.Gravity.LEFT));
            cells.add(v);
        }
        int n = keys.size();
        pos = Math.max(0f, Math.min((n - 1) / 2f, 3f));
        setBackgroundColor(0);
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

    /** Disappears at once: the app that was chosen is about to take over the screen. */
    void closeNow() {
        if (!open) {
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
        if (!open) {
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
        setBackgroundColor(((int) (dim * 56) << 24));
        for (int i = 0; i < n; i++) {
            View v = cells.get(i);
            float a = (i - pos) * stepRad;
            float away = Math.min(1f, Math.abs(a) / EDGE);
            float fade = (float) Math.cos(away * Math.PI / 2);
            fade = fade <= 0.02f ? 0f : fade;
            // icons nearer the middle leave the arrow first
            float p = Math.max(0f, Math.min(1f, (reveal - 0.28f * away) / 0.72f));
            float tx = originX + (float) Math.sin(a) * radius;
            float ty = originY - (float) Math.cos(a) * radius;
            float x = originX + (tx - originX) * p;
            float y = originY + (ty - originY) * p;
            v.setTranslationX(x - cellW / 2f);
            v.setTranslationY(y - cellH / 2f);
            float s = p * (1f - 0.28f * away);
            v.setScaleX(s);
            v.setScaleY(s);
            v.setAlpha(p * fade);
            v.setVisibility(p * fade > 0.01f ? VISIBLE : INVISIBLE);
        }
    }

    // ---------------------------------------------------------------- touch

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        if (!open) {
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
                if (!dragging && Math.abs(e.getX() - downX) > slop) {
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
        if (!open) {
            return false;
        }
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                lastX = downX;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.abs(e.getX() - downX) > slop) {
                    startDrag(e);
                }
                if (dragging) {
                    velocity.addMovement(e);
                    float dx = e.getX() - lastX;
                    lastX = e.getX();
                    int n = cells.size();
                    float slotPx = radius * stepRad;
                    float next = pos - dx / slotPx;
                    if (next < 0f || next > n - 1) {
                        next = pos - dx / slotPx * 0.4f;       // pulling past the end gets stiffer
                    }
                    pos = Math.max(-0.6f, Math.min(n - 1 + 0.6f, next));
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
                    float slotPx = radius * stepRad;
                    float target = pos - vx / slotPx * 0.16f;
                    settle(target);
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
        int n = cells.size();
        if (n == 0) {
            return;
        }
        final float to = Math.max(0, Math.min(n - 1, Math.round(target)));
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
