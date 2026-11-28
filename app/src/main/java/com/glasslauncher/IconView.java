package com.glasslauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;

/** An app icon with its name underneath. */
final class IconView extends TextView {
    Bitmap icon;
    private final int iconPx;
    private final float density;
    private java.util.List<String> badgePkgs;
    private int badge;
    private android.graphics.Paint dotPaint;

    IconView(Context c, boolean showLabel, int sp, boolean bold, int colour, String label, Bitmap icon, int iconPx) {
        super(c);
        this.icon = icon;
        this.iconPx = iconPx;
        float d = c.getResources().getDisplayMetrics().density;
        setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        setSingleLine(true);
        setEllipsize(TextUtils.TruncateAt.END);
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        setTextColor(colour);
        setTypeface(null, bold ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        setShadowLayer(3 * d, 0, 1 * d, 0xAA000000);
        setIncludeFontPadding(false);
        setText(showLabel ? label : "");
        setContentDescription(label);
        BitmapDrawable bd = new BitmapDrawable(c.getResources(), icon);
        bd.setBounds(0, 0, iconPx, iconPx);
        setCompoundDrawables(null, bd, null, null);
        setCompoundDrawablePadding(Math.round(showLabel ? 4 * d : 0));
        setPadding(Math.round(2 * d), Math.round(showLabel ? 6 * d : 10 * d), Math.round(2 * d), Math.round(2 * d));
        density = d;
        setClickable(true);
        setLongClickable(true);
    }

    /** Puts each word of the name on its own line (up to three lines) instead of cutting it short with "...". */
    IconView stacked(String label) {
        if (getText().length() == 0 || label == null) {
            return this;
        }
        String[] w = label.trim().split("\\s+");
        String t;
        if (w.length <= 3) {
            t = TextUtils.join("\n", w);
        } else {
            t = w[0] + "\n" + w[1] + "\n" + TextUtils.join(" ", java.util.Arrays.copyOfRange(w, 2, w.length));
        }
        setSingleLine(false);
        setMaxLines(3);
        setEllipsize(TextUtils.TruncateAt.END);
        setText(t);
        return this;
    }

    /** The packages whose notifications put a dot on this icon (one for an app, several for a folder). */
    IconView badgeFor(java.util.List<String> pkgs, boolean enabled) {
        badgePkgs = pkgs;
        refreshBadge(enabled);
        return this;
    }

    /** Re-reads the notification counts; draws only when something changed. */
    void refreshBadge(boolean enabled) {
        int n = 0;
        if (enabled && badgePkgs != null) {
            for (String p : badgePkgs) {
                n += Notifs.count(p);
            }
        }
        if (n != badge) {
            badge = n;
            invalidate();
        }
    }

    /** Refreshes every icon below a view. */
    static void refreshAll(android.view.View root, boolean enabled) {
        if (root instanceof IconView) {
            ((IconView) root).refreshBadge(enabled);
        } else if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                refreshAll(g.getChildAt(i), enabled);
            }
        }
    }

    @Override
    protected void onDraw(android.graphics.Canvas c) {
        super.onDraw(c);
        if (badge > 0) {
            if (dotPaint == null) {
                dotPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            }
            float r = Math.max(5f * density, iconPx * 0.11f);
            float cx = (getWidth() + iconPx) / 2f - r * 0.4f;
            float cy = getPaddingTop() + r * 0.6f;
            dotPaint.setStyle(android.graphics.Paint.Style.FILL);
            dotPaint.setColor(Skin.accent(getContext()) | 0xFF000000);
            c.drawCircle(cx, cy, r, dotPaint);
            dotPaint.setStyle(android.graphics.Paint.Style.STROKE);
            dotPaint.setStrokeWidth(Math.max(1.5f, 1.5f * density));
            dotPaint.setColor(0xEEFFFFFF);
            c.drawCircle(cx, cy, r, dotPaint);
        }
    }
}
