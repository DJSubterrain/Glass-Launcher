package com.glasslauncher;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.util.List;

/** Draws a folder's icon: a glass tile with its first four apps shown small inside. */
final class FolderUi {
    private FolderUi() { }

    static Bitmap icon(Context c, List<String> apps, int px, int shape, String pack) {
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float r = px * (shape == 1 ? 0.5f : shape == 4 ? 0.08f : 0.3f);
        RectF box = new RectF(px * 0.03f, px * 0.03f, px * 0.97f, px * 0.97f);
        p.setColor(0x40FFFFFF);
        cv.drawRoundRect(box, r, r, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, px * 0.02f));
        p.setColor(0x80FFFFFF);
        cv.drawRoundRect(box, r, r, p);
        int mini = Math.round(px * 0.34f);
        float gap = px * 0.06f;
        float start = (px - 2 * mini - gap) / 2f;
        for (int i = 0; i < Math.min(4, apps.size()); i++) {
            String[] pc = split(apps.get(i));
            if (pc == null) {
                continue;
            }
            Bitmap b = Icons.get(c, new ComponentName(pc[0], pc[1]), mini, shape, pack);
            float x = start + (i % 2) * (mini + gap);
            float y = start + (i / 2) * (mini + gap);
            cv.drawBitmap(b, x, y, null);
        }
        return bmp;
    }

    static String[] split(String key) {
        int i = key.indexOf('/');
        return i <= 0 ? null : new String[]{key.substring(0, i), key.substring(i + 1)};
    }
}
