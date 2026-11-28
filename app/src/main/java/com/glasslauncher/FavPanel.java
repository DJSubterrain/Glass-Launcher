package com.glasslauncher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.util.List;

/**
 * The favourites panel: a translucent panel that lives just outside the left or right edge of the screen, with a
 * half-round handle showing at the edge. Swipe the handle in and the panel is pulled into the screen after it.
 */
final class FavPanel extends FrameLayout {
    private final FavEvents events;
    private final float d;
    private final int slop;
    private final View scrim;
    private final FrameLayout slider;      // the panel and its handle, moved as one
    private final ScrollView card;
    private final LinearLayout list;
    private final Handle handle;

    private boolean right;
    private int panelW;
    private int handleW;
    private int handleH;
    private float fraction;                // 0 = tucked outside the screen, 1 = fully in
    private ValueAnimator anim;
    private boolean enabled = true;
    private boolean openState;             // what the panel is heading for or resting at

    FavPanel(Context c, FavEvents events) {
        super(c);
        this.events = events;
        d = c.getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        scrim = new View(c);
        scrim.setBackgroundColor(0x44000000);
        scrim.setAlpha(0f);
        scrim.setVisibility(GONE);
        scrim.setOnClickListener(v -> close());
        addView(scrim, new LayoutParams(-1, -1));
        slider = new FrameLayout(c);
        addView(slider, new LayoutParams(-2, -1));
        card = new ScrollView(c);
        card.setVerticalScrollBarEnabled(false);
        card.setOverScrollMode(OVER_SCROLL_NEVER);
        card.setClickable(true);
        list = new LinearLayout(c);
        list.setOrientation(LinearLayout.VERTICAL);
        card.addView(list, new ScrollView.LayoutParams(-1, -2));
        slider.addView(card, new LayoutParams(-2, -2));
        handle = new Handle(c);
        slider.addView(handle, new LayoutParams(-2, -2));
    }

    boolean isOpen() {
        return openState;
    }

    /** Draws the panel and its handle again from the saved favourites and settings. */
    void configure(LPrefs.Look look, int screenW, int screenH, int topInset, int bottomInset, boolean on) {
        Context c = getContext();
        enabled = on;
        android.content.SharedPreferences pr = LPrefs.get(c);
        right = pr.getInt(LPrefs.K_PAN_SIDE, 0) == 1;
        int px = Math.round(FavStyle.iconDp(c, FavStyle.PANEL) * d);
        boolean labels = FavStyle.labels(c, FavStyle.PANEL);
        int cols = LPrefs.clamp(pr.getInt(LPrefs.K_PAN_COLS, 1), 1, 3);
        int cellW = px + Math.round((labels ? 30 : 18) * d);
        int cellH = FavStyle.cellHeight(c, FavStyle.PANEL, px, look);
        int pad = Math.round(12 * d);
        List<String> keys = Favourites.compact(c);
        int n = keys.size();
        int rows = Math.max(1, (n + cols - 1) / cols);
        panelW = cols * cellW + pad * 2;
        int maxH = screenH - topInset - bottomInset - Math.round(16 * d);
        int contentH = rows * cellH + pad * 2;
        int panelH = Math.min(contentH, Math.round(maxH * 0.9f));
        handleH = Math.round(LPrefs.clamp(pr.getInt(LPrefs.K_PAN_HANDLE, 64), 36, 140) * d);
        handleW = handleH / 2;
        float yPct = LPrefs.clamp(pr.getInt(LPrefs.K_PAN_Y, 50), 5, 95) / 100f;
        int handleY = Math.round(screenH * yPct);
        handleY = Math.max(topInset + handleH / 2, Math.min(screenH - bottomInset - handleH / 2, handleY));
        int panelTop = handleY - panelH / 2;
        panelTop = Math.max(topInset + Math.round(8 * d), Math.min(screenH - bottomInset - Math.round(8 * d) - panelH, panelTop));

        card.setBackground(Skin.trayPanel(c, d, 26 * d));
        card.getBackground().setAlpha(Math.round(LPrefs.clamp(pr.getInt(LPrefs.K_PAN_ALPHA, 70), 20, 100) * 2.55f));
        list.setPadding(pad, pad, pad, pad);
        list.removeAllViews();
        for (int r = 0; r < rows; r++) {
            LinearLayout row = new LinearLayout(c);
            for (int k = 0; k < cols; k++) {
                int slot = r * cols + k;
                if (slot < n) {
                    final String key = keys.get(slot);
                    final IconView v = FavStyle.cell(c, key, look, FavStyle.PANEL, px);
                    v.setOnClickListener(x -> events.onRun(key, v));
                    row.addView(v, new LinearLayout.LayoutParams(cellW, cellH));
                } else {
                    row.addView(new View(c), new LinearLayout.LayoutParams(cellW, cellH));
                }
            }
            list.addView(row, new LinearLayout.LayoutParams(-2, cellH));
        }
        // the card spans the whole panel, the handle sits against its inner edge
        LayoutParams cp = new LayoutParams(panelW, panelH);
        cp.topMargin = panelTop;
        cp.gravity = Gravity.TOP | (right ? Gravity.RIGHT : Gravity.LEFT);
        card.setLayoutParams(cp);
        LayoutParams hp = new LayoutParams(handleW, handleH);
        hp.topMargin = handleY - handleH / 2;
        hp.gravity = Gravity.TOP | (right ? Gravity.LEFT : Gravity.RIGHT);
        handle.setLayoutParams(hp);
        handle.right = right;
        LayoutParams sp = new LayoutParams(panelW + handleW, -1);
        sp.gravity = right ? Gravity.RIGHT : Gravity.LEFT;
        slider.setLayoutParams(sp);
        setVisibility(enabled ? VISIBLE : GONE);
        apply();
    }

    /** Moves the panel to how far in it is. */
    private void apply() {
        float out = (1f - fraction) * panelW;
        slider.setTranslationX(right ? out : -out);
        scrim.setAlpha(fraction);
        scrim.setVisibility(fraction > 0.01f ? VISIBLE : GONE);
        handle.setTurn(fraction);
    }

    void open() {
        if (!enabled) {
            return;
        }
        animateTo(1f);
    }

    void close() {
        animateTo(0f);
    }

    /** Tucks the panel away without a slide (the app that was picked takes the screen). */
    void closeNow() {
        stopAnim();
        fraction = 0f;
        apply();
        setState(false);
    }

    private void stopAnim() {
        if (anim != null) {
            anim.removeAllListeners();
            anim.cancel();
            anim = null;
        }
    }

    private void setState(boolean now) {
        if (now != openState) {
            openState = now;
            events.onOpenChanged(now);
        }
    }

    private void animateTo(final float target) {
        setState(target > 0.5f);
        stopAnim();
        anim = ValueAnimator.ofFloat(fraction, target);
        anim.setDuration(Math.round(120 + 200 * Math.abs(target - fraction)));
        anim.setInterpolator(new DecelerateInterpolator(1.6f));
        anim.addUpdateListener(a -> {
            fraction = (float) a.getAnimatedValue();
            apply();
        });
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                anim = null;
                fraction = target;
                apply();
            }
        });
        anim.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnim();
        super.onDetachedFromWindow();
    }

    /** The half-round tab at the edge. Drag it into the screen to pull the panel out; tap it to open or close. */
    private final class Handle extends View {
        boolean right;
        private float turn;
        private float downRaw;
        private float startFraction;
        private boolean moved;
        private long downTime;
        private VelocityTracker vt;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path chev = new Path();
        private final RectF oval = new RectF();

        Handle(Context c) {
            super(c);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeCap(Paint.Cap.ROUND);
            line.setStrokeJoin(Paint.Join.ROUND);
            setClickable(true);
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                // the handle sits where the system's back swipe starts: ask for the swipe to belong to the handle
                setSystemGestureExclusionRects(java.util.Collections.singletonList(
                        new android.graphics.Rect(0, 0, r - l, b - t)));
            }
        }

        void setTurn(float t) {
            turn = t;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth();
            int h = getHeight();
            // half a disc with its flat side against the panel (or the screen edge)
            float r = h / 2f;
            float cx = right ? w : 0f;
            oval.set(cx - r, 0f, cx + r, h);
            fill.setColor(0x55FFFFFF);
            c.drawArc(oval, right ? 90f : -90f, 180f, true, fill);
            line.setColor(0xDDFFFFFF);
            line.setStrokeWidth(2.4f * d);
            // the chevron points into the screen when closed and back out when open
            float mx = right ? w * 0.48f : w * 0.52f;
            float my = h / 2f;
            float sz = h * 0.13f;
            float dir = (right ? -1f : 1f) * (1f - 2f * turn);
            chev.reset();
            chev.moveTo(mx - dir * sz * 0.6f, my - sz);
            chev.lineTo(mx + dir * sz * 0.6f, my);
            chev.lineTo(mx - dir * sz * 0.6f, my + sz);
            c.drawPath(chev, line);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    stopAnim();
                    downRaw = e.getRawX();
                    startFraction = fraction;
                    moved = false;
                    downTime = e.getEventTime();
                    vt = VelocityTracker.obtain();
                    vt.addMovement(e);
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    vt.addMovement(e);
                    float dx = e.getRawX() - downRaw;
                    if (!moved && Math.abs(dx) > slop) {
                        moved = true;
                    }
                    if (moved) {
                        float inward = right ? -dx : dx;
                        fraction = Math.max(0f, Math.min(1f, startFraction + inward / Math.max(1, panelW)));
                        apply();
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    vt.addMovement(e);
                    vt.computeCurrentVelocity(1000);
                    float vx = vt.getXVelocity();
                    vt.recycle();
                    vt = null;
                    boolean wasOpen = startFraction > 0.5f;
                    boolean up = e.getActionMasked() == MotionEvent.ACTION_UP;
                    if (!moved && up) {
                        // a tap on the handle
                        if (wasOpen) {
                            close();
                        } else {
                            events.onUserOpen();
                            open();
                        }
                        return true;
                    }
                    float inwardV = right ? -vx : vx;
                    boolean wantOpen = Math.abs(inwardV) > 700f ? inwardV > 0 : fraction > 0.4f;
                    if (wantOpen && !wasOpen) {
                        events.onUserOpen();
                    }
                    animateTo(wantOpen ? 1f : 0f);
                    return true;
                }
                default:
                    return true;
            }
        }
    }
}
