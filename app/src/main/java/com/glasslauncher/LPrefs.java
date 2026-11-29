package com.glasslauncher;

import android.content.Context;
import android.content.SharedPreferences;

/** Settings, kept in one place with their defaults. */
final class LPrefs {
    private LPrefs() { }

    static final String FILE = "glasslauncher";
    static final String K_ROWS = "rows";
    static final String K_COLS = "cols";
    static final String K_DOCK = "dock";
    static final String K_ICON = "icon_pct";
    static final String K_ICON_DOCK = "icon_pct_dock";
    static final String K_ICON_DRAWER = "icon_pct_drawer";
    static final String K_LABEL_SP = "label_sp";
    static final String K_LABELS = "labels";
    static final String K_LABEL_COL = "label_col";
    static final String K_SHAPE = "shape";
    static final String K_TINT = "tint";
    static final String K_DOCK_ALPHA = "dock_alpha";
    static final String K_DRAWER_ALPHA = "drawer_alpha";
    static final String K_BLUR = "blur";
    static final String K_REV = "rev";
    static final String K_LAYOUT = "layout";
    static final String K_NEXT_ID = "next_id";
    static final String K_PAGES = "pages";
    static final String K_SEEDED = "seeded";
    static final String K_DRAWER_ROWS = "drawer_rows";
    static final String K_DRAWER_COLS = "drawer_cols";
    static final String K_PACK_HOME = "pack_home";
    static final String K_PACK_DRAWER = "pack_drawer";
    static final String K_CATS = "cats";
    static final String K_USAGE = "usage";
    static final String K_DOCK_STYLE = "dock_style";
    static final String K_DOCK_SHOW = "dock_show";
    static final String K_LABELS_DRAWER = "labels_drawer";
    static final String K_LABEL_SP_DRAWER = "label_sp_drawer";
    static final String K_BOLD = "bold";
    static final String K_BOLD_DRAWER = "bold_drawer";
    static final String K_TAB_STYLE = "tab_style";
    static final String K_TAB_SP = "tab_sp";
    static final String K_PINNED = "pinned_row";
    static final String K_WIDGETS_LOCK = "widgets_lock";
    static final String K_WIDGET_RADIUS = "widget_radius";
    static final String K_DOCK_PAGES = "dock_pages";
    static final String K_DOCK_DOTS = "dock_dots";
    static final String K_DOCK_LOOP = "dock_loop";
    static final String K_BACKUP_URI = "backup_tree";
    static final String K_BACKUP_AUTO = "backup_auto";
    static final String K_BACKUP_STATUS = "backup_status";
    static final String K_FIRST_ASKED = "first_run_asked";
    static final String K_WIDGET_HOLD = "widget_hold_ms";
    static final String K_PENDING_WIDGETS = "pending_widgets";
    static final String K_DEFAULT_PAGE = "default_page";
    static final String K_WIDGET_ROUND = "widget_round_dp";
    static final String K_SEARCH_GRID = "search_grid";
    static final String K_DOCK_OFFSET = "dock_offset_dp";
    static final String K_BUTTON_STYLE = "button_style";
    static final String K_HIDDEN_ON = "hidden_apps_enabled";
    static final String K_TRAY_TINT = "tray_tint";
    static final String K_TRAY_ALPHA = "tray_alpha";
    static final String K_DRAWER_TINT = "drawer_tint";
    static final String K_RECENT_WIDGETS = "recent_widgets";
    static final String K_DARK = "dark_mode";
    // profiles (Profiles.java): 0 follow the schedules, 1 Normal, 2 Work, 3 Weekend, 4 Night Mode
    static final String K_PROF_MODE = "profile_mode";
    static final String K_PROF_NOTE = "profile_note";
    static final String K_WORK_APPS = "work_apps";
    static final String K_WORK_EVERYWHERE = "work_apps_everywhere";
    static final String K_NIGHT_LEVEL = "night_level";
    static final String K_NIGHT_TINT = "night_tint";

    /** A setting of one profile: "sched", "from", "to", "days" or "dark". */
    static String kp(String what, int profile) {
        return "prof" + profile + "_" + what;
    }
    static final String K_ACCENT = "accent";
    static final String K_ICON_GLASS = "icon_glass";
    static final String K_THEME = "theme_id";
    static final String K_SET_BG = "settings_bg";
    static final String K_SET_TINT = "settings_tint";
    static final String K_SET_ALPHA = "settings_alpha";
    static final String K_SET_SEE = "settings_see";
    static final String K_SET_VEIL = "settings_veil";
    static final String K_SET_BLUR = "settings_blur";
    static final String K_DARK_MODE = "dark_mode_type";     // 0 off, 1 on, 2 follow the system, 3 schedule
    static final String K_DARK_FROM = "dark_from_min";
    static final String K_DARK_TO = "dark_to_min";
    static final String K_ACCENT_WALL = "accent_wallpaper";
    static final String K_ICON_THEMED = "icon_themed";
    static final String K_ICON_GLYPH = "icon_glyph";        // 0 white, 1 accent, 2 dark
    static final String K_BLUR_DP = "blur_dp";
    static final String K_DIM = "wallpaper_dim";
    static final String K_LOG = "debug_log_on";
    static final String K_ICON_TINT_ON = "icon_tint_on";
    static final String K_ICON_TINT = "icon_tint";
    static final String K_ICON_TINT_AMT = "icon_tint_amount";
    static final String K_ICON_FALLBACK = "icon_fallback";
    static final String K_IOS_STYLE = "ios_style";
    static final String K_NOTIF_DOTS = "notif_dots";
    static final String K_NOTIF_STYLE = "notif_style";
    /** How the lock gesture locks the screen: "auto", "accessibility" or "admin". */
    static final String K_LOCK_METHOD = "lock_method";
    static final String K_PARALLAX = "parallax";
    static final String K_TILT = "parallax_tilt";
    static final String K_PAR_ZOOM = "parallax_zoom";
    /** Up-and-down tilt amount; until it is set the up-and-down movement follows K_TILT (the sideways amount). */
    static final String K_TILT_V = "parallax_tilt_v";
    static int tiltV(android.content.SharedPreferences p) {
        return clamp(p.contains(K_TILT_V) ? p.getInt(K_TILT_V, 0) : p.getInt(K_TILT, 0), 0, 100);
    }
    static final String K_TILT_INV = "parallax_tilt_inv";
    static final String K_PW_ON = "page_wallpapers";
    static final String K_FOLDER_STYLE = "folder_style";
    static final String K_NOTIF_PULSE_SPEED = "notif_pulse_speed";
    static final String K_NOTIF_PULSE_SIZE = "notif_pulse_size";
    static final String K_NOTIF_PULSE_GLOW = "notif_pulse_glow";
    static final String[] NOTIF_STYLES = {"Dot", "Highlighted (pulsing glow and icon)", "Numbered", "Pulsing icon"};
    static final String[] FOLDER_STYLES = {"Grid (2 \u00D7 2 small icons)", "Stacked fan", "Large preview"};
    static final String K_PAGE_FX = "page_effect";
    static final String K_ICON_SWIPE = "icon_swipe_up";
    static final String K_DRAWER_SORT = "drawer_sort";
    static final String K_ALPHA_BAR = "alpha_bar";
    static final String K_TAB_SWIPE = "drawer_tab_swipe";
    static final String K_DRAWER_TOP = "drawer_top_dp";
    static final String K_SEARCH_SUGGEST = "search_suggest";
    static final String K_SEARCH_WEB = "search_web";
    static final String K_FAVS = "favourites";
    static final String K_FAV_ON = "fav_on";
    static final String K_FAV_HOLD = "fav_hold_ms";
    static final String K_FAV_COLS = "fav_cols";
    static final String K_FAV_ROWS = "fav_rows";
    static final String K_FAV_OFF = "fav_handle_dp";
    static final String K_FAV_LABELS = "fav_labels";
    static final String K_RING_ON = "ring_on";
    static final String K_RING_ALL = "ring_all_apps";
    static final String K_RING_GAP = "ring_gap_dp";
    static final String K_RING_THICK = "ring_thick_dp";
    static final String K_RING_GLOW = "ring_glow";
    static final String K_RING_DX = "ring_dx_dp";
    static final String K_RING_DY = "ring_dy_dp";
    static final String K_RING_PULSE = "ring_pulse";
    static final String K_RING_TRACK = "ring_track";
    static final String K_RING_LENS = "ring_lens_dp";
    static final String K_RING_STYLE = "ring_style";
    static final String K_RING_START = "ring_start_deg";
    static final String K_RING_PULSE_SPEED = "ring_pulse_speed";
    static final String K_RING_PULSE_REACH = "ring_pulse_reach_dp";
    static final String K_RING_RIPPLE_STYLE = "ring_ripple_style";
    static final String K_RING_CRACKLE = "ring_crackle";
    static final String K_RING_CRACKLE_VIS = "ring_crackle_vis";
    static final String K_RING_ANIM = "ring_anim";
    static final String K_LANG = "language";
    static final String K_RING_COMET_DIR = "ring_comet_dir";
    static final String K_RING_BOLT = "ring_bolt";
    static final String K_RING_BOLT_VIS = "ring_bolt_vis";
    static final String K_DESK_DOTS = "desktop_dots";
    static final String K_FAV_SIZE = "fav_size_pct";
    static final String K_FAV_MINROWS = "fav_min_rows";
    static final String K_DRAWER_DIR = "drawer_dir";          // 0 pages sideways, 1 scrolls up and down
    static final String K_VD_COLS = "vdrawer_cols";
    static final String K_VD_ROWS = "vdrawer_rows";           // rows visible at once
    static final String K_VD_ICON = "vdrawer_icon_pct";
    static final String K_VD_LABELS = "vdrawer_labels";
    static final String K_VD_LABEL_SP = "vdrawer_label_sp";
    static final String K_VD_BOLD = "vdrawer_bold";
    static final String K_ICON_MODE = "icon_mode";            // 0 as before, 1 dark mode icons, 2 light mode icons
    static final String K_ICON_3D = "icon_3d";
    static final String K_ICON_3D_INV = "icon_3d_inverse";
    static final String K_ICON_3D_AMT = "icon_3d_amount";
    static final String K_BG_DOCK = "bg_dock";
    static final String K_BG_FAV = "bg_fav";
    static final String K_BG_FAV_A = "bg_fav_a";
    static final String K_BG_POP = "bg_popup";
    static final String K_BG_POP_A = "bg_popup_a";
    static final String K_BG_FOLDER = "bg_folder";
    static final String K_BG_FOLDER_A = "bg_folder_a";
    static final String K_FAV_STYLE = "fav_style";           // 0 tray, 1 arc, 2 panel
    static final String K_PAN_SIDE = "fpan_side";            // 0 left, 1 right
    static final String K_PAN_Y = "fpan_y_pct";
    static final String K_PAN_HANDLE = "fpan_handle_dp";
    static final String K_PAN_COLS = "fpan_cols";
    static final String K_PAN_ALPHA = "fpan_alpha";
    /** Language codes for LANGUAGES, after the first entry (which follows the phone). */
    static final String[] LANG_CODES = {"en", "fr", "de", "es", "it", "pt", "nl", "pl", "tr", "ru", "ja", "ko", "zh"};

    /** The language the launcher uses: the one chosen, or the phone's own language when "follow the phone" is chosen and it is supported. */
    static String language(android.content.Context c) {
        int i = clamp(get(c).getInt(K_LANG, 0), 0, LANGUAGES.length - 1);
        if (i > 0) {
            return LANG_CODES[i - 1];
        }
        String sys = java.util.Locale.getDefault().getLanguage();
        if ("in".equals(sys)) {
            sys = "id";
        }
        for (String code : LANG_CODES) {
            if (code.equals(sys)) {
                return code;
            }
        }
        return "en";
    }

    static final String[] LANGUAGES = {"Follow the phone's language", "English", "Fran\u00E7ais (French)", "Deutsch (German)", "Espa\u00F1ol (Spanish)",
            "Italiano (Italian)", "Portugu\u00EAs (Portuguese)", "Nederlands (Dutch)", "Polski (Polish)", "T\u00FCrk\u00E7e (Turkish)",
            "\u0420\u0443\u0441\u0441\u043A\u0438\u0439 (Russian)", "\u65E5\u672C\u8A9E (Japanese)", "\uD55C\uAD6D\uC5B4 (Korean)",
            "\u4E2D\u6587 (Chinese)"};
    static final String[] COMET_DIRS = {"Comets run counter-clockwise", "Comets run clockwise"};
    static final String[] RING_ANIMS = {"Water ripples", "Comets", "Breathing glow", "Energy flow", "Embers", "A different one each time it starts charging"};
    static final String[] RIPPLE_STYLES = {"Water", "Plain rings"};
    static final String[] RING_STYLES = {"Red to green along the ring", "One colour that follows the charge"};
    static final String[] DARK_MODES = {"Off", "On", "Follow the system", "On a schedule"};
    static final String[] PAGE_FX = {"Slide (plain)", "Fade", "Zoom out", "Cube", "Tilt"};
    static final String[] DRAWER_SORTS = {"A to Z", "Z to A", "Newest installs first", "Most used first", "Oldest installs first"};
    static final String[] FALLBACKS = {"Keep their own icon", "Their own icon on a glass tile",
            "A silhouette of their icon on a glass tile", "A greyscale version of their icon on a glass tile"};
    static final String[] GLYPH_COLOURS = {"White", "Accent colour", "Dark"};

    static final String[] DOCK_STYLES = {"No background", "Glass bar", "Glass sheet rising from the bottom"};
    static final String[] TAB_STYLES = {"Text only", "Tabs (glass chips)", "Folded (tabs to the right tucked behind)"};
    static final String[] BUTTON_STYLES = {"Rounded rectangle", "Pill"};
    static final String[] SHAPES = {"Original (as the app made it)", "Circle", "Squircle", "Rounded square", "Square", "Trapezoid"};

    static SharedPreferences get(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** Tells the home screen to redraw itself with the current settings. */
    static void bump(Context c) {
        SharedPreferences p = get(c);
        p.edit().putInt(K_REV, p.getInt(K_REV, 0) + 1).apply();
    }

    /** A snapshot of the settings. */
    static final class Look {
        int rows;
        int cols;
        int dock;
        int iconPct;
        int iconPctDock;
        int iconPctDrawer;
        int labelSp;
        boolean labels;
        int labelCol;
        int shape;
        int tint;
        int dockAlpha;
        int drawerAlpha;
        int drawerTint;
        int dockTint;
        int trayTint;
        int trayAlpha;
        boolean blur;
        int dockStyle;
        boolean dockShow;
        int dockPages;
        boolean dockDots;
        boolean dockLoop;
        boolean labelsDrawer;
        int labelSpDrawer;
        boolean bold;
        boolean boldDrawer;
        int tabStyle;
        int tabSp;
        boolean pinned;
        int drawerRows;
        int drawerCols;
        int pageFx;
        boolean iconSwipe;
        boolean notifDots;
        int drawerSort;
        boolean alphaBar;
        boolean tabSwipe;
        int drawerTop;
        String packHome;
        String packDrawer;
        int rev;

        static Look load(Context c) {
            SharedPreferences p = get(c);
            Look l = new Look();
            l.rows = clamp(p.getInt(K_ROWS, 6), 3, 14);
            l.cols = clamp(p.getInt(K_COLS, 5), 3, 10);
            l.dock = clamp(p.getInt(K_DOCK, 5), 3, 6);
            l.iconPct = clamp(p.getInt(K_ICON, 100), 40, 200);
            l.iconPctDock = clamp(p.getInt(K_ICON_DOCK, l.iconPct), 40, 200);
            l.iconPctDrawer = clamp(p.getInt(K_ICON_DRAWER, l.iconPct), 40, 200);
            l.labelSp = clamp(p.getInt(K_LABEL_SP, 11), 8, 16);
            l.labels = p.getBoolean(K_LABELS, true);
            l.labelCol = p.getInt(K_LABEL_COL, 0xFFFFFFFF) | 0xFF000000;
            l.shape = clamp(p.getInt(K_SHAPE, 0), 0, SHAPES.length - 1);
            l.tint = p.getInt(K_TINT, 0xFF8E939C) | 0xFF000000;
            l.dockAlpha = clamp(p.getInt(K_DOCK_ALPHA, 40), 0, 100);
            l.drawerAlpha = clamp(p.getInt(K_DRAWER_ALPHA, 12), 0, 100);
            l.drawerTint = p.contains(K_DRAWER_TINT) ? p.getInt(K_DRAWER_TINT, 0) | 0xFF000000 : l.tint;
            l.dockTint = p.contains(K_BG_DOCK) ? p.getInt(K_BG_DOCK, 0) | 0xFF000000 : l.tint;
            l.trayTint = p.getInt(K_TRAY_TINT, 0xFF0A0C11) | 0xFF000000;
            l.trayAlpha = clamp(p.getInt(K_TRAY_ALPHA, 94), 0, 100);
            l.blur = p.getBoolean(K_BLUR, true);
            l.dockStyle = clamp(p.getInt(K_DOCK_STYLE, 0), 0, 2);
            l.dockShow = p.getBoolean(K_DOCK_SHOW, true);
            l.dockPages = clamp(p.getInt(K_DOCK_PAGES, 1), 1, 5);
            l.dockDots = p.getBoolean(K_DOCK_DOTS, true);
            l.dockLoop = p.getBoolean(K_DOCK_LOOP, false);
            l.labelsDrawer = p.getBoolean(K_LABELS_DRAWER, true);
            l.labelSpDrawer = clamp(p.getInt(K_LABEL_SP_DRAWER, 12), 8, 18);
            l.bold = p.getBoolean(K_BOLD, false);
            l.boldDrawer = p.getBoolean(K_BOLD_DRAWER, false);
            l.tabStyle = clamp(p.getInt(K_TAB_STYLE, 0), 0, 2);
            l.tabSp = clamp(p.getInt(K_TAB_SP, 14), 10, 20);
            l.pinned = p.getBoolean(K_PINNED, true);
            l.drawerRows = clamp(p.getInt(K_DRAWER_ROWS, 5), 3, 8);
            l.drawerCols = clamp(p.getInt(K_DRAWER_COLS, 4), 3, 6);
            l.pageFx = clamp(p.getInt(K_PAGE_FX, 0), 0, PAGE_FX.length - 1);
            l.iconSwipe = p.getBoolean(K_ICON_SWIPE, false);
            l.notifDots = p.getBoolean(K_NOTIF_DOTS, false);
            l.drawerSort = clamp(p.getInt(K_DRAWER_SORT, 0), 0, DRAWER_SORTS.length - 1);
            l.alphaBar = p.getBoolean(K_ALPHA_BAR, false);
            l.tabSwipe = p.getBoolean(K_TAB_SWIPE, false);
            l.drawerTop = clamp(p.getInt(K_DRAWER_TOP, 0), 0, 60);
            l.packHome = Skin.effectivePack(c, p.getString(K_PACK_HOME, ""));
            l.packDrawer = Skin.effectivePack(c, p.getString(K_PACK_DRAWER, ""));
            l.rev = p.getInt(K_REV, 0);
            return l;
        }
    }
}
