package com.glasslauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** Shows a frame with handles on its edges over a widget; dragging a handle resizes it in whole cells. */
final class ResizeOverlay extends View {
    interface Host {
        boolean fits(int x, int y, int sx, int sy);

        void done(int x, int y, int sx, int sy);

        void preview(int x, int y, int sx, int sy);
    }

    private final CellLayout layout;
    private final Host host;
    private final float d;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int x;
    private int y;
    private int sx;
    private int sy;
    private int handle = -1;   // 0 left, 1 top, 2 right, 3 bottom

    ResizeOverlay(Context c, CellLayout layout, Item it, Host host) {
        super(c);
        this.layout = layout;
        this.host = host;
        d = c.getResources().getDisplayMetrics().density;
        x = it.x;
        y = it.y;
        sx = it.spanX;
        sy = it.spanY;
        setClickable(true);
    }

    private float originX() {
        int[] a = new int[2];
        int[] b = new int[2];
        layout.getLocationOnScreen(a);
        getLocationOnScreen(b);
        return a[0] - b[0];
    }

    private float originY() {
        int[] a = new int[2];
        int[] b = new int[2];
        layout.getLocationOnScreen(a);
        getLocationOnScreen(b);
        return a[1] - b[1];
    }

    private RectF rect() {
        float cw = layout.cellW();
        float ch = layout.cellH();
        float ox = originX();
        float oy = originY();
        return new RectF(ox + x * cw + 3 * d, oy + y * ch + 3 * d, ox + (x + sx) * cw - 3 * d, oy + (y + sy) * ch - 3 * d);
    }

    /** The four grab points, set a little inside the frame so they can be reached at the very edge of the screen. */
    private float[][] handles(RectF r) {
        float in = 18 * d;
        return new float[][]{{r.left + in, r.centerY()}, {r.centerX(), r.top + in},
                {r.right - in, r.centerY()}, {r.centerX(), r.bottom - in}};
    }

    /** Keeps Android's back gesture from taking a drag that starts on a handle beside the screen edge. */
    private void excludeFromGestures() {
        if (android.os.Build.VERSION.SDK_INT < 29) {
            return;
        }
        RectF r = rect();
        float[][] pts = handles(r);
        java.util.List<android.graphics.Rect> list = new java.util.ArrayList<>();
        int half = Math.round(48 * d);
        for (int i = 0; i < 4; i += 2) {         // the left and right handles are the ones by the side edges
            int cx = Math.round(pts[i][0]);
            int cy = Math.round(pts[i][1]);
            list.add(new android.graphics.Rect(cx - half, cy - 2 * half, cx + half, cy + 2 * half));
        }
        setSystemGestureExclusionRects(list);
    }

    @Override
    protected void onDraw(Canvas cv) {
        excludeFromGestures();
        RectF r = rect();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x22FFFFFF);
        cv.drawRoundRect(r, 14 * d, 14 * d, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2 * d);
        paint.setColor(0xFFFFFFFF);
        cv.drawRoundRect(r, 14 * d, 14 * d, paint);
        float[][] pts = handles(r);
        for (float[] p : pts) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFFFFFF);
            cv.drawCircle(p[0], p[1], 10 * d, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.5f * d);
            paint.setColor(0xAA000000);
            cv.drawCircle(p[0], p[1], 10 * d, paint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float px = e.getX();
        float py = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                RectF r = rect();
                float reach = 30 * d;
                float[][] pts = handles(r);
                handle = -1;
                float best = reach;
                for (int i = 0; i < 4; i++) {
                    float dist = (float) Math.hypot(px - pts[i][0], py - pts[i][1]);
                    if (dist < best) {
                        best = dist;
                        handle = i;
                    }
                }
                if (handle < 0 && !r.contains(px, py)) {
                    host.done(x, y, sx, sy);
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE:
                if (handle >= 0) {
                    drag(px, py);
                }
                return true;
            default:
                handle = -1;
                return true;
        }
    }

    private void drag(float px, float py) {
        int cellX = Math.round((px - originX()) / layout.cellW());
        int cellY = Math.round((py - originY()) / layout.cellH());
        int nx = x;
        int ny = y;
        int nsx = sx;
        int nsy = sy;
        switch (handle) {
            case 0:
                cellX = Math.max(0, Math.min(x + sx - 1, cellX));
                nx = cellX;
                nsx = x + sx - cellX;
                break;
            case 2:
                cellX = Math.max(x + 1, Math.min(layout.cols, cellX));
                nsx = cellX - x;
                break;
            case 1:
                cellY = Math.max(0, Math.min(y + sy - 1, cellY));
                ny = cellY;
                nsy = y + sy - cellY;
                break;
            default:
                cellY = Math.max(y + 1, Math.min(layout.rows, cellY));
                nsy = cellY - y;
                break;
        }
        if ((nx != x || ny != y || nsx != sx || nsy != sy) && host.fits(nx, ny, nsx, nsy)) {
            x = nx;
            y = ny;
            sx = nsx;
            sy = nsy;
            host.preview(x, y, sx, sy);
            invalidate();
        }
    }

    /** The frame as it stands now, for when the user finishes with the back key. */
    int[] current() {
        return new int[]{x, y, sx, sy};
    }
}
