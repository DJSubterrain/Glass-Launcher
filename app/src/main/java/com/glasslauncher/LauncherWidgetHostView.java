package com.glasslauncher;

import android.appwidget.AppWidgetHostView;
import android.content.Context;
import android.graphics.Outline;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;
import android.widget.RemoteViews;

/**
 * A widget on the home screen. The hold-to-pick-up timer lives in HomeActivity, which sees every touch;
 * a widget that does not use touches never hears about them once the home screen takes a swipe over.
 *
 * This view also gives the widget the corner radius chosen in settings. Many widgets keep their drawing a little way in
 * from the edge of the widget area, so cutting only the outer edge would leave their own square corners showing: the
 * cut is made on the widget's background view itself (the big view that has a background) as well as on the outer edge.
 */
final class LauncherWidgetHostView extends AppWidgetHostView {
    private final float radius;
    private View clipped;

    private final ViewOutlineProvider round = new ViewOutlineProvider() {
        @Override
        public void getOutline(View v, Outline o) {
            o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
        }
    };

    LauncherWidgetHostView(Context c) {
        super(c);
        radius = LPrefs.clamp(LPrefs.get(c).getInt(LPrefs.K_WIDGET_ROUND, 16), 0, 40)
                * c.getResources().getDisplayMetrics().density;
        if (radius > 0) {
            setOutlineProvider(round);
            setClipToOutline(true);
        }
    }

    @Override
    public void updateAppWidget(RemoteViews remoteViews) {
        super.updateAppWidget(remoteViews);
        post(this::enforceCorners);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (changed) {
            invalidateOutline();
            if (clipped != null) {
                clipped.invalidateOutline();
            }
            post(this::enforceCorners);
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

    private void enforceCorners() {
        if (radius <= 0 || getWidth() == 0 || getHeight() == 0) {
            return;
        }
        if (clipped != null && clipped.isAttachedToWindow()) {
            clipped.invalidateOutline();      // the same background view is still there: no need to search again
            return;
        }
        View bg = findBackground(this);
        if (bg == clipped) {
            if (bg != null) {
                bg.invalidateOutline();
            }
            return;
        }
        if (clipped != null) {
            clipped.setClipToOutline(false);
            clipped.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        }
        clipped = bg;
        if (bg != null) {
            bg.setOutlineProvider(round);
            bg.setClipToOutline(true);
            bg.invalidateOutline();
        }
    }

    /** The first big view (most of the widget's size) that draws a background or a picture, looking from the outside in. */
    private View findBackground(ViewGroup g) {
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE) {
                continue;
            }
            boolean big = c.getWidth() >= getWidth() * 0.6f && c.getHeight() >= getHeight() * 0.6f;
            boolean paints = c.getBackground() != null
                    || (c instanceof ImageView && ((ImageView) c).getDrawable() != null);
            if (big && paints) {
                return c;
            }
            if (c instanceof ViewGroup) {
                View deeper = findBackground((ViewGroup) c);
                if (deeper != null) {
                    return deeper;
                }
            }
        }
        return null;
    }
}
