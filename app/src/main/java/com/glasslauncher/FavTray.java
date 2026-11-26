package com.glasslauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * The favourites tray: a glass panel with a grid of shortcuts. Empty slots show a + that opens the app picker.
 * Hold a shortcut to get a Remove button above the tray; the chevron at the top of the tray closes it.
 */
final class FavTray extends FrameLayout {
    interface Listener {
        void onRun(String key, View from);

        void onPick(int slot);
    }

    private final float d;
    private final Listener listener;
    private final View scrim;
    private final LinearLayout panel;
    private final LinearLayout grid;
    private final TextView remove;
    private TextView down;
    private int bottomInset;
    private int removeSlot = -1;
    private boolean open;

    FavTray(Context c, Listener l) {
        super(c);
        listener = l;
        d = c.getResources().getDisplayMetrics().density;
        setVisibility(GONE);

        scrim = new View(c);
        scrim.setBackgroundColor(0x80000000);
        scrim.setOnClickListener(v -> close());
        addView(scrim, new LayoutParams(-1, -1));

        panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setClickable(true);                    // touches on the panel stay on the panel
        panel.setPadding(Math.round(8 * d), Math.round(2 * d), Math.round(8 * d), Math.round(12 * d));
        down = new TextView(c);
        down.setGravity(Gravity.CENTER);
        down.setContentDescription("Close favourites");
        down.setOnClickListener(v -> close());
        panel.addView(down, new LinearLayout.LayoutParams(-1, Math.round(40 * d)));
        grid = new LinearLayout(c);
        grid.setOrientation(LinearLayout.VERTICAL);
        panel.addView(grid, new LinearLayout.LayoutParams(-1, -2));
        addView(panel, new LayoutParams(-1, -2, Gravity.BOTTOM));

        remove = new TextView(c);
        remove.setText("Remove");
        remove.setTextColor(0xFFFFFFFF);
        remove.setTextSize(15);
        remove.setTypeface(null, android.graphics.Typeface.BOLD);
        remove.setGravity(Gravity.CENTER);
        remove.setPadding(Math.round(26 * d), Math.round(12 * d), Math.round(26 * d), Math.round(12 * d));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(30 * d);
        bg.setColor(0xE6C62828);
        bg.setStroke(Math.max(1, Math.round(d)), 0x66FFFFFF);
        remove.setBackground(bg);
        remove.setElevation(8 * d);
        remove.setVisibility(GONE);
        remove.setOnClickListener(v -> {
            if (removeSlot >= 0) {
                Favourites.set(getContext(), removeSlot, "");
                Favourites.compact(getContext());
            }
            hideRemove();
            rebuild(lastLook);
        });
        LayoutParams rp = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        addView(remove, rp);
    }

    private LPrefs.Look lastLook;

    void setInsets(int bottom) {
        bottomInset = bottom;
        ((LayoutParams) panel.getLayoutParams()).bottomMargin = bottom + Math.round(8 * d);
        ((LayoutParams) panel.getLayoutParams()).leftMargin = Math.round(12 * d);
        ((LayoutParams) panel.getLayoutParams()).rightMargin = Math.round(12 * d);
        panel.requestLayout();
    }

    boolean isOpen() {
        return open;
    }

    private void hideRemove() {
        removeSlot = -1;
        remove.setVisibility(GONE);
    }

    /** Draws the grid again from the saved shortcuts and the current settings. */
    void rebuild(LPrefs.Look look) {
        lastLook = look;
        Context c = getContext();
        android.content.SharedPreferences pr = LPrefs.get(c);
        int cols = LPrefs.clamp(pr.getInt(LPrefs.K_FAV_COLS, 4), 3, 5);
        int rows = LPrefs.clamp(pr.getInt(LPrefs.K_FAV_ROWS, 3), 1, 4);
        boolean labels = pr.getBoolean(LPrefs.K_FAV_LABELS, true);
        panel.setBackground(Skin.panel(c, d, 30 * d));
        down.setText("˅");
        down.setTextSize(30);
        down.setTextColor(0xCCFFFFFF);
        down.setTypeface(null, android.graphics.Typeface.BOLD);
        grid.removeAllViews();
        // shortcuts sit packed from the first slot; the tray is only as tall as it needs to be: the rows in use,
        // plus one more row (with a + in its first slot) once the last row is full
        List<String> all = Favourites.compact(c);
        int n = all.size();
        int capacity = cols * rows;
        int shown = Math.min(rows, n / cols + 1);
        int cell = Math.round((c.getResources().getDisplayMetrics().widthPixels - 40 * d) / cols);
        int px = Math.min(Math.round(56 * d * look.iconPct / 100f), Math.round(cell * 0.7f));
        for (int r = 0; r < shown; r++) {
            LinearLayout row = new LinearLayout(c);
            for (int k = 0; k < cols; k++) {
                final int slot = r * cols + k;
                View v;
                if (slot < n) {
                    v = shortcutCell(c, slot, all.get(slot), px, labels, look);
                } else if (slot == n && n < capacity) {
                    v = plusCell(c, slot, px, labels);
                } else {
                    v = new View(c);
                    v.setMinimumHeight(Math.round(px + (labels ? 28 : 12) * d));
                }
                row.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            grid.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private View shortcutCell(Context c, int slot, String key, int px, boolean labels, LPrefs.Look look) {
        String name = Favourites.label(c, key);
        Bitmap icon = Favourites.icon(c, key, px, look);
        final IconView v = new IconView(c, labels, look.labelSp, look.bold, look.labelCol, name, icon, px);
        v.setMinHeight(Math.round((px + (labels ? 28 : 12) * d)));
        v.setOnClickListener(x -> {
            hideRemove();
            listener.onRun(key, v);
        });
        v.setOnLongClickListener(x -> {
            x.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            removeSlot = slot;
            remove.setVisibility(VISIBLE);
            LayoutParams rp = (LayoutParams) remove.getLayoutParams();
            rp.bottomMargin = bottomInset + Math.round(8 * d) + panel.getHeight() + Math.round(10 * d);
            remove.setLayoutParams(rp);
            remove.setAlpha(0f);
            remove.setTranslationY(8 * d);
            remove.animate().alpha(1f).translationY(0f).setDuration(140).start();
            return true;
        });
        return v;
    }

    private View plusCell(Context c, int slot, int px, boolean labels) {
        final View v = new View(c) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path ring = new Path();

            @Override
            protected void onDraw(Canvas cv) {
                float cx = getWidth() / 2f;
                float cy = getPaddingTop() + px / 2f;
                float r = px / 2f - 3 * d;
                p.setStyle(Paint.Style.FILL);
                p.setColor(isPressed() ? 0x40FFFFFF : 0x1AFFFFFF);
                cv.drawCircle(cx, cy, r, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1.5f, 1.6f * d));
                p.setColor(0x80FFFFFF);
                p.setPathEffect(new android.graphics.DashPathEffect(new float[]{6 * d, 5 * d}, 0));
                ring.reset();
                ring.addCircle(cx, cy, r, Path.Direction.CW);
                cv.drawPath(ring, p);
                p.setPathEffect(null);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(2.4f * d);
                p.setColor(0xDDFFFFFF);
                float a = r * 0.38f;
                cv.drawLine(cx - a, cy, cx + a, cy, p);
                cv.drawLine(cx, cy - a, cx, cy + a, p);
            }
        };
        v.setPadding(0, Math.round((labels ? 6 : 10) * d), 0, 0);
        v.setMinimumHeight(Math.round(px + (labels ? 28 : 12) * d));
        v.setContentDescription("Add a favourite");
        v.setClickable(true);
        v.setOnClickListener(x -> {
            hideRemove();
            listener.onPick(slot);
        });
        return v;
    }

    void open(LPrefs.Look look) {
        if (open) {
            return;
        }
        open = true;
        rebuild(look);
        hideRemove();
        setVisibility(VISIBLE);
        scrim.setAlpha(0f);
        scrim.animate().alpha(1f).setDuration(200).start();
        panel.setAlpha(1f);
        panel.post(() -> {
            panel.setTranslationY(panel.getHeight() + bottomInset + 20 * d);
            panel.animate().translationY(0f).setDuration(240)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
        });
        panel.setTranslationY(2000f);
    }

    void close() {
        if (!open) {
            return;
        }
        open = false;
        hideRemove();
        scrim.animate().alpha(0f).setDuration(180).start();
        panel.animate().translationY(panel.getHeight() + bottomInset + 20 * d).setDuration(200)
                .setInterpolator(new android.view.animation.AccelerateInterpolator(1.4f))
                .withEndAction(() -> {
                    if (!open) {
                        setVisibility(GONE);
                    }
                }).start();
    }

    /** Closes at once (used when the screen is left). */
    void closeNow() {
        open = false;
        hideRemove();
        panel.animate().cancel();
        scrim.animate().cancel();
        setVisibility(GONE);
    }

}
