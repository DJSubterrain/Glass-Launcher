package com.glasslauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;

/** Settings for the launcher. Changes apply to the home screen straight away. */
public class SettingsActivity extends Activity {
    private SharedPreferences prefs;
    private LinearLayout page;
    private float density;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        density = getResources().getDisplayMetrics().density;
        prefs = LPrefs.get(this);
        setTitle("Glass Launcher");

        ScrollView sv = new ScrollView(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(12), dp(20), dp(40));
        sv.addView(page);
        setContentView(sv);

        heading("Home app");
        note("Android only shows the launcher you choose as your home app. Pick Glass Launcher in the next screen.");
        button("Make Glass Launcher my home app", v -> {
            try {
                startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
            } catch (RuntimeException e) {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            }
        });

        heading("Home screen");
        slider("Rows: %d", LPrefs.K_ROWS, 3, 8, 6);
        slider("Columns: %d", LPrefs.K_COLS, 3, 6, 5);
        slider("Icons in the dock: %d", LPrefs.K_DOCK, 3, 6, 5);

        heading("Icons");
        slider("Icon size: %d%%", LPrefs.K_ICON, 50, 140, 100);
        spinner(LPrefs.SHAPES, LPrefs.K_SHAPE, 0);
        check("Show app names", LPrefs.K_LABELS, true);
        slider("Name size: %d sp", LPrefs.K_LABEL_SP, 8, 16, 11);
        colourRow("Name colour", LPrefs.K_LABEL_COL, 0xFFFFFFFF);

        heading("Glass");
        colourRow("Glass tint", LPrefs.K_TINT, 0xFF8E939C);
        slider("Dock opacity: %d%%", LPrefs.K_DOCK_ALPHA, 0, 100, 40);
        slider("App drawer opacity: %d%%", LPrefs.K_DRAWER_ALPHA, 0, 100, 55);
        check("Blur the wallpaper behind the app drawer (Android 12 and later)", LPrefs.K_BLUR, true);

        heading("Layout");
        button("Reset the home screen layout", v -> new AlertDialog.Builder(this)
                .setTitle("Reset the layout?")
                .setMessage("This removes every icon and widget from the home screen and dock.")
                .setPositiveButton("Reset", (d, w) -> {
                    prefs.edit().remove(LPrefs.K_LAYOUT).remove(LPrefs.K_SEEDED).putInt(LPrefs.K_PAGES, 1).apply();
                    LPrefs.bump(this);
                })
                .setNegativeButton("Cancel", null).show());

        heading("About");
        String ver = "";
        try {
            ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
            // leave blank
        }
        note("Glass Launcher " + ver + ". No ads, no accounts, no network access.");
    }

    private int dp(float v) {
        return Math.round(v * density);
    }

    private void changed() {
        Icons.clear();
        LPrefs.bump(this);
    }

    private void heading(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(18);
        t.setTextColor(0xFF555555);
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        t.setPadding(0, dp(26), 0, dp(6));
        page.addView(t);
    }

    private void note(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setTextColor(0xFF777777);
        t.setPadding(0, 0, 0, dp(6));
        page.addView(t);
    }

    private void button(String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        page.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void check(String text, String key, boolean def) {
        CheckBox c = new CheckBox(this);
        c.setText(text);
        c.setChecked(prefs.getBoolean(key, def));
        c.setOnCheckedChangeListener((v, on) -> {
            prefs.edit().putBoolean(key, on).apply();
            changed();
        });
        page.addView(c);
    }

    private void slider(String format, String key, int min, int max, int def) {
        final TextView label = new TextView(this);
        label.setPadding(0, dp(10), 0, 0);
        page.addView(label);
        final SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        int start = LPrefs.clamp(prefs.getInt(key, def), min, max);
        bar.setProgress(start - min);
        label.setText(String.format(format, start));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                label.setText(String.format(format, p + min));
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) { }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                prefs.edit().putInt(key, s.getProgress() + min).apply();
                changed();
            }
        });
        page.addView(bar);
    }

    private void spinner(String[] items, String key, int def) {
        Spinner sp = new Spinner(this);
        sp.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, items));
        sp.setSelection(LPrefs.clamp(prefs.getInt(key, def), 0, items.length - 1));
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (pos != prefs.getInt(key, def)) {
                    prefs.edit().putInt(key, pos).apply();
                    changed();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> p) { }
        });
        page.addView(sp);
    }

    private void colourRow(String title, String key, int def) {
        final Button b = new Button(this);
        b.setAllCaps(false);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        final Runnable paintIt = () -> {
            int col = prefs.getInt(key, def) | 0xFF000000;
            GradientDrawable sw = new GradientDrawable();
            sw.setColor(col);
            sw.setCornerRadius(dp(6));
            sw.setStroke(dp(1), 0x66808080);
            sw.setSize(dp(28), dp(28));
            b.setText(title + String.format("   #%06X", col & 0xFFFFFF));
            b.setCompoundDrawablesWithIntrinsicBounds(sw, null, null, null);
            b.setCompoundDrawablePadding(dp(12));
        };
        paintIt.run();
        b.setOnClickListener(v -> ColourDialog.show(this, title, prefs.getInt(key, def), col -> {
            prefs.edit().putInt(key, col | 0xFF000000).apply();
            paintIt.run();
            changed();
        }));
        page.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }
}
