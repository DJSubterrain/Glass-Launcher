package com.glasslauncher;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.List;

/** Draws a folder's icon: a glass tile with its first four apps shown small inside. */
final class FolderUi {
    private FolderUi() { }

    static Bitmap icon(Context c, List<String> apps, int px, int shape, String pack) {
        final boolean dark = Skin.dark(c);
        final boolean ios = Skin.ios(c) || Skin.CLEAR_PACK.equals(pack);
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float r = px * (shape == 1 ? 0.5f : shape == 4 ? 0.1f : 0.29f);
        float in = px * 0.045f;
        RectF box = new RectF(in, in, px - in, px - in);
        if (ios) {
            // the same frosted tile as the glass icons
            android.graphics.Path tile = new android.graphics.Path();
            tile.addRoundRect(box, r, r, android.graphics.Path.Direction.CW);
            p.setColor(0xFF8A94A8);
            p.setShadowLayer(px * 0.05f, 0, px * 0.02f, 0x40000000);
            cv.drawPath(tile, p);
            p.clearShadowLayer();
            p.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
            cv.drawPath(tile, p);
            p.setXfermode(null);
            cv.save();
            cv.clipPath(tile);
            if (dark) {
                p.setColor(0x70101620);
                cv.drawRect(0, 0, px, px, p);
            }
            boolean clear = Skin.CLEAR_PACK.equals(pack);
            if (clear) {
                Icons.frostClear(cv, px, tile);
            } else {
                Icons.frost(cv, px, tile);
            }
            cv.restore();
            if (clear) {
                Icons.drawRimsClear(cv, tile, px);
            } else {
                Icons.drawRims(cv, tile, px);
            }
            drawContents(c, cv, apps, px, shape, pack);
            return bmp;
        }
        // soft shadow under the tile
        p.setColor(dark ? 0xFF0B0D12 : 0xFF8A94A8);
        p.setShadowLayer(px * 0.05f, 0, px * 0.02f, 0x55000000);
        cv.drawRoundRect(box, r, r, p);
        p.clearShadowLayer();
        // frosted body: nearly clear glass, a little lighter at the top
        p.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
        cv.drawRoundRect(box, r, r, p);
        p.setXfermode(null);
        p.setShader(new LinearGradient(0, box.top, 0, box.bottom,
                dark ? new int[]{0xA0262A36, 0xB00C0E14} : new int[]{0x80FFFFFF, 0x4DFFFFFF}, null, Shader.TileMode.CLAMP));
        cv.drawRoundRect(box, r, r, p);
        p.setShader(new LinearGradient(box.left, box.top, box.right, box.bottom,
                new int[]{0x40FFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x2EFFFFFF}, new float[]{0f, 0.4f, 0.65f, 1f}, Shader.TileMode.CLAMP));
        cv.drawRoundRect(box, r, r, p);
        // bright rim at opposite corners
        p.setShader(new LinearGradient(box.left, box.top, box.right, box.bottom,
                new int[]{0xE6FFFFFF, 0x22FFFFFF, 0x22FFFFFF, 0xC0FFFFFF}, new float[]{0f, 0.35f, 0.65f, 1f}, Shader.TileMode.CLAMP));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1.5f, px * 0.022f));
        cv.drawRoundRect(box, r, r, p);
        p.setShader(null);

        drawContents(c, cv, apps, px, shape, pack);
        return bmp;
    }

    /** What is shown on the folder tile, according to the folder style chosen in the settings. */
    private static void drawContents(Context c, Canvas cv, List<String> apps, int px, int shape, String pack) {
        int style = LPrefs.clamp(LPrefs.get(c).getInt(LPrefs.K_FOLDER_STYLE, 0), 0, 2);
        if (style == 1 && !apps.isEmpty()) {
            drawFan(c, cv, apps, px, shape, pack);
        } else if (style == 2 && !apps.isEmpty()) {
            drawLarge(c, cv, apps, px, shape, pack);
        } else {
            drawMinis(c, cv, apps, px, shape, pack);
        }
    }

    private static Bitmap iconOf(Context c, String key, int size, int shape, String pack) {
        String[] pc = split(key);
        return pc == null ? null : Icons.get(c, new ComponentName(pc[0], pc[1]), size, shape, pack);
    }

    /** Up to three icons overlapped like a hand of cards, the first one on top. */
    private static void drawFan(Context c, Canvas cv, List<String> apps, int px, int shape, String pack) {
        int n = Math.min(3, apps.size());
        int size = Math.round(px * 0.52f);
        float pivotX = px / 2f;
        float pivotY = px * 0.80f;
        float[][] angles = {{0f}, {0f, 15f}, {0f, -17f, 17f}};
        Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int i = n - 1; i >= 0; i--) {
            Bitmap b = iconOf(c, apps.get(i), size, shape, pack);
            if (b == null) {
                continue;
            }
            cv.save();
            cv.rotate(angles[n - 1][i], pivotX, pivotY);
            if (i > 0) {
                shade.setColor(0x44000000);
                cv.drawRoundRect(new RectF(pivotX - size / 2f, pivotY - size, pivotX + size / 2f, pivotY), size * 0.22f, size * 0.22f, shade);
            }
            cv.drawBitmap(b, pivotX - size / 2f, pivotY - size, null);
            cv.restore();
        }
    }

    /** The first app large, with the next three small in a row underneath. */
    private static void drawLarge(Context c, Canvas cv, List<String> apps, int px, int shape, String pack) {
        int big = Math.round(px * 0.46f);
        Bitmap first = iconOf(c, apps.get(0), big, shape, pack);
        if (first != null) {
            cv.drawBitmap(first, (px - big) / 2f, px * 0.15f, null);
        }
        int small = Math.round(px * 0.2f);
        float gap = px * 0.05f;
        int count = Math.min(3, apps.size() - 1);
        float start = (px - (count * small + (count - 1) * gap)) / 2f;
        for (int j = 0; j < count; j++) {
            Bitmap b = iconOf(c, apps.get(1 + j), small, shape, pack);
            if (b != null) {
                cv.drawBitmap(b, start + j * (small + gap), px * 0.67f, null);
            }
        }
    }

    /** Two by two icons; with more than four apps the last slot holds a small cluster of the next ones. */
    private static void drawMinis(Context c, Canvas cv, List<String> apps, int px, int shape, String pack) {
        int mini = Math.round(px * 0.36f);
        float gap = px * 0.07f;
        float start = (px - 2 * mini - gap) / 2f;
        int n = apps.size();
        for (int i = 0; i < Math.min(4, n); i++) {
            float x = start + (i % 2) * (mini + gap);
            float y = start + (i / 2) * (mini + gap);
            if (i == 3 && n > 4) {
                int tiny = Math.round(mini * 0.44f);
                float tg = mini * 0.1f;
                float ts = x + (mini - 2 * tiny - tg) / 2f;
                float ty = y + (mini - 2 * tiny - tg) / 2f;
                for (int j = 0; j < Math.min(4, n - 3); j++) {
                    String[] pc = split(apps.get(3 + j));
                    if (pc != null) {
                        Bitmap b = Icons.get(c, new ComponentName(pc[0], pc[1]), tiny, shape, pack);
                        cv.drawBitmap(b, ts + (j % 2) * (tiny + tg), ty + (j / 2) * (tiny + tg), null);
                    }
                }
                continue;
            }
            String[] pc = split(apps.get(i));
            if (pc == null) {
                continue;
            }
            Bitmap b = Icons.get(c, new ComponentName(pc[0], pc[1]), mini, shape, pack);
            cv.drawBitmap(b, x, y, null);
        }
    }

    static String[] split(String key) {
        int i = key.indexOf('/');
        return i <= 0 ? null : new String[]{key.substring(0, i), key.substring(i + 1)};
    }
}
