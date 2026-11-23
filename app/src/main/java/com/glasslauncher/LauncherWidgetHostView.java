package com.glasslauncher;

import android.appwidget.AppWidgetHostView;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

/** A widget that notices a long press, so it can be picked up and moved. */
final class LauncherWidgetHostView extends AppWidgetHostView {
    interface OnLong {
        void onLong(LauncherWidgetHostView v);
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final int slop;
    private final int holdMs;
    private OnLong onLong;
    private float downX;
    private float downY;
    private boolean fired;

    private final Runnable fire = () -> {
        fired = true;
        if (onLong != null) {
            onLong.onLong(this);
        }
    };

    LauncherWidgetHostView(Context c) {
        super(c);
        // a finger that drifts even a little is a swipe, not a hold
        slop = Math.min(ViewConfiguration.get(c).getScaledTouchSlop(),
                Math.round(4 * c.getResources().getDisplayMetrics().density));
        // a widget is never picked up in under a second, however the setting was left before
        holdMs = LPrefs.clamp(LPrefs.get(c).getInt(LPrefs.K_WIDGET_HOLD, 1000), 1000, 3000);
        final float radius = LPrefs.clamp(LPrefs.get(c).getInt(LPrefs.K_WIDGET_ROUND, 16), 0, 40)
                * c.getResources().getDisplayMetrics().density;
        if (radius > 0) {
            // cut the widget's corners to the chosen radius, as Nova does for widgets that draw square ones
            setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override
                public void getOutline(android.view.View v, android.graphics.Outline o) {
                    o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
                }
            });
            setClipToOutline(true);
        }
    }

    void setOnLong(OnLong l) {
        onLong = l;
    }

    /**
     * Watches every touch that reaches the widget. This must be here and not in onInterceptTouchEvent: once the
     * home screen starts a page swipe, the widget only gets a CANCEL, and the interceptor is never asked again,
     * so a slow swipe used to leave the hold timer running and pick the widget up half way through.
     */
    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                fired = false;
                downX = e.getX();
                downY = e.getY();
                handler.removeCallbacks(fire);
                handler.postDelayed(fire, holdMs);
                break;
            case MotionEvent.ACTION_MOVE:
                if (Math.abs(e.getX() - downX) > slop || Math.abs(e.getY() - downY) > slop) {
                    handler.removeCallbacks(fire);
                }
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                handler.removeCallbacks(fire);
                break;
            default:
                break;
        }
        return super.dispatchTouchEvent(e);
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(fire);
        super.onDetachedFromWindow();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        return fired;
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (changed) {
            invalidateOutline();
            float d = getResources().getDisplayMetrics().density;
            int w = Math.round((r - l) / d);
            int h = Math.round((b - t) / d);
            try {
                updateAppWidgetSize(null, w, h, w, h);
            } catch (RuntimeException ignored) {
                // some widgets reject size updates; they keep their default size
            }
        }
    }
}
