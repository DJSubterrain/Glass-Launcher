package com.glasslauncher;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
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
import android.widget.ScrollView;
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

    /** The vertical drawer: scrolls up and down; a pull down from the top closes it, a swipe sideways changes tab. */
    private final class VScroll extends ScrollView {
        private float downX;
        private float downY;
        private boolean atTop;

        VScroll(Context c) {
            super(c);
            setVerticalScrollBarEnabled(false);
            setOverScrollMode(OVER_SCROLL_NEVER);
            setFillViewport(false);
        }

        @Override
        public boolean dispatchTouchEvent(android.view.MotionEvent e) {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    downX = e.getX();
                    downY = e.getY();
                    atTop = getScrollY() <= 0;
                    break;
                case android.view.MotionEvent.ACTION_UP: {
                    float dx = e.getX() - downX;
                    float dy = e.getY() - downY;
                    if (atTop && getScrollY() <= 0 && dy > 110 * d && dy > 1.5f * Math.abs(dx)) {
                        listener.onClose();
                    } else if (Math.abs(dx) > 80 * d && Math.abs(dx) > 1.5f * Math.abs(dy)) {
                        switchTab(dx < 0 ? 1 : -1);
                    }
                    break;
                }
                default:
                    break;
            }
            return super.dispatchTouchEvent(e);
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
    private final VScroll vscroll;                 // the vertical layout: one long scrolling grid
    private CellLayout vgrid;
    private float vCellH;
    private int vVisRows = 6;
    private boolean vertical;
    private final List<List<Object[]>> rowSlots = new ArrayList<>();
    private boolean[] rowFilled = new boolean[0];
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

        eye = iconButton(R.drawable.ic_eye, "Hidden apps", v -> Lock.require(activity(), this::showHidden));
        eye.setVisibility(LPrefs.get(c).getBoolean(LPrefs.K_HIDDEN_ON, true) ? VISIBLE : GONE);
        header.addView(eye, new LayoutParams(Math.round(48 * d), Math.round(48 * d)));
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
            public void onSwipeLeft() {
                switchTab(1);
            }

            @Override
            public void onSwipeRight() {
                switchTab(-1);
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
        pagerBox = new FrameLayout(c);
        pagerBox.setClipChildren(false);
        pagerBox.addView(pager, new FrameLayout.LayoutParams(-1, -1));
        vscroll = new VScroll(c);
        vscroll.setVisibility(GONE);
        vscroll.setOnScrollChangeListener((v, sx, sy, ox, oy) -> fillRows());
        pagerBox.addView(vscroll, new FrameLayout.LayoutParams(-1, -1));
        pagerBox.addOnLayoutChangeListener((v, l1, t1, r1, b1, ol, ot, or, ob) -> {
            if (vertical && (r1 - l1 != builtW || b1 - t1 - pagerBox.getPaddingTop() != builtH)) {
                post(this::buildPages);
            }
        });
        letterBar = new LetterBar(c);
        letterBar.setVisibility(GONE);
        pagerBox.addView(letterBar, new FrameLayout.LayoutParams(Math.round(44 * d), -1, Gravity.END));
        addView(pagerBox, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        dots = new DotsView(c);
        addView(dots, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(20 * d)));
    }

    private ImageView eye;
    private final FrameLayout pagerBox;
    private final LetterBar letterBar;
    private final java.util.LinkedHashMap<Character, Integer> letterPage = new java.util.LinkedHashMap<>();
    private final java.util.HashMap<String, Long> installed = new java.util.HashMap<>();

    /** A strip of letters down the right edge; touching one jumps to the first app starting with it. */
    private final class LetterBar extends View {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private List<Character> letters = new ArrayList<>();
        private int active = -1;
        private float focus = -1f;        // where the finger is along the letters, as a position between them (-1 = not held)

        LetterBar(Context c) {
            super(c);
            p.setTextAlign(android.graphics.Paint.Align.CENTER);
            p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        }

        void setLetters(List<Character> l) {
            letters = l;
            active = -1;
            focus = -1f;
            invalidate();
        }

        @Override
        protected void onDraw(android.graphics.Canvas cv) {
            int n = letters.size();
            if (n == 0) {
                return;
            }
            float step = Math.min(getHeight() / (float) n, 22 * d);
            float top = (getHeight() - step * n) / 2f;
            float base = Math.min(11 * d, step * 0.62f);
            float rest = getWidth() - 13 * d;               // where the letters sit when nothing is held
            // the held letter swells and the ones either side of it settle back to normal size, like a bulge
            final float reach = 3.2f;
            for (int pass = 0; pass < 2; pass++) {
                for (int i = 0; i < n; i++) {
                    if ((i == active) != (pass == 1)) {
                        continue;                            // the held letter is drawn last, on top
                    }
                    float k = 0f;
                    if (focus >= 0f) {
                        float dist = Math.abs(i - focus);
                        if (dist < reach) {
                            k = 0.5f + 0.5f * (float) Math.cos(Math.PI * dist / reach);
                        }
                    }
                    p.setTextSize(base * (1f + 1.2f * k));
                    p.setColor(i == active ? Skin.accent(getContext()) | 0xFF000000 : 0xCCFFFFFF);
                    float x = rest - 9 * d * k;              // the bulge also leans out to the left
                    cv.drawText(String.valueOf(letters.get(i)), x,
                            top + step * i + step / 2f + p.getTextSize() * 0.35f, p);
                }
            }
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent e) {
            int n = letters.size();
            if (n == 0) {
                return false;
            }
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                case android.view.MotionEvent.ACTION_MOVE:
                    if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN && e.getX() < getWidth() - 26 * d) {
                        return false;       // the extra width is only room for the swollen letter, not for touches
                    }
                    getParent().requestDisallowInterceptTouchEvent(true);
                    float step = Math.min(getHeight() / (float) n, 22 * d);
                    float top = (getHeight() - step * n) / 2f;
                    focus = Math.max(0f, Math.min(n - 1f, (e.getY() - top) / step - 0.5f));
                    int i = Math.max(0, Math.min(n - 1, (int) ((e.getY() - top) / step)));
                    invalidate();
                    if (i != active) {
                        active = i;
                        Integer pg = letterPage.get(letters.get(i));
                        if (pg != null && vertical) {
                            vscroll.scrollTo(0, Math.round(pg * vCellH));
                            fillRows();
                            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                        } else if (pg != null && pg < pager.getPageCount()) {
                            pager.setPageNow(pg);
                            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                        }
                    }
                    return true;
                default:
                    active = -1;
                    focus = -1f;
                    invalidate();
                    return true;
            }
        }
    }

    /** Swiping past the last (or first) page moves to the next (or previous) tab. */
    private void switchTab(int dir) {
        if (look == null || !look.tabSwipe) {
            return;
        }
        List<String> names = tabNames();
        names.remove(ADD);
        int i = names.indexOf(tab) + dir;
        if (i < 0 || i >= names.size()) {
            return;
        }
        tab = names.get(i);
        buildTabs();
        toStart();
        buildPages();
    }

    /** Back to the first page (or the top of the list). */
    private void toStart() {
        pager.setPageNow(0);
        vscroll.scrollTo(0, 0);
    }

    private void sortApps(List<AppInfo> apps) {
        switch (look.drawerSort) {
            case 1:
                java.util.Collections.reverse(apps);
                break;
            case 2:
            case 4:
                if (installed.isEmpty()) {
                    android.content.pm.PackageManager pm = getContext().getPackageManager();
                    for (AppInfo a : apps) {
                        String pkg = a.cn.getPackageName();
                        if (!installed.containsKey(pkg)) {
                            try {
                                installed.put(pkg, pm.getPackageInfo(pkg, 0).firstInstallTime);
                            } catch (Exception e) {
                                installed.put(pkg, 0L);
                            }
                        }
                    }
                }
                final boolean oldestFirst = look.drawerSort == 4;
                java.util.Collections.sort(apps, (x, y) -> {
                    Long lx = installed.get(x.cn.getPackageName());
                    Long ly = installed.get(y.cn.getPackageName());
                    long a = lx == null ? 0 : lx;
                    long b = ly == null ? 0 : ly;
                    return oldestFirst ? Long.compare(a, b) : Long.compare(b, a);
                });
                break;
            case 3:
                try {
                    final org.json.JSONObject o = new org.json.JSONObject(LPrefs.get(getContext()).getString(LPrefs.K_USAGE, "{}"));
                    java.util.Collections.sort(apps, (x, y) ->
                            o.optInt(y.cn.flattenToString(), 0) - o.optInt(x.cn.flattenToString(), 0));
                } catch (Exception ignored) {
                    // keep the alphabetical order
                }
                break;
            default:
                break;
        }
    }

    private static char letterOf(AppInfo a) {
        char c = a.lower.isEmpty() ? '#' : Character.toUpperCase(a.lower.charAt(0));
        return Character.isLetter(c) ? c : '#';
    }

    private android.app.Activity activity() {
        Context c = getContext();
        while (c instanceof android.content.ContextWrapper) {
            if (c instanceof android.app.Activity) {
                return (android.app.Activity) c;
            }
            c = ((android.content.ContextWrapper) c).getBaseContext();
        }
        return null;
    }

    private ImageView iconButton(int res, String description, OnClickListener l) {
        ImageView v = new ImageView(getContext());
        v.setImageResource(res);
        v.setContentDescription(description);
        v.setPadding(Math.round(12 * d), Math.round(12 * d), Math.round(12 * d), Math.round(12 * d));
        v.setOnClickListener(l);
        return v;
    }

    private String builtSignature = "";

    /** Everything the drawer's pages are made from, so an unchanged drawer is not built again. */
    private String signature(List<AppInfo> apps, LPrefs.Look look) {
        StringBuilder sb = new StringBuilder(apps.size() * 24 + 256);
        sb.append(look.rev).append('|');
        for (AppInfo a : apps) {
            sb.append(a.cn.flattenToShortString()).append(':').append(a.label).append(';');
        }
        for (java.util.Map.Entry<String, ?> e : LPrefs.get(getContext()).getAll().entrySet()) {
            String k = e.getKey();
            if (k.startsWith("icon_") || k.startsWith("name_") || k.equals(LPrefs.K_USAGE) || k.equals(LPrefs.K_CATS)) {
                sb.append(k).append('=').append(e.getValue()).append(';');
            }
        }
        return sb.toString();
    }

    void setApps(List<AppInfo> apps, LPrefs.Look look) {
        this.look = look;
        String sig = signature(apps, look);
        if (sig.equals(builtSignature) && (pager.getChildCount() > 0 || vscroll.getChildCount() > 0)) {
            return;                     // nothing the drawer shows has changed
        }
        builtSignature = sig;
        installed.clear();
        pagerBox.setPadding(0, Math.round(look.drawerTop * d), 0, 0);
        if (eye != null) {
            eye.setVisibility(LPrefs.get(getContext()).getBoolean(LPrefs.K_HIDDEN_ON, true) ? VISIBLE : GONE);
        }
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
        toStart();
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
                toStart();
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

    private boolean wantsVertical() {
        return LPrefs.get(getContext()).getInt(LPrefs.K_DRAWER_DIR, 0) == 1;
    }

    private int vint(String key, int def, int min, int max) {
        return LPrefs.clamp(LPrefs.get(getContext()).getInt(key, def), min, max);
    }

    /** The vertical drawer: every app in one long grid, made a screenful at a time. */
    private void buildScroll() {
        int w = pagerBox.getWidth();
        int h = pagerBox.getHeight() - pagerBox.getPaddingTop();
        if (w == 0 || h <= 0) {
            return;
        }
        android.content.SharedPreferences pr = LPrefs.get(getContext());
        builtW = w;
        builtH = h;
        int cols = vint(LPrefs.K_VD_COLS, 4, 3, 6);
        int visRows = vint(LPrefs.K_VD_ROWS, 6, 3, 10);
        int pct = vint(LPrefs.K_VD_ICON, 100, 40, 200);
        boolean labels = pr.getBoolean(LPrefs.K_VD_LABELS, true);
        int sp = vint(LPrefs.K_VD_LABEL_SP, 12, 8, 18);
        boolean bold = pr.getBoolean(LPrefs.K_VD_BOLD, false);
        int keepY = vscroll.getChildCount() > 0 ? vscroll.getScrollY() : 0;

        List<AppInfo> apps = listForTab();
        sortApps(apps);
        List<AppInfo> pinned = tab == null && look.pinned ? Usage.top(getContext(), all, cols) : new ArrayList<>();
        List<AppInfo> work = tab == null ? Profiles.workRow(getContext(), all, cols) : new ArrayList<AppInfo>();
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
        float cellH = h / (float) visRows;
        float labelH = labels ? sp * d * 1.3f + 12 * d : 14 * d;
        int px = Math.min(Math.round(52 * d * pct / 100f), Math.round(cellW * 0.82f));
        px = Math.max(Math.round(24 * d), Math.min(px, Math.round(cellH - labelH - 8 * d)));
        vCellH = cellH;
        vVisRows = visRows;
        iconSize = px;
        vLabels = labels;
        vLabelSp = sp;
        vBold = bold;

        int workRows = work.isEmpty() ? 0 : 1;          // the work apps sit in a row above the most used ones
        int startRow = workRows + (pinned.isEmpty() ? 0 : 1);
        int bodyRows = (list.size() + cols - 1) / cols;
        int totalRows = Math.max(visRows, startRow + bodyRows);
        vgrid = new CellLayout(getContext(), cols, totalRows);
        rowSlots.clear();
        for (int r = 0; r < totalRows; r++) {
            rowSlots.add(new ArrayList<Object[]>());
        }
        rowFilled = new boolean[totalRows];
        letterPage.clear();
        for (int i = 0; i < work.size(); i++) {
            rowSlots.get(0).add(new Object[]{work.get(i), i, 0});
        }
        for (int i = 0; i < pinned.size(); i++) {
            rowSlots.get(workRows).add(new Object[]{pinned.get(i), i, workRows});
        }
        if (startRow > 0) {
            vgrid.setDividerAfterRow(startRow - 1);
        }
        for (int i = 0; i < list.size(); i++) {
            Object o = list.get(i);
            int row = startRow + i / cols;
            if (o instanceof AppInfo && !letterPage.containsKey(letterOf((AppInfo) o))) {
                letterPage.put(letterOf((AppInfo) o), row);
            }
            rowSlots.get(row).add(new Object[]{o, i % cols, row});
        }
        vscroll.removeAllViews();
        // a ScrollView measures its child without a height limit, so the grid sits in a box that insists on its full height
        final int fullH = Math.round(totalRows * cellH);
        FrameLayout tall = new FrameLayout(getContext()) {
            @Override
            protected void onMeasure(int wSpec, int hSpec) {
                super.onMeasure(wSpec, android.view.View.MeasureSpec.makeMeasureSpec(fullH, android.view.View.MeasureSpec.EXACTLY));
            }
        };
        tall.addView(vgrid, new FrameLayout.LayoutParams(-1, -1));
        vscroll.addView(tall, new ViewGroup.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT));

        List<Character> letters = new ArrayList<>(letterPage.keySet());
        java.util.Collections.sort(letters);
        if (letters.remove(Character.valueOf('#'))) {
            letters.add('#');
        }
        if (look.drawerSort == 1) {
            java.util.Collections.reverse(letters);
        }
        boolean showBar = look.alphaBar && look.drawerSort <= 1 && letters.size() > 1;
        letterBar.setVisibility(showBar ? VISIBLE : GONE);
        letterBar.setLetters(showBar ? letters : new ArrayList<Character>());
        vscroll.post(() -> {
            vscroll.scrollTo(0, keepY);
            fillRows();
        });
        fillRows();
        warmIcons(list, px);
    }

    private boolean vLabels = true;
    private int vLabelSp = 12;
    private boolean vBold;

    /** Icons are made only for the rows on screen and a few either side, which keeps the drawer quick to open. */
    private void fillRows() {
        if (!vertical || vgrid == null || vCellH <= 0) {
            return;
        }
        int first = (int) (vscroll.getScrollY() / vCellH);
        for (int r = Math.max(0, first - 2); r <= Math.min(rowSlots.size() - 1, first + vVisRows + 3); r++) {
            if (rowFilled[r]) {
                continue;
            }
            rowFilled[r] = true;
            for (Object[] sl : rowSlots.get(r)) {
                View iv = sl[0] instanceof AppInfo ? iconFor((AppInfo) sl[0], iconSize)
                        : folderTile((String) sl[0], iconSize);
                vgrid.addView(iv, new CellLayout.LP((Integer) sl[1], (Integer) sl[2], 1, 1));
            }
        }
    }

    private void buildPages() {
        if (look == null) {
            return;
        }
        vertical = wantsVertical();
        pager.setVisibility(vertical ? GONE : VISIBLE);
        vscroll.setVisibility(vertical ? VISIBLE : GONE);
        dots.setVisibility(vertical ? GONE : VISIBLE);
        if (vertical) {
            pager.removeAllViews();
            buildScroll();
            return;
        }
        vscroll.removeAllViews();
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
        sortApps(apps);
        List<AppInfo> pinned = tab == null && look.pinned ? Usage.top(getContext(), all, cols) : new ArrayList<>();
        List<AppInfo> work = tab == null ? Profiles.workRow(getContext(), all, cols) : new ArrayList<AppInfo>();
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
        letterPage.clear();
        pageSlots.clear();
        filled.clear();
        iconSize = px;
        int idx = 0;
        int page = 0;
        while (idx < list.size() || page == 0) {
            CellLayout cl = new CellLayout(getContext(), cols, rows);
            List<Object[]> slots = new ArrayList<>();
            int startRow = 0;
            if (page == 0 && (!pinned.isEmpty() || !work.isEmpty())) {
                for (int i = 0; i < work.size(); i++) {
                    slots.add(new Object[]{work.get(i), i, 0});          // the work apps, then the most used ones, above the rest
                }
                startRow = work.isEmpty() ? 0 : 1;
                for (int i = 0; i < pinned.size(); i++) {
                    slots.add(new Object[]{pinned.get(i), i, startRow});
                }
                startRow += pinned.isEmpty() ? 0 : 1;
                cl.setDividerAfterRow(startRow - 1);
            }
            int cap = (rows - startRow) * cols;
            for (int i = 0; i < cap && idx < list.size(); i++, idx++) {
                Object o = list.get(idx);
                if (o instanceof AppInfo && !letterPage.containsKey(letterOf((AppInfo) o))) {
                    letterPage.put(letterOf((AppInfo) o), page);
                }
                slots.add(new Object[]{o, i % cols, startRow + i / cols});
            }
            pageSlots.add(slots);
            filled.add(false);
            pager.addView(cl, new ViewGroup.LayoutParams(-1, -1));
            page++;
        }
        List<Character> letters = new ArrayList<>(letterPage.keySet());
        java.util.Collections.sort(letters);
        if (letters.remove(Character.valueOf('#'))) {
            letters.add('#');
        }
        if (look.drawerSort == 1) {
            java.util.Collections.reverse(letters);
        }
        boolean showBar = look.alphaBar && look.drawerSort <= 1 && letters.size() > 1;
        letterBar.setVisibility(showBar ? VISIBLE : GONE);
        letterBar.setLetters(showBar ? letters : new ArrayList<Character>());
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
        List<String> pk = new ArrayList<>();
        for (AppInfo a : membersOf(name)) {
            pk.add(a.cn.getPackageName());
        }
        v.badgeFor(pk, look.notifDots);
        v.setGravity(Gravity.CENTER);          // centred in its cell, so the spacing above the first row matches the rest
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
        sv.setBackground(Skin.folderPanel(c, d, 30 * d));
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
        final IconView v = vertical
                ? new IconView(getContext(), vLabels, vLabelSp, vBold, look.labelCol, a.label, bmp, px)
                : new IconView(getContext(), look.labelsDrawer, look.labelSpDrawer, look.boldDrawer,
                        look.labelCol, a.label, bmp, px);
        v.badgeFor(java.util.Collections.singletonList(a.cn.getPackageName()), look.notifDots);
        v.setGravity(Gravity.CENTER);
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
        final android.content.SharedPreferences pr = LPrefs.get(c);
        final int pad = Math.round(16 * d);
        final android.app.Dialog dlg = new android.app.Dialog(c, android.R.style.Theme_Material_NoActionBar);
        android.view.Window win = dlg.getWindow();
        win.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x99000000));
        win.setStatusBarColor(0);
        win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        // a tap on the dimmed area closes the search; taps inside the panel do not
        FrameLayout root = new FrameLayout(c);
        root.setOnClickListener(v -> dlg.dismiss());
        final LinearLayout panel = new LinearLayout(c);
        panel.setOrientation(VERTICAL);
        panel.setBackground(Skin.panel(c, d, 28 * d));
        panel.setPadding(pad, pad, pad, pad / 2);
        panel.setClickable(true);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(-1, -1);
        plp.setMargins(Math.round(12 * d), Math.round(16 * d), Math.round(12 * d), Math.round(12 * d));
        root.addView(panel, plp);

        // the rounded search field
        LinearLayout field = new LinearLayout(c);
        field.setGravity(Gravity.CENTER_VERTICAL);
        android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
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
        input.setHint("Search apps");
        input.setHintTextColor(0x99FFFFFF);
        input.setTextColor(0xFFFFFFFF);
        input.setTextSize(18);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        input.setPadding(Math.round(12 * d), 0, Math.round(8 * d), 0);
        field.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        final TextView clear = glyph(c, "\u2715");
        clear.setVisibility(View.GONE);
        field.addView(clear, new LinearLayout.LayoutParams(Math.round(40 * d), Math.round(40 * d)));
        final TextView mode = glyph(c, "");
        field.addView(mode, new LinearLayout.LayoutParams(Math.round(40 * d), Math.round(40 * d)));
        panel.addView(field, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(60 * d)));

        final TextView caption = new TextView(c);
        caption.setTextSize(13);
        caption.setTextColor(0x99FFFFFF);
        caption.setPadding(Math.round(6 * d), Math.round(16 * d), 0, Math.round(6 * d));
        panel.addView(caption);

        // results: a list or a grid of icons with names (the person's choice), and a message when nothing matches
        final List<AppInfo> shown = new ArrayList<>();
        final String[] query = {""};
        final SearchAdapter listAd = new SearchAdapter(shown, query, false);
        final SearchAdapter gridAd = new SearchAdapter(shown, query, true);
        FrameLayout body = new FrameLayout(c);
        final ListView list = new ListView(c);
        list.setDivider(null);
        list.setSelector(new android.graphics.drawable.ColorDrawable(0));
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list.setVerticalScrollBarEnabled(false);
        list.setAdapter(listAd);
        final android.widget.GridView grid = new android.widget.GridView(c);
        grid.setNumColumns(Math.max(3, Math.min(5, look.drawerCols)));
        grid.setVerticalSpacing(Math.round(4 * d));
        grid.setSelector(new android.graphics.drawable.ColorDrawable(0));
        grid.setOverScrollMode(View.OVER_SCROLL_NEVER);
        grid.setVerticalScrollBarEnabled(false);
        grid.setAdapter(gridAd);
        body.addView(list, new FrameLayout.LayoutParams(-1, -1));
        body.addView(grid, new FrameLayout.LayoutParams(-1, -1));
        final LinearLayout empty = new LinearLayout(c);
        empty.setOrientation(VERTICAL);
        empty.setGravity(Gravity.CENTER_HORIZONTAL);
        empty.setPadding(0, Math.round(40 * d), 0, 0);
        final TextView none = new TextView(c);
        none.setTextSize(16);
        none.setTextColor(0xCCFFFFFF);
        none.setGravity(Gravity.CENTER);
        empty.addView(none);
        final TextView store = new TextView(c);
        store.setTextSize(15);
        store.setTextColor(Skin.accent(c));
        store.setGravity(Gravity.CENTER);
        store.setPadding(Math.round(20 * d), Math.round(14 * d), Math.round(20 * d), Math.round(14 * d));
        store.setBackground(ripple(24));
        empty.addView(store);
        empty.setVisibility(View.GONE);
        body.addView(empty, new FrameLayout.LayoutParams(-1, -2));
        panel.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        final TextView web = new TextView(c);
        web.setTextSize(15);
        web.setTextColor(0xFFFFFFFF);
        web.setGravity(Gravity.CENTER);
        web.setSingleLine(true);
        web.setEllipsize(android.text.TextUtils.TruncateAt.END);
        web.setPadding(Math.round(20 * d), Math.round(12 * d), Math.round(20 * d), Math.round(12 * d));
        web.setBackground(ripple(24));
        web.setVisibility(View.GONE);
        panel.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final boolean[] asGrid = {pr.getBoolean(LPrefs.K_SEARCH_GRID, false)};
        final Runnable refresh = () -> {
            String q = query[0];
            shown.clear();
            if (q.isEmpty()) {
                shown.addAll(Usage.top(c, all, LPrefs.clamp(pr.getInt(LPrefs.K_SEARCH_SUGGEST, 8), 0, 24)));
            } else {
                List<AppInfo> rest = new ArrayList<>();
                for (AppInfo a : all) {
                    if (a.lower.startsWith(q) || a.lower.contains(" " + q)) {
                        shown.add(a);
                    } else if (a.lower.contains(q)) {
                        rest.add(a);
                    }
                }
                shown.addAll(rest);
            }
            caption.setText(q.isEmpty() ? (shown.isEmpty() ? "Type to search your apps" : "Suggested")
                    : shown.size() + (shown.size() == 1 ? " app" : " apps"));
            mode.setText(asGrid[0] ? "\u2630" : "\u25A6");
            listAd.notifyDataSetChanged();
            gridAd.notifyDataSetChanged();
            boolean noMatch = !q.isEmpty() && shown.isEmpty();
            list.setVisibility(!asGrid[0] && !noMatch ? View.VISIBLE : View.GONE);
            grid.setVisibility(asGrid[0] && !noMatch ? View.VISIBLE : View.GONE);
            empty.setVisibility(noMatch ? View.VISIBLE : View.GONE);
            none.setText("No apps match \u201C" + q + "\u201D");
            store.setText("Search the Play Store for \u201C" + q + "\u201D");
            boolean webOn = !q.isEmpty() && pr.getBoolean(LPrefs.K_SEARCH_WEB, false);
            web.setVisibility(webOn ? View.VISIBLE : View.GONE);
            web.setText("Search the web for \u201C" + q + "\u201D");
        };
        mode.setOnClickListener(v -> {
            asGrid[0] = !asGrid[0];
            pr.edit().putBoolean(LPrefs.K_SEARCH_GRID, asGrid[0]).apply();
            refresh.run();
        });
        clear.setOnClickListener(v -> input.setText(""));
        web.setOnClickListener(v -> {
            String q = query[0];
            dlg.dismiss();
            try {
                c.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                        Uri.parse("https://www.google.com/search?q=" + Uri.encode(q)))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (RuntimeException e) {
                android.widget.Toast.makeText(c, "No browser found.", android.widget.Toast.LENGTH_SHORT).show();
            }
        });
        store.setOnClickListener(v -> {
            String q = Uri.encode(query[0]);
            dlg.dismiss();
            try {
                c.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                        Uri.parse("market://search?q=" + q + "&c=apps")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (RuntimeException e) {
                c.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                        Uri.parse("https://play.google.com/store/search?q=" + q + "&c=apps"))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            }
        });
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
            }
        });
        android.widget.AdapterView.OnItemClickListener open = (p, v, pos, id) -> {
            dlg.dismiss();
            listener.onLaunch(shown.get(pos), Drawer.this);
        };
        android.widget.AdapterView.OnItemLongClickListener menu = (p, v, pos, id) -> {
            AppInfo a = shown.get(pos);
            dlg.dismiss();
            listener.onMenu(a);
            return true;
        };
        list.setOnItemClickListener(open);
        grid.setOnItemClickListener(open);
        list.setOnItemLongClickListener(menu);
        grid.setOnItemLongClickListener(menu);
        input.setOnEditorActionListener((v, actionId, ev) -> {
            if (!query[0].isEmpty() && !shown.isEmpty()) {
                dlg.dismiss();
                listener.onLaunch(shown.get(0), Drawer.this);
            }
            return true;
        });
        refresh.run();

        Edge.pad(root);
        dlg.setContentView(root);
        dlg.show();
        panel.setAlpha(0f);
        panel.setTranslationY(-12 * d);
        panel.animate().alpha(1f).translationY(0f).setDuration(180).start();
        input.requestFocus();
        input.postDelayed(() -> {
            android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                    c.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
            }
        }, 150);
    }

    /** The apps hidden from the drawer, in a panel like the search results. Only reached after unlocking. */
    private void showHidden() {
        final Context c = getContext();
        final android.content.SharedPreferences pr = LPrefs.get(c);
        final int pad = Math.round(16 * d);
        final android.app.Dialog dlg = new android.app.Dialog(c, android.R.style.Theme_Material_NoActionBar);
        android.view.Window win = dlg.getWindow();
        win.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x99000000));
        win.setStatusBarColor(0);
        win.addFlags(WindowManager.LayoutParams.FLAG_SECURE);      // no screenshots or recents preview of hidden apps
        FrameLayout root = new FrameLayout(c);
        root.setOnClickListener(v -> dlg.dismiss());
        final LinearLayout panel = new LinearLayout(c);
        panel.setOrientation(VERTICAL);
        panel.setBackground(Skin.panel(c, d, 28 * d));
        panel.setPadding(pad, pad, pad, pad / 2);
        panel.setClickable(true);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(-1, -1);
        plp.setMargins(Math.round(12 * d), Math.round(16 * d), Math.round(12 * d), Math.round(12 * d));
        root.addView(panel, plp);

        LinearLayout top = new LinearLayout(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(c);
        icon.setImageResource(R.drawable.ic_eye);
        icon.setColorFilter(0xFFFFFFFF);
        top.addView(icon, new LinearLayout.LayoutParams(Math.round(24 * d), Math.round(24 * d)));
        TextView title = new TextView(c);
        title.setText("Hidden apps");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(20);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setPadding(Math.round(12 * d), 0, 0, 0);
        top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView mode = glyph(c, "");
        top.addView(mode, new LinearLayout.LayoutParams(Math.round(44 * d), Math.round(44 * d)));
        TextView close = glyph(c, "\u2715");
        close.setOnClickListener(v -> dlg.dismiss());
        top.addView(close, new LinearLayout.LayoutParams(Math.round(44 * d), Math.round(44 * d)));
        panel.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(52 * d)));

        final List<AppInfo> shown = new ArrayList<>();
        java.util.Set<String> hid = Tweaks.hidden(c);
        for (AppInfo a : Catalog.load(c)) {
            if (hid.contains(a.cn.flattenToString())) {
                shown.add(a);
            }
        }
        final String[] query = {""};
        TextView caption = new TextView(c);
        caption.setTextSize(13);
        caption.setTextColor(0x99FFFFFF);
        caption.setPadding(Math.round(6 * d), Math.round(10 * d), 0, Math.round(6 * d));
        caption.setText(shown.isEmpty() ? "No apps are hidden. Hold an app in the drawer, let go, then choose Hide from drawer."
                : shown.size() + (shown.size() == 1 ? " hidden app. Hold one to show it in the drawer again."
                : " hidden apps. Hold one to show it in the drawer again."));
        panel.addView(caption);

        final SearchAdapter listAd = new SearchAdapter(shown, query, false);
        final SearchAdapter gridAd = new SearchAdapter(shown, query, true);
        FrameLayout body = new FrameLayout(c);
        final ListView list = new ListView(c);
        list.setDivider(null);
        list.setSelector(new android.graphics.drawable.ColorDrawable(0));
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list.setVerticalScrollBarEnabled(false);
        list.setAdapter(listAd);
        final android.widget.GridView grid = new android.widget.GridView(c);
        grid.setNumColumns(Math.max(3, Math.min(5, look.drawerCols)));
        grid.setVerticalSpacing(Math.round(4 * d));
        grid.setSelector(new android.graphics.drawable.ColorDrawable(0));
        grid.setOverScrollMode(View.OVER_SCROLL_NEVER);
        grid.setVerticalScrollBarEnabled(false);
        grid.setAdapter(gridAd);
        body.addView(list, new FrameLayout.LayoutParams(-1, -1));
        body.addView(grid, new FrameLayout.LayoutParams(-1, -1));
        panel.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final boolean[] asGrid = {pr.getBoolean(LPrefs.K_SEARCH_GRID, false)};
        final Runnable refresh = () -> {
            mode.setText(asGrid[0] ? "\u2630" : "\u25A6");
            list.setVisibility(asGrid[0] ? View.GONE : View.VISIBLE);
            grid.setVisibility(asGrid[0] ? View.VISIBLE : View.GONE);
        };
        mode.setOnClickListener(v -> {
            asGrid[0] = !asGrid[0];
            pr.edit().putBoolean(LPrefs.K_SEARCH_GRID, asGrid[0]).apply();
            refresh.run();
        });
        android.widget.AdapterView.OnItemClickListener open = (p, v, pos, id) -> {
            dlg.dismiss();
            listener.onLaunch(shown.get(pos), Drawer.this);
        };
        android.widget.AdapterView.OnItemLongClickListener menu = (p, v, pos, id) -> {
            AppInfo a = shown.get(pos);
            dlg.dismiss();
            listener.onMenu(a);
            return true;
        };
        list.setOnItemClickListener(open);
        grid.setOnItemClickListener(open);
        list.setOnItemLongClickListener(menu);
        grid.setOnItemLongClickListener(menu);
        refresh.run();
        Edge.pad(root);
        dlg.setContentView(root);
        dlg.show();
        panel.setAlpha(0f);
        panel.setTranslationY(-12 * d);
        panel.animate().alpha(1f).translationY(0f).setDuration(180).start();
    }

    private TextView glyph(Context c, String text) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(18);
        t.setTextColor(0xCCFFFFFF);
        t.setGravity(Gravity.CENTER);
        t.setBackground(ripple(20));
        return t;
    }

    private android.graphics.drawable.Drawable ripple(float radiusDp) {
        android.graphics.drawable.GradientDrawable mask = new android.graphics.drawable.GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(radiusDp * d);
        return new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33FFFFFF), null, mask);
    }

    /** The results of the search box, as a list of rows or a grid of icons with names. */
    private final class SearchAdapter extends android.widget.BaseAdapter {
        private final List<AppInfo> shown;
        private final String[] query;
        private final boolean grid;

        SearchAdapter(List<AppInfo> shown, String[] query, boolean grid) {
            this.shown = shown;
            this.query = query;
            this.grid = grid;
        }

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

        private CharSequence marked(String label) {
            android.text.SpannableString sp = new android.text.SpannableString(label);
            String q = query[0];
            int at = q.isEmpty() ? -1 : label.toLowerCase().indexOf(q);
            if (at >= 0) {
                sp.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), at, at + q.length(), 0);
                sp.setSpan(new android.text.style.ForegroundColorSpan(Skin.accent(getContext())), at, at + q.length(), 0);
            }
            return sp;
        }

        @Override
        public View getView(int i, View convert, ViewGroup parent) {
            Context c = parent.getContext();
            AppInfo a = shown.get(i);
            int px = Math.round((grid ? 52 : 46) * d);
            LinearLayout row = new LinearLayout(c);
            ImageView icon = new ImageView(c);
            icon.setImageBitmap(Icons.get(c, a.cn, px, look.shape, look.packDrawer));
            TextView t = new TextView(c);
            t.setText(marked(a.label));
            t.setTextColor(0xFFFFFFFF);
            if (grid) {
                row.setOrientation(VERTICAL);
                row.setGravity(Gravity.CENTER_HORIZONTAL);
                row.setPadding(Math.round(4 * d), Math.round(10 * d), Math.round(4 * d), Math.round(8 * d));
                row.addView(icon, new LinearLayout.LayoutParams(px, px));
                t.setTextSize(12);
                t.setGravity(Gravity.CENTER);
                t.setMaxLines(2);
                t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                t.setPadding(0, Math.round(6 * d), 0, 0);
                row.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
                row.setBackground(ripple(16));
            } else {
                row.setOrientation(HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Math.round(10 * d), Math.round(8 * d), Math.round(10 * d), Math.round(8 * d));
                row.addView(icon, new LinearLayout.LayoutParams(px, px));
                t.setTextSize(17);
                t.setPadding(Math.round(16 * d), 0, 0, 0);
                row.addView(t);
                row.setBackground(ripple(18));
            }
            return row;
        }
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
