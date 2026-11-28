package com.glasslauncher;

import android.app.Dialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A glass panel listing the apps that can set the wallpaper, in the launcher's own style (Android's own chooser is a
 * dark system sheet that cannot be restyled).
 */
final class WallpaperPicker {
    private WallpaperPicker() { }

    /** The apps that are normally the phone's own wallpaper chooser, best first. */
    private static final String[] STOCK = {
            "com.google.android.apps.wallpaper", "com.android.wallpaper", "com.android.wallpaperpicker",
            "com.android.launcher3", "com.sec.android.app.wallpaperchooser", "com.samsung.android.app.dressroom",
            "com.oneplus.wallpaper", "com.miui.miwallpaper", "com.oppo.wallpaper"
    };

    private static final class Cell {
        CharSequence label;
        android.graphics.drawable.Drawable icon;
        Intent intent;
    }

    static void show(final Context c) {
        show(c, false);
    }

    private static void show(final Context c, final boolean withPacks) {
        final PackageManager pm = c.getPackageManager();
        final List<ResolveInfo> found = new ArrayList<>(pm.queryIntentActivities(new Intent(Intent.ACTION_SET_WALLPAPER), 0));
        if (found.isEmpty()) {
            c.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper"));
            return;
        }
        Collections.sort(found, (a, b) -> String.valueOf(a.loadLabel(pm)).compareToIgnoreCase(String.valueOf(b.loadLabel(pm))));
        final float d = c.getResources().getDisplayMetrics().density;

        // the two choices every launcher offers first: the phone's own wallpaper chooser, and live wallpapers
        ResolveInfo stock = null;
        outer:
        for (String pkg : STOCK) {
            for (ResolveInfo ri : found) {
                if (pkg.equals(ri.activityInfo.packageName)) {
                    stock = ri;
                    break outer;
                }
            }
        }
        if (stock == null) {
            for (ResolveInfo ri : found) {
                if ((ri.activityInfo.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0) {
                    stock = ri;
                    break;
                }
            }
        }
        final List<Cell> top = new ArrayList<>();
        Cell photoCell = new Cell();                // the launcher's own chooser for a photo, with previews and parallax
        photoCell.label = "Photo";
        photoCell.icon = c.getDrawable(android.R.drawable.ic_menu_gallery);
        if (photoCell.icon != null) {
            photoCell.icon = photoCell.icon.mutate();
            photoCell.icon.setTint(0xFFFFFFFF);
        }
        photoCell.intent = new Intent(c, WallpaperPhotoActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        top.add(photoCell);
        if (stock != null) {
            top.add(cellFor(pm, stock));
        }
        Intent live = new Intent(android.app.WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER);
        List<ResolveInfo> liveHandlers = pm.queryIntentActivities(live, 0);
        if (!liveHandlers.isEmpty()) {
            Cell lc = new Cell();
            lc.label = "Live wallpapers";
            try {
                lc.icon = liveHandlers.get(0).loadIcon(pm);
            } catch (RuntimeException ignored) {
                // the name alone will do
            }
            lc.intent = new Intent(live).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            top.add(lc);
        }

        // then the other apps that offer wallpapers. Icon pack apps are left out: they tend to list themselves here without
        // having any wallpapers to give (a button below shows them as well)
        final java.util.Set<String> packs = new java.util.HashSet<>(IconPack.list(c).keySet());
        final List<Cell> others = new ArrayList<>();
        // the live wallpaper chooser is already pinned above, so apps that only offer that (or that are named the same as
        // something already listed) are not shown a second time
        final java.util.Set<String> livePkgs = new java.util.HashSet<>();
        for (ResolveInfo lr : liveHandlers) {
            livePkgs.add(lr.activityInfo.packageName);
        }
        final java.util.Set<String> seen = new java.util.HashSet<>();
        for (Cell t : top) {
            seen.add(String.valueOf(t.label).trim().toLowerCase());
        }
        int hiddenPacks = 0;
        for (ResolveInfo ri : found) {
            String pkg = ri.activityInfo.packageName;
            if (ri == stock || pkg.equals(c.getPackageName()) || (stock != null && pkg.equals(stock.activityInfo.packageName))) {
                continue;
            }
            if (packs.contains(pkg) && !withPacks) {
                hiddenPacks++;
                continue;
            }
            Cell oc = cellFor(pm, ri);
            String key = String.valueOf(oc.label).trim().toLowerCase();
            if (livePkgs.contains(pkg) || key.contains("live wallpaper") || !seen.add(key)) {
                continue;
            }
            others.add(oc);
        }

        final Dialog dlg = new Dialog(c, android.R.style.Theme_Material_NoActionBar);
        Window win = dlg.getWindow();
        win.setBackgroundDrawable(new ColorDrawable(0x99000000));
        win.setStatusBarColor(0);
        win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);

        FrameLayout root = new FrameLayout(c);
        root.setOnClickListener(v -> dlg.dismiss());
        LinearLayout panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Skin.trayPanel(c, d, 28 * d));
        int pad = Math.round(14 * d);
        panel.setPadding(pad, pad, pad, pad);
        panel.setClickable(true);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        plp.setMargins(Math.round(12 * d), Math.round(16 * d), Math.round(12 * d), Math.round(16 * d));
        root.addView(panel, plp);

        TextView head = new TextView(c);
        head.setText("Change the wallpaper with");
        head.setTextColor(0xFFFFFFFF);
        head.setTextSize(20);
        head.setTypeface(null, android.graphics.Typeface.BOLD);
        head.setPadding(Math.round(6 * d), 0, 0, Math.round(12 * d));
        panel.addView(head);

        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout grid = new LinearLayout(c);
        grid.setOrientation(LinearLayout.VERTICAL);
        sv.addView(grid);
        int maxH = Math.round(c.getResources().getDisplayMetrics().heightPixels * 0.55f);
        panel.addView(sv, new LinearLayout.LayoutParams(-1, -2));
        sv.setMinimumHeight(0);

        addCells(c, d, dlg, grid, top);
        addParallax(c, d, grid);
        if (!others.isEmpty()) {
            if (!top.isEmpty()) {
                TextView more = new TextView(c);
                more.setText("More wallpaper apps");
                more.setTextColor(0xFFB8C0D0);
                more.setTextSize(13);
                more.setPadding(Math.round(6 * d), Math.round(14 * d), 0, Math.round(4 * d));
                grid.addView(more);
            }
            addCells(c, d, dlg, grid, others);
        }
        if (hiddenPacks > 0) {
            TextView showPacks = new TextView(c);
            showPacks.setText("Also show icon pack apps (" + hiddenPacks + ")");
            showPacks.setTextColor(0xFFB8C0D0);
            showPacks.setTextSize(13);
            showPacks.setPadding(Math.round(6 * d), Math.round(14 * d), 0, Math.round(6 * d));
            showPacks.setOnClickListener(v -> {
                dlg.dismiss();
                show(c, true);
            });
            grid.addView(showPacks);
        }
        dlg.setContentView(root);
        dlg.show();
        // cap the list's height so a long list scrolls instead of filling the screen
        final int cap = maxH;
        sv.post(() -> {
            if (sv.getHeight() > cap) {
                ViewGroup.LayoutParams lp = sv.getLayoutParams();
                lp.height = cap;
                sv.setLayoutParams(lp);
            }
        });
    }

    /** The parallax settings, here as well as in Settings, so they can be tried against the wallpaper that is being chosen. */
    private static void addParallax(final Context c, float d, LinearLayout grid) {
        final android.content.SharedPreferences pr = LPrefs.get(c);
        TextView head = new TextView(c);
        head.setText("Parallax");
        head.setTextColor(0xFFB8C0D0);
        head.setTextSize(13);
        head.setPadding(Math.round(6 * d), Math.round(14 * d), 0, Math.round(2 * d));
        grid.addView(head);
        final android.widget.SeekBar[] bars = new android.widget.SeekBar[2];
        bars[0] = parSlider(c, d, grid, "Sideways tilt", LPrefs.K_TILT, 0, 100, pr.getInt(LPrefs.K_TILT, 0), bars, 0);
        bars[1] = parSlider(c, d, grid, "Up and down tilt", LPrefs.K_TILT_V, 0, 100, LPrefs.tiltV(pr), bars, 1);
        parSlider(c, d, grid, "Swipe", LPrefs.K_PARALLAX, 0, 100, pr.getInt(LPrefs.K_PARALLAX, 0), bars, -1);
        parSlider(c, d, grid, "Zoom", LPrefs.K_PAR_ZOOM, 100, 200, pr.getInt(LPrefs.K_PAR_ZOOM, 115), bars, -1);
    }

    private static android.widget.SeekBar parSlider(final Context c, float d, LinearLayout grid, final String name, final String key,
                                                    final int min, int max, int value, final android.widget.SeekBar[] bars, final int which) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Math.round(6 * d), 0, Math.round(6 * d), 0);
        final TextView label = new TextView(c);
        label.setTextColor(0xFFFFFFFF);
        label.setTextSize(13);
        label.setText(name + " " + value + "%");
        row.addView(label, new LinearLayout.LayoutParams(Math.round(132 * d), -2));
        final android.widget.SeekBar bar = new android.widget.SeekBar(c);
        bar.setMax(max - min);
        bar.setProgress(value - min);
        bar.setProgressTintList(ColorStateList.valueOf(0xFFFFFFFF));
        bar.setThumbTintList(ColorStateList.valueOf(0xFFFFFFFF));
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar b, int progress, boolean fromUser) {
                label.setText(name + " " + (progress + min) + "%");
                if (!fromUser) {
                    return;
                }
                android.content.SharedPreferences p = LPrefs.get(c);
                p.edit().putInt(key, progress + min).apply();
                if (which == 0 && !p.contains(LPrefs.K_TILT_V) && bars[1] != null) {
                    bars[1].setProgress(progress);      // the up and down amount follows until it is set on its own
                }
                if (c instanceof HomeActivity) {
                    ((HomeActivity) c).reconfigureWall();
                }
            }

            @Override
            public void onStartTrackingTouch(android.widget.SeekBar b) { }

            @Override
            public void onStopTrackingTouch(android.widget.SeekBar b) { }
        });
        row.addView(bar, new LinearLayout.LayoutParams(0, -2, 1f));
        grid.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return bar;
    }

    private static Cell cellFor(PackageManager pm, ResolveInfo ri) {
        Cell cell = new Cell();
        cell.label = ri.loadLabel(pm);
        try {
            cell.icon = ri.loadIcon(pm);
        } catch (RuntimeException ignored) {
            // no icon: the name alone will do
        }
        cell.intent = new Intent(Intent.ACTION_SET_WALLPAPER)
                .setComponent(new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return cell;
    }

    /** Lays the cells out four to a row. */
    private static void addCells(final Context c, float d, final Dialog dlg, LinearLayout grid, List<Cell> cells) {
        final int cols = 4;
        LinearLayout row = null;
        for (int i = 0; i < cells.size(); i++) {
            if (i % cols == 0) {
                row = new LinearLayout(c);
                grid.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
            final Cell cl = cells.get(i);
            LinearLayout cell = new LinearLayout(c);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(Math.round(4 * d), Math.round(10 * d), Math.round(4 * d), Math.round(10 * d));
            GradientDrawable mask = new GradientDrawable();
            mask.setColor(0xFFFFFFFF);
            mask.setCornerRadius(18 * d);
            cell.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), null, mask));
            ImageView icon = new ImageView(c);
            if (cl.icon != null) {
                icon.setImageDrawable(cl.icon);
            }
            cell.addView(icon, new LinearLayout.LayoutParams(Math.round(52 * d), Math.round(52 * d)));
            TextView label = new TextView(c);
            label.setText(cl.label);
            label.setTextColor(0xFFFFFFFF);
            label.setTextSize(12);
            label.setGravity(Gravity.CENTER);
            label.setMaxLines(2);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            label.setPadding(0, Math.round(6 * d), 0, 0);
            cell.addView(label, new LinearLayout.LayoutParams(-1, -2));
            cell.setOnClickListener(v -> {
                dlg.dismiss();
                try {
                    c.startActivity(cl.intent);
                } catch (RuntimeException e) {
                    try {
                        c.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper")
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    } catch (RuntimeException ignored) {
                        // nothing can set a wallpaper here
                    }
                }
            });
            row.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        // a last row that is not full still keeps its columns even
        if (row != null) {
            for (int k = row.getChildCount(); k < cols; k++) {
                row.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1f));
            }
        }
    }
}
