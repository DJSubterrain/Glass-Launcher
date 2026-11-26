package com.glasslauncher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * The launcher's own recent apps screen: the apps used lately as cards in a grid, a 3D carousel or a tube, closed with a
 * button on the card or by swiping the card up. Android keeps the real recents to itself, so the cards show an icon and
 * name rather than a picture of the app (see RecentApps for where the list comes from).
 */
final class RecentsView extends FrameLayout {
    interface Listener {
        void onLaunch(RecentApps.Entry e, View from);

        void onDismiss();
    }

    private static final int GRID = 0;
    private static final int CAROUSEL = 1;
    private static final int TUBE = 2;
    private static final int CLOSE_X = 0;
    private static final int CLOSE_FADE = 1;
    private static final int CLOSE_RED = 2;
    private static final int AXIS_NONE = 0;
    private static final int AXIS_HORIZ = 1;
    private static final int AXIS_VERT = 2;
    private static final int AXIS_IGNORE = 3;

    private final Listener listener;
    private final float d;
    private final int slop;
    private final LinearLayout header;
    private final TextView title;
    private final TextView closeAllBtn;
    private final FrameLayout stage;
    private final TextView message;
    private final TextView accessBtn;
    private final TextView caption;
    private final XView target;
    private final List<Card> cards = new ArrayList<>();

    private int mode = CAROUSEL;
    private int closeMode = CLOSE_X;
    private int xPos = 0;
    private int insetTop;
    private int insetBottom;
    private float pos;
    private int lastW;
    private int lastH;
    private ValueAnimator settle;
    private ValueAnimator reflow;
    private int loadGen;
    private static final java.util.concurrent.ExecutorService IO = java.util.concurrent.Executors.newSingleThreadExecutor();
    // touch state
    private float downX;
    private float downY;
    private float startPos;
    private int axis = AXIS_NONE;
    private Card downCard;
    private VelocityTracker vt;

    /** One app's card. */
    private final class Card extends FrameLayout {
        final RecentApps.Entry e;
        final ImageView icon;
        final TextView name;
        final TextView ago;
        final XView x;
        final ShotView shot;
        final LinearLayout bar;
        final ImageView smallIcon;
        int w;
        int h;
        float baseTx;
        float baseTy;
        float baseSx = 1f;
        float baseSy = 1f;
        float baseAlpha = 1f;

        Card(Context c, RecentApps.Entry e, Bitmap bmp) {
            super(c);
            this.e = e;
            setBackground(Skin.trayPanel(c, d, 26 * d));
            setOutlineProvider(null);
            setCameraDistance(8000f * d);
            LinearLayout col = new LinearLayout(c);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER);
            icon = new ImageView(c);
            icon.setImageBitmap(bmp);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            col.addView(icon, new LinearLayout.LayoutParams(Math.round(64 * d), Math.round(64 * d)));
            name = new TextView(c);
            name.setTextColor(0xFFFFFFFF);
            name.setTextSize(16);
            name.setTypeface(null, android.graphics.Typeface.BOLD);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setGravity(Gravity.CENTER);
            name.setText(e.label);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-2, -2);
            nlp.topMargin = Math.round(10 * d);
            col.addView(name, nlp);
            ago = new TextView(c);
            ago.setTextColor(0xB3FFFFFF);
            ago.setTextSize(12);
            ago.setGravity(Gravity.CENTER);
            ago.setText(RecentApps.ago(e.last));
            col.addView(ago, new LinearLayout.LayoutParams(-2, -2));
            addView(col, new FrameLayout.LayoutParams(-1, -1));
            shot = new ShotView(c, 26 * d);
            shot.setVisibility(GONE);
            addView(shot, new FrameLayout.LayoutParams(-1, -1));
            bar = new LinearLayout(c);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setVisibility(GONE);
            bar.setPadding(Math.round(10 * d), Math.round(8 * d), Math.round(10 * d), Math.round(8 * d));
            GradientDrawable scrim = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00000000, 0xB3000000});
            scrim.setCornerRadii(new float[]{0, 0, 0, 0, 26 * d, 26 * d, 26 * d, 26 * d});
            bar.setBackground(scrim);
            smallIcon = new ImageView(c);
            smallIcon.setImageBitmap(bmp);
            bar.addView(smallIcon, new LinearLayout.LayoutParams(Math.round(26 * d), Math.round(26 * d)));
            TextView bn = new TextView(c);
            bn.setTextColor(0xFFFFFFFF);
            bn.setTextSize(13);
            bn.setTypeface(null, android.graphics.Typeface.BOLD);
            bn.setSingleLine(true);
            bn.setEllipsize(android.text.TextUtils.TruncateAt.END);
            bn.setText(e.label);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
            blp.leftMargin = Math.round(8 * d);
            bar.addView(bn, blp);
            addView(bar, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
            if (e.shot != null) {
                shot.setBitmap(e.shot, mode == GRID);
                shot.setVisibility(VISIBLE);
                bar.setVisibility(VISIBLE);
                col.setVisibility(GONE);
            }
            x = new XView(c, 0xAA000000, d);
            addView(x, new FrameLayout.LayoutParams(Math.round(30 * d), Math.round(30 * d)));
        }
    }

    RecentsView(Context c, Listener l) {
        super(c);
        listener = l;
        d = c.getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setBackgroundColor(0x59000000);
        setClickable(true);

        header = new LinearLayout(c);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        title = new TextView(c);
        title.setText("Recent apps");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(24);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        closeAllBtn = pill(c, "Close all");
        closeAllBtn.setOnClickListener(v -> closeAll());
        header.addView(closeAllBtn, new LinearLayout.LayoutParams(-2, Math.round(44 * d)));
        addView(header, new FrameLayout.LayoutParams(-1, Math.round(56 * d), Gravity.TOP));

        stage = new FrameLayout(c);
        stage.setClipChildren(false);
        addView(stage, new FrameLayout.LayoutParams(-1, -1));

        target = new XView(c, 0xFFE5484D, d);
        target.setAlpha(0f);
        addView(target, new FrameLayout.LayoutParams(Math.round(52 * d), Math.round(52 * d), Gravity.TOP | Gravity.CENTER_HORIZONTAL));

        message = new TextView(c);
        message.setTextColor(0xFFFFFFFF);
        message.setTextSize(16);
        message.setGravity(Gravity.CENTER);
        message.setLineSpacing(0f, 1.15f);
        message.setPadding(Math.round(32 * d), 0, Math.round(32 * d), 0);
        message.setVisibility(GONE);
        addView(message, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));

        caption = new TextView(c);
        caption.setTextColor(0xB3FFFFFF);
        caption.setTextSize(12);
        caption.setVisibility(GONE);
        addView(caption, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        accessBtn = pill(c, "Allow usage access");
        accessBtn.setVisibility(GONE);
        accessBtn.setOnClickListener(v -> openAccessSettings());
        addView(accessBtn, new FrameLayout.LayoutParams(-2, Math.round(48 * d), Gravity.CENTER));
        applyInsets();
    }

    private TextView pill(Context c, String text) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(15);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Math.round(20 * d), 0, Math.round(20 * d), 0);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(24 * d);
        g.setColor(0x33FFFFFF);
        g.setStroke(Math.max(1, Math.round(d)), 0x40FFFFFF);
        t.setBackground(g);
        return t;
    }

    void setInsets(int top, int bottom) {
        insetTop = top;
        insetBottom = bottom;
        applyInsets();
    }

    private void applyInsets() {
        FrameLayout.LayoutParams hp = (FrameLayout.LayoutParams) header.getLayoutParams();
        hp.topMargin = insetTop + Math.round(12 * d);
        hp.leftMargin = Math.round(24 * d);
        hp.rightMargin = Math.round(16 * d);
        header.setLayoutParams(hp);
        FrameLayout.LayoutParams cp = (FrameLayout.LayoutParams) caption.getLayoutParams();
        cp.topMargin = insetTop + Math.round(66 * d);
        cp.leftMargin = Math.round(24 * d);
        cp.rightMargin = Math.round(24 * d);
        caption.setLayoutParams(cp);
        FrameLayout.LayoutParams sp = (FrameLayout.LayoutParams) stage.getLayoutParams();
        sp.topMargin = insetTop + Math.round(84 * d);
        sp.bottomMargin = insetBottom + Math.round(28 * d);
        sp.leftMargin = Math.round(18 * d);
        sp.rightMargin = Math.round(18 * d);
        stage.setLayoutParams(sp);
        FrameLayout.LayoutParams tp = (FrameLayout.LayoutParams) target.getLayoutParams();
        tp.topMargin = insetTop + Math.round(14 * d);
        target.setLayoutParams(tp);
    }

    // ---------------------------------------------------------------- loading

    /** Reads the list and the settings again and rebuilds the cards. Call just before showing. */
    void refresh() {
        stopAnimators();
        for (int i = stage.getChildCount() - 1; i >= 0; i--) {
            stage.removeViewAt(i);
        }
        cards.clear();
        LPrefs.Look look = LPrefs.Look.load(getContext());
        android.content.SharedPreferences p = LPrefs.get(getContext());
        mode = LPrefs.clamp(p.getInt(LPrefs.K_REC_VIEW, CAROUSEL), 0, 2);
        closeMode = LPrefs.clamp(p.getInt(LPrefs.K_REC_CLOSE, CLOSE_X), 0, 2);
        xPos = LPrefs.clamp(p.getInt(LPrefs.K_REC_XPOS, 0), 0, 2);
        int max = LPrefs.clamp(p.getInt(LPrefs.K_REC_MAX, 8), 4, 12);
        target.setAlpha(0f);
        message.setVisibility(GONE);
        accessBtn.setVisibility(GONE);
        closeAllBtn.setVisibility(VISIBLE);
        caption.setVisibility(GONE);

        if (!RecentApps.hasAccess(getContext())) {
            closeAllBtn.setVisibility(GONE);
            message.setText("Recent apps needs \"usage access\" to know which apps you have used lately.");
            message.setTranslationY(-Math.round(36 * d));
            message.setVisibility(VISIBLE);
            accessBtn.setTranslationY(Math.round(40 * d));
            accessBtn.setVisibility(VISIBLE);
            return;
        }
        // reading the usage log and looking up each app can take a moment, so it happens off the main thread and the
        // screen can start its opening animation straight away
        final int gen = ++loadGen;
        final Context app = getContext().getApplicationContext();
        final int fmax = max;
        final LPrefs.Look flook = look;
        IO.execute(() -> {
            final List<RecentApps.Entry> list = RecentApps.load(app, fmax);
            post(() -> {
                if (gen == loadGen) {
                    populate(list, flook);
                }
            });
        });
    }

    private void populate(List<RecentApps.Entry> list, LPrefs.Look look) {
        int px = Math.round(72 * d);
        for (RecentApps.Entry e : list) {
            Bitmap bmp = Icons.get(getContext(), e.cn, px, look.shape, look.packHome);
            Card c = new Card(getContext(), e, bmp);
            cards.add(c);
            stage.addView(c, new FrameLayout.LayoutParams(Math.round(120 * d), Math.round(160 * d), Gravity.TOP | Gravity.LEFT));
        }
        pos = 0f;
        lastW = 0;
        lastH = 0;
        if (!RecentApps.exact && !list.isEmpty()) {
            caption.setText("Android does not tell the launcher which apps are still open, so this shows apps you used in the last 12 hours.");
            caption.setVisibility(VISIBLE);
        }
        if (cards.isEmpty()) {
            showEmpty();
        } else {
            sizeCards();
            place();
        }
        requestLayout();
    }

    private void showEmpty() {
        closeAllBtn.setVisibility(GONE);
        message.setText("No recent apps");
        message.setTranslationY(0f);
        message.setVisibility(VISIBLE);
    }

    private void openAccessSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
            i.setData(Uri.parse("package:" + getContext().getPackageName()));
            getContext().startActivity(i);
        } catch (RuntimeException e) {
            try {
                getContext().startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
            } catch (RuntimeException e2) {
                android.widget.Toast.makeText(getContext(), "Open Settings > Apps > Special app access > Usage access.",
                        android.widget.Toast.LENGTH_LONG).show();
            }
        }
    }

    void stopAnimators() {
        loadGen++;                                  // a list still being read is no longer wanted
        if (settle != null) {
            settle.cancel();
            settle = null;
        }
        if (reflow != null) {
            reflow.cancel();
            reflow = null;
        }
    }

    // ---------------------------------------------------------------- layout

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        int w = stage.getWidth();
        int h = stage.getHeight();
        if (w > 0 && h > 0 && (w != lastW || h != lastH) && !cards.isEmpty()) {
            lastW = w;
            lastH = h;
            post(() -> {            // not inside the layout pass: resizing a card asks for another one
                sizeCards();
                place();
            });
        }
    }

    /** Gives each card its size for the current layout. */
    private void sizeCards() {
        int n = cards.size();
        float w = stage.getWidth();
        float h = stage.getHeight();
        if (n == 0 || w <= 0 || h <= 0) {
            return;
        }
        float cw;
        float ch;
        if (mode == GRID) {
            int rows = (n + 1) / 2;
            float gap = 12 * d;
            cw = (w - gap) / 2f;
            ch = Math.min(200 * d, (h - gap * (rows - 1)) / rows);
        } else if (mode == CAROUSEL) {
            cw = Math.min(w * 0.60f, 250 * d);
            ch = Math.min(h * 0.80f, 400 * d);
            if (hasShots()) {                       // cards shaped like the screen, so the picture is not cut
                ch = Math.min(h * 0.82f, 520 * d);
                cw = Math.min(w * 0.62f, ch * screenAspect());
                ch = cw / screenAspect();
            }
        } else {
            cw = Math.min(w * 0.32f, 150 * d);
            ch = cw * 1.35f;
            if (hasShots()) {
                cw = Math.min(w * 0.30f, 130 * d);
                ch = cw / screenAspect();
            }
        }
        for (Card c : cards) {
            c.w = Math.round(cw);
            c.h = Math.round(ch);
            ViewGroup.LayoutParams lp = c.getLayoutParams();
            if (lp.width != c.w || lp.height != c.h) {
                lp.width = c.w;
                lp.height = c.h;
                c.setLayoutParams(lp);
            }
            int ip = Math.round(Math.min(cw, ch) * (mode == TUBE ? 0.46f : 0.40f));
            LinearLayout.LayoutParams ilp = (LinearLayout.LayoutParams) c.icon.getLayoutParams();
            if (ilp.width != ip) {
                ilp.width = ip;
                ilp.height = ip;
                c.icon.setLayoutParams(ilp);
            }
            c.name.setTextSize(mode == TUBE ? 13 : 16);
            c.ago.setVisibility(mode == TUBE ? GONE : VISIBLE);
            c.setPivotX(c.w / 2f);
            c.setPivotY(c.h / 2f);
            placeX(c);
        }
    }

    private boolean hasShots() {
        for (Card c : cards) {
            if (c.e.shot != null) {
                return true;
            }
        }
        return false;
    }

    private float screenAspect() {
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        int bar = id > 0 ? getResources().getDimensionPixelSize(id) : 0;   // the saved pictures have the status bar cut off
        float a = Math.min(m.widthPixels, m.heightPixels) / (float) (Math.max(m.widthPixels, m.heightPixels) - bar);
        return Math.max(0.40f, Math.min(0.75f, a));
    }

    private float[] xCentre(Card c) {
        float r = 26 * d;
        if (xPos == 0) {
            return new float[]{c.w - r, r};
        }
        if (xPos == 1) {
            return new float[]{c.w - r, c.h / 2f};
        }
        return new float[]{c.w / 2f, c.h - r - 2 * d};
    }

    private void placeX(Card c) {
        float[] xc = xCentre(c);
        c.x.setTranslationX(xc[0] - 15 * d);
        c.x.setTranslationY(xc[1] - 15 * d);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) c.x.getLayoutParams();
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        c.x.setLayoutParams(lp);
    }

    /** The transform of card i: x, y, scale x, scale y, rotation about the vertical axis, alpha, depth. */
    private float[] compute(int i) {
        int n = cards.size();
        Card c = cards.get(i);
        float w = stage.getWidth();
        float h = stage.getHeight();
        float cw = c.w;
        float ch = c.h;
        if (mode == GRID) {
            int rows = (n + 1) / 2;
            float gap = 12 * d;
            int row = i / 2;
            int col = i % 2;
            float left = (w - (2 * cw + gap)) / 2f;
            float cx = left + col * (cw + gap) + cw / 2f;
            float cy = row * (ch + gap) + ch / 2f;
            return new float[]{cx - cw / 2f, cy - ch / 2f, 1f, 1f, 0f, 1f, 0f};
        }
        if (mode == CAROUSEL) {
            float dd = i - pos;
            float ad = Math.abs(dd);
            float sg = Math.signum(dd);
            float t = Math.min(ad, 1f);
            float cx = w / 2f + sg * (t * 0.33f * w + Math.max(0f, ad - 1f) * 0.10f * w);
            float cy = h * 0.46f;
            float sc = 1f - 0.14f * t - 0.05f * Math.max(0f, Math.min(ad, 3f) - 1f);
            float rot = sg * t * 40f;
            float alpha = ad > 3.2f ? 0f : (ad <= 1f ? 1f - 0.14f * ad : Math.max(0f, 0.86f - 0.28f * (ad - 1f)));
            return new float[]{cx - cw / 2f, cy - ch / 2f, sc, sc, rot, alpha, 100f - ad * 10f};
        }
        float step = (float) (2 * Math.PI / n);
        float a = (i - pos) * step;
        a = (float) Math.atan2(Math.sin(a), Math.cos(a));
        float co = (float) Math.cos(a);
        float radius = 0.34f * w;
        float cx = w / 2f + radius * (float) Math.sin(a);
        float cy = h * 0.48f - (1f - co) * 0.09f * h;
        float depth = (co + 1f) / 2f;
        float sc = 0.60f + 0.40f * depth;
        float alpha = 0.22f + 0.78f * (float) Math.pow(depth, 1.4);
        return new float[]{cx - cw / 2f, cy - ch / 2f, sc, sc, 0f, alpha, co * 100f};
    }

    private int frontIndex() {
        int n = cards.size();
        if (n == 0) {
            return -1;
        }
        int i = Math.round(pos);
        if (mode == TUBE) {
            return ((i % n) + n) % n;
        }
        return Math.max(0, Math.min(n - 1, i));
    }

    private void apply(Card c, float[] t) {
        c.baseTx = t[0];
        c.baseTy = t[1];
        c.baseSx = t[2];
        c.baseSy = t[3];
        c.baseAlpha = t[5];
        c.setTranslationX(t[0]);
        c.setTranslationY(t[1]);
        c.setScaleX(t[2]);
        c.setScaleY(t[3]);
        c.setRotationY(t[4]);
        c.setAlpha(t[5]);
        c.setTranslationZ(t[6]);
    }

    private void place() {
        int front = frontIndex();
        for (int i = 0; i < cards.size(); i++) {
            Card c = cards.get(i);
            apply(c, compute(i));
            boolean showX = closeMode == CLOSE_X && (mode == GRID || i == front);
            c.x.setVisibility(showX ? VISIBLE : GONE);
        }
    }

    /** Moves every card smoothly to where the layout now wants it (after one has been closed). */
    private void animatePlace() {
        if (reflow != null) {
            reflow.cancel();
        }
        final int n = cards.size();
        if (n == 0) {
            return;
        }
        final float[][] from = new float[n][7];
        final float[][] to = new float[n][];
        for (int i = 0; i < n; i++) {
            Card c = cards.get(i);
            from[i] = new float[]{c.getTranslationX(), c.getTranslationY(), c.getScaleX(), c.getScaleY(), c.getRotationY(),
                    c.getAlpha(), c.getTranslationZ()};
            to[i] = compute(i);
        }
        reflow = ValueAnimator.ofFloat(0f, 1f);
        reflow.setDuration(240);
        reflow.setInterpolator(new DecelerateInterpolator());
        reflow.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            for (int i = 0; i < n && i < cards.size(); i++) {
                float[] m = new float[7];
                for (int k = 0; k < 7; k++) {
                    m[k] = from[i][k] + (to[i][k] - from[i][k]) * f;
                }
                apply(cards.get(i), m);
            }
        });
        reflow.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                place();
            }
        });
        reflow.start();
    }

    // ---------------------------------------------------------------- closing

    private void closeCard(final Card c, boolean animated) {
        RecentApps.close(getContext(), c.e.pkg);
        int idx = cards.indexOf(c);
        cards.remove(c);
        if (animated) {
            c.animate().alpha(0f).scaleX(0.8f).scaleY(0.8f).translationY(c.getTranslationY() - 40 * d).setDuration(180)
                    .withEndAction(() -> stage.removeView(c)).start();
        } else {
            stage.removeView(c);
        }
        if (cards.isEmpty()) {
            showEmpty();
            return;
        }
        sizeCards();
        if (mode != GRID) {
            int n = cards.size();
            if (mode == TUBE) {
                pos = idx < Math.round(pos) ? pos - 1f : pos;
                pos = ((pos % n) + n) % n;
            } else {
                pos = Math.max(0f, Math.min(n - 1f, Math.round(pos) > idx ? Math.round(pos) - 1f : Math.round(pos)));
            }
        }
        animatePlace();
    }

    private void closeAll() {
        if (cards.isEmpty()) {
            return;
        }
        stopAnimators();
        final List<Card> all = new ArrayList<>(cards);
        cards.clear();
        int i = 0;
        for (final Card c : all) {
            RecentApps.close(getContext(), c.e.pkg);
            c.animate().alpha(0f).scaleX(0.85f).scaleY(0.85f).setStartDelay(i * 40L).setDuration(200)
                    .withEndAction(() -> stage.removeView(c)).start();
            i++;
        }
        postDelayed(this::showEmpty, 200L + all.size() * 40L);
    }

    // ---------------------------------------------------------------- touch

    private Card hitCard(float px, float py) {
        float sx = px - stage.getLeft();
        float sy = py - stage.getTop();
        Card best = null;
        for (Card c : cards) {
            if (c.getAlpha() < 0.25f) {
                continue;
            }
            float w = c.w * c.getScaleX() * (float) Math.max(0.4, Math.cos(Math.toRadians(c.getRotationY())));
            float h = c.h * c.getScaleY();
            float cx = c.getTranslationX() + c.w / 2f;
            float cy = c.getTranslationY() + c.h / 2f;
            if (Math.abs(sx - cx) <= w / 2f && Math.abs(sy - cy) <= h / 2f) {
                if (best == null || c.getTranslationZ() > best.getTranslationZ()) {
                    best = c;
                }
            }
        }
        return best;
    }

    private boolean over(View v, float x, float y) {
        if (v.getVisibility() != VISIBLE) {
            return false;
        }
        return x >= v.getLeft() && x <= v.getRight() && y >= v.getTop() && y <= v.getBottom();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            float x = ev.getX();
            float y = ev.getY();
            boolean onHeader = y >= header.getTop() && y <= header.getBottom() && x >= closeAllBtn.getLeft() + header.getLeft();
            if (onHeader && closeAllBtn.getVisibility() == VISIBLE || over(accessBtn, x, y)) {
                return false;       // the buttons handle their own touches
            }
            return true;
        }
        return super.onInterceptTouchEvent(ev);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (vt == null) {
            vt = VelocityTracker.obtain();
        }
        vt.addMovement(ev);
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                downY = ev.getY();
                startPos = pos;
                axis = AXIS_NONE;
                downCard = hitCard(downX, downY);
                if (settle != null) {
                    settle.cancel();
                }
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dx = ev.getX() - downX;
                float dy = ev.getY() - downY;
                if (axis == AXIS_NONE && (Math.abs(dx) > slop || Math.abs(dy) > slop)) {
                    if (closeMode != CLOSE_X && downCard != null && dy < 0 && Math.abs(dy) > Math.abs(dx)) {
                        axis = AXIS_VERT;
                        if (closeMode == CLOSE_RED) {
                            target.animate().alpha(1f).setDuration(120).start();
                        }
                    } else if (mode != GRID && Math.abs(dx) > Math.abs(dy)) {
                        axis = AXIS_HORIZ;
                    } else {
                        axis = AXIS_IGNORE;
                    }
                }
                if (axis == AXIS_HORIZ) {
                    float stepPx = Math.max(1f, 0.33f * stage.getWidth());
                    pos = startPos - dx / stepPx;
                    if (mode == CAROUSEL) {
                        pos = Math.max(-0.35f, Math.min(cards.size() - 1f + 0.35f, pos));
                    }
                    place();
                } else if (axis == AXIS_VERT) {
                    swipeMove(Math.min(0f, dy));
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                boolean up = ev.getActionMasked() == MotionEvent.ACTION_UP;
                vt.computeCurrentVelocity(1000);
                float vx = vt.getXVelocity();
                float vy = vt.getYVelocity();
                vt.recycle();
                vt = null;
                if (!up) {
                    if (axis == AXIS_VERT) {
                        swipeEnd(false, 0f);
                    } else if (axis == AXIS_HORIZ) {
                        settleTo(Math.round(pos));
                    }
                } else if (axis == AXIS_NONE) {
                    tap(ev.getX(), ev.getY());
                } else if (axis == AXIS_HORIZ) {
                    float stepPx = Math.max(1f, 0.33f * stage.getWidth());
                    settleTo(Math.round(pos - vx / stepPx * 0.2f));
                } else if (axis == AXIS_VERT) {
                    swipeEnd(true, vy);
                }
                axis = AXIS_NONE;
                downCard = null;
                return true;
            }
            default:
                return true;
        }
    }

    private void tap(float x, float y) {
        Card c = hitCard(x, y);
        if (c == null) {
            listener.onDismiss();
            return;
        }
        int i = cards.indexOf(c);
        boolean front = mode == GRID || i == frontIndex();
        if (!front) {
            float t = i;
            if (mode == TUBE) {
                int n = cards.size();
                float delta = i - pos;
                delta -= n * Math.round(delta / n);
                t = pos + delta;
            }
            settleTo(t);
            return;
        }
        if (closeMode == CLOSE_X) {
            float cx = c.getTranslationX() + c.w / 2f + stage.getLeft();
            float cy = c.getTranslationY() + c.h / 2f + stage.getTop();
            float lx = (x - cx) / c.getScaleX() + c.w / 2f;
            float ly = (y - cy) / c.getScaleY() + c.h / 2f;
            float[] xc = xCentre(c);
            if (Math.abs(lx - xc[0]) <= 26 * d && Math.abs(ly - xc[1]) <= 26 * d) {
                closeCard(c, true);
                return;
            }
        }
        listener.onLaunch(c.e, c);
    }

    private void settleTo(final float to) {
        if (settle != null) {
            settle.cancel();
        }
        final int n = cards.size();
        float goal = to;
        if (mode == CAROUSEL) {
            goal = Math.max(0f, Math.min(n - 1f, goal));
        }
        settle = ValueAnimator.ofFloat(pos, goal);
        settle.setDuration(260);
        settle.setInterpolator(new DecelerateInterpolator());
        settle.addUpdateListener(a -> {
            pos = (float) a.getAnimatedValue();
            place();
        });
        final float finalGoal = goal;
        settle.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (mode == TUBE && n > 0) {
                    pos = ((finalGoal % n) + n) % n;
                    place();
                }
            }
        });
        settle.start();
    }

    // ---------------------------------------------------------------- swiping a card up

    private float[] targetCentre() {
        return new float[]{getWidth() / 2f, target.getTop() + target.getHeight() / 2f};
    }

    private boolean overTarget(Card c) {
        float[] t = targetCentre();
        float cx = c.getTranslationX() + c.w / 2f + stage.getLeft();
        float cy = c.getTranslationY() + c.h / 2f + stage.getTop();
        return Math.hypot(cx - t[0], cy - t[1]) < 110 * d || cy < t[1] + 40 * d;
    }

    private void swipeMove(float dy) {
        Card c = downCard;
        if (c == null) {
            return;
        }
        c.setTranslationY(c.baseTy + dy);
        if (closeMode == CLOSE_FADE) {
            float frac = Math.min(1f, -dy / (200 * d));
            c.setAlpha(c.baseAlpha * (1f - frac));
        } else {
            float frac = Math.min(1f, -dy / (0.6f * stage.getHeight()));
            float s = 1f - 0.35f * frac;
            c.setScaleX(c.baseSx * s);
            c.setScaleY(c.baseSy * s);
            boolean over = overTarget(c);
            target.setScaleX(over ? 1.25f : 1f);
            target.setScaleY(over ? 1.25f : 1f);
        }
    }

    private void swipeEnd(boolean released, float vy) {
        final Card c = downCard;
        if (c == null) {
            return;
        }
        float dy = c.getTranslationY() - c.baseTy;
        boolean fling = vy < -1200f;
        boolean close;
        if (!released) {
            close = false;
        } else if (closeMode == CLOSE_FADE) {
            close = -dy > 90 * d || fling;
        } else {
            close = overTarget(c) || (fling && -dy > 40 * d);
        }
        if (close) {
            if (closeMode == CLOSE_FADE) {
                c.animate().translationY(c.baseTy - 0.5f * stage.getHeight()).alpha(0f).setDuration(180)
                        .withEndAction(() -> finishSwipeClose(c)).start();
            } else {
                float[] t = targetCentre();
                c.animate().translationX(t[0] - stage.getLeft() - c.w / 2f).translationY(t[1] - stage.getTop() - c.h / 2f)
                        .scaleX(0.05f).scaleY(0.05f).alpha(0f).setDuration(220)
                        .withEndAction(() -> finishSwipeClose(c)).start();
                target.animate().scaleX(1.5f).scaleY(1.5f).setDuration(120).start();
            }
        } else {
            c.animate().translationY(c.baseTy).alpha(c.baseAlpha).scaleX(c.baseSx).scaleY(c.baseSy).setDuration(200).start();
        }
        if (closeMode == CLOSE_RED && !close) {
            target.animate().alpha(0f).scaleX(1f).scaleY(1f).setDuration(160).start();
        }
    }

    private void finishSwipeClose(Card c) {
        target.animate().alpha(0f).scaleX(1f).scaleY(1f).setDuration(160).start();
        closeCard(c, false);
    }

    /** Draws a picture with rounded corners, filling the view and cutting off what does not fit. */
    private static final class ShotView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final float radius;
        private android.graphics.BitmapShader shader;
        private Bitmap bmp;
        private boolean top;
        private final android.graphics.Matrix m = new android.graphics.Matrix();
        private final android.graphics.RectF r = new android.graphics.RectF();

        ShotView(Context c, float radius) {
            super(c);
            this.radius = radius;
        }

        void setBitmap(Bitmap b, boolean alignTop) {
            bmp = b;
            top = alignTop;
            shader = new android.graphics.BitmapShader(b, android.graphics.Shader.TileMode.CLAMP,
                    android.graphics.Shader.TileMode.CLAMP);
            p.setShader(shader);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas cv) {
            if (bmp == null || getWidth() == 0 || getHeight() == 0) {
                return;
            }
            float s = Math.max(getWidth() / (float) bmp.getWidth(), getHeight() / (float) bmp.getHeight());
            float dx = (getWidth() - bmp.getWidth() * s) / 2f;
            float dy = top ? 0f : (getHeight() - bmp.getHeight() * s) / 2f;
            m.reset();
            m.setScale(s, s);
            m.postTranslate(dx, dy);
            shader.setLocalMatrix(m);
            r.set(0, 0, getWidth(), getHeight());
            cv.drawRoundRect(r, radius, radius, p);
        }
    }

    /** A circle with a cross in it: the close button on a card, and the red target at the top. */
    private static final class XView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int bg;
        private final float dens;

        XView(Context c, int bg, float dens) {
            super(c);
            this.bg = bg;
            this.dens = dens;
            setClickable(false);
        }

        @Override
        protected void onDraw(Canvas cv) {
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float r = Math.min(getWidth(), getHeight()) / 2f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(bg);
            cv.drawCircle(cx, cy, r, p);
            p.setStyle(Paint.Style.STROKE);
            p.setColor(0xFFFFFFFF);
            p.setStrokeWidth(Math.max(2f * dens, r * 0.14f));
            p.setStrokeCap(Paint.Cap.ROUND);
            float k = r * 0.34f;
            cv.drawLine(cx - k, cy - k, cx + k, cy + k, p);
            cv.drawLine(cx + k, cy - k, cx - k, cy + k, p);
        }
    }

    /** Used by the home screen to launch what the card stands for. */
    static ComponentName componentOf(RecentApps.Entry e) {
        return e.cn;
    }
}
