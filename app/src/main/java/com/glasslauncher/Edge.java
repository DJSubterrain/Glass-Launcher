package com.glasslauncher;

import android.os.Build;
import android.view.View;
import android.view.WindowInsets;

/**
 * Android 15 and later draw every app edge to edge, so a screen must keep its own content clear of the status bar,
 * the navigation bar, the camera cut-out and the keyboard. On older Android the system already does this and the
 * insets reach the view as zero, so the padding added here is nothing.
 */
final class Edge {
    private Edge() { }

    /** Pads {@code v} by the system bars, cut-out and keyboard, on top of whatever padding it already has. */
    static void pad(final View v) {
        final int l = v.getPaddingLeft();
        final int t = v.getPaddingTop();
        final int r = v.getPaddingRight();
        final int b = v.getPaddingBottom();
        v.setOnApplyWindowInsetsListener((view, ins) -> {
            int il;
            int it;
            int ir;
            int ib;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                android.graphics.Insets ime = ins.getInsets(WindowInsets.Type.ime());
                il = bars.left;
                it = bars.top;
                ir = bars.right;
                ib = Math.max(bars.bottom, ime.bottom);
            } else {
                il = ins.getSystemWindowInsetLeft();
                it = ins.getSystemWindowInsetTop();
                ir = ins.getSystemWindowInsetRight();
                ib = ins.getSystemWindowInsetBottom();
            }
            view.setPadding(l + il, t + it, r + ir, b + ib);
            return Build.VERSION.SDK_INT >= 30 ? WindowInsets.CONSUMED : ins.consumeSystemWindowInsets();
        });
        v.requestApplyInsets();
    }
}
