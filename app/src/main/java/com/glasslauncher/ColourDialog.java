package com.glasslauncher;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** A small colour chooser: hue, saturation and brightness sliders plus a hex box. */
final class ColourDialog {
    interface Listener {
        void picked(int colour);
    }

    private ColourDialog() { }

    static void show(Context c, String title, int initial, Listener listener) {
        final float[] hsv = new float[3];
        Color.colorToHSV(initial, hsv);
        final float density = c.getResources().getDisplayMetrics().density;

        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * density);
        box.setPadding(pad, pad / 2, pad, 0);

        final View swatch = new View(c);
        box.addView(swatch, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(48 * density)));
        final EditText hex = new EditText(c);
        hex.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        hex.setSingleLine(true);
        hex.setHint("#RRGGBB");
        box.addView(hex);

        final boolean[] busy = {false};
        final SeekBar[] bars = new SeekBar[3];
        final Runnable refresh = () -> {
            int col = Color.HSVToColor(hsv);
            GradientDrawable g = new GradientDrawable();
            g.setColor(col);
            g.setCornerRadius(10 * density);
            g.setStroke(Math.round(density), 0x55808080);
            swatch.setBackground(g);
            busy[0] = true;
            hex.setText(String.format("#%06X", col & 0xFFFFFF));
            busy[0] = false;
        };
        String[] names = {"Hue", "Saturation", "Brightness"};
        int[] max = {360, 100, 100};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView label = new TextView(c);
            label.setText(names[i]);
            label.setPadding(0, Math.round(8 * density), 0, 0);
            box.addView(label);
            SeekBar bar = new SeekBar(c);
            bar.setMax(max[i]);
            bar.setProgress(Math.round(i == 0 ? hsv[0] : hsv[i] * 100f));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                    if (fromUser) {
                        hsv[idx] = idx == 0 ? p : p / 100f;
                        refresh.run();
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar sb) { }

                @Override
                public void onStopTrackingTouch(SeekBar sb) { }
            });
            bars[i] = bar;
            box.addView(bar);
        }
        hex.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int d) { }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int d) { }

            @Override
            public void afterTextChanged(Editable e) {
                if (busy[0]) {
                    return;
                }
                try {
                    int col = Color.parseColor(e.toString().trim());
                    Color.colorToHSV(col, hsv);
                    bars[0].setProgress(Math.round(hsv[0]));
                    bars[1].setProgress(Math.round(hsv[1] * 100));
                    bars[2].setProgress(Math.round(hsv[2] * 100));
                    GradientDrawable g = new GradientDrawable();
                    g.setColor(Color.HSVToColor(hsv));
                    g.setCornerRadius(10 * density);
                    swatch.setBackground(g);
                } catch (IllegalArgumentException ignored) {
                    // not a full colour yet
                }
            }
        });
        refresh.run();

        new AlertDialog.Builder(c)
                .setTitle(title)
                .setView(box)
                .setPositiveButton(android.R.string.ok, (d, w) -> listener.picked(Color.HSVToColor(hsv)))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
