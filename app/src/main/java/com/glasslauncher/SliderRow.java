package com.glasslauncher;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** A slider with its name on the left and a box on the right to type the value into: every slider in the launcher has both. */
final class SliderRow {
    interface Listener {
        void onValue(int value);
    }

    final LinearLayout view;
    final SeekBar bar;
    private final EditText box;
    private final int min;
    private final int max;
    private final Listener listener;

    SliderRow(Context c, String name, final int min, final int max, int value, Listener l) {
        this.min = min;
        this.max = max;
        this.listener = l;
        float d = c.getResources().getDisplayMetrics().density;
        view = new LinearLayout(c);
        view.setOrientation(LinearLayout.HORIZONTAL);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setPadding(Math.round(6 * d), 0, Math.round(6 * d), 0);
        TextView label = new TextView(c);
        label.setText(name);
        label.setTextColor(0xFFFFFFFF);
        label.setTextSize(13);
        view.addView(label, new LinearLayout.LayoutParams(Math.round(112 * d), -2));
        bar = new SeekBar(c);
        bar.setMax(max - min);
        bar.setProgress(LPrefs.clamp(value, min, max) - min);
        bar.setProgressTintList(ColorStateList.valueOf(0xFFFFFFFF));
        bar.setThumbTintList(ColorStateList.valueOf(0xFFFFFFFF));
        view.addView(bar, new LinearLayout.LayoutParams(0, -2, 1f));
        box = new EditText(c);
        box.setInputType(min < 0 ? InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED : InputType.TYPE_CLASS_NUMBER);
        box.setSingleLine(true);
        box.setGravity(Gravity.CENTER);
        box.setTextColor(0xFFFFFFFF);
        box.setTextSize(13);
        box.setPadding(0, Math.round(4 * d), 0, Math.round(4 * d));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(12 * d);
        bg.setColor(0x26FFFFFF);
        bg.setStroke(Math.max(1, Math.round(d)), 0x40FFFFFF);
        box.setBackground(bg);
        box.setText(String.valueOf(LPrefs.clamp(value, min, max)));
        box.setImeOptions(EditorInfo.IME_ACTION_DONE);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Math.round(54 * d), -2);
        blp.leftMargin = Math.round(8 * d);
        view.addView(box, blp);

        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser) {
                    box.setText(String.valueOf(p + min));
                    listener.onValue(p + min);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) { }

            @Override
            public void onStopTrackingTouch(SeekBar s) { }
        });
        final Runnable commit = () -> {
            int v;
            try {
                v = Integer.parseInt(box.getText().toString().trim());
            } catch (NumberFormatException e) {
                v = bar.getProgress() + min;
            }
            v = LPrefs.clamp(v, min, max);
            box.setText(String.valueOf(v));
            bar.setProgress(v - min);
            listener.onValue(v);
        };
        box.setOnEditorActionListener((tv, action, ev) -> {
            commit.run();
            InputMethodManager imm = (InputMethodManager) tv.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(tv.getWindowToken(), 0);
            }
            box.setSelection(box.getText().length());
            return true;
        });
        box.setOnFocusChangeListener((v2, focus) -> {
            if (!focus) {
                commit.run();
            }
        });
    }

    /** Moves the slider and the box without telling the listener (for a value that changed by itself). */
    void set(int value) {
        int v = LPrefs.clamp(value, min, max);
        bar.setProgress(v - min);
        box.setText(String.valueOf(v));
    }
}
