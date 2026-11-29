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
    private android.animation.ValueAnimator pulseAnim;
    private float pulse;               // 0 to 1 and back, as the icon and its glow swell
    private float pulseSize = 0.08f;   // how much bigger the icon gets
    private float pulseSpread = 0.4f;  // how much wider the glow gets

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
        updatePulse();
    }

    /** Shows a pretend notification count (the sample on the settings page). */
    IconView previewBadge(int n) {
        badge = n;
        updatePulse();
        invalidate();
        return this;
    }

    private int badgeStyle() {
        return badge > 0 ? LPrefs.clamp(LPrefs.get(getContext()).getInt(LPrefs.K_NOTIF_STYLE, 0), 0, 3) : 0;
    }

    /** Starts or stops the pulsing of the icon and its glow, which is wanted for the Highlighted and Pulsing icon styles. */
    private void updatePulse() {
        int style = badgeStyle();
        boolean want = (style == 1 || style == 3) && isAttachedToWindow();
        if (want) {
            android.content.SharedPreferences sp = LPrefs.get(getContext());
            pulseSize = LPrefs.clamp(sp.getInt(LPrefs.K_NOTIF_PULSE_SIZE, 8), 2, 30) / 100f;
            pulseSpread = LPrefs.clamp(sp.getInt(LPrefs.K_NOTIF_PULSE_GLOW, 40), 0, 100) / 100f;
            long period = Math.round(1600.0 / (LPrefs.clamp(sp.getInt(LPrefs.K_NOTIF_PULSE_SPEED, 100), 30, 300) / 100.0));
            if (pulseAnim == null) {
                pulseAnim = android.animation.ValueAnimator.ofFloat(0f, 1f);
                pulseAnim.setRepeatCount(android.animation.ValueAnimator.INFINITE);
                pulseAnim.setInterpolator(new android.view.animation.LinearInterpolator());
                pulseAnim.addUpdateListener(a -> {
                    pulse = 0.5f - 0.5f * (float) Math.cos(2 * Math.PI * a.getAnimatedFraction());
                    applyPulse();
                });
                pulseAnim.setDuration(period);
                pulseAnim.start();
            } else if (pulseAnim.getDuration() != period) {
                pulseAnim.setDuration(period);
            }
        } else if (pulseAnim != null) {
            pulseAnim.cancel();
            pulseAnim = null;
            pulse = 0f;
            applyPulse();
        }
    }

    /** Swells the icon about its centre by the current pulse and redraws. */
    private void applyPulse() {
        android.graphics.drawable.Drawable d = getCompoundDrawables()[1];
        if (d != null) {
            float half = iconPx * (1f + pulseSize * pulse) / 2f;
            float mid = iconPx / 2f;
            d.setBounds(Math.round(mid - half), Math.round(mid - half), Math.round(mid + half), Math.round(mid + half));
        }
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updatePulse();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (pulseAnim != null) {
            pulseAnim.cancel();
            pulseAnim = null;
            pulse = 0f;
        }
        super.onDetachedFromWindow();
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

    // reused on every frame of the pulse instead of being made again
    private final float[] glowStops = {0.45f, 0.7f, 1f};
    private final int[] glowColours = new int[3];
    private final android.graphics.RectF pillRect = new android.graphics.RectF();

    @Override
    protected void onDraw(android.graphics.Canvas c) {
        int style = badgeStyle();
        if (badge > 0 && style == 1) {
            // a soft glow in the accent colour behind the icon
            if (dotPaint == null) {
                dotPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            }
            int accent = Skin.accent(getContext()) | 0xFF000000;
            float gx = getWidth() / 2f;
            float gy = getPaddingTop() + iconPx / 2f;
            float gr = iconPx * 0.82f * (1f + pulseSpread * pulse);
            int top = Math.round(0xA0 * (0.65f + 0.35f * pulse));
            int mid = Math.round(0x60 * (0.65f + 0.35f * pulse));
            dotPaint.setStyle(android.graphics.Paint.Style.FILL);
            glowColours[0] = (accent & 0xFFFFFF) | (top << 24);
            glowColours[1] = (accent & 0xFFFFFF) | (mid << 24);
            glowColours[2] = accent & 0xFFFFFF;
            dotPaint.setShader(new android.graphics.RadialGradient(gx, gy, gr, glowColours, glowStops,
                    android.graphics.Shader.TileMode.CLAMP));
            c.drawCircle(gx, gy, gr, dotPaint);
            dotPaint.setShader(null);
        }
        super.onDraw(c);
        if (badge > 0 && style != 3) {
            if (dotPaint == null) {
                dotPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            }
            dotPaint.setShader(null);
            int accent = Skin.accent(getContext()) | 0xFF000000;
            if (style == 2) {
                // a pill with the number of notifications
                String t = badge > 99 ? "99+" : String.valueOf(badge);
                float h = Math.max(15f * density, iconPx * 0.30f);
                dotPaint.setTextSize(h * 0.62f);
                dotPaint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                dotPaint.setTextAlign(android.graphics.Paint.Align.CENTER);
                float w = Math.max(h, dotPaint.measureText(t) + h * 0.55f);
                float right = (getWidth() + iconPx) / 2f + h * 0.15f;
                float top = Math.max(0f, getPaddingTop() - h * 0.25f);
                android.graphics.RectF pill = pillRect;
                pill.set(right - w, top, right, top + h);
                dotPaint.setStyle(android.graphics.Paint.Style.FILL);
                dotPaint.setColor(accent);
                c.drawRoundRect(pill, h / 2f, h / 2f, dotPaint);
                dotPaint.setStyle(android.graphics.Paint.Style.STROKE);
                dotPaint.setStrokeWidth(Math.max(1.5f, 1.5f * density));
                dotPaint.setColor(0xEEFFFFFF);
                c.drawRoundRect(pill, h / 2f, h / 2f, dotPaint);
                dotPaint.setStyle(android.graphics.Paint.Style.FILL);
                dotPaint.setColor(0xFFFFFFFF);
                c.drawText(t, pill.centerX(), pill.centerY() + dotPaint.getTextSize() * 0.35f, dotPaint);
                dotPaint.setTypeface(null);
                dotPaint.setTextAlign(android.graphics.Paint.Align.LEFT);
                return;
            }
            float r = Math.max(5f * density, iconPx * 0.11f);
            float cx = (getWidth() + iconPx) / 2f - r * 0.4f;
            float cy = getPaddingTop() + r * 0.6f;
            dotPaint.setStyle(android.graphics.Paint.Style.FILL);
            dotPaint.setColor(accent);
            c.drawCircle(cx, cy, r, dotPaint);
            dotPaint.setStyle(android.graphics.Paint.Style.STROKE);
            dotPaint.setStrokeWidth(Math.max(1.5f, 1.5f * density));
            dotPaint.setColor(0xEEFFFFFF);
            c.drawCircle(cx, cy, r, dotPaint);
        }
    }
}
