package com.glasslauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewOutlineProvider;

/**
 * A button in the "liquid glass" look: a clear, lightly tinted body with a soft inner glow, a diagonal
 * sheen, and a rim that catches the light at the top left and bottom right. Either a rounded rectangle
 * or a pill, depending on the Button style setting.
 */
final class GlassButton extends Drawable {
    static final int STYLE_RECT = 0;
    static final int STYLE_PILL = 1;

    private final float radius;      // 0 or less means a full pill
    private final float density;
    private final boolean dark;
    private final float stroke;
    private final Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint press = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private boolean pressed;

    GlassButton(float radiusPx, float density, boolean dark) {
        this.radius = radiusPx;
        this.density = density;
        this.dark = dark;
        this.stroke = Math.max(1.5f, 1.6f * density);
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeWidth(stroke * 5f);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(stroke);
        press.setColor(0x33FFFFFF);
    }

    /** Which look the person chose: 0 rounded rectangle, 1 pill. */
    static int style(Context c) {
        return LPrefs.clamp(LPrefs.get(c).getInt(LPrefs.K_BUTTON_STYLE, STYLE_RECT), 0, 1);
    }

    static Drawable create(Context c) {
        float d = c.getResources().getDisplayMetrics().density;
        return new GlassButton(style(c) == STYLE_PILL ? -1f : 14f * d, d, Skin.dark(c));
    }

    /** A ready-made glass button with centred white text. */
    static android.widget.TextView text(Context c, String label, View.OnClickListener l) {
        android.widget.TextView t = new android.widget.TextView(c);
        t.setText(label);
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(15);
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        t.setGravity(android.view.Gravity.CENTER);
        float d = c.getResources().getDisplayMetrics().density;
        t.setPadding(Math.round(16 * d), 0, Math.round(16 * d), 0);
        t.setMinHeight(Math.round(46 * d));
        apply(t);
        t.setElevation(4 * d);
        t.setOnClickListener(l);
        return t;
    }

    /** Gives a view the glass background, the matching outline for its shadow, and a press response. */
    static void apply(View v) {
        Context c = v.getContext();
        final float d = c.getResources().getDisplayMetrics().density;
        final boolean pill = style(c) == STYLE_PILL;
        v.setBackground(create(c));
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline o) {
                float r = pill ? Math.min(view.getWidth(), view.getHeight()) / 2f : 14f * d;
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), r);
                o.setAlpha(0.35f);
            }
        });
        v.invalidateOutline();
    }

    private static int withAlpha(int colour, float f) {
        int a = Math.round(Math.max(0f, Math.min(1f, f)) * 255f);
        return (colour & 0x00FFFFFF) | (a << 24);
    }

    @Override
    protected void onBoundsChange(Rect b) {
        float h = stroke / 2f;
        RectF r = new RectF(b.left + h, b.top + h, b.right - h, b.bottom - h);
        float rad = radius <= 0 ? Math.min(r.width(), r.height()) / 2f
                : Math.min(radius, Math.min(r.width(), r.height()) / 2f);
        path.reset();
        path.addRoundRect(r, rad, rad, Path.Direction.CW);

        // The body: dark enough to read white text on any wallpaper, lighter towards the top.
        body.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                dark ? new int[]{withAlpha(0xFF1B1E28, 0.64f), withAlpha(0xFF08090D, 0.74f)}
                        : new int[]{withAlpha(0xFF2A2F3C, 0.42f), withAlpha(0xFF14161D, 0.50f)},
                null, Shader.TileMode.CLAMP));
        // A broad diagonal sheen with a second soft patch near the bottom right, like the reference.
        sheen.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                new int[]{withAlpha(Color.WHITE, 0.20f), withAlpha(Color.WHITE, 0.02f),
                        withAlpha(Color.WHITE, 0.03f), withAlpha(Color.WHITE, 0.17f)},
                new float[]{0f, 0.40f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        // Inner glow: a wide, faint stroke clipped to the inside of the shape.
        glow.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                new int[]{withAlpha(Color.WHITE, 0.20f), withAlpha(Color.WHITE, 0.04f), withAlpha(Color.WHITE, 0.16f)},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        // The rim: bright at opposite corners, nearly clear between them.
        rim.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                new int[]{withAlpha(Color.WHITE, 0.95f), withAlpha(Color.WHITE, 0.14f),
                        withAlpha(Color.WHITE, 0.14f), withAlpha(Color.WHITE, 0.85f)},
                new float[]{0f, 0.32f, 0.68f, 1f}, Shader.TileMode.CLAMP));
    }

    @Override
    public void draw(Canvas canvas) {
        canvas.drawPath(path, body);
        canvas.drawPath(path, sheen);
        int save = canvas.save();
        canvas.clipPath(path);
        canvas.drawPath(path, glow);
        canvas.restoreToCount(save);
        if (pressed) {
            canvas.drawPath(path, press);
        }
        canvas.drawPath(path, rim);
    }

    @Override
    public boolean isStateful() {
        return true;
    }

    @Override
    protected boolean onStateChange(int[] state) {
        boolean p = false;
        for (int s : state) {
            if (s == android.R.attr.state_pressed) {
                p = true;
            }
        }
        if (p != pressed) {
            pressed = p;
            invalidateSelf();
            return true;
        }
        return false;
    }

    @Override
    public void setAlpha(int alpha) { }

    @Override
    public void setColorFilter(ColorFilter colorFilter) { }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
