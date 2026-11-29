package com.glasslauncher;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Chooses what goes into an empty favourites slot. It looks and works like the drawer search: the most used apps
 * are listed first when the box is empty, typing narrows the list, and settings screens and launcher actions
 * are offered alongside the apps.
 */
final class FavPicker {
    private FavPicker() { }

    interface Result {
        void chosen(String key);
    }

    /** One line of the list: a heading (key == null) or something to pick. */
    private static final class Row {
        final String key;
        final String label;

        Row(String key, String label) {
            this.key = key;
            this.label = label;
        }
    }

    static void show(Activity a, List<AppInfo> apps, LPrefs.Look look, Result result, Runnable cancelled) {
        final Context c = a;
        final float d = c.getResources().getDisplayMetrics().density;
        final boolean[] picked = {false};
        final Dialog dlg = new Dialog(c, android.R.style.Theme_Material_NoActionBar);
        android.view.Window win = dlg.getWindow();
        win.setBackgroundDrawable(new ColorDrawable(0x99000000));
        win.setStatusBarColor(0);
        win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        FrameLayout root = new FrameLayout(c);
        root.setOnClickListener(v -> dlg.dismiss());
        final LinearLayout panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Skin.panel(c, d, 28 * d));
        int pad = Math.round(16 * d);
        panel.setPadding(pad, pad, pad, pad / 2);
        panel.setClickable(true);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(-1, -1);
        plp.setMargins(Math.round(12 * d), Math.round(16 * d), Math.round(12 * d), Math.round(12 * d));
        root.addView(panel, plp);

        LinearLayout field = new LinearLayout(c);
        field.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(32 * d);
        pill.setColor(0x26FFFFFF);
        pill.setStroke(Math.max(1, Math.round(d)), 0x40FFFFFF);
        field.setBackground(pill);
        field.setPadding(Math.round(18 * d), 0, Math.round(10 * d), 0);
        ImageView mag = new ImageView(c);
        mag.setImageResource(R.drawable.ic_search);
        mag.setColorFilter(0xCCFFFFFF);
        field.addView(mag, new LinearLayout.LayoutParams(Math.round(22 * d), Math.round(22 * d)));
        final EditText input = new EditText(c);
        input.setBackground(null);
        input.setHint("Add an app or shortcut");
        input.setHintTextColor(0x99FFFFFF);
        input.setTextColor(0xFFFFFFFF);
        input.setTextSize(18);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setPadding(Math.round(12 * d), 0, Math.round(8 * d), 0);
        field.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        panel.addView(field, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(60 * d)));

        final List<AppInfo> sorted = new ArrayList<>(apps);
        java.util.Collections.sort(sorted, (x, y) -> x.lower.compareTo(y.lower));
        final List<Row> rows = new ArrayList<>();
        final String[] query = {""};
        final LPrefs.Look lk = look;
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
                return rows.get(i).key != null;
            }

            @Override
            public int getViewTypeCount() {
                return 2;
            }

            @Override
            public int getItemViewType(int i) {
                return rows.get(i).key == null ? 0 : 1;
            }

            @Override
            public View getView(int i, View convert, ViewGroup parent) {
                Row r = rows.get(i);
                if (r.key == null) {
                    TextView h = convert instanceof TextView ? (TextView) convert : new TextView(c);
                    h.setText(r.label);
                    h.setTextSize(13);
                    h.setTextColor(0x99FFFFFF);
                    h.setPadding(Math.round(6 * d), Math.round(16 * d), 0, Math.round(6 * d));
                    return h;
                }
                // the rows are reused as the list scrolls; only the icon and the name change
                int px = Math.round(44 * d);
                LinearLayout row;
                ImageView icon;
                TextView t;
                if (convert instanceof LinearLayout) {
                    row = (LinearLayout) convert;
                    icon = (ImageView) row.getChildAt(0);
                    t = (TextView) row.getChildAt(1);
                } else {
                    row = new LinearLayout(c);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(Math.round(10 * d), Math.round(7 * d), Math.round(10 * d), Math.round(7 * d));
                    GradientDrawable mask = new GradientDrawable();
                    mask.setColor(0xFFFFFFFF);
                    mask.setCornerRadius(18 * d);
                    row.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x33FFFFFF), null, mask));
                    icon = new ImageView(c);
                    row.addView(icon, new LinearLayout.LayoutParams(px, px));
                    t = new TextView(c);
                    t.setTextColor(0xFFFFFFFF);
                    t.setTextSize(17);
                    t.setPadding(Math.round(16 * d), 0, 0, 0);
                    row.addView(t);
                }
                icon.setImageBitmap(Favourites.icon(c, r.key, px, lk));
                t.setText(marked(r.label, query[0], c));
                return row;
            }
        };

        final Runnable refresh = () -> {
            rows.clear();
            String q = query[0];
            if (q.isEmpty()) {
                List<AppInfo> top = Usage.top(c, sorted, 8);
                if (!top.isEmpty()) {
                    rows.add(new Row(null, "Most used"));
                    for (AppInfo x : top) {
                        rows.add(new Row(Favourites.keyOf(x.cn), x.label));
                    }
                }
                rows.add(new Row(null, "Shortcuts"));
                for (String[] s : Favourites.SHORTCUTS) {
                    if (!Favourites.offered(s[0])) {
                        continue;
                    }
                    rows.add(new Row(s[0], s[1]));
                }
                rows.add(new Row(null, "All apps"));
                for (AppInfo x : sorted) {
                    rows.add(new Row(Favourites.keyOf(x.cn), x.label));
                }
            } else {
                List<Row> first = new ArrayList<>();
                List<Row> rest = new ArrayList<>();
                for (AppInfo x : sorted) {
                    if (x.lower.startsWith(q) || x.lower.contains(" " + q)) {
                        first.add(new Row(Favourites.keyOf(x.cn), x.label));
                    } else if (x.lower.contains(q)) {
                        rest.add(new Row(Favourites.keyOf(x.cn), x.label));
                    }
                }
                List<Row> sys = new ArrayList<>();
                for (String[] s : Favourites.SHORTCUTS) {
                    if (Favourites.offered(s[0]) && s[1].toLowerCase().contains(q)) {
                        sys.add(new Row(s[0], s[1]));
                    }
                }
                first.addAll(rest);
                if (!first.isEmpty() && !sys.isEmpty()) {
                    rows.add(new Row(null, "Apps"));
                }
                rows.addAll(first);
                if (!first.isEmpty() && !sys.isEmpty()) {
                    rows.add(new Row(null, "Shortcuts"));
                }
                rows.addAll(sys);
                if (rows.isEmpty()) {
                    rows.add(new Row(null, "Nothing matches “" + q + "”"));
                }
            }
            adapter.notifyDataSetChanged();
        };

        final ListView list = new ListView(c);
        list.setDivider(null);
        list.setSelector(new ColorDrawable(0));
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list.setVerticalScrollBarEnabled(false);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            Row r = rows.get(pos);
            if (r.key != null) {
                picked[0] = true;
                dlg.dismiss();
                result.chosen(r.key);
            }
        });
        panel.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int x, int y, int z) { }

            @Override
            public void onTextChanged(CharSequence s, int x, int y, int z) { }

            @Override
            public void afterTextChanged(Editable s) {
                query[0] = s.toString().trim().toLowerCase();
                refresh.run();
                list.setSelection(0);
            }
        });
        input.setOnEditorActionListener((v, actionId, ev) -> {
            if (!query[0].isEmpty()) {
                for (Row r : rows) {
                    if (r.key != null) {
                        picked[0] = true;
                        dlg.dismiss();
                        result.chosen(r.key);
                        break;
                    }
                }
            }
            return true;
        });
        refresh.run();

        dlg.setOnDismissListener(x -> {
            if (!picked[0] && cancelled != null) {
                cancelled.run();
            }
        });
        Edge.pad(root);
        dlg.setContentView(root);
        dlg.show();
        panel.setAlpha(0f);
        panel.setTranslationY(-12 * d);
        panel.animate().alpha(1f).translationY(0f).setDuration(180).start();
        input.requestFocus();
    }

    private static CharSequence marked(String label, String q, Context c) {
        android.text.SpannableString sp = new android.text.SpannableString(label);
        int at = q.isEmpty() ? -1 : label.toLowerCase().indexOf(q);
        if (at >= 0) {
            sp.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), at, at + q.length(), 0);
            sp.setSpan(new android.text.style.ForegroundColorSpan(Skin.accent(c)), at, at + q.length(), 0);
        }
        return sp;
    }
}
