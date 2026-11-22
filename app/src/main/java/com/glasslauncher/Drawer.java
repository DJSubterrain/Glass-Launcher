package com.glasslauncher;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

/** The all-apps panel: a search box and a grid of every app. */
final class Drawer extends LinearLayout {
    interface Listener {
        void onLaunch(AppInfo app, View v);

        void onPickUp(AppInfo app, Icon icon);

        void onClose();
    }

    /** What the drag needs to draw the dragged icon. */
    static final class Icon {
        final android.graphics.Bitmap bitmap;

        Icon(android.graphics.Bitmap b) {
            bitmap = b;
        }
    }

    private final EditText search;
    private final GridView grid;
    private final List<AppInfo> all = new ArrayList<>();
    private final List<AppInfo> shown = new ArrayList<>();
    private final Listener listener;
    private LPrefs.Look look;
    private final float d;
    private int iconPx;

    Drawer(Context c, Listener l) {
        super(c);
        listener = l;
        d = c.getResources().getDisplayMetrics().density;
        setOrientation(VERTICAL);

        search = new EditText(c);
        search.setHint("Search apps");
        search.setHintTextColor(0xAAFFFFFF);
        search.setTextColor(0xFFFFFFFF);
        search.setSingleLine(true);
        search.setImeOptions(EditorInfo.IME_ACTION_GO);
        search.setPadding(Math.round(18 * d), 0, Math.round(18 * d), 0);
        search.setBackground(new GlassDrawable(0xFFFFFFFF, 18, 28 * d, false, d));
        LayoutParams sp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(48 * d));
        sp.setMargins(Math.round(16 * d), Math.round(14 * d), Math.round(16 * d), Math.round(8 * d));
        addView(search, sp);

        grid = new GridView(c);
        grid.setSelector(new android.graphics.drawable.ColorDrawable(0));
        grid.setVerticalScrollBarEnabled(false);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setClipToPadding(false);
        addView(grid, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c2) { }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c2) { }

            @Override
            public void afterTextChanged(Editable s) {
                filter(s.toString());
            }
        });
        search.setOnEditorActionListener((v, actionId, ev) -> {
            if (!shown.isEmpty()) {
                listener.onLaunch(shown.get(0), search);
            }
            return true;
        });
        grid.setOnItemClickListener((p, v, pos, id) -> listener.onLaunch(shown.get(pos), v));
        grid.setOnItemLongClickListener((p, v, pos, id) -> {
            if (v instanceof IconView) {
                listener.onPickUp(shown.get(pos), new Icon(((IconView) v).icon));
            }
            return true;
        });
    }

    void setApps(List<AppInfo> apps, LPrefs.Look look, int iconPx) {
        this.look = look;
        this.iconPx = iconPx;
        all.clear();
        all.addAll(apps);
        grid.setNumColumns(look.cols);
        grid.setAdapter(new Adapter());
        filter(search.getText().toString());
    }

    void setInsets(int top, int bottom) {
        setPadding(0, top, 0, 0);
        grid.setPadding(Math.round(8 * d), 0, Math.round(8 * d), bottom + Math.round(8 * d));
    }

    void resetSearch() {
        search.setText("");
        search.clearFocus();
        grid.setSelection(0);
    }

    private void filter(String q) {
        String s = q.trim().toLowerCase();
        shown.clear();
        for (AppInfo a : all) {
            if (s.isEmpty() || a.lower.contains(s)) {
                shown.add(a);
            }
        }
        if (grid.getAdapter() instanceof BaseAdapter) {
            ((BaseAdapter) grid.getAdapter()).notifyDataSetChanged();
        }
    }

    private final class Adapter extends BaseAdapter {
        @Override
        public int getCount() {
            return shown.size();
        }

        @Override
        public Object getItem(int i) {
            return shown.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public View getView(int i, View convert, ViewGroup parent) {
            AppInfo a = shown.get(i);
            LPrefs.Look labelled = look;
            IconView v = new IconView(getContext(), labelled, a.label,
                    Icons.get(getContext(), a.cn, iconPx, look.shape), iconPx);
            v.setText(a.label);
            v.setLayoutParams(new GridView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(iconPx + 52 * d)));
            return v;
        }
    }
}
