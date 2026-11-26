package com.glasslauncher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * The small chevron above the dock that opens the favourites tray. It only reacts to a press-and-hold,
 * so a swipe up for the app drawer that passes over it does not open the tray by accident.
 * While held, a ring fills round the chevron to show how long is left.
 */
final class FavHandle extends View {
    interface Listener {
        void onHold();
    }

    private final float d;
    private final Paint chev = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint disc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF box = new RectF();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final int slop;
    private Listener listener;
    private long holdMs = 600;
    private float progress;
    private boolean down;
    private float downX;
    private float downY;
    private ValueAnimator fill;
    private final Runnable fire = () -> {
        if (down) {
            down = false;
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            resetProgress();
            if (listener != null) {
                listener.onHold();
            }
        }
    };

    FavHandle(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        chev.setStyle(Paint.Style.STROKE);
        chev.setStrokeCap(Paint.Cap.ROUND);
        chev.setStrokeJoin(Paint.Join.ROUND);
        chev.setStrokeWidth(2.4f * d);
        disc.setStyle(Paint.Style.FILL);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeCap(Paint.Cap.ROUND);
        ring.setStrokeWidth(2.4f * d);
        setContentDescription("Favourites. Touch and hold to open.");
        setClickable(true);
    }

    void setListener(Listener l) {
        listener = l;
    }

    void setHoldMs(int ms) {
        holdMs = Math.max(250, ms);
    }

    private void resetProgress() {
        if (fill != null) {
            fill.cancel();
            fill = null;
        }
        progress = 0f;
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                down = true;
                downX = e.getX();
                downY = e.getY();
                getParent().requestDisallowInterceptTouchEvent(true);
                fill = ValueAnimator.ofFloat(0f, 1f);
                fill.setDuration(holdMs);
                fill.setInterpolator(new android.view.animation.LinearInterpolator());
                fill.addUpdateListener(a -> {
                    progress = (float) a.getAnimatedValue();
                    invalidate();
                });
                fill.start();
                handler.postDelayed(fire, holdMs);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (down && Math.hypot(e.getX() - downX, e.getY() - downY) > slop * 2) {
                    cancelHold();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                cancelHold();
                return true;
            default:
                return true;
        }
    }

    private void cancelHold() {
        down = false;
        handler.removeCallbacks(fire);
        resetProgress();
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(fire);
        if (fill != null) {
            fill.cancel();
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = Math.min(getWidth(), getHeight()) / 2f - 2 * d;
        int accent = Skin.accent(getContext()) | 0xFF000000;
        disc.setColor(down ? 0x55FFFFFF : 0x26FFFFFF);
        c.drawCircle(cx, cy, r, disc);
        if (progress > 0f) {
            box.set(cx - r, cy - r, cx + r, cy + r);
            ring.setColor(accent);
            c.drawArc(box, -90f, 360f * progress, false, ring);
        }
        chev.setColor(0xDDFFFFFF);
        float w = r * 0.42f;
        float h = r * 0.24f;
        path.reset();
        path.moveTo(cx - w, cy + h);
        path.lineTo(cx, cy - h);
        path.lineTo(cx + w, cy + h);
        c.drawPath(path, chev);
    }
}
