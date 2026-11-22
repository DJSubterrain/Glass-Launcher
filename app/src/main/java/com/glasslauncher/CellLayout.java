package com.glasslauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.ViewGroup;

/** A grid of cells that icons and widgets sit in. */
final class CellLayout extends ViewGroup {
    static final class LP extends ViewGroup.LayoutParams {
        int x;
        int y;
        int spanX = 1;
        int spanY = 1;

        LP(int x, int y, int sx, int sy) {
            super(WRAP_CONTENT, WRAP_CONTENT);
            this.x = x;
            this.y = y;
            this.spanX = sx;
            this.spanY = sy;
        }
    }

    final int cols;
    final int rows;
    private final Paint hi = new Paint(Paint.ANTI_ALIAS_FLAG);
    private RectF highlight;
    private int dividerRow = -1;

    CellLayout(Context c, int cols, int rows) {
        super(c);
        this.cols = cols;
        this.rows = rows;
        setWillNotDraw(false);
        hi.setColor(0x44FFFFFF);
    }

    float cellW() {
        return getWidth() / (float) cols;
    }

    float cellH() {
        return getHeight() / (float) rows;
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        int h = MeasureSpec.getSize(hSpec);
        setMeasuredDimension(w, h);
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            LP lp = (LP) v.getLayoutParams();
            int cw = Math.round(w / (float) cols * lp.spanX);
            int ch = Math.round(h / (float) rows * lp.spanY);
            v.measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY));
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        float cw = (r - l) / (float) cols;
        float ch = (b - t) / (float) rows;
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            LP lp = (LP) v.getLayoutParams();
            int left = Math.round(lp.x * cw);
            int top = Math.round(lp.y * ch);
            v.layout(left, top, left + v.getMeasuredWidth(), top + v.getMeasuredHeight());
        }
    }

    @Override
    protected boolean checkLayoutParams(ViewGroup.LayoutParams p) {
        return p instanceof LP;
    }

    @Override
    protected ViewGroup.LayoutParams generateDefaultLayoutParams() {
        return new LP(0, 0, 1, 1);
    }

    @Override
    protected ViewGroup.LayoutParams generateLayoutParams(ViewGroup.LayoutParams p) {
        return new LP(0, 0, 1, 1);
    }

    void setHighlight(int x, int y, int sx, int sy) {
        float cw = cellW();
        float ch = cellH();
        highlight = new RectF(x * cw + 4, y * ch + 4, (x + sx) * cw - 4, (y + sy) * ch - 4);
        invalidate();
    }

    /** Draws a thin line under the given row (-1 for none). */
    void setDividerAfterRow(int row) {
        dividerRow = row;
        invalidate();
    }

    void clearHighlight() {
        if (highlight != null) {
            highlight = null;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (dividerRow >= 0) {
            hi.setColor(0x55FFFFFF);
            float y = (dividerRow + 1) * cellH();
            canvas.drawRect(getWidth() * 0.08f, y - 1, getWidth() * 0.92f, y, hi);
            hi.setColor(0x44FFFFFF);
        }
        if (highlight != null) {
            canvas.drawRoundRect(highlight, 24, 24, hi);
        }
    }
}
