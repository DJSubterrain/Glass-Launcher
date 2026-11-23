package com.glasslauncher;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** The all-apps panel: category tabs, search and Play Store buttons, and pages of apps. */
final class Drawer extends LinearLayout {
    interface Listener {
        void onLaunch(AppInfo app, View v);

        void onPickUp(AppInfo app, Bitmap icon);

        void onMenu(AppInfo app);

        void onPlay();

        void onClose();
    }

    /** The tab row only scrolls when it has been opened with the "…" button. */
    private static final class TabScroll extends HorizontalScrollView {
        boolean scrollable;

        TabScroll(Context c) {
            super(c);
            setHorizontalScrollBarEnabled(false);
        }

        @Override
        public boolean onInterceptTouchEvent(android.view.MotionEvent e) {
            return scrollable && super.onInterceptTouchEvent(e);
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent e) {
            return scrollable && super.onTouchEvent(e);
        }
    }

    private static final String ADD = "\u0000add";

    private final Listener listener;
    private final float d;
    private final TabScroll scroll;
    private final LinearLayout tabRow;
    private final TextView toggle;
    private final Workspace pager;
    private final DotsView dots;
    private final List<AppInfo> all = new ArrayList<>();
    private LPrefs.Look look;
    private Cats cats = new Cats();
    private String tab;            // null = the main Apps list
    private boolean expanded;
    private int builtW;
    private int builtH;
    private int iconSize;
    private final List<List<Object[]>> pageSlots = new ArrayList<>();
    private final List<Boolean> filled = new ArrayList<>();

    Drawer(Context c, Listener l) {
        super(c);
        listener = l;
        d = c.getResources().getDisplayMetrics().density;
        setOrientation(VERTICAL);

        LinearLayout header = new LinearLayout(c);
        header.setOrientation(HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        addView(header, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(52 * d)));

        scroll = new TabScroll(c);
        tabRow = new LinearLayout(c);
        tabRow.setOrientation(HORIZONTAL);
        tabRow.setGravity(Gravity.CENTER_VERTICAL);
        tabRow.setClipChildren(false);
        tabRow.setClipToPadding(false);
        scroll.setClipChildren(false);
        scroll.addView(tabRow, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        header.addView(scroll, new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        toggle = new TextView(c);
        toggle.setTextColor(0xFFFFFFFF);
        toggle.setTextSize(20);
        toggle.setGravity(Gravity.CENTER);
        toggle.setVisibility(GONE);
        toggle.setOnClickListener(v -> {
            expanded = !expanded;
            buildTabs();
        });
        header.addView(toggle, new LayoutParams(Math.round(40 * d), ViewGroup.LayoutParams.MATCH_PARENT));

        header.addView(iconButton(R.drawable.ic_search, "Search", v -> showSearch()),
                new LayoutParams(Math.round(48 * d), Math.round(48 * d)));
        header.addView(iconButton(R.drawable.ic_store, "Play Store", v -> listener.onPlay()),
                new LayoutParams(Math.round(48 * d), Math.round(48 * d)));

        View line = new View(c);
        line.setBackgroundColor(0x44FFFFFF);
        addView(line, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Math.round(d))));

        pager = new Workspace(c);
        pager.setListener(new Workspace.Listener() {
            @Override
            public void onSwipeDown() {
                listener.onClose();
            }

            @Override
            public void onScrolled() {
                updateDots();
            }
        });
        pager.addOnLayoutChangeListener((v, l1, t1, r1, b1, ol, ot, or, ob) -> {
            if (r1 - l1 != builtW || b1 - t1 != builtH) {
                post(this::buildPages);
            }
        });
        addView(pager, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        dots = new DotsView(c);
        addView(dots, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(20 * d)));
    }

    private ImageView iconButton(int res, String description, OnClickListener l) {
        ImageView v = new ImageView(getContext());
        v.setImageResource(res);
        v.setContentDescription(description);
        v.setPadding(Math.round(12 * d), Math.round(12 * d), Math.round(12 * d), Math.round(12 * d));
        v.setOnClickListener(l);
        return v;
    }

    void setApps(List<AppInfo> apps, LPrefs.Look look) {
        this.look = look;
        all.clear();
        all.addAll(apps);
        cats = Cats.load(getContext());
        if (tab != null && !cats.tabs().contains(tab)) {
            tab = null;
        }
        buildTabs();
        builtW = -1;
        buildPages();
    }

    void setInsets(int top, int bottom) {
        setPadding(0, top, 0, bottom);
    }

    /** Back to the main list, first page, when the drawer is closed. */
    void resetView() {
        if (tab != null || expanded) {
            tab = null;
            expanded = false;
            if (look != null) {
                buildTabs();
                buildPages();
            }
        }
        pager.setPageNow(0);
    }

    // ---------------------------------------------------------------- tabs

    private List<String> tabNames() {
        List<String> t = new ArrayList<>();
        t.add(null);
        t.addAll(cats.tabs());
        t.add(ADD);
        return t;
    }

    private void buildTabs() {
        if (look == null) {
            return;
        }
        tabRow.removeAllViews();
        List<String> names = tabNames();
        List<TextView> views = new ArrayList<>();
        int total = 0;
        for (String n : names) {
            TextView t = tabView(n);
            t.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED);
            total += t.getMeasuredWidth();
            views.add(t);
        }
        int screen = getResources().getDisplayMetrics().widthPixels;
        int avail = screen - Math.round((96 + 44) * d);
        boolean overflow = total > avail;
        if (overflow && !expanded) {
            int selected = names.indexOf(tab);
            int keep = views.size();
            while (total > avail && keep > 1) {
                int drop = keep - 1;
                if (drop == selected) {
                    drop--;
                }
                if (drop < 1 && selected != 0) {
                    break;
                }
                total -= views.get(drop).getMeasuredWidth();
                views.remove(drop);
                names.remove(drop);
                keep--;
            }
        }
        for (TextView t : views) {
            tabRow.addView(t);
        }
        scroll.scrollable = expanded;
        if (!expanded) {
            scroll.scrollTo(0, 0);
        }
        toggle.setVisibility(overflow ? VISIBLE : GONE);
        toggle.setText(expanded ? "‹" : "…");
        if (look.tabStyle == 2) {
            fold(names, views);
        }
    }

    /** Folded style: the tabs to the right of the current one are tucked behind it. */
    private void fold(List<String> names, List<TextView> views) {
        int sel = Math.max(0, names.indexOf(tab));
        float x = 0;
        float[] natural = new float[views.size()];
        for (int i = 0; i < views.size(); i++) {
            natural[i] = x;
            x += views.get(i).getMeasuredWidth();
        }
        float peek = 26 * d;
        for (int i = 0; i < views.size(); i++) {
            TextView t = views.get(i);
            if (i == sel) {
                t.setTranslationZ(12 * d);
            } else if (i > sel) {
                float desired = natural[sel] + views.get(sel).getMeasuredWidth() - 14 * d + (i - sel - 1) * peek;
                t.setTranslationX(desired - natural[i]);
                t.setAlpha(Math.max(0.35f, 1f - 0.18f * (i - sel)));
                t.setTranslationZ(Math.max(0f, 8 * d - (i - sel) * d));
            }
        }
    }

    private TextView tabView(final String name) {
        boolean sel = name == null ? tab == null : name.equals(tab);
        TextView t = new TextView(getContext());
        t.setText(name == null ? "Apps" : name.equals(ADD) ? "+" : name);
        t.setAllCaps(true);
        t.setSingleLine(true);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(look.tabSp);
        t.setTextColor(sel ? 0xFFFFFFFF : 0xB3FFFFFF);
        t.setTypeface(null, sel ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        t.setPadding(Math.round(14 * d), Math.round(8 * d), Math.round(14 * d), Math.round(8 * d));
        if (look.tabStyle == 0 && sel) {
            t.setPaintFlags(t.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        } else if (look.tabStyle == 1 && sel) {
            t.setBackground(new GlassDrawable(0xFFFFFFFF, 30, 18 * d, false, d));
        } else if (look.tabStyle == 2) {
            t.setBackground(new GlassDrawable(0xFF8E939C, sel ? 60 : 38, 18 * d, false, d));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (look.tabStyle != 0) {
            lp.setMargins(Math.round(3 * d), 0, Math.round(3 * d), 0);
        }
        t.setLayoutParams(lp);
        t.setOnClickListener(v -> {
            if (ADD.equals(name)) {
                newCategory();
            } else {
                tab = name;
                buildTabs();
                pager.setPageNow(0);
                buildPages();
            }
        });
        if (name != null && !ADD.equals(name)) {
            t.setOnLongClickListener(v -> {
                categoryMenu(name);
                return true;
            });
        }
        return t;
    }

    // ---------------------------------------------------------------- pages

    private List<AppInfo> listForTab() {
        List<AppInfo> out = new ArrayList<>();
        for (AppInfo a : all) {
            Cats.Assign as = cats.of(a.cn);
            if (tab == null ? (as == null || !as.hidden) : (as != null && tab.equals(as.cat))) {
                out.add(a);
            }
        }
        return out;
    }

    private void updateDots() {
        if (pager.getWidth() > 0) {
            fillAround(pager.nearestPage());
            dots.set(pager.getPageCount(), pager.getScrollX() / (float) pager.getWidth());
        }
    }

    private void buildPages() {
        if (look == null) {
            return;
        }
        int w = pager.getWidth();
        int h = pager.getHeight();
        if (w == 0 || h == 0) {
            return;
        }
        builtW = w;
        builtH = h;
        int keep = pager.getChildCount() > 0 ? pager.getCurrentPage() : 0;
        int cols = look.drawerCols;
        int rows = look.drawerRows;
        List<AppInfo> apps = listForTab();
        List<AppInfo> pinned = tab == null && look.pinned ? Usage.top(getContext(), all, cols) : new ArrayList<>();
        List<Object> list = new ArrayList<>();
        if (tab == null) {
            for (String f : cats.folderList()) {
                if (!membersOf(f).isEmpty()) {
                    list.add(f);
                }
            }
        }
        list.addAll(apps);

        float cellW = w / (float) cols;
        float cellH = h / (float) rows;
        float labelH = look.labelsDrawer ? look.labelSpDrawer * d * 1.3f + 12 * d : 14 * d;
        int px = Math.min(Math.round(52 * d * look.iconPctDrawer / 100f), Math.round(cellW * 0.82f));
        px = Math.max(Math.round(24 * d), Math.min(px, Math.round(cellH - labelH - 8 * d)));

        pager.removeAllViews();
        pageSlots.clear();
        filled.clear();
        iconSize = px;
        int idx = 0;
        int page = 0;
        while (idx < list.size() || page == 0) {
            CellLayout cl = new CellLayout(getContext(), cols, rows);
            List<Object[]> slots = new ArrayList<>();
            int startRow = 0;
            if (page == 0 && !pinned.isEmpty()) {
                for (int i = 0; i < pinned.size(); i++) {
                    slots.add(new Object[]{pinned.get(i), i, 0});
                }
                cl.setDividerAfterRow(0);
                startRow = 1;
            }
            int cap = (rows - startRow) * cols;
            for (int i = 0; i < cap && idx < list.size(); i++, idx++) {
                slots.add(new Object[]{list.get(idx), i % cols, startRow + i / cols});
            }
            pageSlots.add(slots);
            filled.add(false);
            pager.addView(cl, new ViewGroup.LayoutParams(-1, -1));
            page++;
        }
        pager.setPageNow(Math.min(keep, page - 1));
        fillAround(pager.getCurrentPage());
        updateDots();
        warmIcons(list, px);
    }

    /** Icons are only made for the page on screen and its neighbours, which keeps the drawer quick to open. */
    private void fillAround(int p) {
        for (int i = Math.max(0, p - 1); i <= Math.min(pager.getPageCount() - 1, p + 2); i++) {
            if (i < filled.size() && !filled.get(i)) {
                filled.set(i, true);
                CellLayout cl = (CellLayout) pager.pageView(i);
                for (Object[] sl : pageSlots.get(i)) {
                    View iv = sl[0] instanceof AppInfo ? iconFor((AppInfo) sl[0], iconSize)
                            : folderTile((String) sl[0], iconSize);
                    cl.addView(iv, new CellLayout.LP((Integer) sl[1], (Integer) sl[2], 1, 1));
                }
            }
        }
    }

    private int warmGeneration;

    /**
     * Makes every icon of the list on a background thread, so that when a page first comes into view its icons
     * are already in the cache and the swipe does not have to wait for them.
     */
    private void warmIcons(final List<Object> list, final int px) {
        final int gen = ++warmGeneration;
        final Context c = getContext().getApplicationContext();
        final int shape = look.shape;
        final String pack = look.packDrawer;
        final List<Object> copy = new ArrayList<>(list);
        Thread t = new Thread(() -> {
            for (Object o : copy) {
                if (gen != warmGeneration) {
                    return;
                }
                if (o instanceof AppInfo) {
                    try {
                        Icons.get(c, ((AppInfo) o).cn, px, shape, pack);
                    } catch (RuntimeException ignored) {
                        // that icon is made on demand instead
                    }
                }
            }
        }, "icon-warm");
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private List<AppInfo> membersOf(String folder) {
        List<AppInfo> out = new ArrayList<>();
        for (AppInfo a : all) {
            Cats.Assign as = cats.of(a.cn);
            if (as != null && folder.equals(as.cat)) {
                out.add(a);
            }
        }
        return out;
    }

    private View folderTile(final String name, int px) {
        List<String> keys = new ArrayList<>();
        for (AppInfo a : membersOf(name)) {
            keys.add(a.cn.getPackageName() + "/" + a.cn.getClassName());
        }
        Bitmap bmp = FolderUi.icon(getContext(), keys, px, look.shape, look.packDrawer);
        final IconView v = new IconView(getContext(), look.labelsDrawer, look.labelSpDrawer, look.boldDrawer,
                look.labelCol, name, bmp, px);
        v.setOnClickListener(x -> showFolder(name, v));
        v.setOnLongClickListener(x -> {
            categoryMenu(name);
            return true;
        });
        return v;
    }

    private FrameLayout folderLayer;
    private View folderPanel;
    private View folderTile;

    /** Opens a folder as a dark panel that grows out of its tile, like Nova's. */
    private void showFolder(String name, View tile) {
        if (folderLayer != null) {
            return;
        }
        final Context c = getContext();
        final List<AppInfo> apps = membersOf(name);
        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        int cols = 4;
        int px = Math.round(46 * d);
        LinearLayout grid = new LinearLayout(c);
        grid.setOrientation(VERTICAL);
        int pad = Math.round(10 * d);
        grid.setPadding(pad, pad, pad, pad);
        LinearLayout row = null;
        for (int i = 0; i < apps.size(); i++) {
            if (i % cols == 0) {
                row = new LinearLayout(c);
                grid.addView(row, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            final AppInfo a = apps.get(i);
            final Bitmap bmp = Icons.get(c, a.cn, px, look.shape, look.packDrawer);
            final IconView v = new IconView(c, true, 11, false, 0xFFFFFFFF, a.label, bmp, px);
            v.setOnClickListener(x -> {
                closeFolder(false);
                listener.onLaunch(a, v);
            });
            v.setOnLongClickListener(x -> {
                closeFolder(false);
                listener.onPickUp(a, bmp);
                return true;
            });
            row.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        android.widget.ScrollView sv = new android.widget.ScrollView(c);
        sv.addView(grid);
        sv.setBackground(new GlassDrawable(0xFF000000, 88, 22 * d, false, d));
        int width = Math.round(sw * 0.94f);
        int maxH = Math.round(sh * 0.5f);
        sv.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED);
        int height = Math.min(sv.getMeasuredHeight(), maxH);

        int[] loc = new int[2];
        tile.getLocationOnScreen(loc);
        final FrameLayout layer = new FrameLayout(c);
        layer.setClickable(true);
        layer.setOnClickListener(x -> closeFolder(true));
        FrameLayout content = (FrameLayout) ((android.app.Activity) c).findViewById(android.R.id.content);
        int[] cl = new int[2];
        content.getLocationOnScreen(cl);
        int top = loc[1] + tile.getHeight() + Math.round(6 * d);
        if (top + height > sh - Math.round(24 * d)) {
            top = Math.max(Math.round(48 * d), loc[1] - height - Math.round(6 * d));
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(width, height);
        lp.leftMargin = (sw - width) / 2 - cl[0];
        lp.topMargin = top - cl[1];
        sv.setClickable(true);
        layer.addView(sv, lp);
        content.addView(layer, new FrameLayout.LayoutParams(-1, -1));
        folderLayer = layer;
        folderPanel = sv;
        folderTile = tile;
        // start exactly over the tile and grow to the panel
        float tcx = loc[0] + tile.getWidth() / 2f;
        float tcy = loc[1] + tile.getHeight() / 2f;
        float pcx = lp.leftMargin + cl[0] + width / 2f;
        float pcy = lp.topMargin + cl[1] + height / 2f;
        sv.setPivotX(width / 2f);
        sv.setPivotY(height / 2f);
        sv.setScaleX(Math.max(0.05f, tile.getWidth() / (float) width));
        sv.setScaleY(Math.max(0.05f, tile.getHeight() / (float) height));
        sv.setTranslationX(tcx - pcx);
        sv.setTranslationY(tcy - pcy);
        sv.setAlpha(0f);
        tile.animate().alpha(0f).setDuration(120).start();
        sv.animate().scaleX(1f).scaleY(1f).translationX(0f).translationY(0f).alpha(1f)
                .setDuration(240).setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
    }

    /** Folds the open folder back into its tile. Returns true if one was open. */
    boolean closeFolder(boolean animate) {
        final FrameLayout layer = folderLayer;
        if (layer == null) {
            return false;
        }
        folderLayer = null;
        final View tile = folderTile;
        final View panel = folderPanel;
        folderTile = null;
        folderPanel = null;
        final Runnable gone = () -> {
            if (layer.getParent() instanceof ViewGroup) {
                ((ViewGroup) layer.getParent()).removeView(layer);
            }
            if (tile != null) {
                tile.setAlpha(1f);
            }
        };
        if (!animate || panel == null || tile == null || !tile.isAttachedToWindow()) {
            gone.run();
            return true;
        }
        int[] loc = new int[2];
        tile.getLocationOnScreen(loc);
        int[] pl = new int[2];
        panel.getLocationOnScreen(pl);
        float dx = (loc[0] + tile.getWidth() / 2f) - (pl[0] + panel.getWidth() / 2f);
        float dy = (loc[1] + tile.getHeight() / 2f) - (pl[1] + panel.getHeight() / 2f);
        layer.setClickable(false);
        tile.animate().alpha(1f).setDuration(200).start();
        panel.animate().scaleX(Math.max(0.05f, tile.getWidth() / (float) panel.getWidth()))
                .scaleY(Math.max(0.05f, tile.getHeight() / (float) panel.getHeight()))
                .translationX(dx).translationY(dy).alpha(0f)
                .setDuration(200).setInterpolator(new android.view.animation.AccelerateInterpolator(1.4f))
                .withEndAction(gone).start();
        return true;
    }

    private View iconFor(final AppInfo a, int px) {
        Bitmap bmp = Icons.get(getContext(), a.cn, px, look.shape, look.packDrawer);
        final IconView v = new IconView(getContext(), look.labelsDrawer, look.labelSpDrawer, look.boldDrawer,
                look.labelCol, a.label, bmp, px);
        v.setOnClickListener(x -> listener.onLaunch(a, v));
        v.setOnLongClickListener(x -> {
            listener.onPickUp(a, bmp);
            return true;
        });
        return v;
    }

    // ---------------------------------------------------------------- search

    /** Opens the search box (used by the search gesture). */
    void openSearch() {
        showSearch();
    }

    private void showSearch() {
        final Context c = getContext();
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(VERTICAL);
        int pad = Math.round(16 * d);
        box.setPadding(pad, pad / 2, pad, 0);
        final EditText input = new EditText(c);
        input.setHint("Search apps");
        input.setSingleLine(true);
        box.addView(input);
        final List<AppInfo> shown = new ArrayList<>(all);
        final ArrayAdapter<AppInfo> ad = new ArrayAdapter<AppInfo>(c, 0, shown) {
            @Override
            public View getView(int i, View convert, ViewGroup parent) {
                AppInfo a = shown.get(i);
                TextView t = new TextView(c);
                t.setText(a.label);
                t.setTextSize(16);
                t.setGravity(Gravity.CENTER_VERTICAL);
                t.setPadding(0, Math.round(8 * d), 0, Math.round(8 * d));
                int px = Math.round(40 * d);
                BitmapDrawable bd = new BitmapDrawable(c.getResources(),
                        Icons.get(c, a.cn, px, look.shape, look.packDrawer));
                bd.setBounds(0, 0, px, px);
                t.setCompoundDrawables(bd, null, null, null);
                t.setCompoundDrawablePadding(Math.round(14 * d));
                return t;
            }
        };
        ListView list = new ListView(c);
        list.setAdapter(ad);
        box.addView(list, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(300 * d)));
        final AlertDialog dlg = new AlertDialog.Builder(c, android.R.style.Theme_Material_Dialog_Alert)
                .setView(box).create();
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c2) { }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c2) { }

            @Override
            public void afterTextChanged(Editable s) {
                String q = s.toString().trim().toLowerCase();
                shown.clear();
                for (AppInfo a : all) {
                    if (q.isEmpty() || a.lower.contains(q)) {
                        shown.add(a);
                    }
                }
                ad.notifyDataSetChanged();
            }
        });
        list.setOnItemClickListener((p, v, pos, id) -> {
            dlg.dismiss();
            listener.onLaunch(shown.get(pos), Drawer.this);
        });
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            AppInfo a = shown.get(pos);
            dlg.dismiss();
            listener.onMenu(a);
            return true;
        });
        input.setOnEditorActionListener((v, actionId, ev) -> {
            if (!shown.isEmpty()) {
                dlg.dismiss();
                listener.onLaunch(shown.get(0), Drawer.this);
            }
            return true;
        });
        dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dlg.show();
        input.requestFocus();
        input.postDelayed(() -> {
            android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                    c.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
            }
        }, 150);
    }

    // ---------------------------------------------------------------- categories

    private AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(getContext(), android.R.style.Theme_Material_Dialog_Alert);
    }

    private void askName(String title, String initial, final java.util.function.Consumer<String> done) {
        final EditText in = new EditText(getContext());
        in.setSingleLine(true);
        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        in.setText(initial);
        in.setSelection(initial.length());
        dialog().setTitle(title).setView(in)
                .setPositiveButton("OK", (dd, w) -> done.accept(in.getText().toString()))
                .setNegativeButton("Cancel", null).show();
    }

    private void newCategory() {
        askName("New category", "", name -> dialog().setTitle("Show \"" + name.trim() + "\" as")
                .setItems(new String[]{"A tab along the top", "A folder in the Apps list"}, (dd, which) -> {
                    if (cats.add(name)) {
                        if (which == 1) {
                            cats.folders.add(name.trim());
                        }
                        cats.save(getContext());
                        tab = which == 1 ? null : name.trim();
                        expanded = false;
                        buildTabs();
                        buildPages();
                    }
                }).show());
    }

    private void categoryMenu(final String name) {
        dialog().setTitle(name).setItems(new String[]{"Rename", "Delete"}, (dd, which) -> {
            if (which == 0) {
                askName("Rename category", name, now -> {
                    cats.rename(name, now);
                    cats.save(getContext());
                    if (name.equals(tab)) {
                        tab = now.trim();
                    }
                    buildTabs();
                    buildPages();
                });
            } else {
                dialog().setTitle("Delete \"" + name + "\"?")
                        .setMessage("The apps in it go back to the main list.")
                        .setPositiveButton("Delete", (d2, w) -> {
                            cats.delete(name);
                            cats.save(getContext());
                            if (name.equals(tab)) {
                                tab = null;
                            }
                            buildTabs();
                            buildPages();
                        })
                        .setNegativeButton("Cancel", null).show();
            }
        }).show();
    }

    /** Lets the user pick a category for an app, and whether it also stays in the main list. */
    /** One tap to file an app under a tab or folder (the full dialog is behind "More options"). */
    void quickCategory(final AppInfo app) {
        final Context c = getContext();
        final Cats.Assign cur = cats.of(app.cn);
        final List<String> labels = new ArrayList<>();
        final List<String> values = new ArrayList<>();     // null = none, "" = more options
        for (String n : cats.names) {
            boolean here = cur != null && cur.cat.equals(n);
            labels.add(n + (cats.isFolder(n) ? "  (folder)" : "  (tab)") + (here ? "   \u2713" : ""));
            values.add(n);
        }
        if (cur != null) {
            labels.add("Take out of its folder or tab");
            values.add(null);
        }
        labels.add("More options\u2026");
        values.add("");
        dialog().setTitle("Add " + app.label + " to").setItems(labels.toArray(new String[0]), (dd, which) -> {
            String v = values.get(which);
            if ("".equals(v)) {
                showCategoryDialog(app);
                return;
            }
            // an app in a folder leaves the main list (as in Nova); an app in a tab stays in it
            cats.set(app.cn, v, v != null && cats.isFolder(v));
            cats.save(c);
            buildTabs();
            buildPages();
        }).setNegativeButton("Cancel", null).show();
    }

    void showCategoryDialog(final AppInfo app) {
        final Context c = getContext();
        final Cats.Assign cur = cats.of(app.cn);
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(VERTICAL);
        int pad = Math.round(20 * d);
        box.setPadding(pad, pad / 2, pad, 0);
        final RadioGroup g = new RadioGroup(c);
        final List<String> options = new ArrayList<>();
        options.add(null);
        options.addAll(cats.names);
        for (int i = 0; i < options.size(); i++) {
            RadioButton rb = new RadioButton(c);
            rb.setId(i + 1);
            rb.setText(options.get(i) == null ? "No category (main list only)"
                    : options.get(i) + (cats.isFolder(options.get(i)) ? "  (folder)" : ""));
            g.addView(rb);
            if ((options.get(i) == null && cur == null) || (cur != null && cur.cat.equals(options.get(i)))) {
                rb.setChecked(true);
            }
        }
        box.addView(g);
        final EditText fresh = new EditText(c);
        fresh.setHint("Or make a new category");
        fresh.setSingleLine(true);
        box.addView(fresh);
        final CheckBox asFolder = new CheckBox(c);
        asFolder.setText("Make the new one a folder, not a tab");
        box.addView(asFolder);
        final CheckBox also = new CheckBox(c);
        also.setText("Also show in the main Apps list");
        also.setChecked(cur == null || !cur.hidden);
        box.addView(also);
        android.widget.ScrollView sv = new android.widget.ScrollView(c);
        sv.addView(box);
        dialog().setTitle(app.label).setView(sv)
                .setPositiveButton("Save", (dd, w) -> {
                    String chosen = options.get(Math.max(0, g.getCheckedRadioButtonId() - 1));
                    String typed = fresh.getText().toString().trim();
                    if (!typed.isEmpty() && cats.add(typed)) {
                        chosen = typed;
                        if (asFolder.isChecked()) {
                            cats.folders.add(typed);
                        }
                    } else if (!typed.isEmpty() && cats.names.contains(typed)) {
                        chosen = typed;
                    }
                    cats.set(app.cn, chosen, chosen != null && !also.isChecked());
                    cats.save(c);
                    buildTabs();
                    buildPages();
                })
                .setNegativeButton("Cancel", null).show();
    }
}
