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

        /** The tray opened or started to close; the handle that opens it hides while it is up. */
        void onOpenChanged(boolean open);
    }

    private final float d;
    private final Listener listener;
    private final View scrim;
    private final FrameLayout holder;        // the panel plus the close tab that straddles its top edge
    private final LinearLayout panel;
    private final LinearLayout grid;
    private final TextView remove;
    private final View down;
    private int bottomInset;
    private int removeSlot = -1;
    private boolean open;

    FavTray(Context c, Listener l) {
        super(c);
        listener = l;
        d = c.getResources().getDisplayMetrics().density;
        setVisibility(GONE);

        scrim = new View(c);
        scrim.setBackgroundColor(0);               // a tap anywhere else closes the tray; nothing is dimmed
        scrim.setOnClickListener(v -> close());
        addView(scrim, new LayoutParams(-1, -1));

        holder = new FrameLayout(c);
        holder.setClipChildren(false);
        panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setClickable(true);                    // touches on the panel stay on the panel
        panel.setPadding(Math.round(10 * d), Math.round(20 * d), Math.round(10 * d), Math.round(8 * d));
        grid = new LinearLayout(c);
        grid.setOrientation(LinearLayout.VERTICAL);
        panel.addView(grid, new LinearLayout.LayoutParams(-2, -2));
        // the panel starts half a tab below the top of the holder, so the tab sits half on its edge
        FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        pp.topMargin = Math.round(18 * d);
        holder.addView(panel, pp);
        down = new CloseTab(c);
        down.setContentDescription("Close favourites");
        down.setOnClickListener(v -> close());
        holder.addView(down, new FrameLayout.LayoutParams(Math.round(52 * d), Math.round(36 * d),
                Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        addView(holder, new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));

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

    /** The tray sits just above this height: the top of the dock (or the bottom of the screen when there is no dock). */
    void setInsets(int dockTop) {
        bottomInset = dockTop;
        LayoutParams lp = (LayoutParams) holder.getLayoutParams();
        lp.bottomMargin = dockTop + Math.round(10 * d);
        holder.setLayoutParams(lp);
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
        int rows = LPrefs.clamp(pr.getInt(LPrefs.K_FAV_ROWS, 3), 1, 8);
        int minRows = Math.min(rows, LPrefs.clamp(pr.getInt(LPrefs.K_FAV_MINROWS, 1), 1, 8));
        int sizePct = LPrefs.clamp(pr.getInt(LPrefs.K_FAV_SIZE, 100), 50, 150);
        boolean labels = pr.getBoolean(LPrefs.K_FAV_LABELS, true);
        panel.setBackground(Skin.trayPanel(c, d, 26 * d));
        grid.removeAllViews();
        // shortcuts sit packed from the first slot; the tray is only as tall as it needs to be: the rows in use,
        // plus one more row (with a + in its first slot) once the last row is full, and never fewer than the
        // "starting rows" setting
        List<String> all = Favourites.compact(c);
        int n = all.size();
        int capacity = cols * rows;
        int shown = Math.max(minRows, Math.min(rows, n / cols + 1));
        int px = Math.round(48 * d * sizePct / 100f);
        int cellW = Math.min(px + Math.round(34 * d), Math.round((c.getResources().getDisplayMetrics().widthPixels - 44 * d) / cols));
        px = Math.min(px, Math.round(cellW * 0.86f));
        int cellH = px + Math.round((labels ? 30 : 14) * d);
        grid.setLayoutParams(new LinearLayout.LayoutParams(cols * cellW, -2));
        for (int r = 0; r < shown; r++) {
            LinearLayout row = new LinearLayout(c);
            for (int k = 0; k < cols; k++) {
                final int slot = r * cols + k;
                View v;
                if (slot < n) {
                    v = shortcutCell(c, slot, all.get(slot), px, labels, look);
                } else if (slot < capacity) {
                    v = plusCell(c, n, px, labels, slot == n);
                } else {
                    v = new View(c);
                }
                row.addView(v, new LinearLayout.LayoutParams(cellW, cellH));
            }
            grid.addView(row, new LinearLayout.LayoutParams(-2, cellH));
        }
    }

    private View shortcutCell(Context c, int slot, String key, int px, boolean labels, LPrefs.Look look) {
        String name = Favourites.label(c, key);
        Bitmap icon = Favourites.icon(c, key, px, look);
        final IconView v = new IconView(c, labels, FavStyle.labelSp(c, FavStyle.TRAY, look), FavStyle.bold(c, FavStyle.TRAY, look),
                FavStyle.labelColour(c, FavStyle.TRAY, look), name, icon, px);
        v.setOnClickListener(x -> {
            hideRemove();
            listener.onRun(key, v);
        });
        v.setOnLongClickListener(x -> {
            x.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            removeSlot = slot;
            remove.setVisibility(VISIBLE);
            LayoutParams rp = (LayoutParams) remove.getLayoutParams();
            rp.bottomMargin = bottomInset + Math.round(10 * d) + holder.getHeight() + Math.round(8 * d);
            remove.setLayoutParams(rp);
            remove.setAlpha(0f);
            remove.setTranslationY(8 * d);
            remove.animate().alpha(1f).translationY(0f).setDuration(140).start();
            return true;
        });
        return v;
    }

    /** An empty slot. The first one has a + in it; any further empty slots in the starting rows are just faint outlines. */
    private View plusCell(Context c, int slot, int px, boolean labels, boolean plus) {
        final View v = new View(c) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path ring = new Path();

            @Override
            protected void onDraw(Canvas cv) {
                float cx = getWidth() / 2f;
                float cy = getPaddingTop() + px / 2f;
                float r = px / 2f - 3 * d;
                p.setStyle(Paint.Style.FILL);
                p.setColor(isPressed() ? 0x40FFFFFF : (plus ? 0x1AFFFFFF : 0x0DFFFFFF));
                cv.drawCircle(cx, cy, r, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1.5f, 1.6f * d));
                p.setColor(plus ? 0x80FFFFFF : 0x40FFFFFF);
                p.setPathEffect(new android.graphics.DashPathEffect(new float[]{6 * d, 5 * d}, 0));
                ring.reset();
                ring.addCircle(cx, cy, r, Path.Direction.CW);
                cv.drawPath(ring, p);
                p.setPathEffect(null);
                if (!plus) {
                    return;
                }
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(2.4f * d);
                p.setColor(0xDDFFFFFF);
                float a = r * 0.38f;
                cv.drawLine(cx - a, cy, cx + a, cy, p);
                cv.drawLine(cx, cy - a, cx, cy + a, p);
            }
        };
        v.setPadding(0, Math.round((labels ? 4 : 6) * d), 0, 0);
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
        listener.onOpenChanged(true);
        rebuild(look);
        hideRemove();
        setVisibility(VISIBLE);
        // it fades in as it rises out of the dock
        holder.animate().cancel();
        holder.setAlpha(0f);
        holder.setTranslationY(26 * d);
        holder.animate().alpha(1f).translationY(0f).setDuration(240)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
    }

    void close() {
        if (!open) {
            return;
        }
        open = false;
        listener.onOpenChanged(false);
        hideRemove();
        holder.animate().alpha(0f).translationY(20 * d).setDuration(170)
                .setInterpolator(new android.view.animation.AccelerateInterpolator(1.2f))
                .withEndAction(() -> {
                    if (!open) {
                        setVisibility(GONE);
                    }
                }).start();
    }

    /** Closes at once (used when the screen is left). */
    void closeNow() {
        boolean was = open;
        open = false;
        if (was) {
            listener.onOpenChanged(false);
        }
        hideRemove();
        holder.animate().cancel();
        setVisibility(GONE);
    }


    /** The round tab on the top edge of the panel that closes it: the same size and look as the handle, pointing down. */
    private static final class CloseTab extends View {
        private final float d;
        private final Paint disc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint chev = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        CloseTab(Context c) {
            super(c);
            d = c.getResources().getDisplayMetrics().density;
            disc.setStyle(Paint.Style.FILL);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(Math.max(1f, d));
            edge.setColor(0x40FFFFFF);
            chev.setStyle(Paint.Style.STROKE);
            chev.setStrokeCap(Paint.Cap.ROUND);
            chev.setStrokeJoin(Paint.Join.ROUND);
            chev.setStrokeWidth(2.4f * d);
            chev.setColor(0xDDFFFFFF);
            setClickable(true);
        }

        @Override
        protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float r = Math.min(getWidth(), getHeight()) / 2f - 2 * d;
            disc.setColor(isPressed() ? 0x66FFFFFF : 0x30FFFFFF);
            c.drawCircle(cx, cy, r, disc);
            c.drawCircle(cx, cy, r, edge);
            float w = r * 0.42f;
            float h = r * 0.24f;
            path.reset();
            path.moveTo(cx - w, cy - h);
            path.lineTo(cx, cy + h);
            path.lineTo(cx + w, cy - h);
            c.drawPath(path, chev);
        }
    }
}
