package com.glasslauncher;

import android.appwidget.AppWidgetHostView;
import android.content.Context;

/**
 * A widget on the home screen. The hold-to-pick-up timer lives in HomeActivity, which sees every touch;
 * a widget that does not use touches never hears about them once the home screen takes a swipe over.
 */
final class LauncherWidgetHostView extends AppWidgetHostView {
    interface OnLong {
        void onLong(LauncherWidgetHostView v);
    }

    private OnLong onLong;

    LauncherWidgetHostView(Context c) {
        super(c);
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
