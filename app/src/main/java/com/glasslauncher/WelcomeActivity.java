package com.glasslauncher;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * The first-run guide: makes the launcher the home app, then offers the optional permissions one at a time,
 * saying plainly what each is for. Nothing here is switched on without the person tapping it.
 */
public class WelcomeActivity extends Activity {
    static final String K_DONE = "welcome_done";
    private static final int STEPS = 5;
    private static final int REQ_ROLE = 41;

    private SharedPreferences prefs;
    private float density;
    private int step;
    private LinearLayout body;
    private TextView counter;
    private TextView back;
    private TextView next;

    /** True on a fresh install that has not been through the guide. An update never shows it. */
    static boolean due(Context c) {
        SharedPreferences p = LPrefs.get(c);
        if (p.getBoolean(K_DONE, false)) {
            return false;
        }
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            if (pi.lastUpdateTime > pi.firstInstallTime) {
                p.edit().putBoolean(K_DONE, true).apply();       // an existing install that was updated
                return false;
            }
        } catch (Exception e) {
            return false;
        }
        return true;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        density = getResources().getDisplayMetrics().density;
        prefs = LPrefs.get(this);
        step = b == null ? 0 : b.getInt("step", 0);
        int bg = prefs.getInt(LPrefs.K_SET_BG, 0xFF10182C) | 0xFF000000;
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{
                Skin.mix(bg, 0xFFFFFFFF, 0.16f), bg, Skin.mix(bg, 0xFF000000, 0.40f)});
        getWindow().setBackgroundDrawable(g);
        getWindow().setStatusBarColor(Skin.mix(bg, 0xFFFFFFFF, 0.10f));
        getWindow().setNavigationBarColor(Skin.mix(bg, 0xFF000000, 0.40f));

        LinearLayout frame = new LinearLayout(this);
        frame.setOrientation(LinearLayout.VERTICAL);
        counter = new TextView(this);
        counter.setTextSize(13);
        counter.setTextColor(0xB3FFFFFF);
        counter.setPadding(dp(24), dp(28), dp(24), 0);
        frame.addView(counter, new LinearLayout.LayoutParams(-1, -2));
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), dp(8), dp(24), dp(24));
        sv.addView(body);
        frame.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout bar = new LinearLayout(this);
        bar.setPadding(dp(16), dp(8), dp(16), dp(20));
        back = GlassButton.text(this, tr("Back"), v -> go(step - 1));
        bar.addView(back, bp(0));
        next = GlassButton.text(this, tr("Next"), v -> {
            if (step >= STEPS - 1) {
                finishGuide();
            } else {
                go(step + 1);
            }
        });
        bar.addView(next, bp(10));
        frame.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        Edge.pad(frame);
        setContentView(frame);
    }

    private LinearLayout.LayoutParams bp(int left) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(54), 1f);
        lp.leftMargin = dp(left);
        return lp;
    }

    @Override
    protected void onResume() {
        super.onResume();
        show();                  // the ticks change after the person comes back from a system screen
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("step", step);
    }

    private void go(int s) {
        step = Math.max(0, Math.min(STEPS - 1, s));
        show();
    }

    private void finishGuide() {
        prefs.edit().putBoolean(K_DONE, true).apply();
        finish();
    }

    @Override
    public void onBackPressed() {
        if (step > 0) {
            go(step - 1);
        } else {
            finishGuide();
        }
    }

    private void show() {
        body.removeAllViews();
        counter.setText(tr("Step") + " " + (step + 1) + " / " + STEPS);
        back.setVisibility(step == 0 ? View.INVISIBLE : View.VISIBLE);
        next.setText(tr(step == STEPS - 1 ? "Done" : (step == 0 ? "Get started" : "Next")));
        switch (step) {
            case 0:
                title("Welcome to Pinnacle Launcher");
                text("A home screen with everything you should need, and almost everything can be changed. "
                        + "These few steps get it ready. Only the first one matters; the rest are optional and you can "
                        + "do any of them later in Settings.");
                text("Nothing is switched on unless you tap it, and Pinnacle Launcher does not collect or share any of your data.");
                break;
            case 1:
                title("Make it your home screen");
                status(isHome(), "Pinnacle Launcher is your home app", "Not your home app yet");
                text("Android needs you to choose a home app. Tap the button and pick Pinnacle Launcher. "
                        + "You can switch back to another launcher at any time from Android's Settings.");
                action("Make Pinnacle Launcher my home app", v -> requestHome());
                break;
            case 2:
                title("Notification badges");
                status(Notifs.hasAccess(this), "Notification access is on", "Notification access is off");
                text("Optional. To show a dot, glow or number on an icon that has notifications, Android has to let the "
                        + "launcher see which apps have notifications waiting. Only the app name and the count are used, "
                        + "and nothing leaves your phone.");
                action("Open notification access", v -> startActivity(Notifs.accessSettings()));
                text("If Android says the setting is restricted (it can for apps installed outside the Play Store), open the "
                        + "app info, tap the ⋮ menu and choose Allow restricted settings, then come back.");
                action("Open app info", v -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName()))));
                break;
            case 3:
                title("Gestures and screen lock");
                text(BuildConfig.PLAY
                        ? "Swipes, double tap and pinch work straight away. Locking the screen with a double tap needs one "
                        + "permission from Android. Choose what suits you, or skip this."
                        : "Swipes, double tap and pinch work straight away. Locking the screen and a few other actions need an "
                        + "extra permission from Android. Choose what suits you, or skip this.");
                heading("Lock the screen with a double tap");
                status(LockAdmin.active(this), "Device admin is on", "Device admin is off");
                text("The device admin can lock the screen and nothing else: it cannot wipe the phone, change your "
                        + "password or read anything. Android asks for your PIN or pattern, not your fingerprint, after this kind of lock.");
                action("Allow the device admin", v -> {
                    prefs.edit().putString(LPrefs.K_LOCK_METHOD, "admin").apply();
                    startActivity(LockAdmin.enableIntent(this));
                });
                if (BuildConfig.PLAY) {
                    break;
                }
                heading("Everything else: the accessibility switch");
                status(Gestures.enabled(), "The accessibility switch is on", "The accessibility switch is off");
                text("Opening recent apps, the power menu, screenshots, quick settings and the battery ring round the camera "
                        + "can only be done through Android's accessibility service. It also locks like the power button, "
                        + "so your fingerprint still works.");
                disclosure("Pinnacle Launcher uses Android's accessibility service only to perform these actions when you "
                        + "make the gesture: lock the screen, open recent apps, the notification tray, quick settings, the "
                        + "power menu, take a screenshot, and draw the battery ring. It does not read what is on your "
                        + "screen, and it does not record, collect or share anything.");
                action("Agree and open accessibility settings", v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
                text("If Android says the setting is restricted, use Open app info on the previous step first.");
                break;
            default:
                title("You're ready");
                text("Tap Done to finish, then press Home to see your launcher. To change anything, open Settings: two-finger swipe up on the home "
                        + "screen does it by default, or tap the Pinnacle Launcher icon in your app list.");
                text("You can run this guide again from Settings, under This app.");
                break;
        }
    }

    private boolean isHome() {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                RoleManager rm = (RoleManager) getSystemService(Context.ROLE_SERVICE);
                if (rm != null) {
                    return rm.isRoleHeld(RoleManager.ROLE_HOME);
                }
            }
            android.content.pm.ResolveInfo ri = getPackageManager().resolveActivity(
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                    android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            return ri != null && ri.activityInfo != null && getPackageName().equals(ri.activityInfo.packageName);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void requestHome() {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                RoleManager rm = (RoleManager) getSystemService(Context.ROLE_SERVICE);
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), REQ_ROLE);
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

    private void title(String en) {
        TextView t = new TextView(this);
        t.setText(tr(en));
        t.setTextSize(28);
        t.setTextColor(0xFFFFFFFF);
        t.setTypeface(null, Typeface.BOLD);
        t.setPadding(0, dp(12), 0, dp(12));
        body.addView(t);
    }

    private void heading(String en) {
        TextView t = new TextView(this);
        t.setText(tr(en));
        t.setTextSize(17);
        t.setTextColor(Skin.accent(this));
        t.setTypeface(null, Typeface.BOLD);
        t.setPadding(0, dp(22), 0, dp(6));
        body.addView(t);
    }

    private void text(String en) {
        TextView t = new TextView(this);
        t.setText(tr(en));
        t.setTextSize(16);
        t.setLineSpacing(0, 1.15f);
        t.setTextColor(0xFFE6EAF2);
        t.setPadding(0, dp(6), 0, dp(6));
        body.addView(t);
    }

    /** The plain-language statement of what the accessibility service does, shown before it is offered. */
    private void disclosure(String en) {
        TextView t = new TextView(this);
        t.setText(tr(en));
        t.setTextSize(15);
        t.setLineSpacing(0, 1.15f);
        t.setTextColor(0xFFFFFFFF);
        t.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x26FFFFFF);
        bg.setCornerRadius(dp(16));
        t.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(6);
        body.addView(t, lp);
    }

    private void status(boolean on, String yes, String no) {
        TextView t = new TextView(this);
        t.setText((on ? "✓  " : "○  ") + tr(on ? yes : no));
        t.setTextSize(16);
        t.setTypeface(null, Typeface.BOLD);
        t.setTextColor(on ? Skin.accent(this) : 0xFFB8C0D0);
        t.setPadding(0, dp(4), 0, dp(8));
        body.addView(t);
    }

    private void action(String en, View.OnClickListener l) {
        TextView b = GlassButton.text(this, tr(en), l);
        b.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(52));
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(8);
        body.addView(b, lp);
    }

    private String tr(String s) {
        return Strings.tr(this, s);
    }

    private int dp(float v) {
        return Math.round(v * density);
    }
}
