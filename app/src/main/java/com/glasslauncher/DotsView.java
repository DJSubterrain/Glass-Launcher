package com.glasslauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** The row of page dots under the home screen. */
final class DotsView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;
    private int count = 1;
    private float position;

    DotsView(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
    }

    void set(int count, float position) {
        if (count != this.count || position != this.position) {
            this.count = count;
            this.position = position;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (count <= 1) {
            return;
        }
        float gap = 16 * d;
        float total = (count - 1) * gap;
        float x0 = (getWidth() - total) / 2f;
        float cy = getHeight() / 2f;
        for (int i = 0; i < count; i++) {
            float near = Math.max(0f, 1f - Math.abs(i - position));
            p.setColor(0xFFFFFFFF);
            p.setAlpha(Math.round(90 + 165 * near));
            canvas.drawCircle(x0 + i * gap, cy, (3f + 1.5f * near) * d, p);
        }
    }
}
