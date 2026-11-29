package com.glasslauncher;

import android.app.Dialog;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A searchable list of the widgets that can be added; the ones chosen most recently come first. */
final class WidgetPicker {
    interface Listener {
        void picked(AppWidgetProviderInfo info);
    }

    private static final int RECENT_MAX = 8;

    private WidgetPicker() { }

    static void show(Context c, Listener l) {
        show(c, "Add a widget", l);
    }

    /** The installed widget with this provider, or null. */
    static AppWidgetProviderInfo find(Context c, String pkg, String cls) {
        for (AppWidgetProviderInfo i : AppWidgetManager.getInstance(c).getInstalledProviders()) {
            if (i.provider.getPackageName().equals(pkg) && i.provider.getClassName().equals(cls)) {
                return i;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- recent widgets

    private static List<String> recent(Context c) {
        List<String> out = new ArrayList<>();
        String s = LPrefs.get(c).getString(LPrefs.K_RECENT_WIDGETS, "");
        for (String k : s.split("\n")) {
            if (!k.isEmpty()) {
                out.add(k);
            }
        }
        return out;
    }

    /** Remembers that this widget was just chosen (newest first). */
    static void remember(Context c, AppWidgetProviderInfo info) {
        String key = info.provider.flattenToString();
        List<String> r = recent(c);
        r.remove(key);
        r.add(0, key);
        while (r.size() > RECENT_MAX) {
            r.remove(r.size() - 1);
        }
        StringBuilder sb = new StringBuilder();
        for (String k : r) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(k);
        }
        LPrefs.get(c).edit().putString(LPrefs.K_RECENT_WIDGETS, sb.toString()).apply();
    }

    // ---------------------------------------------------------------- the picker

    static void show(final Context c, String title, final Listener l) {
        final float d = c.getResources().getDisplayMetrics().density;
        final int pad = Math.round(16 * d);
        final List<AppWidgetProviderInfo> all = new ArrayList<>(AppWidgetManager.getInstance(c).getInstalledProviders());
        final Map<AppWidgetProviderInfo, String> names = new HashMap<>();
        final Map<AppWidgetProviderInfo, String> apps = new HashMap<>();
        for (AppWidgetProviderInfo i : all) {
            names.put(i, name(c, i));
            apps.put(i, appLabel(c, i));
        }
        Collections.sort(all, (a, b) -> names.get(a).compareToIgnoreCase(names.get(b)));

        final Dialog dlg = new Dialog(c, android.R.style.Theme_Material_NoActionBar);
        Window win = dlg.getWindow();
        win.setBackgroundDrawable(new ColorDrawable(0x99000000));
        win.setStatusBarColor(0);
        win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        FrameLayout root = new FrameLayout(c);
        root.setOnClickListener(v -> dlg.dismiss());
        LinearLayout panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Skin.panel(c, d, 28 * d));
        panel.setPadding(pad, pad, pad, pad / 2);
        panel.setClickable(true);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(-1, -1);
        plp.setMargins(Math.round(12 * d), Math.round(16 * d), Math.round(12 * d), Math.round(12 * d));
        root.addView(panel, plp);

        TextView head = new TextView(c);
        head.setText(title);
        head.setTextColor(0xFFFFFFFF);
        head.setTextSize(20);
        head.setTypeface(null, android.graphics.Typeface.BOLD);
        head.setPadding(Math.round(6 * d), 0, 0, Math.round(12 * d));
        panel.addView(head);

        // the rounded search field
        LinearLayout field = new LinearLayout(c);
        field.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(32 * d);
        pill.setColor(0x26FFFFFF);
        pill.setStroke(Math.max(1, Math.round(d)), 0x40FFFFFF);
        field.setBackground(pill);
        field.setPadding(Math.round(18 * d), 0, Math.round(6 * d), 0);
        ImageView mag = new ImageView(c);
        mag.setImageResource(R.drawable.ic_search);
        mag.setColorFilter(0xCCFFFFFF);
        field.addView(mag, new LinearLayout.LayoutParams(Math.round(22 * d), Math.round(22 * d)));
        final EditText input = new EditText(c);
        input.setBackground(null);
        input.setHint("Search widgets");
        input.setHintTextColor(0x99FFFFFF);
        input.setTextColor(0xFFFFFFFF);
        input.setTextSize(18);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        input.setPadding(Math.round(12 * d), 0, Math.round(8 * d), 0);
        field.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        final TextView clear = new TextView(c);
        clear.setText("\u2715");
        clear.setTextSize(18);
        clear.setTextColor(0xCCFFFFFF);
        clear.setGravity(Gravity.CENTER);
        clear.setVisibility(View.GONE);
        clear.setOnClickListener(v -> input.setText(""));
        field.addView(clear, new LinearLayout.LayoutParams(Math.round(40 * d), Math.round(40 * d)));
        panel.addView(field, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(56 * d)));

        final ListView list = new ListView(c);
        list.setDivider(null);
        list.setSelector(new ColorDrawable(0));
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list.setVerticalScrollBarEnabled(false);
        panel.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        final TextView none = new TextView(c);
        none.setTextSize(16);
        none.setTextColor(0xCCFFFFFF);
        none.setGravity(Gravity.CENTER);
        none.setPadding(0, Math.round(40 * d), 0, 0);
        none.setVisibility(View.GONE);
        panel.addView(none, new LinearLayout.LayoutParams(-1, -2));

        // rows: a String is a heading, an AppWidgetProviderInfo is a widget
        final List<Object> rows = new ArrayList<>();
        final String[] query = {""};
        final Map<AppWidgetProviderInfo, Drawable> icons = new HashMap<>();
        final BaseAdapter adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return rows.size();
            }

            @Override
            public Object getItem(int i) {
                return rows.get(i);
            }

            @Override
            public long getItemId(int i) {
                return i;
            }

            @Override
            public boolean isEnabled(int i) {
                return rows.get(i) instanceof AppWidgetProviderInfo;
            }

            @Override
            public View getView(int i, View convert, ViewGroup parent) {
                Object o = rows.get(i);
                if (o instanceof String) {
                    TextView h = new TextView(c);
                    h.setText((String) o);
                    h.setTextSize(13);
                    h.setTextColor(0x99FFFFFF);
                    h.setPadding(Math.round(6 * d), Math.round(14 * d), 0, Math.round(4 * d));
                    return h;
                }
                AppWidgetProviderInfo info = (AppWidgetProviderInfo) o;
                LinearLayout row = new LinearLayout(c);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Math.round(10 * d), Math.round(8 * d), Math.round(10 * d), Math.round(8 * d));
                GradientDrawable mask = new GradientDrawable();
                mask.setColor(0xFFFFFFFF);
                mask.setCornerRadius(18 * d);
                row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), null, mask));
                ImageView icon = new ImageView(c);
                Drawable ic = icons.get(info);
                if (ic == null) {
                    try {
                        ic = info.loadIcon(c, c.getResources().getDisplayMetrics().densityDpi);
                    } catch (RuntimeException e) {
                        ic = null;
                    }
                    if (ic != null) {
                        icons.put(info, ic);
                    }
                }
                icon.setImageDrawable(ic);
                row.addView(icon, new LinearLayout.LayoutParams(Math.round(44 * d), Math.round(44 * d)));
                LinearLayout texts = new LinearLayout(c);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setPadding(Math.round(16 * d), 0, 0, 0);
                TextView t = new TextView(c);
                t.setText(marked(c, apps.get(info), query[0]));
                t.setTextColor(0xFFFFFFFF);
                t.setTextSize(17);
                t.setTypeface(null, android.graphics.Typeface.BOLD);
                texts.addView(t);
                TextView sub = new TextView(c);
                String w = info.loadLabel(c.getPackageManager());
                int cw = cells(info.minWidth, d);
                int ch = cells(info.minHeight, d);
                String label = w == null || w.equalsIgnoreCase(apps.get(info)) ? "" : w + "   ";
                sub.setText(android.text.TextUtils.concat(marked(c, label, query[0]), cw + " \u00D7 " + ch));
                sub.setTextColor(0x99FFFFFF);
                sub.setTextSize(13);
                texts.addView(sub);
                row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                return row;
            }
        };
        list.setAdapter(adapter);

        final Runnable refresh = () -> {
            String q = query[0];
            rows.clear();
            if (q.isEmpty()) {
                List<AppWidgetProviderInfo> rec = new ArrayList<>();
                for (String k : recent(c)) {
                    for (AppWidgetProviderInfo i : all) {
                        if (i.provider.flattenToString().equals(k)) {
                            rec.add(i);
                            break;
                        }
                    }
                }
                if (!rec.isEmpty()) {
                    rows.add("Recently added");
                    rows.addAll(rec);
                }
                rows.add("All widgets");
                rows.addAll(all);
            } else {
                List<AppWidgetProviderInfo> first = new ArrayList<>();
                List<AppWidgetProviderInfo> rest = new ArrayList<>();
                for (AppWidgetProviderInfo i : all) {
                    String n = names.get(i).toLowerCase();
                    String a = apps.get(i).toLowerCase();
                    if (a.startsWith(q) || n.startsWith(q) || n.contains(" " + q)) {
                        first.add(i);
                    } else if (n.contains(q)) {
                        rest.add(i);
                    }
                }
                int total = first.size() + rest.size();
                if (total > 0) {
                    rows.add(total + (total == 1 ? " widget" : " widgets"));
                    rows.addAll(first);
                    rows.addAll(rest);
                }
            }
            adapter.notifyDataSetChanged();
            boolean empty = !q.isEmpty() && rows.isEmpty();
            list.setVisibility(empty ? View.GONE : View.VISIBLE);
            none.setVisibility(empty ? View.VISIBLE : View.GONE);
            none.setText("No widgets match “" + q + "”");
        };
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c2) { }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c2) { }

            @Override
            public void afterTextChanged(Editable s) {
                query[0] = s.toString().trim().toLowerCase();
                clear.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
                refresh.run();
                list.setSelection(0);
            }
        });
        input.setOnEditorActionListener((v, action, ev) -> {
            android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                    c.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
            }
            return true;
        });
        list.setOnItemClickListener((p, v, pos, id) -> {
            Object o = rows.get(pos);
            if (o instanceof AppWidgetProviderInfo) {
                dlg.dismiss();
                remember(c, (AppWidgetProviderInfo) o);
                l.picked((AppWidgetProviderInfo) o);
            }
        });
        refresh.run();

        Edge.pad(root);
        dlg.setContentView(root);
        dlg.show();
        panel.setAlpha(0f);
        panel.setTranslationY(-12 * d);
        panel.animate().alpha(1f).translationY(0f).setDuration(180).start();
    }

    private static int cells(int px, float d) {
        return Math.max(1, Math.round((px / d + 30f) / 70f));
    }

    private static CharSequence marked(Context c, String label, String q) {
        android.text.SpannableString sp = new android.text.SpannableString(label);
        int at = q.isEmpty() ? -1 : label.toLowerCase().indexOf(q);
        if (at >= 0) {
            sp.setSpan(new android.text.style.ForegroundColorSpan(Skin.accent(c)), at, at + q.length(), 0);
        }
        return sp;
    }

    private static String appLabel(Context c, AppWidgetProviderInfo info) {
        try {
            android.content.pm.PackageManager pm = c.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(info.provider.getPackageName(), 0)).toString();
        } catch (Exception e) {
            return info.provider.getPackageName();
        }
    }

    private static String name(Context c, AppWidgetProviderInfo info) {
        String app = appLabel(c, info);
        String w = info.loadLabel(c.getPackageManager());
        return w == null || w.equalsIgnoreCase(app) ? app : app + " \u2013 " + w;
    }
}
