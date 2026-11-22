package com.glasslauncher;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** A tinted, see-through glass panel with a soft sheen and a bright edge. */
final class GlassDrawable extends Drawable {
    private final int tint;
    private final int alphaPct;
    private final float radius;
    private final boolean topOnly;
    private final float stroke;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    GlassDrawable(int tint, int alphaPct, float radiusPx, boolean topOnly, float density) {
        this.tint = tint;
        this.alphaPct = alphaPct;
        this.radius = radiusPx;
        this.topOnly = topOnly;
        this.stroke = Math.max(1f, 1.2f * density);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(stroke);
    }

    private static int withAlpha(int colour, float f) {
        int a = Math.round(Math.max(0f, Math.min(1f, f)) * 255f);
        return (colour & 0x00FFFFFF) | (a << 24);
    }

    @Override
    protected void onBoundsChange(android.graphics.Rect b) {
        float h = stroke / 2f;
        RectF r = new RectF(b.left + h, b.top + h, b.right - h, b.bottom - h);
        path.reset();
        float rad = Math.min(radius, Math.min(r.width(), r.height()) / 2f);
        if (topOnly) {
            path.addRoundRect(r, new float[]{rad, rad, rad, rad, 0, 0, 0, 0}, Path.Direction.CW);
        } else {
            path.addRoundRect(r, rad, rad, Path.Direction.CW);
        }
        fill.setColor(withAlpha(tint, alphaPct / 100f));
        sheen.setShader(new LinearGradient(b.left, b.top, b.left + b.width() * 0.35f, b.top + b.height() * 0.7f,
                withAlpha(Color.WHITE, 0.22f), withAlpha(Color.WHITE, 0f), Shader.TileMode.CLAMP));
        edge.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                withAlpha(Color.WHITE, 0.55f), withAlpha(Color.WHITE, 0.08f), Shader.TileMode.CLAMP));
    }

    @Override
    public void draw(Canvas canvas) {
        canvas.drawPath(path, fill);
        canvas.drawPath(path, sheen);
        canvas.drawPath(path, edge);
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
