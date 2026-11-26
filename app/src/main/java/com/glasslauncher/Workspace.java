package com.glasslauncher;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.OverScroller;

/** The swipeable pages of the home screen. */
final class Workspace extends ViewGroup {
    interface Listener {
        default void onSwipeUp() { }

        default void onSwipeDown() { }

        default void onLongPressEmpty() { }

        default void onScrolled() { }

        default void onDoubleTap() { }

        default void onEditTap() { }

        default void onSwipeLeft() { }

        default void onSwipeRight() { }

        default void onDoubleTapSwipeUp() { }

        /** An upward swipe that began on an icon (only when the setting is on). */
        default void onIconSwipeUp(View icon) { }

        default void onDoubleTapSwipeDown() { }
    }

    private static final int IDLE = 0;
    private static final int SCROLLING = 1;
    private static final int SWIPED = 2;
    private static final int LONG = 3;

    private final OverScroller scroller;
    private final int slop;
    private final int minFling;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private VelocityTracker tracker;
    private Listener listener;
    private int state = IDLE;
    private float downX;
    private float downY;
    private float lastX;
    private int page;
    private boolean editMode;
    private long lastTap;
    private boolean wrap;
    private float downScroll;
    private boolean dtMode;
    private int effect;
    private boolean iconSwipe;

    /** 0 plain slide, 1 fade, 2 zoom out, 3 cube, 4 tilt. */
    void setEffect(int fx) {
        if (fx != effect) {
            effect = fx;
            for (int i = 0; i < getChildCount(); i++) {
                resetChild(getChildAt(i));
            }
            applyEffect();
        }
    }

    void setIconSwipe(boolean on) {
        iconSwipe = on;
    }

    private static void resetChild(View v) {
        v.setAlpha(1f);
        v.setScaleX(1f);
        v.setScaleY(1f);
        v.setRotationY(0f);
        v.setRotation(0f);
        v.setTranslationX(0f);
    }

    private void applyEffect() {
        if (effect == 0 || getWidth() == 0) {
            return;
        }
        float w = getWidth();
        float h = getHeight();
        int sx = getScrollX();
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            float t = (v.getLeft() - sx) / w;           // 0 on screen, -1 one page left, +1 one page right
            float a = Math.min(1f, Math.abs(t));
            if (Math.abs(t) >= 1f || t == 0f) {
                resetChild(v);
                continue;
            }
            switch (effect) {
                case 1:
                    v.setAlpha(1f - a);
                    break;
                case 2:
                    v.setPivotX(w / 2f);
                    v.setPivotY(h / 2f);
                    v.setScaleX(1f - 0.25f * a);
                    v.setScaleY(1f - 0.25f * a);
                    v.setAlpha(1f - 0.6f * a);
                    break;
                case 3:
                    v.setCameraDistance(w * 12f);
                    v.setPivotX(t < 0 ? w : 0f);
                    v.setPivotY(h / 2f);
                    v.setRotationY(90f * t);
                    v.setAlpha(1f - 0.4f * a);
                    break;
                default:
                    v.setPivotX(w / 2f);
                    v.setPivotY(h * 1.1f);
                    v.setRotation(-14f * t);
                    // the page leaving is completely gone by the halfway point, and only then does the next one fade in
                    v.setAlpha(Math.max(0f, 1f - 2f * a));
                    break;
            }
        }
    }

    /** The icon under a point (in this view's coordinates) on the page that is showing, if there is one. */
    private View iconAt(float x, float y) {
        if (getChildCount() == 0) {
            return null;
        }
        View page = getChildAt(nearestPage());
        if (!(page instanceof ViewGroup)) {
            return null;
        }
        float px = x + getScrollX() - page.getLeft();
        float py = y - page.getTop();
        ViewGroup g = (ViewGroup) page;
        for (int i = g.getChildCount() - 1; i >= 0; i--) {
            View c = g.getChildAt(i);
            if (c instanceof IconView && px >= c.getLeft() && px <= c.getRight() && py >= c.getTop() && py <= c.getBottom()) {
                return c;
            }
        }
        return null;
    }

    /** With this on, swiping past the last page carries on round to the first (and the other way). */
    void setWrap(boolean on) {
        wrap = on;
    }

    private boolean wraps() {
        return wrap && getChildCount() > 1;
    }

    /** While scrolled past either end, shows the page from the other end beside it. */
    private void updateWrapLayout() {
        int n = getChildCount();
        if (!wraps() || getWidth() == 0) {
            return;
        }
        int w = getWidth();
        int h = getHeight();
        int sx = getScrollX();
        View first = getChildAt(0);
        View last = getChildAt(n - 1);
        if (sx > (n - 1) * w) {
            first.layout(n * w, 0, (n + 1) * w, h);
        } else {
            first.layout(0, 0, w, h);
        }
        if (sx < 0) {
            last.layout(-w, 0, 0, h);
        } else {
            last.layout((n - 1) * w, 0, n * w, h);
        }
    }

    private final Runnable longPress = () -> {
        if (state == IDLE) {
            state = LONG;
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            if (listener != null) {
                listener.onLongPressEmpty();
            }
        }
    };

    Workspace(Context c) {
        super(c);
        scroller = new OverScroller(c);
        ViewConfiguration vc = ViewConfiguration.get(c);
        slop = vc.getScaledTouchSlop();
        minFling = vc.getScaledMinimumFlingVelocity() * 4;
    }

    /** In edit mode every touch belongs to the pages themselves: swipe to change page, tap to leave. */
    void setEditMode(boolean on) {
        editMode = on;
    }

    void setListener(Listener l) {
        listener = l;
    }

    int getPageCount() {
        return getChildCount();
    }

    int getCurrentPage() {
        return page;
    }

    /** The page most on screen right now (the current page, unless a swipe is under way). */
    int nearestPage() {
        int w = Math.max(1, getWidth());
        return Math.max(0, Math.min(getChildCount() - 1, Math.round(getScrollX() / (float) w)));
    }

    void setPageNow(int p) {
        page = Math.max(0, Math.min(Math.max(0, getChildCount() - 1), p));
        scroller.forceFinished(true);
        scrollTo(page * getWidth(), 0);
    }

    void snapTo(int p) {
        int lo = wraps() ? -1 : 0;
        int hi = wraps() ? getChildCount() : Math.max(0, getChildCount() - 1);
        page = Math.max(lo, Math.min(hi, p));
        int dx = page * getWidth() - getScrollX();
        scroller.startScroll(getScrollX(), 0, dx, 0, 280);
        postInvalidateOnAnimation();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        int h = MeasureSpec.getSize(hSpec);
        setMeasuredDimension(w, h);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l;
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).layout(i * w, 0, (i + 1) * w, b - t);
        }
        if (changed) {
            scrollTo(Math.max(0, Math.min(getChildCount() - 1, page)) * w, 0);
        }
        updateWrapLayout();
    }

    @Override
    protected void onScrollChanged(int l, int t, int oldl, int oldt) {
        super.onScrollChanged(l, t, oldl, oldt);
        updateWrapLayout();
        applyEffect();
        if (listener != null) {
            listener.onScrolled();
        }
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollTo(scroller.getCurrX(), 0);
            postInvalidateOnAnimation();
        } else if (page < 0 || page >= getChildCount()) {
            // arrived on the copy of a page shown past the end: jump to the real one
            int n = Math.max(1, getChildCount());
            page = ((page % n) + n) % n;
            scrollTo(page * getWidth(), 0);
        }
    }

    private void track(MotionEvent e) {
        if (tracker == null) {
            tracker = VelocityTracker.obtain();
        }
        tracker.addMovement(e);
    }

    private void release() {
        if (tracker != null) {
            tracker.recycle();
            tracker = null;
        }
    }

    private void checkStart(MotionEvent e) {
        float dx = e.getX() - downX;
        float dy = e.getY() - downY;
        if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) {
            state = SCROLLING;
            lastX = e.getX();
            handler.removeCallbacks(longPress);
            scroller.forceFinished(true);
        } else if (editMode) {
            return;
        } else if (-dy > slop * 3 && Math.abs(dy) > Math.abs(dx) * 1.5f) {
            state = SWIPED;
            handler.removeCallbacks(longPress);
            View icon = iconSwipe && !dtMode ? iconAt(downX, downY) : null;
            if (icon != null && listener != null) {
                listener.onIconSwipeUp(icon);
            } else if (listener != null) {
                if (dtMode) {
                    lastTap = 0;
                    listener.onDoubleTapSwipeUp();
                } else {
                    listener.onSwipeUp();
                }
            }
        } else if (dy > slop * 3 && Math.abs(dy) > Math.abs(dx) * 1.5f) {
            state = SWIPED;
            handler.removeCallbacks(longPress);
            if (listener != null) {
                if (dtMode) {
                    lastTap = 0;
                    listener.onDoubleTapSwipeDown();
                } else {
                    listener.onSwipeDown();
                }
            }
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        track(e);
        if (editMode) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downX = e.getX();
                downY = e.getY();
                lastX = downX;
                state = IDLE;
            }
            return true;
        }
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                lastX = downX;
                state = IDLE;
                downScroll = getScrollX();
                dtMode = System.currentTimeMillis() - lastTap < 320;
                if (!scroller.isFinished()) {
                    scroller.forceFinished(true);
                    state = SCROLLING;
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (state == IDLE) {
                    checkStart(e);
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                handler.removeCallbacks(longPress);
                if (state != SCROLLING) {
                    state = IDLE;
                    release();
                }
                break;
            default:
                break;
        }
        return state == SCROLLING || state == SWIPED;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        track(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                lastX = downX;
                state = IDLE;
                if (!editMode) {
                    handler.postDelayed(longPress, ViewConfiguration.getLongPressTimeout());
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (state == IDLE) {
                    checkStart(e);
                }
                if (state == SCROLLING) {
                    float dx = lastX - e.getX();
                    lastX = e.getX();
                    int max = Math.max(0, (getChildCount() - 1) * getWidth());
                    int lo = wraps() ? -getWidth() : 0;
                    int hi = wraps() ? max + getWidth() : max;
                    int target = Math.max(lo, Math.min(hi, Math.round(getScrollX() + dx)));
                    scrollTo(target, 0);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                handler.removeCallbacks(longPress);
                if (e.getActionMasked() == MotionEvent.ACTION_UP && state == IDLE
                        && Math.abs(e.getX() - downX) < slop && Math.abs(e.getY() - downY) < slop) {
                    if (editMode) {
                        if (listener != null) {
                            listener.onEditTap();
                        }
                    } else {
                        long now = System.currentTimeMillis();
                        if (now - lastTap < 320) {
                            lastTap = 0;
                            if (listener != null) {
                                listener.onDoubleTap();
                            }
                        } else {
                            lastTap = now;
                        }
                    }
                }
                if (state == SCROLLING) {
                    int w = Math.max(1, getWidth());
                    tracker.computeCurrentVelocity(1000);
                    float vx = tracker.getXVelocity();
                    int lo = wraps() ? -1 : 0;
                    int hi = wraps() ? getChildCount() : getChildCount() - 1;
                    int target = Math.max(lo, Math.min(hi, Math.round(getScrollX() / (float) w)));
                    if (Math.abs(vx) > minFling) {
                        int base = Math.round(getScrollX() / (float) w - Math.signum(vx) * 0.35f);
                        target = vx < 0 ? Math.max(base, (int) Math.floor(getScrollX() / (double) w) + 1)
                                : Math.min(base, (int) Math.ceil(getScrollX() / (double) w) - 1);
                        target = Math.max(lo, Math.min(hi, target));
                    }
                    snapTo(target);
                    // a swipe on the first or last page that has nowhere to go runs the left / right gesture
                    if (e.getActionMasked() == MotionEvent.ACTION_UP && !editMode && !wraps() && listener != null) {
                        int start = Math.round(downScroll / (float) w);
                        float moved = e.getX() - downX;
                        float need = 64 * getResources().getDisplayMetrics().density;
                        if (target == start && moved > need && start == 0) {
                            listener.onSwipeRight();
                        } else if (target == start && moved < -need && start == getChildCount() - 1) {
                            listener.onSwipeLeft();
                        }
                    }
                }
                state = IDLE;
                release();
                return true;
            default:
                return true;
        }
    }

    /** Stops anything in progress (used when a drag takes over). */
    void cancelGestures() {
        handler.removeCallbacks(longPress);
        state = IDLE;
        release();
    }

    View pageView(int i) {
        return getChildAt(i);
    }
}
