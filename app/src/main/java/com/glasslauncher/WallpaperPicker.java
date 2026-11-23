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

    static void show(final Context c) {
        final PackageManager pm = c.getPackageManager();
        final List<ResolveInfo> found = new ArrayList<>(pm.queryIntentActivities(new Intent(Intent.ACTION_SET_WALLPAPER), 0));
        if (found.isEmpty()) {
            c.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper"));
            return;
        }
        Collections.sort(found, (a, b) -> String.valueOf(a.loadLabel(pm)).compareToIgnoreCase(String.valueOf(b.loadLabel(pm))));
        final float d = c.getResources().getDisplayMetrics().density;

        final Dialog dlg = new Dialog(c, android.R.style.Theme_Material_NoActionBar);
        Window win = dlg.getWindow();
        win.setBackgroundDrawable(new ColorDrawable(0x66000000));
        win.setStatusBarColor(0);
        win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);

        FrameLayout root = new FrameLayout(c);
        root.setOnClickListener(v -> dlg.dismiss());
        LinearLayout panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Skin.panel(c, d, 28 * d));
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

        final int cols = 4;
        LinearLayout row = null;
        for (int i = 0; i < found.size(); i++) {
            if (i % cols == 0) {
                row = new LinearLayout(c);
                grid.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
            final ResolveInfo ri = found.get(i);
            LinearLayout cell = new LinearLayout(c);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(Math.round(4 * d), Math.round(10 * d), Math.round(4 * d), Math.round(10 * d));
            GradientDrawable mask = new GradientDrawable();
            mask.setColor(0xFFFFFFFF);
            mask.setCornerRadius(18 * d);
            cell.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), null, mask));
            ImageView icon = new ImageView(c);
            try {
                icon.setImageDrawable(ri.loadIcon(pm));
            } catch (RuntimeException ignored) {
                // no icon: the name alone will do
            }
            cell.addView(icon, new LinearLayout.LayoutParams(Math.round(52 * d), Math.round(52 * d)));
            TextView label = new TextView(c);
            label.setText(ri.loadLabel(pm));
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
                    c.startActivity(new Intent(Intent.ACTION_SET_WALLPAPER)
                            .setComponent(new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (RuntimeException e) {
                    c.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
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
}
