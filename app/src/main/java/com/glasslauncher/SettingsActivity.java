package com.glasslauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.net.Uri;
import android.os.Build;
import android.widget.Toast;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.ListView;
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
    static final String EXTRA_PAGE = "page";
    private static final String EXTRA_FOCUS = "focus";         // the title of the option to scroll to (from the search)
    private static final String EXTRA_TOKEN = "token";
    private static long lastFocusToken;

    private SharedPreferences prefs;
    private LinearLayout rootPage;
    private LinearLayout pinned;          // sits under the title and does not scroll (the battery ring preview)     // everything on the screen
    private LinearLayout card;         // the glass card that the current section's controls go into
    private boolean main;              // the first screen puts each row on its own card
    private float density;
    private String section;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        density = getResources().getDisplayMetrics().density;
        prefs = LPrefs.get(this);
        section = getIntent().getStringExtra(EXTRA_PAGE);
        sig = lookSig();

        applyWindow();
        main = section == null;
        // the section's name sits at the top, its settings scroll under it, and a glass Back button stays at the bottom
        LinearLayout frame = new LinearLayout(this);
        frame.setOrientation(LinearLayout.VERTICAL);
        final TextView head = new TextView(this);
        head.setTextSize(main ? 30 : 28);
        head.setTextColor(0xFFFFFFFF);
        head.setTypeface(null, android.graphics.Typeface.BOLD);
        head.setPadding(dp(22), dp(22), dp(22), dp(6));
        shade(head);
        frame.addView(head, new LinearLayout.LayoutParams(-1, -2));
        pinned = new LinearLayout(this);
        pinned.setOrientation(LinearLayout.VERTICAL);
        pinned.setPadding(dp(16), dp(4), dp(16), dp(8));
        pinned.setVisibility(View.GONE);
        frame.addView(pinned, new LinearLayout.LayoutParams(-1, -2));
        focusTitle = getIntent().getStringExtra(EXTRA_FOCUS);
        long token = getIntent().getLongExtra(EXTRA_TOKEN, 0L);
        if (token == lastFocusToken) {
            focusTitle = null;                  // this page was only redrawn: the search already took the person there
        } else if (focusTitle != null) {
            lastFocusToken = token;
        }
        if (main) {
            buildSearchBox();
        }
        ScrollView sv = new ScrollView(this);
        scroll = sv;
        sv.setVerticalScrollBarEnabled(false);
        rootPage = new LinearLayout(this);
        rootPage.setOrientation(LinearLayout.VERTICAL);
        rootPage.setPadding(dp(16), dp(8), dp(16), dp(24));
        sv.addView(rootPage);
        frame.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout bar = new LinearLayout(this);
        bar.setPadding(dp(16), dp(10), dp(16), dp(16));
        undoBtn = GlassButton.text(this, "\u21B6   Undo", v -> undoLast());
        undoBtn.setTextSize(17);
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(0, dp(54), 1f);
        bar.addView(undoBtn, ulp);
        if (!main) {
            TextView back = GlassButton.text(this, "\u2039   Back", v -> finish());
            back.setTextSize(17);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, dp(54), 1f);
            blp.leftMargin = dp(10);
            bar.addView(back, blp);
        }
        frame.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        Edge.pad(frame);
        setContentView(frame);
        UndoLog.sync(prefs);
        undoListener = (sp, key) -> {
            UndoLog.onChanged(sp, key);
            showUndoState();
        };
        prefs.registerOnSharedPreferenceChangeListener(undoListener);
        showUndoState();
        if (keepScrollY > 0 && java.util.Objects.equals(keepScrollPage, section)) {
            restoreScroll(keepScrollY);
        }
        keepScrollY = -1;

        if (section == null) {
            setTitle("Pinnacle Launcher");
            if (WelcomeActivity.due(this)) {
                startActivity(new Intent(this, WelcomeActivity.class));
            }
            buildMain();
        } else {
            if (getActionBar() != null) {
                getActionBar().setDisplayHomeAsUpEnabled(true);
            }
            buildSection(section);
        }
        head.setText(getTitle());
        head.setAlpha(0f);
        head.setTranslationY(dp(18));
        head.animate().alpha(1f).translationY(0f).setDuration(260).start();
    }

    private void buildSection(String sec) {
    switch (sec) {
        case "home":
            pageTitle("Home screen");
            buildHome();
            break;
        case "themes":
            pageTitle("Themes & look");
            buildThemes();
            break;
        case "profiles":
            pageTitle("Profiles");
            buildProfiles();
            break;
        case "widgets":
            pageTitle("Widgets");
            buildWidgets();
            break;
        case "dock":
            pageTitle("Dock");
            buildDock();
            break;
        case "favs":
            pageTitle("Favourites");
            buildFavs();
            break;
        case "favlist":
            pageTitle("Favourites");
            buildFavList();
            break;
        case "bgcolours":
            pageTitle("Background colours");
            buildBackgrounds();
            break;
        case "glass":
            pageTitle("Glass");
            buildGlass();
            break;
        case "haptics":
            pageTitle("Haptic feedback");
            buildHaptics();
            break;
        case "ring":
            pageTitle("Battery ring");
            buildRing();
            break;
        case "drawer":
            pageTitle("App drawer");
            buildDrawer();
            break;
        case "search":
            pageTitle("Search & hidden apps");
            buildSearch();
            break;
        case "wallpaper":
            pageTitle("Wallpaper Settings");
            buildWallpaper();
            break;
        case "language":
            pageTitle("Language");
            buildLanguage();
            break;
        case "icons":
            pageTitle("Icons");
            buildIcons();
            break;
        case "badges":
            pageTitle("Notification badges");
            buildBadges();
            break;
        case "look":                       // the old Look & feel page: its options now live under Themes & look and Icons
            pageTitle("Themes & look");
            buildThemes();
            break;
        case "gestures":
            pageTitle("Gestures");
            buildGestures();
            break;
        case "backup":
            pageTitle("Backup & restore");
            buildBackup();
            break;
        default:
            pageTitle("About");
            buildAbout();
            break;
    }
    }

    private void pageTitle(String tEn) {
        final String t = tr(tEn);
        if (recording) {
            recTitle = t;
        } else {
            setTitle(t);
        }
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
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
        if (Lock.onResult(req, res)) {
            return;
        }
        if (req == REQ_SHORTCUT) {
            if (res == RESULT_OK && data != null && pendingGesture != null) {
                Intent target = data.getParcelableExtra(Intent.EXTRA_SHORTCUT_INTENT);
                String name = data.getStringExtra(Intent.EXTRA_SHORTCUT_NAME);
                if (target != null) {
                    GestureMap.set(this, pendingGesture, "short:" + (name == null ? "Shortcut" : name.replace('\n', ' '))
                            + "\n" + target.toUri(0));
                    LPrefs.bump(this);
                } else {
                    Toast.makeText(this, tr("That shortcut did not give anything to open."), Toast.LENGTH_LONG).show();
                }
            }
            pendingGesture = null;
            return;
        }
        if (req == REQ_BASEWALL) {
            if (res == RESULT_OK && data != null && data.getData() != null) {
                if (PageWall.saveTo(this, PageWall.baseFile(this), data.getData())) {
                    changed();
                    recreate();
                } else {
                    Toast.makeText(this, tr("That picture could not be used."), Toast.LENGTH_LONG).show();
                }
            }
            return;
        }
        if (req >= REQ_PAGEWALL && req < REQ_PAGEWALL + 100) {
            if (res == RESULT_OK && data != null && data.getData() != null) {
                if (PageWall.save(this, req - REQ_PAGEWALL, data.getData())) {
                    changed();
                    recreate();
                } else {
                    Toast.makeText(this, tr("That picture could not be used."), Toast.LENGTH_LONG).show();
                }
            }
            return;
        }
        if (res != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        if (req == REQ_TREE) {
            Uri tree = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(tree,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (RuntimeException e) {
                Toast.makeText(this, tr("That location did not allow permanent access."), Toast.LENGTH_LONG).show();
                return;
            }
            Backup.setLocation(this, tree);
            Backup.schedule(this);
            recreate();
            return;
        }
        if (req == REQ_IMPORT) {
            String msg;
            try (java.io.InputStream in = getContentResolver().openInputStream(data.getData())) {
                Backup.restore(this, in);
                msg = "Your setup has been restored.";
            } catch (Exception e) {
                msg = "The import failed: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            }
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle(tr("Import")).setMessage(msg).setPositiveButton(tr("OK"), null).show();
            return;
        }
        if (req != 77) {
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
                .setTitle(tr("Nova import"))
                .setMessage(msg)
                .setPositiveButton(tr("OK"), null).show();
    }

    /** What the look of every settings page depends on: when it changes, pages already open must be drawn again. */
    private String lookSig() {
        StringBuilder b = new StringBuilder();
        for (String k : new String[]{LPrefs.K_SET_BG, LPrefs.K_SET_TINT, LPrefs.K_SET_ALPHA, LPrefs.K_SET_VEIL,
                LPrefs.K_SET_BLUR, LPrefs.K_DARK_MODE, LPrefs.K_ACCENT, LPrefs.K_BUTTON_STYLE}) {
            b.append(prefs.getAll().get(k)).append('|');
        }
        b.append(prefs.getBoolean(LPrefs.K_SET_SEE, false)).append(prefs.getBoolean(LPrefs.K_ACCENT_WALL, false))
                .append(Skin.dark(this));
        return b.toString();
    }

    /** True when the settings let the wallpaper show through, so text and cards need a little more help to stay readable. */
    private boolean see() {
        return prefs.getBoolean(LPrefs.K_SET_SEE, false);
    }

    private String sig;
    private ScrollView scroll;
    private String focusTitle;                     // the option the search sent the person to
    private final java.util.HashMap<String, View> titled = new java.util.HashMap<>();
    private boolean searching;
    private android.widget.EditText searchBox;

    /** One thing the search can find: an option, a heading or a page. */
    private static final class Hit {
        String section;      // the page that holds it (for a page entry, the page it opens)
        String pageTitle;
        String heading;
        String title;
        String desc = "";
        int kind;            // 0 option, 1 page, 2 heading
    }

    private boolean recording;                     // true while the pages are built off-screen to list what they hold
    private String recSection;
    private String recTitle;
    private String recHeading = "";
    private Hit lastHit;
    private java.util.ArrayList<Hit> hits;
    private java.util.ArrayList<Hit> index;

    private void addHit(String title, String desc, String target, int kind) {
        Hit h = new Hit();
        h.section = kind == 1 ? target : recSection;
        h.pageTitle = recTitle;
        h.heading = recHeading;
        h.title = title;
        h.desc = desc == null ? "" : desc;
        h.kind = kind;
        hits.add(h);
        lastHit = h;
    }

    private void regHeading(String text, View v) {
        if (recording) {
            recHeading = text;
            addHit(text, "", null, 2);
        } else if (focusTitle != null) {
            titled.putIfAbsent(text.toLowerCase(), v);
        }
    }

    private void reg(String title, View v) {
        if (title == null || title.isEmpty()) {
            return;
        }
        if (recording) {
            addHit(title, "", null, 0);
        } else if (focusTitle != null) {
            titled.putIfAbsent(title.toLowerCase(), v);
        }
    }

    private void recNote(String text) {
        if (recording && lastHit != null && lastHit.desc.length() < 700) {
            lastHit.desc += " " + text;
        }
    }

    private static String sliderTitle(String format) {
        return format.replace("%%", "%").replaceAll("\\s*:?\\s*%d.*$", "").trim();
    }

    /** Builds every page off-screen once, to list the options each one holds. */
    private void buildIndex() {
        if (index != null) {
            return;
        }
        LinearLayout realRoot = rootPage;
        LinearLayout realPinned = pinned;
        LinearLayout realCard = card;
        boolean realMain = main;
        Runnable realLive = live;
        hits = new java.util.ArrayList<>();
        recording = true;
        String[] pages = {"main", "home", "dock", "ring", "favs", "drawer", "search", "widgets", "themes", "icons", "badges", "profiles", "glass", "wallpaper",
                "bgcolours", "gestures", "haptics", "backup", "language", "about"};
        for (String pg : pages) {
            rootPage = new LinearLayout(this);
            pinned = new LinearLayout(this);
            card = null;
            main = false;
            live = null;
            recSection = "main".equals(pg) ? null : pg;
            recTitle = "Settings";
            recHeading = "";
            lastHit = null;
            try {
                if ("main".equals(pg)) {
                    buildMain();
                } else {
                    buildSection(pg);
                }
            } catch (RuntimeException e) {
                // a page that cannot be listed is simply left out of the search
            }
        }
        recording = false;
        rootPage = realRoot;
        pinned = realPinned;
        card = realCard;
        main = realMain;
        live = realLive;
        index = hits;
        hits = null;
    }

    private android.window.OnBackInvokedCallback backCb;

    /** While a search is typed, the back gesture clears it instead of leaving the settings. */
    private void updateBackCallback(boolean active) {
        if (Build.VERSION.SDK_INT < 33) {
            return;
        }
        if (active && backCb == null) {
            backCb = () -> {
                if (searchBox != null) {
                    searchBox.setText("");
                }
            };
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCb);
        } else if (!active && backCb != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCb);
            backCb = null;
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (searching && searchBox != null && searchBox.getText().length() > 0) {
            searchBox.setText("");
            return;
        }
        super.onBackPressed();
    }

    private void buildSearchBox() {
        final int barBg = prefs.getInt(LPrefs.K_SET_BG, 0xFF10182C) | 0xFF000000;
        final View clearBtn = new View(this) {
            private final android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

            @Override
            protected void onDraw(android.graphics.Canvas cv) {
                float r = Math.min(getWidth(), getHeight()) / 2f;
                float cx = getWidth() / 2f;
                float cy = getHeight() / 2f;
                pt.setStyle(android.graphics.Paint.Style.FILL);
                pt.setColor(barBg);
                cv.drawCircle(cx, cy, r, pt);
                pt.setStyle(android.graphics.Paint.Style.STROKE);
                pt.setStrokeWidth(dp(1));
                pt.setColor(0x66FFFFFF);
                cv.drawCircle(cx, cy, r - dp(0.5f), pt);
                float k = r * 0.36f;
                pt.setStrokeWidth(dp(2));
                pt.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                pt.setColor(0xFFFFFFFF);
                cv.drawLine(cx - k, cy - k, cx + k, cy + k, pt);
                cv.drawLine(cx - k, cy + k, cx + k, cy - k, pt);
            }
        };
        clearBtn.setVisibility(View.GONE);
        clearBtn.setContentDescription("Clear the search");
        clearBtn.setOnClickListener(v -> searchBox.setText(""));
        searchBox = new android.widget.EditText(this);
        searchBox.setHint(tr("Search settings"));
        searchBox.setHintTextColor(0x99FFFFFF);
        searchBox.setTextColor(0xFFFFFFFF);
        searchBox.setSingleLine(true);
        searchBox.setTextSize(16);
        searchBox.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        searchBox.setPadding(dp(18), dp(10), dp(48), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(26));
        bg.setColor(0x2EFFFFFF);
        bg.setStroke(Math.max(1, dp(1)), 0x55FFFFFF);
        searchBox.setBackground(bg);
        searchBox.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence cs, int a, int b, int c) { }

            @Override
            public void onTextChanged(CharSequence cs, int a, int b, int c) { }

            @Override
            public void afterTextChanged(android.text.Editable e) {
                clearBtn.setVisibility(e.length() > 0 ? View.VISIBLE : View.GONE);
                updateBackCallback(e.toString().trim().length() > 0);
                showResults(e.toString().trim());
            }
        });
        FrameLayout holder = new FrameLayout(this);
        holder.addView(searchBox, new FrameLayout.LayoutParams(-1, -2));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(dp(28), dp(28), Gravity.END | Gravity.CENTER_VERTICAL);
        clp.rightMargin = dp(10);
        holder.addView(clearBtn, clp);
        pinned.addView(holder, new LinearLayout.LayoutParams(-1, -2));
        pinned.setVisibility(View.VISIBLE);
    }

    private void showResults(String q) {
        if (q.isEmpty()) {
            if (searching) {
                searching = false;
                clearPage();
                buildMain();
            }
            return;
        }
        searching = true;
        buildIndex();
        String[] words = q.toLowerCase().split("\\s+");
        final java.util.ArrayList<Hit> found = new java.util.ArrayList<>();
        final java.util.ArrayList<Integer> score = new java.util.ArrayList<>();
        for (Hit h : index) {
            String t = h.title.toLowerCase();
            String all = t + " " + (h.heading == null ? "" : h.heading.toLowerCase()) + " " + h.desc.toLowerCase()
                    + " " + (h.pageTitle == null ? "" : h.pageTitle.toLowerCase());
            boolean ok = true;
            boolean inTitle = true;
            for (String w : words) {
                if (!all.contains(w)) {
                    ok = false;
                    break;
                }
                if (!t.contains(w)) {
                    inTitle = false;
                }
            }
            if (!ok) {
                continue;
            }
            int sc = t.contains(q.toLowerCase()) ? 0 : inTitle ? 1 : (h.heading != null && h.heading.toLowerCase().contains(words[0])) ? 2 : 3;
            if (h.kind == 2 && sc > 1) {
                sc++;
            }
            // keep the page order among equals
            int at = found.size();
            while (at > 0 && score.get(at - 1) > sc) {
                at--;
            }
            found.add(at, h);
            score.add(at, sc);
        }
        rootPage.removeAllViews();
        card = null;
        if (found.isEmpty()) {
            TextView none = new TextView(this);
            none.setText("Nothing found for \u201C" + q + "\u201D.");
            none.setTextColor(0xFFC0C6D4);
            none.setTextSize(15);
            none.setPadding(dp(6), dp(16), 0, 0);
            rootPage.addView(none);
            return;
        }
        int shown = 0;
        for (final Hit h : found) {
            if (shown++ >= 40) {
                break;
            }
            String where = h.kind == 1 ? "Opens the " + h.title + " page" : h.pageTitle
                    + (h.heading != null && !h.heading.isEmpty() && !h.heading.equals(h.title) ? "  \u203A  " + h.heading : "");
            entryRow(h.title, where, () -> {
                android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                        getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null && searchBox != null) {
                    imm.hideSoftInputFromWindow(searchBox.getWindowToken(), 0);
                }
                Intent in = new Intent(this, SettingsActivity.class);
                if (h.section != null) {
                    in.putExtra(EXTRA_PAGE, h.section);
                }
                if (h.kind != 1) {
                    in.putExtra(EXTRA_FOCUS, h.title).putExtra(EXTRA_TOKEN, System.nanoTime());
                }
                startActivity(in);
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            });
        }
    }

    /** Scrolls to an option the search found and makes it blink so it is easy to spot. */
    private void focusOn(String title) {
        final View v = titled.get(title.toLowerCase());
        if (v == null || scroll == null) {
            return;
        }
        int y = 0;
        View x = v;
        while (x != null && x != rootPage) {
            y += x.getTop();
            x = x.getParent() instanceof View ? (View) x.getParent() : null;
        }
        scroll.smoothScrollTo(0, Math.max(0, y - dp(90)));
        android.animation.ObjectAnimator blink = android.animation.ObjectAnimator.ofFloat(v, "alpha", 1f, 0.15f, 1f);
        blink.setDuration(500);
        blink.setRepeatCount(2);
        blink.setStartDelay(300);
        blink.start();
    }
    private static int keepScrollY = -1;           // where the page was scrolled to when it was redrawn
    private static String keepScrollPage;
    private TextView undoBtn;

    /** Redraws the page and keeps it scrolled to where it was. */
    @Override
    public void recreate() {
        if (scroll != null) {
            keepScrollY = scroll.getScrollY();
            keepScrollPage = section;
        }
        super.recreate();
    }

    private void restoreScroll(final int y) {
        if (y <= 0 || scroll == null) {
            return;
        }
        final Runnable r = () -> scroll.scrollTo(0, y);
        scroll.post(r);
        scroll.postDelayed(r, 80);
    }
    private SharedPreferences.OnSharedPreferenceChangeListener undoListener;   // held here so it is not collected

    private void showUndoState() {
        if (undoBtn != null) {
            boolean can = UndoLog.canUndo();
            undoBtn.setAlpha(can ? 1f : 0.4f);
        }
    }

    /** Rolls back the last change made on any settings page. */
    private void undoLast() {
        if (!UndoLog.undo(prefs)) {
            Toast.makeText(this, tr("Nothing to undo."), Toast.LENGTH_SHORT).show();
            return;
        }
        Icons.clear();
        IconPack.forget();
        LPrefs.bump(this);
        Toast.makeText(this, tr("Last change undone."), Toast.LENGTH_SHORT).show();
        recreate();
    }

    @Override
    protected void onDestroy() {
        updateBackCallback(false);
        if (undoListener != null) {
            prefs.unregisterOnSharedPreferenceChangeListener(undoListener);
        }
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (sig != null && !sig.equals(lookSig())) {
            recreate();         // a setting changed on another page: this page must look the same
            return;
        }
        if ("gestures".equals(section)) {
            clearPage();
            buildGestures();
        } else if (section == null) {
            if (!searching) {
                clearPage();   // the home app button disappears once the launcher is the default
                buildMain();
            }
        } else if ("badges".equals(section)) {
            clearPage();   // the notification access note changes after the person allows it
            buildBadges();
        } else if ("themes".equals(section) && pinned.getVisibility() != View.VISIBLE) {
            clearPage();   // the Glass card names the style picked on the page above
            buildThemes();
        }
        if (focusTitle != null) {
            final String f = focusTitle;
            focusTitle = null;
            rootPage.postDelayed(() -> focusOn(f), 250);
        }
    }

    // ---------------------------------------------------------------- pages

    private static final int REQ_PAGEWALL = 200;          // plus the page number
    private static final int REQ_BASEWALL = 300;
    private static final int REQ_ROLE = 73;
    private static final int REQ_TREE = 71;
    private static final int REQ_IMPORT = 70;
    private static final int REQ_SHORTCUT = 72;
    private String pendingGesture;

    private void buildBackup() {
        heading("Backup location");
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        TextView where = new TextView(this);
        where.setText("Backup location: " + Backup.locationLabel(this));
        where.setTextColor(0xFFFFFFFF);
        where.setSingleLine(true);
        where.setEllipsize(android.text.TextUtils.TruncateAt.END);
        line.addView(where, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button browse = new Button(this);
        browse.setText("Browse");
        browse.setAllCaps(false);
        browse.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
            if (Backup.location(this) != null && Build.VERSION.SDK_INT >= 26) {
                i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, Backup.location(this));
            }
            startActivityForResult(i, REQ_TREE);
        });
        line.addView(browse);
        put(line);
        note("Opens your phone's file picker, where you can also make a new folder. Choose a folder in Google Drive, "
                + "Dropbox or OneDrive (if their apps are installed) to back up to the cloud. The place you choose is "
                + "remembered. Files are named Pinnacle_Launcher_Backup_ followed by the date and time.");
        String status = prefs.getString(LPrefs.K_BACKUP_STATUS, null);
        if (status != null) {
            note(status);
        }

        heading("Pinnacle Launcher setup");
        button("Export now", v -> {
            try {
                String name = Backup.exportNow(this);
                Toast.makeText(this, tr("Saved ") + name, Toast.LENGTH_LONG).show();
                recreate();
            } catch (Exception e) {
                new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                        .setTitle(tr("Could not export"))
                        .setMessage(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage())
                        .setPositiveButton(tr("OK"), null).show();
            }
        });
        button("Share a backup\u2026", v -> {
            try {
                ShareProvider.shareBackup(this);
            } catch (Exception e) {
                new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                        .setTitle(tr("Could not share"))
                        .setMessage(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage())
                        .setPositiveButton(tr("OK"), null).show();
            }
        });
        note("Makes a backup and opens the share sheet, so you can send it to Drive, email it to yourself or keep it anywhere "
                + "without choosing a folder first.");
        button("Import a Pinnacle Launcher backup", v -> new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(tr("Replace your setup?"))
                .setMessage(tr("Your current layout and settings will be replaced by the ones in the backup."))
                .setNegativeButton(tr("Cancel"), null)
                .setPositiveButton(tr("Choose file"), (d, w) -> {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                    if (Backup.location(this) != null && Build.VERSION.SDK_INT >= 26) {
                        try {
                            Uri t = Backup.location(this);
                            i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                                    android.provider.DocumentsContract.buildDocumentUriUsingTree(t,
                                            android.provider.DocumentsContract.getTreeDocumentId(t)));
                        } catch (RuntimeException ignored) {
                            // the picker simply opens where it likes
                        }
                    }
                    startActivityForResult(i, REQ_IMPORT);
                }).show());
        note("Widgets are saved as markers (Android cannot restore a widget itself); tap a marker to choose the widget again.");

        heading("Automatic backup");
        spinner(new String[]{"Off", "Every day", "Every week"}, LPrefs.K_BACKUP_AUTO, 0);
        note("Saved to the backup location above. Choose a location first.");

        heading("Move from Nova Launcher");
        note("Choose a .novabackup file made in Nova (Nova Settings > Backup & import settings). This replaces your current "
                + "home screen, dock, drawer tabs and grid settings.");
        button("Import from Nova Launcher backup", v -> new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(tr("Replace your layout?"))
                .setMessage(tr("Your current home screen, dock and drawer tabs will be replaced by the ones in the backup."))
                .setNegativeButton(tr("Cancel"), null)
                .setPositiveButton(tr("Choose file"), (d, w) -> {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                    startActivityForResult(i, 77);
                }).show());

        heading("Reset");
        button("Reset to default setup", v -> new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(tr("Are you sure?"))
                .setMessage(tr("Your layout, drawer tabs and settings will go back to how they were when Pinnacle Launcher was new. "
                        + "Export a backup first if you might want them again."))
                .setNegativeButton(tr("Cancel"), null)
                .setPositiveButton(tr("Reset"), (d, w) -> {
                    Backup.reset(this);
                    Toast.makeText(this, tr("Back to the default setup."), Toast.LENGTH_LONG).show();
                }).show());
    }

    @Override
    protected void onPause() {
        Backup.schedule(this);     // picks up a changed automatic backup setting
        Profiles.scheduleAlarm(this);   // and a changed profile schedule
        super.onPause();
    }

    private void buildMain() {
        heading("Layout");
        entry("Home screen", "Grid, pages, folders and names under icons", "home");
        entry("Dock", "Show or hide it, its background and pages", "dock");
        entry("Favourites", "Tray, arc or panel, and the apps in them", "favs");
        entry("App drawer", "Orientation, pages, grid, tabs, search and hidden apps", "drawer");
        entry("Widgets", "Locking, corner radius and hold time", "widgets");
        heading("Look");
        entry("Themes & look", "Glass styles, dark mode, accent colour, buttons and panels", "themes");
        entry("Icons", "Icon style, icon packs, shape, glass finish and 3D", "icons");
        entry("Background colours", "Colour and opacity for the dock, drawer, folders, favourites and more", "bgcolours");
        entry("Wallpaper Settings", "Parallax, dimming, and a different picture on each page", "wallpaper");
        heading("Behaviour");
        entry("Gestures", "Swipes, double tap and pinch on the desktop", "gestures");
        entry("Profiles", "Work, Weekend and Night Mode that switch on by themselves", "profiles");
        entry("Notification badges", "A dot, glow or number on icons that have notifications", "badges");
        entry("Haptic feedback", "Vibration when the favourites, drawer, notifications and menu open", "haptics");
        heading("Extras");
        entry("Battery ring", "A glowing battery gauge round the front camera", "ring");
        heading("This app");
        entry("Backup & restore", "Export, import, automatic backups, move from Nova, reset", "backup");
        entry("Language", "The language of the settings", "language");
        flatRow(tr("Welcome guide"), tr("Set up the home app, badges and gestures again"), "welcome",
                () -> startActivity(new Intent(this, WelcomeActivity.class)));
        entry("About", "Version and information", "about");
        if (!isDefaultHome()) {
            button("Make Pinnacle Launcher my home app", v -> requestHomeRole());
        }
    }

    /** Asks Android's own "make this your home app" question; falls back to the Home app settings screen. */
    private void requestHomeRole() {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                android.app.role.RoleManager rm = (android.app.role.RoleManager) getSystemService(Context.ROLE_SERVICE);
                if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)
                        && !rm.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)) {
                    startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME), REQ_ROLE);
                    return;
                }
            }
        } catch (RuntimeException ignored) {
            // use the settings screen below
        }
        try {
            startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
        } catch (RuntimeException e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    /** True when Pinnacle Launcher is already the phone's home app. */
    private boolean isDefaultHome() {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                android.app.role.RoleManager rm = (android.app.role.RoleManager) getSystemService(Context.ROLE_SERVICE);
                if (rm != null) {
                    return rm.isRoleHeld(android.app.role.RoleManager.ROLE_HOME);
                }
            }
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            android.content.pm.ResolveInfo ri = getPackageManager().resolveActivity(home,
                    android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            return ri != null && ri.activityInfo != null && getPackageName().equals(ri.activityInfo.packageName);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void buildHome() {
        heading("Grid and pages");
        slider("Icon size: %d%%", LPrefs.K_ICON, 40, 200, 100);
        slider("Rows: %d", LPrefs.K_ROWS, 3, 14, 6);
        slider("Columns: %d", LPrefs.K_COLS, 3, 10, 5);
        slider("Default page: %d", LPrefs.K_DEFAULT_PAGE, 1, 10, 1);
        note("The page the Home button returns to, and the \"Default page\" gesture action.");
        check("Show page dots on the desktop", LPrefs.K_DESK_DOTS, false);
        note("The dots above the dock that show which page you are on. Off by default; the favourites handle sits where they were.");
        heading("Moving between pages");
        spinner(LPrefs.PAGE_FX, LPrefs.K_PAGE_FX, 0);
        note("How the pages look as you swipe from one to the next.");
        heading("Folders");
        spinner(LPrefs.FOLDER_STYLES, LPrefs.K_FOLDER_STYLE, 0);
        note("How a folder looks on the desktop and in the drawer. Grid shows its first four apps. Stacked fan overlaps up to three "
                + "like a hand of cards. Large preview shows the first app big with the next three small beneath it.");
        heading("Names under icons");
        check("Show the name under each icon", LPrefs.K_LABELS, true);
        slider("Name size: %d sp", LPrefs.K_LABEL_SP, 8, 16, 11);
        check("Bold names", LPrefs.K_BOLD, false);
    }


    /** Notification badges on icons, with the notification access they need. */
    private void buildBadges() {
        check("Show a badge on icons that have notifications", LPrefs.K_NOTIF_DOTS, false);
        spinner(LPrefs.NOTIF_STYLES, LPrefs.K_NOTIF_STYLE, 0);
        note("Dot is a small accent-coloured dot. Highlighted makes a soft glow pulse round the icon while the icon swells and shrinks with "
                + "it. Numbered shows how many notifications the app has (a folder adds up its apps). Pulsing icon only swells and shrinks the icon.");
        int nstyle = prefs.getInt(LPrefs.K_NOTIF_STYLE, 0);
        if (nstyle == 1 || nstyle == 3) {
            heading("Pulse");
            android.graphics.Bitmap sample = Icons.get(this, new android.content.ComponentName(this, SettingsActivity.class),
                    dp(56), LPrefs.Look.load(this).shape, "");
            IconView demo = new IconView(this, true, 12, false, 0xFFFFFFFF, "Sample", sample, dp(56));
            demo.previewBadge(3);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(110), dp(100));
            dlp.gravity = Gravity.CENTER_HORIZONTAL;
            dlp.topMargin = dp(10);
            put(demo, dlp);
            slider("Pulse speed: %d%%", LPrefs.K_NOTIF_PULSE_SPEED, 30, 300, 100);
            slider("Icon size change: %d%%", LPrefs.K_NOTIF_PULSE_SIZE, 2, 30, 8);
            if (nstyle == 1) {
                slider("Glow spread: %d%%", LPrefs.K_NOTIF_PULSE_GLOW, 0, 100, 40);
            }
            note("Speed is how fast it pulses, size change is how much bigger the icon gets at the top of each pulse, and glow spread is "
                    + "how much wider the glow grows. The sample above shows the result.");
        }
        boolean access = Notifs.hasAccess(this);
        note(access ? "Notification access is allowed. The launcher only counts notifications for each app; it never reads them."
                : "This needs notification access, which you allow in Android's settings. The launcher only counts notifications "
                + "for each app and never reads them. On Android 13 and later, if the switch there is greyed out, open Pinnacle Launcher's "
                + "App info, tap the three dots at the top right and choose Allow restricted settings.");
        if (!access) {
            button("Allow notification access", v -> {
                try {
                    startActivity(Notifs.accessSettings());
                } catch (RuntimeException e) {
                    Toast.makeText(this, tr("Could not open that settings page."), Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    private void buildWidgets() {
        heading("Moving widgets");
        check("Lock widgets", LPrefs.K_WIDGETS_LOCK, false);
        note("When on, holding a widget never drags it. It opens the menu (Resize, Edit, Remove) instead. "
                + "Turn this off to move widgets to another spot or page.");
        heading("Widget corners");
        slider("Corner radius: %d dp", LPrefs.K_WIDGET_ROUND, 0, 40, 16);
        note("Cuts every widget to this corner radius, which rounds widgets that draw square corners (Nova's is about 16). "
                + "0 leaves each widget as it draws itself. A widget that already draws bigger rounded corners of its own "
                + "can only be changed in its own settings.");
        slider("Hold time to pick up a widget: %d ms", LPrefs.K_WIDGET_HOLD, 1000, 3000, 1000);
        note("A widget is only picked up after the finger has stayed still on it for this long (never under 1 second), "
                + "so swipes between pages are ignored.");
    }

    private void buildDock() {
        check("Show the dock", LPrefs.K_DOCK_SHOW, true);
        note("Icons you put in the dock are kept while it is hidden.");
        heading("Background");
        spinner(LPrefs.DOCK_STYLES, LPrefs.K_DOCK_STYLE, 0);
        slider("Icon size: %d%%", LPrefs.K_ICON_DOCK, 40, 200, 100);
        slider("Icons in the dock: %d", LPrefs.K_DOCK, 3, 6, 5);
        heading("Position");
        slider("Distance from the bottom: %d dp", LPrefs.K_DOCK_OFFSET, -60, 60, 0);
        note("0 is the standard position. Use a negative number to move the dock lower, or a positive number to raise it.");
        heading("Dock pages");
        slider("Pages: %d", LPrefs.K_DOCK_PAGES, 1, 5, 1);
        note("With more than one page, swipe left and right on the dock to move between them.");
        check("Show page dots on the dock", LPrefs.K_DOCK_DOTS, true);
        check("Infinite swipe (after the last page, swiping on goes back to the first)", LPrefs.K_DOCK_LOOP, false);
        note("Leave Infinite swipe off for fixed pages: at the last page swiping on does nothing, and swiping back returns.");
        heading("Glass");
        slider("Glass opacity: %d%%", LPrefs.K_DOCK_ALPHA, 0, 100, 40);
    }

    private void buildFavs() {
        final LPrefs.Look look = LPrefs.Look.load(this);
        final int style = FavStyle.current(this);
        if (style == FavStyle.ARC) {
            arcPreview(look);
        }
        heading("Style");
        spinner(new String[]{"Tray", "Arc", "Panel"}, LPrefs.K_FAV_STYLE, 0);
        note(style == FavStyle.TRAY
                ? "A glass grid that rises above the dock. Hold the chevron above the dock to open it."
                : style == FavStyle.ARC
                ? "The shortcuts grow out of the chevron above the dock and sit on an arc. Swipe left or right on the arc to turn it."
                : "A translucent panel that waits just outside the edge of the screen. Swipe its handle in to pull it out.");
        int count = Favourites.compact(this).size();
        entry("Favourites", count == 0 ? "Nothing added yet: tap to choose apps and shortcuts"
                : count + (count == 1 ? " app or shortcut" : " apps and shortcuts") + " (shared by all three styles)", "favlist");

        if (style == FavStyle.PANEL) {
            check("Show the panel", LPrefs.K_FAV_ON, true);
            heading("Position");
            spinner(new String[]{"Left side of the screen", "Right side of the screen"}, LPrefs.K_PAN_SIDE, 0);
            slider("Vertical position: %d%% down the screen", LPrefs.K_PAN_Y, 5, 95, 50);
            slider("Handle size: %d dp", LPrefs.K_PAN_HANDLE, 36, 140, 64);
            note("The handle is the translucent half circle at the edge of the screen. Swipe it into the screen to open the panel, "
                    + "or tap it. Tap the handle again, or anywhere outside the panel, to close it.");
            heading("The panel");
            slider("Columns: %d", LPrefs.K_PAN_COLS, 1, 3, 1);
            slider("Panel opacity: %d%%", LPrefs.K_PAN_ALPHA, 20, 100, 70);
        } else {
            check("Show the handle above the dock", LPrefs.K_FAV_ON, true);
            note("A small chevron sits just above the dock, in the middle of the screen (above the page dots if you turn them on). Touch and hold it to open "
                    + (style == FavStyle.ARC ? "the arc" : "the tray") + ", so an ordinary swipe up for the app drawer never opens it by accident. "
                    + "You can also open it with a gesture: choose Favourites tray under Gestures.");
            slider("Hold time to open: %d ms", LPrefs.K_FAV_HOLD, 300, 1500, 600);
            slider("Height above the page dots: %d dp", LPrefs.K_FAV_OFF, -20, 60, 0);
        }

        if (style == FavStyle.TRAY) {
            heading("The tray");
            slider("Columns: %d", LPrefs.K_FAV_COLS, 3, 5, 4);
            slider("Shortcut size: %d%%", LPrefs.K_FAV_SIZE, 50, 150, 100);
            slider("Starting rows: %d", LPrefs.K_FAV_MINROWS, 1, 8, 1);
            slider("Rows available: %d (the most the tray can grow to)", LPrefs.K_FAV_ROWS, 1, 8, 3);
            note("Once every row is full the tray stops growing. If yours is full and you want room for more shortcuts, raise this: the next row appears with a + in its first slot. "
                    + "Hold a shortcut in the tray to get a Remove button above it.");
        } else {
            heading(style == FavStyle.ARC ? "The arc" : "Icons");
            slider("Icon size: %d dp", FavStyle.key(style, "size"), 28, 96, style == FavStyle.ARC ? 52 : 46);
            if (style == FavStyle.ARC) {
                slider("Spacing between icons: %d%%", FavArc.K_SPACING, 50, 220, 100);
                slider("Arc angle: %d degrees (how much of a circle it covers)", FavArc.K_ANGLE, 60, 180, 164);
                slider("Arc radius: %d dp (how big the curve is)", FavArc.K_RADIUS, 100, 300, 180);
                note("Icons fade out towards the two ends of the arc. The arc goes round: swipe past the last shortcut and it carries on from the first. "
                        + "A name with several words is stacked, one word to a line.");
            }
        }
        heading("Names");
        check("Show names under the icons", style == FavStyle.TRAY ? LPrefs.K_FAV_LABELS : FavStyle.key(style, "labels"), true);
        slider("Name size: %d sp", FavStyle.key(style, "label_sp"), 8, 20, look.labelSp);
        check("Bold names", FavStyle.key(style, "bold"), look.bold);
        colourRow("Name colour", FavStyle.key(style, "col"), look.labelCol);
    }

    /** A small picture of the arc that follows every change made on the Favourites page. */
    private void arcPreview(final LPrefs.Look look) {
        final FrameLayout stage = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(0xFF14161B);
        stage.setBackground(bg);
        final FavArc arc = new FavArc(this, new FavEvents() {
            @Override
            public void onRun(String key, View from) { }

            @Override
            public void onOpenChanged(boolean open) { }

            @Override
            public void onUserOpen() { }
        });
        stage.addView(arc, new FrameLayout.LayoutParams(1, 1, Gravity.TOP | Gravity.LEFT));
        final String[] sampleKeys = {"sys:android.settings.WIFI_SETTINGS", "sys:android.settings.BLUETOOTH_SETTINGS",
                "sys:android.settings.AIRPLANE_MODE_SETTINGS", "sys:android.settings.BATTERY_SAVER_SETTINGS",
                "sys:android.settings.DATA_USAGE_SETTINGS", "nova:quick", "nova:screenshot", "nova:lock",
                "sys:android.settings.SOUND_SETTINGS", "sys:android.settings.SETTINGS"};
        final int availW = getResources().getDisplayMetrics().widthPixels - dp(32);
        live = () -> {
            int[] want = FavArc.previewSize(this, look, 1f);
            // drawn smaller than real when it would not fit: the shape stays the same
            float sc = Math.min(1f, Math.min(availW / (float) want[0], dp(230) / (float) want[1]));
            int h = Math.round(want[1] * sc);
            ViewGroup.LayoutParams sp = stage.getLayoutParams();
            if (sp != null && sp.height != h) {
                sp.height = h;
                stage.setLayoutParams(sp);
            }
            FrameLayout.LayoutParams ap = new FrameLayout.LayoutParams(availW, h, Gravity.TOP | Gravity.LEFT);
            arc.setLayoutParams(ap);
            arc.preview(look, java.util.Arrays.asList(sampleKeys), availW, h, sc);
        };
        pinned.setVisibility(View.VISIBLE);
        pinned.addView(stage, new LinearLayout.LayoutParams(-1, dp(200)));
        live.run();
    }

    /** The Favourites page: the apps and shortcuts that the tray, the arc and the panel all show. */
    private void buildFavList() {
        final LPrefs.Look look = LPrefs.Look.load(this);
        final List<String> list = Favourites.compact(this);
        heading("Your favourites");
        if (list.isEmpty()) {
            note("Nothing here yet. Add the apps and shortcuts you want in the tray, the arc and the panel.");
        } else {
            note("Use the arrows to change the order. The first one is at the left of the tray, the left end of the arc and the top of the panel.");
        }
        for (int i = 0; i < list.size(); i++) {
            final int at = i;
            final String key = list.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(4), 0, dp(4));
            android.widget.ImageView pic = new android.widget.ImageView(this);
            pic.setImageBitmap(Favourites.icon(this, key, dp(40), look));
            row.addView(pic, new LinearLayout.LayoutParams(dp(40), dp(40)));
            TextView name = new TextView(this);
            String shown = Favourites.label(this, key);
            name.setText(shown.isEmpty() ? key : shown);
            name.setTextColor(0xFFFFFFFF);
            name.setTextSize(16);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setPadding(dp(12), 0, dp(8), 0);
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
            row.addView(favButton("\u2191", at > 0, v -> moveFav(list, at, at - 1)), new LinearLayout.LayoutParams(dp(44), dp(44)));
            row.addView(favButton("\u2193", at < list.size() - 1, v -> moveFav(list, at, at + 1)), new LinearLayout.LayoutParams(dp(44), dp(44)));
            row.addView(favButton("\u2715", true, v -> {
                list.remove(at);
                Favourites.save(this, list);
                changed();
                refreshFavList();
            }), new LinearLayout.LayoutParams(dp(44), dp(44)));
            put(row);
        }
        button("Add an app or shortcut", v -> {
            java.util.Set<String> hid = Tweaks.hidden(this);
            List<AppInfo> apps = new ArrayList<>();
            for (AppInfo a : Catalog.load(this)) {
                if (!Tweaks.isHidden(hid, a.cn)) {
                    apps.add(a);
                }
            }
            FavPicker.show(this, apps, look, key -> {
                List<String> now = Favourites.compact(this);
                if (!now.contains(key)) {
                    now.add(key);
                    Favourites.save(this, now);
                    changed();
                }
                refreshFavList();
            }, null);
        });
        if (!list.isEmpty()) {
            button("Clear all favourites", v -> new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle(tr("Clear all favourites?"))
                    .setMessage(tr("Every shortcut will be removed from the tray, the arc and the panel."))
                    .setPositiveButton(tr("Clear"), (dd, w) -> {
                        Favourites.save(this, new ArrayList<>());
                        changed();
                        refreshFavList();
                    })
                    .setNegativeButton(tr("Cancel"), null).show());
        }
    }

    private void moveFav(List<String> list, int from, int to) {
        if (to < 0 || to >= list.size()) {
            return;
        }
        String k = list.remove(from);
        list.add(to, k);
        Favourites.save(this, list);
        changed();
        refreshFavList();
    }

    private void refreshFavList() {
        clearPage();
        buildFavList();
    }

    private TextView favButton(String glyph, boolean enabled, View.OnClickListener l) {
        TextView b = new TextView(this);
        b.setText(glyph);
        b.setTextSize(20);
        b.setGravity(Gravity.CENTER);
        b.setTextColor(enabled ? 0xFFFFFFFF : 0x44FFFFFF);
        if (enabled) {
            b.setOnClickListener(l);
        }
        return b;
    }

    private void buildHaptics() {
        note("A short vibration when something opens. Each one can be switched off, and has its own pattern, strength and length. "
                + "Press Play to feel it. The phone's own \"Touch feedback\" setting still applies, and a phone without fine strength control "
                + "vibrates at its fixed strength.");
        for (final String[] ev : Haptics.EVENTS) {
            final String id = ev[0];
            heading(ev[1]);
            if (Haptics.NOTIF.equals(id)) {
                note("Only when the launcher opens the tray for you (a gesture on the home screen, such as Swipe down). "
                        + "Android does not tell a launcher when the tray is pulled down from the status bar.");
            }
            check("Vibrate", Haptics.keyOn(id), true);
            spinner(Haptics.PATTERN_NAMES, Haptics.keyPattern(id), 0);
            slider("Strength: %d%%", Haptics.keyStrength(id), 5, 100, Haptics.DEF_STRENGTH);
            slider("Length of each pulse: %d ms", Haptics.keyMs(id), 5, 200, Haptics.DEF_MS);
            button("Play", v -> Haptics.test(this, id));
        }
    }

    /** A small picture of the ring that follows every change made on this page. */
    private void ringPreview() {
        final FrameLayout stage = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(0xFF14161B);
        stage.setBackground(bg);
        final View hole = new View(this);
        android.graphics.drawable.GradientDrawable disc = new android.graphics.drawable.GradientDrawable();
        disc.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        disc.setColor(0xFF000000);
        hole.setBackground(disc);
        final BatteryRing demo = new BatteryRing(this);
        stage.addView(hole, new FrameLayout.LayoutParams(1, 1, Gravity.CENTER));
        stage.addView(demo, new FrameLayout.LayoutParams(1, 1, Gravity.CENTER));
        final int[] lv = {67};
        final boolean[] chg = {false};
        live = () -> {
            int own = LPrefs.clamp(prefs.getInt(LPrefs.K_RING_LENS, 20), 0, 60);
            float lens = dp(own > 0 ? own : 20);
            int size = BatteryRing.sizeFor(this, lens);
            FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(Math.round(lens * 2), Math.round(lens * 2), Gravity.CENTER);
            hole.setLayoutParams(hp);
            FrameLayout.LayoutParams rp = new FrameLayout.LayoutParams(size, size, Gravity.CENTER);
            demo.setLayoutParams(rp);
            demo.configure(lens);
            demo.setDemo(lv[0], chg[0]);
            // the picture grows to leave room for long ripples
            int reach = LPrefs.clamp(prefs.getInt(LPrefs.K_RING_PULSE_REACH, 26), 8, 90);
            int want = Math.max(dp(130), Math.min(dp(230), Math.round(2 * (lens + dp(reach + 14)))));
            ViewGroup.LayoutParams sp = stage.getLayoutParams();
            if (sp != null && sp.height != want) {
                sp.height = want;
                stage.setLayoutParams(sp);
            }
        };
        pinned.setVisibility(View.VISIBLE);
        pinned.addView(stage, new LinearLayout.LayoutParams(-1, dp(130)));
        live.run();
        final TextView lab = new TextView(this);
        lab.setTextColor(0xFFFFFFFF);
        lab.setPadding(0, dp(8), 0, 0);
        lab.setText("Preview charge: 67%");
        pinned.addView(lab);
        SeekBar bar = new SeekBar(this);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Skin.accent(this)));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(Skin.accent(this)));
        bar.setMax(100);
        bar.setProgress(67);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                lv[0] = p;
                lab.setText("Preview charge: " + p + "%");
                demo.setDemo(lv[0], chg[0]);
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) { }

            @Override
            public void onStopTrackingTouch(SeekBar s) { }
        });
        pinned.addView(bar);
        CheckBox c = new CheckBox(this);
        c.setText("Preview it charging");
        c.setTextColor(0xFFFFFFFF);
        c.setButtonTintList(android.content.res.ColorStateList.valueOf(Skin.accent(this)));
        c.setOnCheckedChangeListener((v, on) -> {
            chg[0] = on;
            demo.setDemo(lv[0], chg[0]);
        });
        pinned.addView(c);
        note(BuildConfig.PLAY
                ? "This is only a picture to help you set things up; it does not change anything by itself. The real ring follows "
                + "these settings when you go back to the home screen."
                : "This is only a picture to help you set things up; it does not change anything by itself. The real ring follows these "
                + "settings when you go back to the home screen (or straight away if it is shown over other apps).");
    }

    private void buildRing() {
        ringPreview();
        check("Show the battery ring round the camera", LPrefs.K_RING_ON, true);
        note("The ring starts at the top and runs counter-clockwise as the battery fills: red, then orange, yellow and "
                + "green, so a full battery is the whole ring. While the phone charges, ripples spread outward from it.");
        if (!BuildConfig.PLAY) {
            check("Also show it over other apps", LPrefs.K_RING_ALL, false);
            note("Normally the ring shows on the home screen and in the app drawer. This also draws it over every app, "
                    + "using the Pinnacle Launcher accessibility switch (see Gestures). It never reads your screen.");
        }
        heading("Position and size");
        slider("Camera hole size: %d dp (0 = as Android reports it)", LPrefs.K_RING_LENS, 0, 60, 20);
        note("The ring is centred on the camera. Android often reports a box bigger than the hole itself, which pushes the ring "
                + "too far out. Make this smaller to bring the ring in, or larger to move it out.");
        slider("Gap between the camera and the ring: %d dp", LPrefs.K_RING_GAP, -10, 40, 0);
        slider("Ring thickness: %d dp", LPrefs.K_RING_THICK, 1, 10, 4);
        slider("Move left or right: %d dp", LPrefs.K_RING_DX, -60, 60, 0);
        slider("Move up or down: %d dp", LPrefs.K_RING_DY, -60, 60, 0);
        slider("Where the ring starts: %d\u00B0 (0 = straight above the camera)", LPrefs.K_RING_START, -180, 180, 0);
        note("Turns the start of the ring round the camera. Positive numbers move it clockwise (to the right), negative ones "
                + "counter-clockwise (to the left). The ring always runs counter-clockwise from its start.");
        heading("Look");
        spinner(LPrefs.RING_STYLES, LPrefs.K_RING_STYLE, 0);
        note("\u201CRed to green along the ring\u201D draws the whole spectrum round the ring, so the colour at the end of the glow "
                + "shows the charge. \u201COne colour\u201D paints the whole glow in the colour of the current charge instead.");
        slider("Glow strength: %d%%", LPrefs.K_RING_GLOW, 0, 100, 60);
        check("Faint track for the empty part of the ring", LPrefs.K_RING_TRACK, true);
        check("Animate while charging", LPrefs.K_RING_PULSE, true);
        spinner(LPrefs.RING_ANIMS, LPrefs.K_RING_ANIM, 0);
        spinner(LPrefs.COMET_DIRS, LPrefs.K_RING_COMET_DIR, 0);
        note("Which way the comets run round the ring. It only affects the Comets animation.");
        note("Water ripples spread outward from the ring. Comets chase each other round it. Breathing glow swells and fades. Energy flow "
                + "runs along the filled part into its tip. Embers drift off and fade. With the last choice, each time the phone starts charging "
                + "it picks one at random. Turn on \u201CPreview it charging\u201D above to see each one. The speed, reach and glow settings apply "
                + "to all of them; the ripple look, electric discharge and lightning belong to the water ripples.");
        spinner(LPrefs.RIPPLE_STYLES, LPrefs.K_RING_RIPPLE_STYLE, 0);
        note("\u201CWater\u201D draws each ripple with a lit crest and a shaded trough so it looks like a wave spreading over water. "
                + "It is drawn on top, so it does not bend what is behind it.");
        slider("Electric discharge: chance of one %d%% (0 = never)", LPrefs.K_RING_CRACKLE, 0, 100, 35);
        slider("Electric discharge: how visible %d%%", LPrefs.K_RING_CRACKLE_VIS, 0, 100, 35);
        slider("Lightning spikes: chance of one %d%% (0 = never)", LPrefs.K_RING_BOLT, 0, 100, 25);
        slider("Lightning spikes: how visible %d%%", LPrefs.K_RING_BOLT_VIS, 0, 100, 60);
        note("Now and then a thin bolt of lightning leaps out from the camera to a random distance. The ripples bend it as it crosses "
                + "them, a little differently every time, and it fades as it reaches out. They only appear while the ripples are showing.");
        note("A thin, faint discharge with its own glow crawls along the middle ripple at a random spot now and then, with a fork here and there. A higher chance means more often. Lower the visibility "
                + "to make it more transparent.");
        slider("Ripple speed: %d%%", LPrefs.K_RING_PULSE_SPEED, 25, 300, 100);
        slider("How far the ripples reach: %d dp", LPrefs.K_RING_PULSE_REACH, 8, 90, 26);
    }

    private void buildWallpaper() {
        if (!recording) {
            final ParallaxPreview preview = new ParallaxPreview(this);
            pinned.setVisibility(View.VISIBLE);
            pinned.addView(preview, new LinearLayout.LayoutParams(-1, dp(230)));
            TextView hint = new TextView(this);
            hint.setText("Preview: tilt your phone, or drag your finger over the screen. It follows the sliders below as you move them.");
            hint.setTextColor(0xFFC0C6D4);
            hint.setTextSize(12);
            hint.setGravity(Gravity.CENTER);
            pinned.addView(hint);
            live = preview::invalidate;
        }
        heading("Dimming");
        slider("Dim the wallpaper: %d%%", LPrefs.K_DIM, 0, 70, 0);
        note("Darkens the wallpaper behind your icons so names stay easy to read. 0 leaves it as it is.");
        heading("Parallax");
        slider("Sideways tilt parallax: %d%%", LPrefs.K_TILT, 0, 100, 0);
        slider("Up and down tilt parallax: %d%%", LPrefs.K_TILT_V, 0, 100, LPrefs.get(this).getInt(LPrefs.K_TILT, 0));
        check("Reverse the tilt direction", LPrefs.K_TILT_INV, false);
        note("The wallpaper moves as you tilt the phone, so it seems to sit behind the icons. It uses the phone's motion sensor only while "
                + "the home screen is showing, and counts however you are holding the phone as straight. Sideways follows both rolling the phone from side "
                + "to side and turning it left and right; up and down follows leaning it forwards and back. 0 leaves that direction still.");
        slider("Swipe parallax: %d%%", LPrefs.K_PARALLAX, 0, 100, 0);
        note("The wallpaper also slides a little as you swipe from page to page.");
        slider("Zoom: %d%%", LPrefs.K_PAR_ZOOM, 100, 200, 115);
        note("How much larger than the screen the picture is drawn. A larger zoom leaves more of the picture outside the screen for the "
                + "movement to reveal, so the effect is bigger. A picture that is not the shape of the screen already has some room.");
        note("With either parallax on, the launcher draws the wallpaper picture itself so that it can move: it tries to read your current "
                + "wallpaper, and if Android does not allow that you can choose the picture here (pick the same one you use as your wallpaper). "
                + "A live wallpaper moves by itself and is left alone.");
        final boolean hasBase = PageWall.baseFile(this).exists();
        button(hasBase ? "Parallax picture: change it" : "Parallax picture: choose one", v -> {
            try {
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("image/*"), REQ_BASEWALL);
            } catch (RuntimeException e) {
                Toast.makeText(this, tr("No picture picker found."), Toast.LENGTH_SHORT).show();
            }
        });
        if (hasBase) {
            button("Parallax picture: go back to my current wallpaper", v -> {
                //noinspection ResultOfMethodCallIgnored
                PageWall.baseFile(this).delete();
                changed();
                recreate();
            });
        }
        heading("A different picture on each page");
        check("Use a different picture on each page", LPrefs.K_PW_ON, false);
        note("Pages without a picture show your normal wallpaper. The pictures fade into one another as you swipe.");
        int pages = Store.pages(this);
        for (int i = 0; i < pages; i++) {
            final int page = i;
            final boolean has = PageWall.has(this, page);
            button("Page " + (page + 1) + ": " + (has ? "change the picture" : "choose a picture"), v -> {
                try {
                    startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("image/*"), REQ_PAGEWALL + page);
                } catch (RuntimeException e) {
                    Toast.makeText(this, tr("No picture picker found."), Toast.LENGTH_SHORT).show();
                }
            });
            if (has) {
                button("Page " + (page + 1) + ": remove the picture", v -> {
                    PageWall.remove(this, page);
                    changed();
                    recreate();
                });
            }
        }
    }

    private void buildLanguage() {
        heading("Language of the settings");
        spinner(LPrefs.LANGUAGES, LPrefs.K_LANG, 0);
        String code = LPrefs.language(this);
        String shown = LPrefs.LANGUAGES[1];
        for (int i = 0; i < LPrefs.LANG_CODES.length; i++) {
            if (LPrefs.LANG_CODES[i].equals(code)) {
                shown = LPrefs.LANGUAGES[i + 1];
            }
        }
        note("By default the launcher uses your phone's language when it is one of these, and English when it is not. Now using: "
                + shown + ".");
        note("Your choice is saved. The settings screens are translated; anything that has no translation yet shows in English.");
    }

    private void buildDrawer() {
        entry("Search & hidden apps", "How search results look and which apps are hidden", "search");
        heading("Orientation");
        spinner(new String[]{"Pages: swipe sideways", "Vertical: scroll up and down"}, LPrefs.K_DRAWER_DIR, 0);
        final boolean vert = prefs.getInt(LPrefs.K_DRAWER_DIR, 0) == 1;
        if (vert) {
            note("The apps run down in one long list. Pull down from the top to close it. Swipe sideways to change tab, if that is switched on below.");
            heading("Layout");
            slider("Icon size: %d%%", LPrefs.K_VD_ICON, 40, 200, 100);
            slider("Columns: %d", LPrefs.K_VD_COLS, 3, 6, 4);
            slider("Rows on screen at once: %d", LPrefs.K_VD_ROWS, 3, 10, 6);
            note("More rows on screen makes each row shorter, so the icons sit closer together. Apps run alphabetically left to right, row by row.");
        } else {
            heading("Layout of each page");
            slider("Icon size: %d%%", LPrefs.K_ICON_DRAWER, 40, 200, 100);
            slider("Columns: %d", LPrefs.K_DRAWER_COLS, 3, 6, 4);
            slider("Rows: %d", LPrefs.K_DRAWER_ROWS, 3, 8, 5);
            note("Apps run alphabetically left to right, row by row, and carry on at the top left of the next page.");
        }
        check("Pin the most used apps in the first row", LPrefs.K_PINNED, true);
        note("Turn this off to show only the alphabetical list.");
        slider("Space above the icons: %d dp", LPrefs.K_DRAWER_TOP, 0, 60, 0);
        heading("Order of apps");
        spinner(LPrefs.DRAWER_SORTS, LPrefs.K_DRAWER_SORT, 0);
        check("Show an A\u2013Z strip down the right edge", LPrefs.K_ALPHA_BAR, false);
        note("The strip appears when apps are sorted A to Z or Z to A. Touch or slide along it to jump to a letter.");
        check(vert ? "Swipe sideways to change tab" : "Swipe past the last page to change tab", LPrefs.K_TAB_SWIPE, false);
        note(vert ? "Swiping left goes to the next tab, and swiping right goes back."
                : "Swiping left on the last page goes to the next tab, and swiping right on the first page goes back.");
        heading("Names under icons");
        check("Show the name under each icon", vert ? LPrefs.K_VD_LABELS : LPrefs.K_LABELS_DRAWER, true);
        slider("Name size: %d sp", vert ? LPrefs.K_VD_LABEL_SP : LPrefs.K_LABEL_SP_DRAWER, 8, 18, 12);
        check("Bold names", vert ? LPrefs.K_VD_BOLD : LPrefs.K_BOLD_DRAWER, false);
        heading("Category tabs");
        note("Hold an app in the drawer and let go without moving it to choose its category. "
                + "Hold a tab to rename or delete it, and tap + to make a new one.");
        spinner(LPrefs.TAB_STYLES, LPrefs.K_TAB_STYLE, 0);
        slider("Tab text size: %d sp", LPrefs.K_TAB_SP, 10, 20, 14);
        heading("Background");
        colourRow("Drawer tint", LPrefs.K_DRAWER_TINT, prefs.getInt(LPrefs.K_TINT, 0xFF8E939C));
        slider("Glass opacity: %d%%", LPrefs.K_DRAWER_ALPHA, 0, 100, 12);
        check("Blur the wallpaper behind the drawer (Android 12 and later)", LPrefs.K_BLUR, true);
        slider("Blur strength: %d dp", LPrefs.K_BLUR_DP, 0, 100, 32);
    }

    private void buildSearch() {
        heading("Search");
        check("Show search results as icons with names (instead of a list)", LPrefs.K_SEARCH_GRID, false);
        note("You can also switch between the two with the button inside the search box.");
        slider("Suggested apps before you type: %d", LPrefs.K_SEARCH_SUGGEST, 0, 24, 8);
        note("Your most used apps, shown when the search box is empty. 0 shows none.");
        check("Offer to search the web for what I typed", LPrefs.K_SEARCH_WEB, false);
        heading("Hidden apps");
        check("Enable hidden apps", LPrefs.K_HIDDEN_ON, true);
        note("Shows an eye icon at the top right of the app drawer. It opens your hidden apps after your fingerprint, face or "
                + "screen lock. Turn this off to remove the eye icon and the Hide from drawer option; apps that are already "
                + "hidden stay hidden.");
        button("Choose apps to hide\u2026", v -> Lock.require(this, this::showHiddenApps));
        note("Hide an app from the drawer (hold it and let go, then Hide from drawer). Hidden apps stay installed and keep "
                + "working on the desktop. This list asks for your fingerprint or screen lock too.");
    }

    private void showHiddenApps() {
        final List<AppInfo> list = Catalog.load(this);
        final java.util.Set<String> hid = Tweaks.hidden(this);
        String[] names = new String[list.size()];
        final boolean[] on = new boolean[list.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = list.get(i).label;
            on[i] = Tweaks.isHidden(hid, list.get(i).cn);
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(tr("Hidden apps"))
                .setMultiChoiceItems(names, on, (d, i, checked) -> on[i] = checked)
                .setPositiveButton(tr("Save"), (d, w) -> {
                    java.util.Set<String> now = new java.util.HashSet<>();
                    for (int i = 0; i < on.length; i++) {
                        if (on[i]) {
                            now.add(list.get(i).cn.flattenToString());
                        }
                    }
                    Tweaks.setHiddenAll(this, now);
                    LPrefs.bump(this);
                })
                .setNegativeButton(tr("Cancel"), null).show();
    }

    private void darkModeControls() {
        spinner(LPrefs.DARK_MODES, LPrefs.K_DARK_MODE, Skin.darkMode(this));
        if (Skin.darkMode(this) == 3) {
            timeRow("Dark from", LPrefs.K_DARK_FROM, 20 * 60);
            timeRow("Light again at", LPrefs.K_DARK_TO, 7 * 60);
        }
        note("A deeper, darker glass for folders, buttons, panels, the dock, the app drawer, the tray and these settings. "
                + "\"Follow the system\" uses Android's own dark theme setting.");
    }

    private void accentControls() {
        accentRow();
        if (Build.VERSION.SDK_INT >= 27) {
            check("Match the accent colour to my wallpaper", LPrefs.K_ACCENT_WALL, false);
        }
        note("Used for headings, switches, sliders and highlights.");
    }

    private void glassIconControls() {
        check("Glass finish on icons", LPrefs.K_ICON_GLASS, false);
        note("Adds a light sheen and a bright rim to icons. It needs a shape chosen above; Original leaves icons as the app drew them.");
        if (Build.VERSION.SDK_INT >= 33) {
            check("Themed glass icons for system icons", LPrefs.K_ICON_THEMED, false);
            note("You can also pick \"Glass icons (themed)\" under Icon pack in Icons, separately for the desktop and the drawer.");
            spinner(LPrefs.GLYPH_COLOURS, LPrefs.K_ICON_GLYPH, 0);
            check("Tint the glass", LPrefs.K_ICON_TINT_ON, false);
            colourRow("Glass tint colour", LPrefs.K_ICON_TINT, 0xFF2F6BFF);
            slider("Tint strength: %d%%", LPrefs.K_ICON_TINT_AMT, 0, 100, 45);
            note("Draws apps that have a single-colour icon as a clear glass tile with a light rim and the symbol on it. "
                    + "The symbol colour is chosen above. Apps without a single-colour icon keep their normal icon, and an icon "
                    + "pack's icons are left alone.");
            note("Apps that have no single-colour icon:");
            spinner(LPrefs.FALLBACKS, LPrefs.K_ICON_FALLBACK, 0);
            note("Greyscale keeps the whole design: each colour becomes a shade of grey, so the icon stays recognisable on glass. "
                    + "A silhouette is a single flat shape and works best for simple logos. Where an icon can't be reduced to a clean "
                    + "logo (a photo or a solid square) the whole icon is shrunk onto the glass instead, in grey for the greyscale choice. "
                    + "The symbol colour above does not change greyscale icons.");
            button("Check which apps have themed icons", v -> checkThemed());
        } else {
            note("Themed glass icons need Android 13 or later.");
        }
    }

    /** Counts the apps that offer a single-colour icon and shows what the launcher is set to do with them. */
    private void checkThemed() {
        Toast.makeText(this, tr("Checking your apps\u2026"), Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            List<AppInfo> apps = Catalog.load(this);
            int adaptive = 0;
            int viaIcon = 0;
            int usable = 0;
            StringBuilder sample = new StringBuilder();
            for (AppInfo a : apps) {
                android.graphics.drawable.Drawable d;
                try {
                    d = getPackageManager().getActivityIcon(a.cn);
                } catch (Exception e) {
                    continue;
                }
                boolean ad = d instanceof android.graphics.drawable.AdaptiveIconDrawable;
                if (ad) {
                    adaptive++;
                    if (((android.graphics.drawable.AdaptiveIconDrawable) d).getMonochrome() != null) {
                        viaIcon++;
                    }
                }
                if (Icons.monochrome(this, a.cn, d) != null) {
                    usable++;
                    if (sample.length() < 120) {
                        sample.append(sample.length() == 0 ? "" : ", ").append(a.label);
                    }
                }
            }
            final String home = Skin.effectivePack(this, prefs.getString(LPrefs.K_PACK_HOME, ""));
            final String drawerPack = Skin.effectivePack(this, prefs.getString(LPrefs.K_PACK_DRAWER, ""));
            final StringBuilder msg = new StringBuilder();
            msg.append("Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
            msg.append("Desktop and dock icons: ").append(Skin.themedIcons(this, Skin.effectivePack(this, prefs.getString(LPrefs.K_PACK_HOME, "")))
                    ? "themed glass" : "not themed").append("\n");
            msg.append("App drawer icons: ").append(Skin.themedIcons(this, Skin.effectivePack(this, prefs.getString(LPrefs.K_PACK_DRAWER, "")))
                    ? "themed glass" : "not themed").append("\n");
            msg.append("Icon shape: ").append(LPrefs.SHAPES[LPrefs.clamp(prefs.getInt(LPrefs.K_SHAPE, 0), 0, LPrefs.SHAPES.length - 1)]).append("\n");
            msg.append("\n");
            msg.append(apps.size()).append(" apps checked.\n");
            msg.append(adaptive).append(" have an adaptive icon.\n");
            msg.append(viaIcon).append(" have a single-colour layer in the icon itself.\n");
            msg.append(usable).append(" can be themed in total.");
            if (sample.length() > 0) {
                msg.append("\n\nFor example: ").append(sample);
            }
            boolean realPack = (!home.isEmpty() && !Skin.ownPack(home))
                    || (!drawerPack.isEmpty() && !Skin.ownPack(drawerPack));
            if (usable > 0 && realPack) {
                msg.append("\n\nAn icon pack is set, and its icons are used instead of themed ones.");
            }
            final int total = usable;
            runOnUiThread(() -> {
                if (!isFinishing()) {
                    new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                            .setTitle(total == 0 ? "No apps can be themed" : "Themed icons")
                            .setMessage(msg)
                            .setPositiveButton(tr("OK"), null).show();
                }
            });
        }, "themed-check").start();
    }

    private Button glassButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setStateListAnimator(null);
        GlassButton.apply(b);
        return b;
    }

    private void timeRow(String titleEn, final String key, final int def) {
        final String title = tr(titleEn);
        final Button b = glassButton("");
        final Runnable paint = () -> {
            int m = prefs.getInt(key, def);
            b.setText(String.format(java.util.Locale.getDefault(), "%s   %02d:%02d", title, m / 60, m % 60));
        };
        paint.run();
        b.setOnClickListener(v -> {
            int m = prefs.getInt(key, def);
            new android.app.TimePickerDialog(this, (tp, h, mi) -> {
                prefs.edit().putInt(key, h * 60 + mi).apply();
                paint.run();
                changed();
                recreate();
            }, m / 60, m % 60, true).show();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(52));
        lp.topMargin = dp(8);
        put(b, lp);
    }

    // ---- profiles

    private void buildProfiles() {
        note("A profile changes how the launcher looks and behaves for a while. It can switch itself on at set times, or you can pick one by hand. "
                + "The launcher changes over when you next open it, and the clock is checked while it is open.");
        heading("Current profile");
        spinner(new String[]{"Automatic (follow the schedules)", "Normal", "Work", "Weekend", "Night Mode"}, LPrefs.K_PROF_MODE, 0);
        String now = Profiles.note(this);
        note(now == null ? "Right now: Normal." : "Right now: " + now.replace(" is on", "").replace(" mode", "") + ".");
        check("Show a note on the desktop while a profile is on", LPrefs.K_PROF_NOTE, true);
        note("A small pill at the top of the desktop. Tap it to come back to this page.");
        for (int id = Profiles.WORK; id <= Profiles.NIGHT; id++) {
            profileSection(id);
        }
    }

    private void profileSection(final int id) {
        heading(Profiles.NAMES[id] + (id == Profiles.NIGHT ? "" : " mode"));
        check("Switch on automatically", LPrefs.kp("sched", id), false);
        check("Follow system Modes / routines", LPrefs.kp("sys", id), false);
        if (id == Profiles.NIGHT || prefs.getBoolean(LPrefs.kp("sys", id), false)) {
            note("Also switches on while one of your phone's Modes (Bedtime, Driving, Do Not Disturb...) is on and silencing it. "
                    + "Android tells the launcher that a Mode is on but not which one, and a Mode that silences nothing cannot be seen. "
                    + "It is checked when you open the launcher and while it is showing.");
        }
        if (prefs.getBoolean(LPrefs.kp("sched", id), false)) {
            timeRow("From", LPrefs.kp("from", id), Profiles.from(prefs, id));
            timeRow("Until", LPrefs.kp("to", id), Profiles.to(prefs, id));
            final Button db = glassButton("Days   " + Profiles.daysSummary(Profiles.days(prefs, id)));
            db.setOnClickListener(v -> {
                final int[] mask = {Profiles.days(prefs, id)};
                final boolean[] on = new boolean[7];
                for (int i = 0; i < 7; i++) {
                    on[i] = (mask[0] & (1 << i)) != 0;
                }
                new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                        .setTitle(tr("Days for ") + Profiles.NAMES[id])
                        .setMultiChoiceItems(Profiles.DAYS, on, (d, i, checked) -> on[i] = checked)
                        .setPositiveButton(tr("Save"), (d, w) -> {
                            int m = 0;
                            for (int i = 0; i < 7; i++) {
                                if (on[i]) {
                                    m |= 1 << i;
                                }
                            }
                            prefs.edit().putInt(LPrefs.kp("days", id), m).apply();
                            changed();
                            recreate();
                        })
                        .setNegativeButton(tr("Cancel"), null).show();
            });
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, dp(52));
            dlp.topMargin = dp(8);
            put(db, dlp);
            note("If two schedules overlap, Night Mode wins over Work, and Work over Weekend. A window that ends before it starts, "
                    + "such as 22:00 to 06:00, runs overnight.");
        }
        note("Dark mode while this profile is on:");
        spinner(new String[]{"Leave it as it is", "Light", "Dark"}, LPrefs.kp("dark", id), Profiles.darkChoice(prefs, id));
        if (id == Profiles.WORK) {
            final int n = Profiles.workSet(this).size();
            button(n == 0 ? "Choose work apps\u2026" : "Work apps: " + n + " chosen\u2026", v -> showWorkApps());
            note("In Work mode these apps get their own row at the top of the app drawer.");
            check("Show the work apps in other profiles too", LPrefs.K_WORK_EVERYWHERE, false);
        } else if (id == Profiles.NIGHT) {
            slider("Dim level: %d%%", LPrefs.K_NIGHT_LEVEL, 0, 80, 40);
            spinner(Profiles.TINTS, LPrefs.K_NIGHT_TINT, 0);
            note("A dimming layer over the launcher. Warm amber is easier on the eyes at bedtime; it does not change other apps.");
        }
    }

    private void showWorkApps() {
        final List<AppInfo> list = Catalog.load(this);
        final java.util.Set<String> cur = Profiles.workSet(this);
        String[] names = new String[list.size()];
        final boolean[] on = new boolean[list.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = list.get(i).label;
            on[i] = cur.contains(list.get(i).cn.flattenToString());
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(tr("Work apps"))
                .setMultiChoiceItems(names, on, (d, i, checked) -> on[i] = checked)
                .setPositiveButton(tr("Save"), (d, w) -> {
                    java.util.Set<String> now = new java.util.HashSet<>();
                    for (int i = 0; i < on.length; i++) {
                        if (on[i]) {
                            now.add(list.get(i).cn.flattenToString());
                        }
                    }
                    prefs.edit().putStringSet(LPrefs.K_WORK_APPS, now).apply();
                    LPrefs.bump(this);
                    recreate();
                })
                .setNegativeButton(tr("Cancel"), null).show();
    }

    private void buildThemes() {
        main = true;       // each theme is its own glass card
        note("Choose how the launcher looks. A Glass style also sets the panel colours and opacity, dark mode, accent colour and button style. "
                + "Your layout, icons, gestures and other settings stay as they are.");
        main = true;
        final String cur = Themes.current(this);
        Themes.Theme shown = Themes.ALL[0];
        for (Themes.Theme t : Themes.ALL) {
            if (t.id.equals(cur)) {
                shown = t;
            }
        }
        LinearLayout grow = new LinearLayout(this);
        grow.setGravity(Gravity.CENTER_VERTICAL);
        grow.setPadding(dp(12), dp(12), dp(14), dp(12));
        grow.setBackground(new GlassDrawable(Skin.accent(this), 38, dp(22), false, density));
        grow.addView(new ThemePreview(this, shown, density), new LinearLayout.LayoutParams(dp(66), dp(88)));
        LinearLayout gtexts = new LinearLayout(this);
        gtexts.setOrientation(LinearLayout.VERTICAL);
        gtexts.setPadding(dp(16), 0, dp(8), 0);
        TextView gn = new TextView(this);
        gn.setText("Glass");
        gn.setTextSize(18);
        gn.setTextColor(0xFFFFFFFF);
        gn.setTypeface(null, android.graphics.Typeface.BOLD);
        gtexts.addView(gn);
        TextView gd = new TextView(this);
        gd.setText("Glass icons, folders and panels in six styles. Now: " + shown.name + ".");
        gd.setTextSize(14);
        gd.setTextColor(0xFFC0C6D4);
        gtexts.addView(gd);
        grow.addView(gtexts, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView gmark = new TextView(this);
        gmark.setText("\u203A");
        gmark.setTextSize(28);
        gmark.setTextColor(0x99FFFFFF);
        grow.addView(gmark);
        grow.setOnClickListener(v -> {
            startActivity(new Intent(this, SettingsActivity.class).putExtra(EXTRA_PAGE, "glass"));
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        });
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, -2);
        glp.bottomMargin = dp(10);
        rootPage.addView(grow, glp);
        main = false;
        card = null;
        heading("Personal style");
        darkModeControls();
        heading("Accent colour");
        accentControls();
        heading("Colours");
        colourRow("Glass tint", LPrefs.K_TINT, 0xFF8E939C);
        heading("Buttons");
        spinner(LPrefs.BUTTON_STYLES, LPrefs.K_BUTTON_STYLE, 0);
        note("The shape of the glass buttons, such as the \u2212 and + that add and remove pages.");
        heading("Panels and folders");
        check("Light frosted panels and folders (iOS style)", LPrefs.K_IOS_STYLE, false);
        note("Folders and pop-up panels become light, frosted glass like the glass icons, instead of near-black glass.");
    }

    /** The icons page: the icon style and its colours, the shape, the glass finish, 3D, and the name colour. */
    private void buildIcons() {
        main = false;
        card = null;
        iconStylePreview();
        heading("Icon style");
        spinner(new String[]{"Glass", "Dark mode icons", "Light mode icons", "Icon pack", "Dark at night, light by day"}, LPrefs.K_ICON_MODE, 0);
        final int iconMode = Skin.iconMode(this);
        final boolean byDay = Skin.iconStyleChoice(this) == 4;
        if (iconMode != 0) {
            if (iconMode == 3) {
                note("Use the icons from an icon pack app. The dock uses the desktop's choice.");
                heading("Icon pack");
                packRow("Desktop and dock icons", LPrefs.K_PACK_HOME);
                packRow("App drawer icons", LPrefs.K_PACK_DRAWER);
            } else if (byDay) {
                note("Dark icons are used while dark mode is on (including Night Mode and any schedule), and light icons the rest of the time. "
                        + "Set when dark mode is on under Personal style in Themes & look.");
                heading("Dark icons (night)");
                modeControls(1);
                heading("Light icons (day)");
                modeControls(2);
            } else {
                modeControls(iconMode);
            }
            main = false;
            card = null;
        }
        heading("Icon shape");
        shapeRow();
        note("The shape applies to Glass, Dark mode and Light mode icons alike. Original keeps each app's own shape.");
        if (iconMode == 0) {
            heading("Glass icons");
            glassIconControls();
        }
        heading("3D icons");
        threeDControls();
        heading("Names");
        colourRow("Name colour", LPrefs.K_LABEL_COL, 0xFFFFFFFF);
    }

    /** The colours of the dark or light icon style. */
    private void modeControls(final int mode) {
        note(mode == 1
                ? "Every icon sits on a dark tile of your choosing. Its artwork is turned to greys, then tinted with the overlay colour."
                : "Every icon sits on a light tile of your choosing. Its artwork is turned to greys, then tinted with the overlay colour.");
        heading("Tile");
        bgRow("Tile colour", Skin.modeKey(mode, "bg"), Skin.modeKey(mode, "bga"),
                mode == 1 ? 0xFF1C1F26 : 0xFFF1F0EC, mode == 1 ? 92 : 95);
        note("Use the wheel for the colour, Lightness to make it paler or darker, and Opacity to let the wallpaper show through.");
        heading("Artwork tint");
        colourRow("Overlay colour", Skin.modeKey(mode, "ov"), mode == 1 ? 0xFF9DB8FF : 0xFF55627F);
        slider("Overlay strength: %d%%", Skin.modeKey(mode, "ova"), 0, 100, 35);
        note("0% leaves the artwork plain grey. Higher values colour the greys with the overlay colour. Icons you changed by hand keep "
                + "their own look. Icon packs apply under the Icon pack style.");
        button("Reset this style's colours", v -> {
            SharedPreferences.Editor e = prefs.edit();
            for (String w : new String[]{"bg", "bga", "ov", "ova"}) {
                e.remove(Skin.modeKey(mode, w));
            }
            e.apply();
            changed();
            recreate();
        });
    }

    /** 3D icons: they work with every icon style. */
    private void threeDControls() {
        check("3D icons", LPrefs.K_ICON_3D, false);
        note("Gives the colours inside each icon depth. By default the darker colours sit at the back and the lighter ones stand "
                + "in front, getting lighter the nearer they are.");
        check("Inverse (lighter colours at the back)", LPrefs.K_ICON_3D_INV, false);
        slider("Depth: %d%%", LPrefs.K_ICON_3D_AMT, 10, 100, 60);
    }

    /** A row of example icons, drawn again whenever a setting on the page changes. */
    private void iconStylePreview() {
        if (recording) {
            return;
        }
        final LinearLayout stage = new LinearLayout(this);
        stage.setGravity(Gravity.CENTER);
        stage.setPadding(dp(8), dp(14), dp(8), dp(14));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF5B3F8C, 0xFF1F6F8F, 0xFF2D8F6A});
        bg.setCornerRadius(dp(16));
        stage.setBackground(bg);
        final List<android.content.ComponentName> sample = new ArrayList<>();
        String[] likely = {"com.google.android.dialer", "com.android.chrome", "com.google.android.apps.messaging",
                "com.google.android.GoogleCamera", "com.android.settings", "com.google.android.apps.photos",
                "com.google.android.youtube", "com.google.android.apps.maps", "com.google.android.gm"};
        List<AppInfo> all = Catalog.load(this);
        for (String pkg : likely) {
            for (AppInfo a : all) {
                if (sample.size() < 5 && a.cn.getPackageName().equals(pkg)) {
                    sample.add(a.cn);
                    break;
                }
            }
        }
        for (AppInfo a : all) {
            if (sample.size() >= 5) {
                break;
            }
            if (!sample.contains(a.cn)) {
                sample.add(a.cn);
            }
        }
        final int shape = LPrefs.Look.load(this).shape;
        live = () -> {
            stage.removeAllViews();
            int size = Math.min(dp(60), (getResources().getDisplayMetrics().widthPixels - dp(64)) / 5 - dp(8));
            for (android.content.ComponentName cn : sample) {
                android.widget.ImageView iv = new android.widget.ImageView(this);
                iv.setImageBitmap(Icons.preview(this, cn, size, shape));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
                lp.setMargins(dp(4), 0, dp(4), 0);
                stage.addView(iv, lp);
            }
        };
        pinned.setVisibility(View.VISIBLE);
        pinned.addView(stage, new LinearLayout.LayoutParams(-1, -2));
        live.run();
    }

    /** A button that shows a colour and, when asked, its opacity, and opens the colour chooser. */
    private void bgRow(String titleEn, final String colKey, final String alphaKey, final int defCol, final int defAlpha) {
        final String title = tr(titleEn);
        final Button b = new Button(this);
        reg(title, b);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setStateListAnimator(null);
        GlassButton.apply(b);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setPadding(dp(16), 0, dp(16), 0);
        final Runnable paintIt = () -> {
            int col = prefs.getInt(colKey, defCol) | 0xFF000000;
            int a = alphaKey == null ? 100 : LPrefs.clamp(prefs.getInt(alphaKey, defAlpha), 0, 100);
            GradientDrawable sw = new GradientDrawable();
            sw.setColor((col & 0xFFFFFF) | (Math.round(a * 2.55f) << 24));
            sw.setCornerRadius(dp(6));
            sw.setStroke(dp(1), 0x66808080);
            sw.setSize(dp(28), dp(28));
            b.setText(title + String.format("   #%06X", col & 0xFFFFFF) + (alphaKey == null ? "" : "   " + a + "%"));
            b.setCompoundDrawablesWithIntrinsicBounds(sw, null, null, null);
            b.setCompoundDrawablePadding(dp(12));
        };
        paintIt.run();
        b.setOnClickListener(v -> {
            int col = prefs.getInt(colKey, defCol) | 0xFF000000;
            if (alphaKey == null) {
                ColourDialog.show(this, title, col, c2 -> {
                    prefs.edit().putInt(colKey, c2 | 0xFF000000).apply();
                    paintIt.run();
                    changed();
                    restyleIf(colKey);
                });
            } else {
                ColourDialog.showWithOpacity(this, title, col, prefs.getInt(alphaKey, defAlpha), (c2, a2) -> {
                    prefs.edit().putInt(colKey, c2 | 0xFF000000).putInt(alphaKey, a2).apply();
                    paintIt.run();
                    changed();
                    restyleIf(colKey);
                });
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        lp.topMargin = dp(10);
        lp.bottomMargin = dp(4);
        put(b, lp);
    }

    /** The colour and opacity of every background panel, in one place. */
    private void buildBackgrounds() {
        note("Tap a panel to choose its colour with the wheel, make it lighter or darker, and set how see-through it is. "
                + "With dark mode on, the dock, drawer and page tray are also deepened a little, as before.");
        int glassTint = prefs.getInt(LPrefs.K_TINT, 0xFF8E939C);
        heading("Home screen");
        bgRow("Dock", LPrefs.K_BG_DOCK, LPrefs.K_DOCK_ALPHA, glassTint, 40);
        bgRow("Page tray (hold the home screen)", LPrefs.K_TRAY_TINT, LPrefs.K_TRAY_ALPHA, 0xFF0A0C11, 94);
        heading("App drawer");
        bgRow("App drawer", LPrefs.K_DRAWER_TINT, LPrefs.K_DRAWER_ALPHA, glassTint, 12);
        heading("Favourites");
        bgRow("Tray, arc and panel", LPrefs.K_BG_FAV, LPrefs.K_BG_FAV_A, 0xFF12141A, 94);
        heading("Windows and folders");
        bgRow("Pop-up windows (search, pickers, colour chooser)", LPrefs.K_BG_POP, LPrefs.K_BG_POP_A, 0xFF12141A, 92);
        bgRow("Folders", LPrefs.K_BG_FOLDER, LPrefs.K_BG_FOLDER_A, 0xFF3A4254, 66);
        heading("These settings screens");
        bgRow("Background", LPrefs.K_SET_BG, null, 0xFF10182C, 100);
        bgRow("Cards", LPrefs.K_SET_TINT, LPrefs.K_SET_ALPHA, 0xFFB8C4E0, 24);
        check("See the wallpaper through the settings", LPrefs.K_SET_SEE, false);
        slider("Background strength: %d%%", LPrefs.K_SET_VEIL, 10, 100, 55);
        if (Build.VERSION.SDK_INT >= 31) {
            slider("Wallpaper blur: %d%%", LPrefs.K_SET_BLUR, 0, 100, 50);
        }
        note("With the wallpaper showing, the background colour above lets it show through (never the home screen). "
                + "A lower strength shows more of the wallpaper; keep it high enough to read the text. "
                + "The blur needs Android 12 or newer and is switched off by battery saver.");
        button("Reset favourites, pop-ups and folders", v -> {
            prefs.edit().remove(LPrefs.K_BG_FAV).remove(LPrefs.K_BG_FAV_A).remove(LPrefs.K_BG_POP).remove(LPrefs.K_BG_POP_A)
                    .remove(LPrefs.K_BG_FOLDER).remove(LPrefs.K_BG_FOLDER_A).remove(LPrefs.K_BG_DOCK).apply();
            changed();
            recreate();
        });
        note("This returns those panels to the look their style gives them. The dock, drawer, page tray and settings keep the colours above.");
    }

    /** The six glass styles, one card each. */
    private void buildGlass() {
        main = true;       // each style is its own glass card
        note("Pick a glass style. A style sets the glass colours and opacity, dark mode, accent colour, button style, icon shape and "
                + "glass finish, and the look of these settings. Your layout, icons, gestures and other settings stay as they are.");
        final String cur = Themes.current(this);
        for (final Themes.Theme t : Themes.ALL) {
            final boolean sel = t.id.equals(cur);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(12), dp(14), dp(12));
            row.setBackground(sel ? new GlassDrawable(Skin.accent(this), 38, dp(22), false, density) : cardBg());
            row.addView(new ThemePreview(this, t, density), new LinearLayout.LayoutParams(dp(66), dp(88)));
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(dp(16), 0, dp(8), 0);
            TextView n = new TextView(this);
            n.setText(t.name);
            n.setTextSize(18);
            n.setTextColor(0xFFFFFFFF);
            n.setTypeface(null, android.graphics.Typeface.BOLD);
            texts.addView(n);
            TextView d = new TextView(this);
            d.setText(t.blurb);
            d.setTextSize(14);
            d.setTextColor(0xFFC0C6D4);
            texts.addView(d);
            row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView mark = new TextView(this);
            mark.setText(sel ? "\u2713" : "\u203A");
            mark.setTextSize(sel ? 22 : 28);
            mark.setTextColor(sel ? 0xFFFFFFFF : 0x99FFFFFF);
            row.addView(mark);
            row.setOnClickListener(v -> new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle(t.name)
                    .setMessage(tr("Apply this theme? It replaces your glass colours, opacity, buttons and icon style."))
                    .setPositiveButton(tr("Apply"), (dl, w) -> {
                        Themes.apply(this, t);
                        recreate();
                    })
                    .setNegativeButton(tr("Cancel"), null).show());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(10);
            rootPage.addView(row, lp);
        }
    }

    /** A little home screen drawn in a theme's colours: icons on a wallpaper and a glass dock. */
    private static final class ThemePreview extends View {
        private final Themes.Theme t;
        private final float d;

        ThemePreview(Context c, Themes.Theme t, float density) {
            super(c);
            this.t = t;
            this.d = density;
        }

        @Override
        protected void onDraw(android.graphics.Canvas cv) {
            float w = getWidth();
            float h = getHeight();
            android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            android.graphics.RectF r = new android.graphics.RectF(0, 0, w, h);
            p.setShader(new android.graphics.LinearGradient(0, 0, w, h, t.previewA, t.previewB,
                    android.graphics.Shader.TileMode.CLAMP));
            cv.drawRoundRect(r, 14 * d, 14 * d, p);
            p.setShader(null);
            float s = w * 0.26f;
            float gap = w * 0.09f;
            float x0 = (w - 2 * s - gap) / 2f;
            float y0 = h * 0.14f;
            for (int i = 0; i < 4; i++) {
                cv.save();
                cv.translate(x0 + (i % 2) * (s + gap), y0 + (i / 2) * (s + gap));
                android.graphics.Path path = Icons.shapePath(t.shape == 0 ? 3 : t.shape, s);
                p.setStyle(android.graphics.Paint.Style.FILL);
                p.setColor((t.glassIcons || t.glassPack) ? 0x66FFFFFF : 0xDDFFFFFF);
                cv.drawPath(path, p);
                if (t.glassIcons || t.glassPack) {
                    p.setStyle(android.graphics.Paint.Style.STROKE);
                    p.setStrokeWidth(Math.max(1f, d));
                    p.setColor(0xE6FFFFFF);
                    cv.drawPath(path, p);
                }
                cv.restore();
            }
            android.graphics.RectF dock = new android.graphics.RectF(w * 0.1f, h * 0.74f, w * 0.9f, h * 0.92f);
            p.setStyle(android.graphics.Paint.Style.FILL);
            p.setColor((t.tint & 0xFFFFFF) | (Math.round(Math.max(40, t.dockAlpha) * 2.55f) << 24));
            cv.drawRoundRect(dock, 8 * d, 8 * d, p);
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, d));
            p.setColor(0x99FFFFFF);
            cv.drawRoundRect(dock, 8 * d, 8 * d, p);
            p.setStyle(android.graphics.Paint.Style.FILL);
            p.setColor(t.accent | 0xFF000000);
            cv.drawCircle(w * 0.5f, h * 0.83f, w * 0.045f, p);
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.5f, 1.5f * d));
            p.setColor(0xB0FFFFFF);
            cv.drawRoundRect(r, 14 * d, 14 * d, p);
        }
    }

    /** A row of gradient circles to pick the accent colour, and one to choose any colour. */
    private void accentRow() {
        final int cur = Skin.accent(this);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(4));
        for (int i = 0; i <= Skin.ACCENTS.length; i++) {
            final boolean custom = i == Skin.ACCENTS.length;
            final int col = custom ? 0 : Skin.ACCENTS[i];
            TextView dot = new TextView(this);
            dot.setGravity(Gravity.CENTER);
            dot.setTextSize(22);
            dot.setTextColor(0xFFFFFFFF);
            android.graphics.drawable.GradientDrawable g;
            boolean sel;
            if (custom) {
                g = new android.graphics.drawable.GradientDrawable();
                g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                g.setColor(0x33FFFFFF);
                dot.setText("+");
                sel = false;
                boolean preset = false;
                for (int a : Skin.ACCENTS) {
                    preset |= a == cur;
                }
                sel = !preset;
                if (sel) {
                    g.setColor(cur);
                    dot.setText("");
                }
            } else {
                g = new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                        new int[]{col, Skin.ACCENTS_END[i]});
                g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                sel = col == cur;
            }
            g.setStroke(sel ? dp(3) : Math.max(1, dp(1)), sel ? 0xFFFFFFFF : 0x66FFFFFF);
            dot.setBackground(g);
            dot.setOnClickListener(v -> {
                if (custom) {
                    ColourDialog.show(this, "Accent colour", cur, c -> {
                        prefs.edit().putInt(LPrefs.K_ACCENT, c | 0xFF000000).apply();
                        changed();
                        restyleIf(LPrefs.K_ACCENT);
                    });
                } else {
                    prefs.edit().putInt(LPrefs.K_ACCENT, col).apply();
                    changed();
                    restyleIf(LPrefs.K_ACCENT);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1f);
            lp.leftMargin = dp(4);
            lp.rightMargin = dp(4);
            row.addView(dot, lp);
        }
        put(row);
    }

    /** One tile per icon shape, drawn as that shape. */
    private void shapeRow() {
        final int cur = LPrefs.clamp(prefs.getInt(LPrefs.K_SHAPE, 0), 0, LPrefs.SHAPES.length - 1);
        final String[] names = {"Original", "Circle", "Squircle", "Rounded", "Square", "Trapezoid"};
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, dp(8), 0, dp(4));
        for (int i = 0; i < LPrefs.SHAPES.length; i++) {
            final int shape = i;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(dp(2), dp(8), dp(2), dp(8));
            if (i == cur) {
                cell.setBackground(new GlassDrawable(Skin.accent(this), 40, dp(16), false, density));
            }
            final int accent = Skin.accent(this);
            View tile = new View(this) {
                @Override
                protected void onDraw(android.graphics.Canvas cv) {
                    float s = Math.min(getWidth(), getHeight());
                    android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                    android.graphics.Path path = Icons.shapePath(shape == 0 ? 3 : shape, s);
                    if (shape == 0) {
                        p.setStyle(android.graphics.Paint.Style.STROKE);
                        p.setStrokeWidth(dp(2));
                        p.setColor(0xCCFFFFFF);
                        p.setPathEffect(new android.graphics.DashPathEffect(new float[]{dp(5), dp(4)}, 0));
                        android.graphics.Matrix m = new android.graphics.Matrix();
                        m.setScale((s - dp(4)) / s, (s - dp(4)) / s, s / 2f, s / 2f);
                        path.transform(m);
                        cv.drawPath(path, p);
                        return;
                    }
                    p.setShader(new android.graphics.LinearGradient(0, 0, s, s,
                            new int[]{0xFFFFFFFF, accent}, null, android.graphics.Shader.TileMode.CLAMP));
                    p.setAlpha(230);
                    cv.drawPath(path, p);
                    p.setShader(null);
                    p.setStyle(android.graphics.Paint.Style.STROKE);
                    p.setStrokeWidth(dp(1.5f));
                    p.setColor(0xCCFFFFFF);
                    cv.drawPath(path, p);
                }
            };
            cell.addView(tile, new LinearLayout.LayoutParams(dp(44), dp(44)));
            TextView cap = new TextView(this);
            cap.setText(names[i]);
            cap.setTextSize(11);
            cap.setTextColor(i == cur ? 0xFFFFFFFF : 0xCCFFFFFF);
            cap.setGravity(Gravity.CENTER);
            cap.setPadding(0, dp(4), 0, 0);
            cell.addView(cap);
            cell.setOnClickListener(v -> {
                prefs.edit().putInt(LPrefs.K_SHAPE, shape).apply();
                changed();
                recreate();
            });
            row.addView(cell, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        put(row);
    }

    private void buildGestures() {
        heading("Gestures");
        for (String[] g : GestureMap.GESTURES) {
            gestureRow(g[0], g[1]);
        }
        note("Swipe left / right work on the last / first page, where there is no further page to swipe to. "
                + "Double tap + swipe: tap once, then tap again and swipe without lifting. "
                + "Home button: runs when you press Home while already on the default page.");
        heading("Icon actions");
        check("Swipe up on an icon for its menu", LPrefs.K_ICON_SWIPE, false);
        note("Swiping up from an app opens its menu (shortcuts, pin, rename, hide and more); from a folder it opens the folder. "
                + "Swiping up from empty space still runs your Swipe up gesture.");
        buildLockMethod();
        if (BuildConfig.PLAY) {
            note("Opening the notification tray and quick settings work on most phones. Recent apps, the power menu and "
                    + "screenshots are not available in this edition, because Android only allows them through an accessibility service.");
            return;
        }
        heading("Accessibility switch");
        boolean on = Gestures.enabled();
        TextView st = new TextView(this);
        st.setText(on ? "Gesture service: on" : "Gesture service: off");
        st.setTextSize(16);
        st.setTypeface(null, android.graphics.Typeface.BOLD);
        st.setPadding(0, dp(4), 0, dp(4));
        put(st);
        note("Locking the screen, opening recent apps, quick settings, the power menu, screenshots and pulling down the "
                + "notification tray need Android's accessibility switch. Pinnacle Launcher's service does not read your screen. "
                + "Find it under Installed apps → Pinnacle Launcher.");
        note("If Android says \"App was denied access\" or \"Restricted setting\", do this first: open Pinnacle Launcher's "
                + "app info below, tap the ⋮ menu at the top right, choose \"Allow restricted settings\", then switch "
                + "the service on. (Android blocks this for apps installed outside the Play Store until you allow it.)");
        button("1. Open Pinnacle Launcher's app info", v -> startActivity(new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + getPackageName()))));
        button("2. Open accessibility settings", v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
    }

    /** Two ways to lock the screen: the accessibility switch (keeps fingerprint unlock) or the device admin. */
    private void buildLockMethod() {
        heading("Screen lock");
        final boolean admin = LockAdmin.active(this);
        String m = prefs.getString(LPrefs.K_LOCK_METHOD, "auto");
        TextView st = new TextView(this);
        String how;
        if (BuildConfig.PLAY) {
            how = admin ? "Device admin" : "Not set up yet";
        } else if ("admin".equals(m)) {
            how = admin ? "Device admin" : "Device admin (not turned on yet)";
        } else if ("accessibility".equals(m)) {
            how = "Accessibility switch";
        } else {
            how = Gestures.enabled() ? "Accessibility switch" : (admin ? "Device admin" : "Not set up yet");
        }
        st.setText(tr("The screen is locked with:") + " " + tr(how));
        st.setTextSize(16);
        st.setTypeface(null, android.graphics.Typeface.BOLD);
        st.setPadding(0, dp(4), 0, dp(4));
        put(st);
        if (BuildConfig.PLAY) {
            note("The double tap lock uses the device admin. It can lock the screen and nothing else, and Android then asks for "
                    + "your PIN, pattern or password the first time you unlock.");
        } else {
            note("The accessibility switch locks like the power button, so your fingerprint or face still unlocks the phone. "
                    + "The device admin works without any accessibility access, but Android then asks for your PIN, pattern "
                    + "or password the first time you unlock.");
            button("Lock with the accessibility switch", v -> {
                prefs.edit().putString(LPrefs.K_LOCK_METHOD, "accessibility").apply();
                clearPage();
                buildGestures();
            });
        }
        button(admin ? "Lock with the device admin" : "Set up the device admin", v -> {
            prefs.edit().putString(LPrefs.K_LOCK_METHOD, "admin").apply();
            if (admin) {
                clearPage();
                buildGestures();
            } else {
                startActivity(LockAdmin.enableIntent(this));
            }
        });
        if (admin) {
            button("Turn the device admin off", v -> {
                LockAdmin.remove(this);
                prefs.edit().putString(LPrefs.K_LOCK_METHOD, "auto").apply();
                clearPage();
                buildGestures();
            });
            note("Android will not let you uninstall an app while its device admin is on. Turn it off here first.");
        }
    }

    private void gestureRow(final String id, final String title) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(4), dp(12), dp(4), dp(12));
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(18);
        row.addView(t);
        TextView sub = new TextView(this);
        sub.setText(GestureMap.label(this, GestureMap.get(this, id)));
        sub.setTextSize(14);
        sub.setTextColor(softText(0xFFB0B0B0));
        shade(sub);
        row.addView(sub);
        row.setOnClickListener(v -> showActionPicker(id, title));
        put(row);
    }

    private void chosen(String id, String action) {
        GestureMap.set(this, id, action);
        LPrefs.bump(this);
        clearPage();
        buildGestures();
    }

    /** One row of the action picker. */
    private static final class Opt {
        final String label;
        final String glyph;
        final android.graphics.drawable.Drawable icon;
        final Runnable pick;

        Opt(String label, String glyph, android.graphics.drawable.Drawable icon, Runnable pick) {
            this.label = label;
            this.glyph = glyph;
            this.icon = icon;
            this.pick = pick;
        }
    }

    /** Full-screen picker with the same three tabs as Nova's: built-in actions, apps and shortcuts. */
    private void showActionPicker(final String id, String title) {
        final android.app.Dialog d = new android.app.Dialog(this, android.R.style.Theme_Material_NoActionBar);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF111111);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xFF303030);
        bar.setPadding(dp(8), dp(28), dp(16), dp(10));
        TextView close = new TextView(this);
        close.setText("\u2715");
        close.setTextSize(22);
        close.setTextColor(0xFFFFFFFF);
        close.setGravity(Gravity.CENTER);
        close.setOnClickListener(v -> d.dismiss());
        bar.addView(close, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView head = new TextView(this);
        head.setText(title);
        head.setTextSize(22);
        head.setTextColor(0xFFFFFFFF);
        head.setPadding(dp(12), 0, 0, 0);
        bar.addView(head);
        root.addView(bar);

        final String[] names = {"LAUNCHER", "APPS", "SHORTCUTS"};
        final TextView[] tabs = new TextView[3];
        LinearLayout tabRow = new LinearLayout(this);
        tabRow.setBackgroundColor(0xFF26324A);
        final ListView list = new ListView(this);
        list.setDivider(null);
        final Runnable[] show = new Runnable[1];
        final int[] current = {0};
        for (int i = 0; i < 3; i++) {
            final int which = i;
            TextView tv = new TextView(this);
            tv.setText(names[i]);
            tv.setTextSize(14);
            tv.setTypeface(null, android.graphics.Typeface.BOLD);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(0, dp(14), 0, dp(14));
            tv.setOnClickListener(v -> {
                current[0] = which;
                show[0].run();
            });
            tabs[i] = tv;
            tabRow.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        root.addView(tabRow);
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        show[0] = () -> {
            for (int i = 0; i < 3; i++) {
                tabs[i].setTextColor(i == current[0] ? 0xFFFFFFFF : 0xFF8FA0C0);
                tabs[i].setBackgroundColor(i == current[0] ? 0xFF3A4C72 : 0x00000000);
            }
            final List<Opt> opts = current[0] == 0 ? launcherOptions(id, d)
                    : current[0] == 1 ? appOptions(id, d) : shortcutOptions(id, d);
            list.setAdapter(new ArrayAdapter<Opt>(this, 0, opts) {
                @Override
                public View getView(int pos, View convert, ViewGroup parent) {
                    Opt o = opts.get(pos);
                    LinearLayout line = new LinearLayout(getContext());
                    line.setGravity(Gravity.CENTER_VERTICAL);
                    line.setPadding(dp(14), dp(7), dp(14), dp(7));
                    if (o.icon != null) {
                        android.widget.ImageView iv = new android.widget.ImageView(getContext());
                        iv.setImageDrawable(o.icon);
                        line.addView(iv, new LinearLayout.LayoutParams(dp(44), dp(44)));
                    } else {
                        TextView g = new TextView(getContext());
                        g.setText(o.glyph);
                        g.setTextSize(18);
                        g.setTextColor(0xFFFFFFFF);
                        g.setGravity(Gravity.CENTER);
                        GradientDrawable bg = new GradientDrawable();
                        bg.setShape(GradientDrawable.OVAL);
                        bg.setColor(0xFF303030);
                        g.setBackground(bg);
                        line.addView(g, new LinearLayout.LayoutParams(dp(44), dp(44)));
                    }
                    TextView tv = new TextView(getContext());
                    tv.setText(o.label);
                    tv.setTextSize(18);
                    tv.setTextColor(0xFFE8E8E8);
                    tv.setPadding(dp(18), 0, 0, 0);
                    line.addView(tv);
                    return line;
                }
            });
            list.setOnItemClickListener((p, v, pos, rid) -> opts.get(pos).pick.run());
        };
        show[0].run();
        Edge.pad(root);
        d.setContentView(root);
        d.show();
    }

    private List<Opt> launcherOptions(final String id, final android.app.Dialog d) {
        List<Opt> out = new ArrayList<>();
        out.add(new Opt("None", "\u2205", null, () -> {
            d.dismiss();
            chosen(id, "none");
        }));
        for (final String[] a : GestureMap.ACTIONS) {
            if (!GestureMap.available(a[0])) {
                continue;
            }
            out.add(new Opt(a[1], a[2], null, () -> {
                if ("jump".equals(a[0])) {
                    choosePage(id, d);
                    return;
                }
                d.dismiss();
                chosen(id, "nova:" + a[0]);
            }));
        }
        return out;
    }

    private void choosePage(final String id, final android.app.Dialog d) {
        int n = Math.max(1, Math.min(10, Store.pages(this)));
        final String[] names = new String[n];
        for (int i = 0; i < n; i++) {
            names[i] = "Page " + (i + 1);
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(tr("Jump to which page?"))
                .setItems(names, (dlg, which) -> {
                    d.dismiss();
                    chosen(id, "nova:jump:" + (which + 1));
                })
                .setNegativeButton(tr("Cancel"), null).show();
    }

    private List<Opt> appOptions(final String id, final android.app.Dialog d) {
        List<Opt> out = new ArrayList<>();
        LPrefs.Look look = LPrefs.Look.load(this);
        int px = dp(44);
        for (final AppInfo a : Catalog.load(this)) {
            android.graphics.drawable.BitmapDrawable ic = new android.graphics.drawable.BitmapDrawable(getResources(),
                    Icons.get(this, a.cn, px, look.shape, look.packDrawer));
            out.add(new Opt(a.label, null, ic, () -> {
                d.dismiss();
                chosen(id, "app:" + a.cn.getPackageName() + "/" + a.cn.getClassName());
            }));
        }
        return out;
    }

    private List<Opt> shortcutOptions(final String id, final android.app.Dialog d) {
        List<Opt> out = new ArrayList<>();
        android.content.pm.PackageManager pm = getPackageManager();
        List<android.content.pm.ResolveInfo> found = pm.queryIntentActivities(new Intent(Intent.ACTION_CREATE_SHORTCUT), 0);
        java.util.Collections.sort(found, new android.content.pm.ResolveInfo.DisplayNameComparator(pm));
        for (final android.content.pm.ResolveInfo r : found) {
            out.add(new Opt(String.valueOf(r.loadLabel(pm)), null, r.loadIcon(pm), () -> {
                pendingGesture = id;
                d.dismiss();
                try {
                    startActivityForResult(new Intent(Intent.ACTION_CREATE_SHORTCUT).setClassName(
                            r.activityInfo.packageName, r.activityInfo.name), REQ_SHORTCUT);
                } catch (RuntimeException e) {
                    pendingGesture = null;
                    Toast.makeText(this, tr("That app would not open its shortcut list."), Toast.LENGTH_LONG).show();
                }
            }));
        }
        return out;
    }

    private void buildAbout() {
        String ver = "";
        try {
            ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
            // leave blank
        }
        note("Pinnacle Launcher " + ver + "\nNo ads, no accounts and no network access.");
        heading("Support");
        check("Record crashes and errors", LPrefs.K_LOG, true);
        note("The launcher keeps a short log of its own crashes and errors on this phone. It is never sent anywhere unless you "
                + "choose to copy or share it.");
        button("Copy the debug log", v -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(android.content.ClipData.newPlainText("Pinnacle Launcher debug log", DebugLog.read(this)));
                Toast.makeText(this, tr("Debug log copied"), Toast.LENGTH_SHORT).show();
            }
        });
        button("Share the debug log", v -> {
            String log = DebugLog.read(this);
            if (log.length() > 60000) {
                log = log.substring(log.length() - 60000);
            }
            startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "Pinnacle Launcher debug log").putExtra(Intent.EXTRA_TEXT, log),
                    "Share the debug log"));
        });
        button("Clear the debug log", v -> {
            DebugLog.clear(this);
            Toast.makeText(this, tr("Debug log cleared"), Toast.LENGTH_SHORT).show();
        });
    }

    // ---------------------------------------------------------------- building blocks

    /** The settings screen has a background colour and glass tint of its own (Background colours > These settings screens). */
    private void applyWindow() {
        int bg = prefs.getInt(LPrefs.K_SET_BG, 0xFF10182C) | 0xFF000000;
        if (Skin.dark(this)) {
            bg = Skin.mix(bg, 0xFF000000, 0.55f);
        }
        // how much of the wallpaper shows through: opaque unless the person asked to see it
        boolean see = prefs.getBoolean(LPrefs.K_SET_SEE, false);
        int a = see ? Math.round(LPrefs.clamp(prefs.getInt(LPrefs.K_SET_VEIL, 55), 10, 100) * 2.55f) : 255;
        int top = veil(Skin.mix(bg, 0xFFFFFFFF, 0.16f), a);
        int mid = veil(bg, a);
        int low = veil(Skin.mix(bg, 0xFF000000, 0.40f), a);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{top, mid, low});
        getWindow().setBackgroundDrawable(g);
        getWindow().setStatusBarColor(veil(Skin.mix(bg, 0xFFFFFFFF, 0.10f), a));
        getWindow().setNavigationBarColor(low);
        if (getActionBar() != null) {
            getActionBar().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(veil(Skin.mix(bg, 0xFFFFFFFF, 0.10f), a)));
        }
        if (Build.VERSION.SDK_INT >= 31) {
            // blur what is behind the window: only the wallpaper, as the window is not see-through to the home screen
            int blur = see ? Math.round(LPrefs.clamp(prefs.getInt(LPrefs.K_SET_BLUR, 50), 0, 100) / 100f * dp(60)) : 0;
            getWindow().setBackgroundBlurRadius(blur);
        }
    }

    private static int veil(int colour, int alpha) {
        return (alpha << 24) | (colour & 0xFFFFFF);
    }

    private android.graphics.drawable.Drawable cardBg() {
        int tint = Skin.tint(this, prefs.getInt(LPrefs.K_SET_TINT, 0xFFB8C4E0));
        int alpha = Skin.alpha(this, LPrefs.clamp(prefs.getInt(LPrefs.K_SET_ALPHA, 24), 0, 100));
        GlassDrawable glass = new GlassDrawable(tint, alpha, dp(22), false, density);
        if (!see()) {
            return glass;
        }
        // a soft dark base under the glass, so text stays readable over any wallpaper
        android.graphics.drawable.GradientDrawable base = new android.graphics.drawable.GradientDrawable();
        base.setCornerRadius(dp(22));
        base.setColor(0x58000000);
        return new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{base, glass});
    }

    /** The colour of small print (notes, subtitles): brighter, with a faint shadow, when the wallpaper shows through. */
    private int softText(int normal) {
        return see() ? 0xF2FFFFFF : normal;
    }

    private void shade(TextView t) {
        if (see()) {
            t.setShadowLayer(dp(3), 0, dp(1), 0x99000000);
        }
    }

    /** Adds a control to the current glass card (one card per section, started by a heading). */
    private void put(View v) {
        put(v, null);
    }

    private void put(View v, ViewGroup.LayoutParams lp) {
        if (main) {
            rootPage.addView(v, lp == null ? new LinearLayout.LayoutParams(-1, -2) : lp);
            return;
        }
        if (card == null) {
            card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(cardBg());
            card.setPadding(dp(16), dp(8), dp(16), dp(12));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
            cp.bottomMargin = dp(4);
            rootPage.addView(card, cp);
        }
        if (lp == null) {
            card.addView(v);
        } else {
            card.addView(v, lp);
        }
    }

    private void clearPage() {
        int y = scroll == null ? 0 : scroll.getScrollY();
        titled.clear();
        rootPage.removeAllViews();
        card = null;
        restoreScroll(y);      // the page is built again straight after: keep the person where they were
    }

    /** Settings that change the look of this screen itself: redraw it. */
    private void restyleIf(String key) {
        if (LPrefs.K_SET_BG.equals(key) || LPrefs.K_SET_TINT.equals(key) || LPrefs.K_SET_ALPHA.equals(key)
                || LPrefs.K_SET_SEE.equals(key) || LPrefs.K_SET_VEIL.equals(key) || LPrefs.K_SET_BLUR.equals(key)
                || LPrefs.K_DARK.equals(key) || LPrefs.K_DARK_MODE.equals(key) || LPrefs.K_ACCENT.equals(key)
                || LPrefs.K_ACCENT_WALL.equals(key) || LPrefs.K_BUTTON_STYLE.equals(key)
                || LPrefs.K_FAV_STYLE.equals(key) || LPrefs.K_DRAWER_DIR.equals(key) || LPrefs.K_ICON_MODE.equals(key)
                || LPrefs.K_NOTIF_STYLE.equals(key) || LPrefs.K_NOTIF_PULSE_SPEED.equals(key)
                || LPrefs.K_NOTIF_PULSE_SIZE.equals(key) || LPrefs.K_NOTIF_PULSE_GLOW.equals(key)
                || LPrefs.K_PROF_MODE.equals(key) || key.startsWith("prof")) {
            recreate();
        }
    }

    private String tr(String s) {
        return Strings.tr(this, s);
    }

    private String[] trAll(String[] s) {
        return Strings.trAll(this, s);
    }

    private int dp(float v) {
        return Math.round(v * density);
    }

    /** Redraws the battery ring preview, while that page is open. */
    private Runnable live;

    private void changed() {
        if (live != null) {
            live.run();
        }
        Icons.clear();
        IconPack.forget();
        LPrefs.bump(this);
    }

    private void entry(String titleEn, String subtitleEn, final String target) {
        final String title = tr(titleEn);
        final String subtitle = tr(subtitleEn);
        if (recording) {
            addHit(title, subtitle, target, 1);
        }
        Runnable open = () -> {
            startActivity(new Intent(this, SettingsActivity.class).putExtra(EXTRA_PAGE, target));
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        };
        if (main) {
            flatRow(title, subtitle, target, open);
        } else {
            entryRow(title, subtitle, open);
        }
    }

    /** The main page's rows: flat, with a round icon, like other launchers' settings. */
    private void flatRow(String title, String subtitle, String target, final Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(64));
        row.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(dp(16));
        row.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33FFFFFF), null, mask));
        int accent = Skin.accent(this);
        android.widget.ImageView icon = new android.widget.ImageView(this);
        int res = getResources().getIdentifier("ic_s_" + target, "drawable", getPackageName());
        GradientDrawable disc = new GradientDrawable();
        disc.setShape(GradientDrawable.OVAL);
        disc.setColor(0x26FFFFFF);
        icon.setBackground(disc);
        icon.setPadding(dp(9), dp(9), dp(9), dp(9));
        if (res != 0) {
            icon.setImageResource(res);
            icon.setImageTintList(android.content.res.ColorStateList.valueOf(accent));
        }
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(42), dp(42));
        ilp.rightMargin = dp(16);
        row.addView(icon, ilp);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(17);
        t.setTextColor(0xFFFFFFFF);
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        shade(t);
        texts.addView(t);
        TextView st = new TextView(this);
        st.setText(subtitle);
        st.setTextSize(13);
        st.setMaxLines(2);
        st.setEllipsize(android.text.TextUtils.TruncateAt.END);
        st.setTextColor(softText(0xFFB0B0B0));
        shade(st);
        texts.addView(st);
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        row.setOnClickListener(v -> onClick.run());
        rootPage.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void entryRow(String title, String subtitle, final Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(16), dp(14), dp(16));
        row.setBackground(cardBg());
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(19);
        t.setTextColor(0xFFFFFFFF);
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        texts.addView(t);
        TextView st = new TextView(this);
        st.setText(subtitle);
        st.setTextSize(14);
        st.setTextColor(softText(0xFFB0B0B0));
        shade(st);
        shade(t);
        texts.addView(st);
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView chev = new TextView(this);
        chev.setText("\u203A");
        chev.setTextSize(28);
        chev.setTextColor(0x99FFFFFF);
        row.addView(chev);
        row.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(10);
        rootPage.addView(row, lp);
    }

    private void heading(String textEn) {
        final String text = tr(textEn);
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(16);
        t.setTextColor(Skin.accent(this));
        shade(t);
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        t.setPadding(dp(6), dp(20), 0, dp(8));
        regHeading(text, t);
        card = null;                 // the next control starts a new glass card under this heading
        rootPage.addView(t);
    }

    private void note(String textEn) {
        final String text = tr(textEn);
        recNote(text);
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setTextColor(softText(0xFFB8C0D0));
        shade(t);
        t.setPadding(0, dp(4), 0, dp(6));
        put(t);
    }

    private void button(String textEn, View.OnClickListener l) {
        final String text = tr(textEn);
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setStateListAnimator(null);
        GlassButton.apply(b);
        b.setOnClickListener(l);
        reg(text, b);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        lp.topMargin = dp(10);
        lp.bottomMargin = dp(6);
        put(b, lp);
    }

    private void check(String textEn, String key, boolean def) {
        final String text = tr(textEn);
        CheckBox c = new CheckBox(this);
        c.setText(text);
        c.setTextColor(0xFFFFFFFF);
        c.setButtonTintList(android.content.res.ColorStateList.valueOf(Skin.accent(this)));
        reg(text, c);
        c.setChecked(prefs.getBoolean(key, def));
        c.setOnCheckedChangeListener((v, on) -> {
            prefs.edit().putBoolean(key, on).apply();
            changed();
            restyleIf(key);
        });
        put(c);
    }

    private void slider(String formatEn, String key, int min, int max, int def) {
        final String format = tr(formatEn);
        final TextView label = new TextView(this);
        label.setPadding(0, dp(12), 0, 0);
        put(label);
        reg(sliderTitle(format), label);
        label.setTextColor(0xFFFFFFFF);
        final SeekBar bar = new SeekBar(this);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Skin.accent(this)));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(Skin.accent(this)));
        bar.setMax(max - min);
        int start = LPrefs.clamp(prefs.getInt(key, def), min, max);
        bar.setProgress(start - min);
        label.setText(String.format(format, start));
        final android.widget.EditText box = new android.widget.EditText(this);
        box.setInputType(min < 0
                ? android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
                : android.text.InputType.TYPE_CLASS_NUMBER);
        box.setSingleLine(true);
        box.setGravity(Gravity.CENTER);
        box.setTextColor(0xFFFFFFFF);
        android.graphics.drawable.GradientDrawable boxBg = new android.graphics.drawable.GradientDrawable();
        boxBg.setCornerRadius(dp(14));
        boxBg.setColor(0x26FFFFFF);
        boxBg.setStroke(Math.max(1, dp(1)), 0x40FFFFFF);
        box.setBackground(boxBg);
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
            restyleIf(key);
        };
        box.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        box.setOnEditorActionListener((tv, action, ev) -> {
            commit.run();
            // Close the keyboard but keep the cursor in this field; returning true stops the jump to the next one.
            android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                    getSystemService(Context.INPUT_METHOD_SERVICE);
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
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                label.setText(String.format(format, p + min));
                if (fromUser) {
                    box.setText(String.valueOf(p + min));
                    if (live != null) {
                        // the ring changes as the slider moves (the real ring too, when it is shown over other apps)
                        prefs.edit().putInt(key, p + min).apply();
                        live.run();
                    }
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) { }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                prefs.edit().putInt(key, s.getProgress() + min).apply();
                changed();
                restyleIf(key);
            }
        });
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.addView(bar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        line.addView(box, new LinearLayout.LayoutParams(dp(72), ViewGroup.LayoutParams.WRAP_CONTENT));
        put(line);
    }

    private void spinner(String[] itemsEn, String key, int def) {
        final String[] items = trAll(itemsEn);
        recNote(String.join(", ", items));
        Spinner sp = new Spinner(this);
        sp.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, items));
        sp.setSelection(LPrefs.clamp(prefs.getInt(key, def), 0, items.length - 1));
        sp.setPopupBackgroundDrawable(Skin.panel(this, density, dp(16)));
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (pos != prefs.getInt(key, def)) {
                    prefs.edit().putInt(key, pos).apply();
                    changed();
                    restyleIf(key);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> p) { }
        });
        put(sp);
    }

    private void packRow(String titleEn, final String key) {
        final String title = tr(titleEn);
        final Button b = new Button(this);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setStateListAnimator(null);
        GlassButton.apply(b);
        b.setPadding(dp(16), dp(8), dp(16), dp(8));
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        final Map<String, String> packs = IconPack.list(this);
        final Runnable paintIt = () -> {
            String cur = prefs.getString(key, "");
            String name = cur.isEmpty() ? "System icons" : Skin.GLASS_PACK.equals(cur) ? "Glass icons (themed)"
                    : Skin.CLEAR_PACK.equals(cur) ? "iOS Clear icons"
                    : packs.containsKey(cur) ? packs.get(cur) : cur;
            b.setText(title + "\n" + name);
        };
        paintIt.run();
        b.setOnClickListener(v -> {
            final List<String> ids = new ArrayList<>();
            final List<String> names = new ArrayList<>();
            ids.add("");
            names.add("System icons (no icon pack)");
            if (Build.VERSION.SDK_INT >= 33) {
                ids.add(Skin.GLASS_PACK);
                names.add("Glass icons (themed)");
                ids.add(Skin.CLEAR_PACK);
                names.add("iOS Clear icons");
            }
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
                    .setNegativeButton(tr("Cancel"), null).show();
        });
        put(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (packs.isEmpty() && "pack_home".equals(key)) {
            note("No icon packs were found. Install one from the Play Store (for example any pack that lists "
                    + "itself as Nova, ADW or Apex compatible) and it will appear here.");
        }
    }

    private void colourRow(String titleEn, String key, int def) {
        final String title = tr(titleEn);
        final Button b = new Button(this);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setStateListAnimator(null);
        reg(title, b);
        GlassButton.apply(b);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setPadding(dp(16), 0, dp(16), 0);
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
            restyleIf(key);
        }));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        lp.topMargin = dp(10);
        lp.bottomMargin = dp(4);
        put(b, lp);
    }
}
