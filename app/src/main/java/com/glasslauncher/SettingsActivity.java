package com.glasslauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MenuItem;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Settings, split into pages like Nova's: a list of sections on the first screen, each opening its own page.
 * Changes apply to the home screen straight away.
 */
public class SettingsActivity extends Activity {
    private static final String EXTRA_PAGE = "page";

    private SharedPreferences prefs;
    private LinearLayout page;
    private float density;
    private String section;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        density = getResources().getDisplayMetrics().density;
        prefs = LPrefs.get(this);
        section = getIntent().getStringExtra(EXTRA_PAGE);

        ScrollView sv = new ScrollView(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(8), dp(20), dp(40));
        sv.addView(page);
        setContentView(sv);

        if (section == null) {
            setTitle("Glass Launcher");
            buildMain();
        } else {
            if (getActionBar() != null) {
                getActionBar().setDisplayHomeAsUpEnabled(true);
            }
            switch (section) {
                case "home":
                    setTitle("Home screen");
                    buildHome();
                    break;
                case "dock":
                    setTitle("Dock");
                    buildDock();
                    break;
                case "drawer":
                    setTitle("App drawer");
                    buildDrawer();
                    break;
                case "look":
                    setTitle("Look & feel");
                    buildLook();
                    break;
                case "gestures":
                    setTitle("Gestures");
                    buildGestures();
                    break;
                default:
                    setTitle("About");
                    buildAbout();
                    break;
            }
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 77 || res != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        String msg;
        try {
            msg = NovaImport.run(this, data.getData());
        } catch (Exception e) {
            msg = "The import failed: " + e.getClass().getSimpleName()
                    + (e.getMessage() == null ? "" : " - " + e.getMessage());
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Nova import")
                .setMessage(msg)
                .setPositiveButton("OK", null).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if ("gestures".equals(section)) {
            page.removeAllViews();
            buildGestures();
        }
    }

    // ---------------------------------------------------------------- pages

    private void buildMain() {
        button("Make Glass Launcher my home app", v -> {
            try {
                startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
            } catch (RuntimeException e) {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            }
        });
        entry("Home screen", "Grid, page layout and names under icons", "home");
        entry("Dock", "Show or hide it and choose its background", "dock");
        entry("App drawer", "Pages, grid, tabs and names under icons", "drawer");
        entry("Look & feel", "Icon size, shape, icon packs and glass tint", "look");
        entry("Gestures", "Swipes, double tap and pinch on the desktop", "gestures");
        entry("About", "Version and information", "about");
        heading("Move from Nova Launcher");
        note("Choose a .novabackup file made in Nova (Nova Settings > Backup & import settings). This replaces your current "
                + "home screen, dock, drawer tabs and grid settings.");
        button("Import a Nova backup", v -> new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Replace your layout?")
                .setMessage("Your current home screen, dock and drawer tabs will be replaced by the ones in the backup.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Choose file", (d, w) -> {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                    startActivityForResult(i, 77);
                }).show());
    }

    private void buildHome() {
        slider("Icon size: %d%%", LPrefs.K_ICON, 40, 200, 100);
        slider("Hold time to pick up a widget: %d ms", LPrefs.K_WIDGET_HOLD, 300, 2000, 800);
        note("A longer hold stops a slow swipe between pages from picking a widget up. The finger must also stay still.");
        slider("Rows: %d", LPrefs.K_ROWS, 3, 9, 6);
        slider("Columns: %d", LPrefs.K_COLS, 3, 6, 5);
        heading("Names under icons");
        check("Show the name under each icon", LPrefs.K_LABELS, true);
        slider("Name size: %d sp", LPrefs.K_LABEL_SP, 8, 16, 11);
        check("Bold names", LPrefs.K_BOLD, false);
    }

    private void buildDock() {
        check("Show the dock", LPrefs.K_DOCK_SHOW, true);
        note("Icons you put in the dock are kept while it is hidden.");
        heading("Background");
        spinner(LPrefs.DOCK_STYLES, LPrefs.K_DOCK_STYLE, 0);
        slider("Icon size: %d%%", LPrefs.K_ICON_DOCK, 40, 200, 100);
        slider("Icons in the dock: %d", LPrefs.K_DOCK, 3, 6, 5);
        slider("Glass opacity: %d%%", LPrefs.K_DOCK_ALPHA, 0, 100, 40);
    }

    private void buildDrawer() {
        heading("Layout of each page");
        slider("Icon size: %d%%", LPrefs.K_ICON_DRAWER, 40, 200, 100);
        slider("Columns: %d", LPrefs.K_DRAWER_COLS, 3, 6, 4);
        slider("Rows: %d", LPrefs.K_DRAWER_ROWS, 3, 8, 5);
        note("Apps run alphabetically left to right, row by row, and carry on at the top left of the next page.");
        check("Pin the most used apps in the first row", LPrefs.K_PINNED, true);
        heading("Names under icons");
        check("Show the name under each icon", LPrefs.K_LABELS_DRAWER, true);
        slider("Name size: %d sp", LPrefs.K_LABEL_SP_DRAWER, 8, 18, 12);
        check("Bold names", LPrefs.K_BOLD_DRAWER, false);
        heading("Category tabs");
        note("Hold an app in the drawer and let go without moving it to choose its category. "
                + "Hold a tab to rename or delete it, and tap + to make a new one.");
        spinner(LPrefs.TAB_STYLES, LPrefs.K_TAB_STYLE, 0);
        slider("Tab text size: %d sp", LPrefs.K_TAB_SP, 10, 20, 14);
        heading("Background");
        slider("Glass opacity: %d%%", LPrefs.K_DRAWER_ALPHA, 0, 100, 12);
        check("Blur the wallpaper behind the drawer (Android 12 and later)", LPrefs.K_BLUR, true);
    }

    private void buildLook() {
        heading("Icons");
        spinner(LPrefs.SHAPES, LPrefs.K_SHAPE, 0);
        note("The shape applies to icons that are not from an icon pack.");
        heading("Icon packs");
        packRow("Desktop and dock icons", LPrefs.K_PACK_HOME);
        packRow("App drawer icons", LPrefs.K_PACK_DRAWER);
        heading("Colours");
        colourRow("Name colour", LPrefs.K_LABEL_COL, 0xFFFFFFFF);
        colourRow("Glass tint", LPrefs.K_TINT, 0xFF8E939C);
        heading("Layout");
        button("Reset the home screen layout", v -> new AlertDialog.Builder(this)
                .setTitle("Reset the layout?")
                .setMessage("This removes every icon and widget from the home screen and dock.")
                .setPositiveButton("Reset", (d, w) -> {
                    prefs.edit().remove(LPrefs.K_LAYOUT).remove(LPrefs.K_SEEDED).putInt(LPrefs.K_PAGES, 1).apply();
                    LPrefs.bump(this);
                })
                .setNegativeButton("Cancel", null).show());
    }

    private void buildGestures() {
        boolean on = Gestures.enabled();
        TextView st = new TextView(this);
        st.setText(on ? "Gesture service: on" : "Gesture service: off");
        st.setTextSize(16);
        st.setTypeface(null, android.graphics.Typeface.BOLD);
        st.setPadding(0, dp(12), 0, dp(4));
        page.addView(st);
        note("Locking the screen, opening recent apps and pulling down the notification tray need Android's "
                + "accessibility switch. Glass Launcher's service does not read your screen. "
                + "Find it under Installed apps → Glass Launcher.");
        note("If Android says \"App was denied access\" or \"Restricted setting\", do this first: open Glass Launcher's "
                + "app info below, tap the ⋮ menu at the top right, choose \"Allow restricted settings\", then switch "
                + "the service on. (Android blocks this for apps installed outside the Play Store until you allow it.)");
        button("1. Open Glass Launcher's app info", v -> startActivity(new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + getPackageName()))));
        button("2. Open accessibility settings", v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        heading("On the desktop");
        note("• Swipe up: open the app drawer\n"
                + "• Swipe down: open the notification tray\n"
                + "• Double tap an empty spot: lock the screen (unlock the usual way)\n"
                + "• Two-finger swipe up: open these settings\n"
                + "• Hold an empty spot: page previews, with + and − to add or remove a page\n"
                + "• Pinch outward: show recent apps");
    }

    private void buildAbout() {
        String ver = "";
        try {
            ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
            // leave blank
        }
        note("Glass Launcher " + ver + "\nNo ads, no accounts and no network access.");
    }

    // ---------------------------------------------------------------- building blocks

    private int dp(float v) {
        return Math.round(v * density);
    }

    private void changed() {
        Icons.clear();
        IconPack.forget();
        LPrefs.bump(this);
    }

    private void entry(String title, String subtitle, String target) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(4), dp(16), dp(4), dp(16));
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(19);
        row.addView(t);
        TextView s = new TextView(this);
        s.setText(subtitle);
        s.setTextSize(14);
        s.setTextColor(0xFFB0B0B0);
        row.addView(s);
        row.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class).putExtra(EXTRA_PAGE, target)));
        page.addView(row);
    }

    private void heading(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(16);
        t.setTextColor(0xFF8AB4F8);
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        t.setPadding(0, dp(24), 0, dp(6));
        page.addView(t);
    }

    private void note(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setTextColor(0xFFB0B0B0);
        t.setPadding(0, dp(4), 0, dp(6));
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
        label.setPadding(0, dp(12), 0, 0);
        page.addView(label);
        final SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        int start = LPrefs.clamp(prefs.getInt(key, def), min, max);
        bar.setProgress(start - min);
        label.setText(String.format(format, start));
        final android.widget.EditText box = new android.widget.EditText(this);
        box.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        box.setSingleLine(true);
        box.setGravity(Gravity.CENTER);
        box.setTextColor(0xFFFFFFFF);
        box.setText(String.valueOf(start));
        final Runnable commit = () -> {
            int v;
            try {
                v = Integer.parseInt(box.getText().toString().trim());
            } catch (NumberFormatException e) {
                v = prefs.getInt(key, def);
            }
            v = LPrefs.clamp(v, min, max);
            box.setText(String.valueOf(v));
            bar.setProgress(v - min);
            label.setText(String.format(format, v));
            prefs.edit().putInt(key, v).apply();
            changed();
        };
        box.setOnEditorActionListener((tv, action, ev) -> {
            commit.run();
            box.clearFocus();
            return false;
        });
        box.setOnFocusChangeListener((v2, focus) -> {
            if (!focus) {
                commit.run();
            }
        });
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                label.setText(String.format(format, p + min));
                if (fromUser) {
                    box.setText(String.valueOf(p + min));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) { }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                prefs.edit().putInt(key, s.getProgress() + min).apply();
                changed();
            }
        });
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.addView(bar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        line.addView(box, new LinearLayout.LayoutParams(dp(72), ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(line);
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

    private void packRow(final String title, final String key) {
        final Button b = new Button(this);
        b.setAllCaps(false);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        final Map<String, String> packs = IconPack.list(this);
        final Runnable paintIt = () -> {
            String cur = prefs.getString(key, "");
            String name = cur.isEmpty() ? "System icons" : packs.containsKey(cur) ? packs.get(cur) : cur;
            b.setText(title + "\n" + name);
        };
        paintIt.run();
        b.setOnClickListener(v -> {
            final List<String> ids = new ArrayList<>();
            final List<String> names = new ArrayList<>();
            ids.add("");
            names.add("System icons (no icon pack)");
            for (Map.Entry<String, String> e : packs.entrySet()) {
                ids.add(e.getKey());
                names.add(e.getValue());
            }
            int checked = Math.max(0, ids.indexOf(prefs.getString(key, "")));
            new AlertDialog.Builder(this).setTitle(title)
                    .setSingleChoiceItems(names.toArray(new String[0]), checked, (d, which) -> {
                        prefs.edit().putString(key, ids.get(which)).apply();
                        paintIt.run();
                        changed();
                        d.dismiss();
                    })
                    .setNegativeButton("Cancel", null).show();
        });
        page.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (packs.isEmpty() && "pack_home".equals(key)) {
            note("No icon packs were found. Install one from the Play Store (for example any pack that lists "
                    + "itself as Nova, ADW or Apex compatible) and it will appear here.");
        }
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
