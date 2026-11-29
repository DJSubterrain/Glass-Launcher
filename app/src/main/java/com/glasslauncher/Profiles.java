package com.glasslauncher;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Profiles: Normal, Work, Weekend and Night Mode. Each one except Normal can switch on by itself at set times on set days, or
 * be chosen by hand. A profile can force the launcher light or dark, Work shows a row of work apps at the top of the drawer, and
 * Night Mode dims everything.
 */
final class Profiles {
    private Profiles() { }

    static final int NORMAL = 0;
    static final int WORK = 1;
    static final int WEEKEND = 2;
    static final int NIGHT = 3;
    static final String[] NAMES = {"Normal", "Work", "Weekend", "Night Mode"};
    static final String[] DAYS = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
    static final String[] TINTS = {"Black", "Warm amber", "Red", "Deep blue"};
    private static final int[] TINT_RGB = {0x000000, 0xFF8A1F, 0xB00000, 0x0A2A99};
    static final String ACTION_TICK = "com.glasslauncher.PROFILE_TICK";

    // ---- the settings of each profile

    static boolean scheduled(SharedPreferences p, int id) {
        return p.getBoolean(LPrefs.kp("sched", id), false);
    }

    static int from(SharedPreferences p, int id) {
        return p.getInt(LPrefs.kp("from", id), id == WORK ? 9 * 60 : id == NIGHT ? 22 * 60 : 0);
    }

    static int to(SharedPreferences p, int id) {
        return p.getInt(LPrefs.kp("to", id), id == WORK ? 17 * 60 : id == NIGHT ? 6 * 60 : 23 * 60 + 59);
    }

    /** Bit 0 is Monday, bit 6 is Sunday. */
    static int days(SharedPreferences p, int id) {
        return p.getInt(LPrefs.kp("days", id), id == WORK ? 0x1F : id == WEEKEND ? 0x60 : 0x7F);
    }

    /** 0 leave dark mode as it is, 1 light, 2 dark. Night Mode starts out dark. */
    static int darkChoice(SharedPreferences p, int id) {
        return p.getInt(LPrefs.kp("dark", id), id == NIGHT ? 2 : 0);
    }

    static String daysSummary(int mask) {
        if (mask == 0x7F) {
            return "every day";
        }
        if (mask == 0x1F) {
            return "Monday to Friday";
        }
        if (mask == 0x60) {
            return "Saturday and Sunday";
        }
        if (mask == 0) {
            return "no days";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            if ((mask & (1 << i)) != 0) {
                if (sb.length() > 0) {
                    sb.append(", ");
                }
                sb.append(DAYS[i], 0, 3);
            }
        }
        return sb.toString();
    }

    // ---- which profile is on

    private static boolean matches(SharedPreferences p, int id, int dow, int min) {
        if (!scheduled(p, id)) {
            return false;
        }
        int from = from(p, id);
        int to = to(p, id);
        int days = days(p, id);
        if (from == to) {
            return false;
        }
        if (from < to) {
            return (days & (1 << dow)) != 0 && min >= from && min < to;
        }
        // overnight: the evening belongs to the day it starts on, the early morning to the day before
        int prev = (dow + 6) % 7;
        return ((days & (1 << dow)) != 0 && min >= from) || ((days & (1 << prev)) != 0 && min < to);
    }

    /** Whether this profile also switches on while one of the phone's own Modes (Bedtime, Driving, Do Not Disturb...) is on. */
    static boolean follows(SharedPreferences p, int id) {
        return p.getBoolean(LPrefs.kp("sys", id), false);
    }

    /**
     * True while a system Mode (or Do Not Disturb) is silencing the phone. Android only tells an app that, not which Mode it is,
     * and a Mode that does not silence anything cannot be seen.
     */
    static boolean systemModeOn(Context c) {
        try {
            android.app.NotificationManager nm = (android.app.NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return false;
            }
            int f = nm.getCurrentInterruptionFilter();
            return f != android.app.NotificationManager.INTERRUPTION_FILTER_ALL
                    && f != android.app.NotificationManager.INTERRUPTION_FILTER_UNKNOWN;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static final int[] ORDER = {NIGHT, WORK, WEEKEND};

    private static int activeAt(SharedPreferences p, int dow, int min, boolean systemOn) {
        for (int id : ORDER) {
            if (matches(p, id, dow, min) || (systemOn && follows(p, id))) {
                return id;
            }
        }
        return NORMAL;
    }

    private static boolean anyFollow(SharedPreferences p) {
        return follows(p, WORK) || follows(p, WEEKEND) || follows(p, NIGHT);
    }

    private static boolean anySchedule(SharedPreferences p) {
        return scheduled(p, WORK) || scheduled(p, WEEKEND) || scheduled(p, NIGHT) || anyFollow(p);
    }

    /** The profile that is on now: the one chosen by hand, or else the first scheduled one that matches the time. */
    static int active(Context c) {
        SharedPreferences p = LPrefs.get(c);
        int mode = p.getInt(LPrefs.K_PROF_MODE, 0);
        if (mode > 0) {
            return LPrefs.clamp(mode - 1, 0, 3);
        }
        if (!anySchedule(p)) {
            return NORMAL;
        }
        Calendar now = Calendar.getInstance();
        int dow = (now.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        int min = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        int byTime = activeAt(p, dow, min, false);
        if (byTime == NIGHT || !anyFollow(p)) {
            return byTime;
        }
        // only ask Android about the phone's Modes when a profile follows them and nothing of higher priority has already won
        return systemModeOn(c) ? activeAt(p, dow, min, true) : byTime;
    }

    /**
     * Milliseconds until the schedules next change the profile, or 0 when they never will (or one is chosen by hand).
     * A schedule can only change at a From or Until time or at midnight (the days chosen change then), so only those minutes are tried.
     */
    static long millisToSwitch(Context c) {
        SharedPreferences p = LPrefs.get(c);
        if (p.getInt(LPrefs.K_PROF_MODE, 0) > 0 || !anySchedule(p)) {
            return 0;
        }
        int[] marks = new int[7];
        int n = 0;
        marks[n++] = 0;
        for (int id : ORDER) {
            if (scheduled(p, id)) {
                marks[n++] = from(p, id);
                marks[n++] = to(p, id);
            }
        }
        java.util.Arrays.sort(marks, 0, n);
        Calendar now = Calendar.getInstance();
        int dow = (now.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        int min = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        int cur = activeAt(p, dow, min, false);
        for (int day = 0; day <= 8; day++) {
            for (int i = 0; i < n; i++) {
                int t = day * 1440 + marks[i];
                if (t <= min || (i > 0 && marks[i] == marks[i - 1])) {
                    continue;
                }
                if (activeAt(p, (dow + t / 1440) % 7, t % 1440, false) != cur) {
                    return (t - min) * 60000L - now.get(Calendar.SECOND) * 1000L + 1000L;
                }
            }
        }
        return 0;
    }

    // ---- what a profile does

    /** 0 leave the dark mode setting alone, 1 force light, 2 force dark. */
    static int darkOverride(Context c) {
        int id = active(c);
        return id == NORMAL ? 0 : darkChoice(LPrefs.get(c), id);
    }

    /** The colour laid over everything while Night Mode is on, or 0 when it is not. */
    static int nightOverlay(Context c) {
        if (active(c) != NIGHT) {
            return 0;
        }
        SharedPreferences p = LPrefs.get(c);
        int level = LPrefs.clamp(p.getInt(LPrefs.K_NIGHT_LEVEL, 40), 0, 80);
        if (level == 0) {
            return 0;
        }
        int rgb = TINT_RGB[LPrefs.clamp(p.getInt(LPrefs.K_NIGHT_TINT, 0), 0, TINTS.length - 1)];
        return Color.argb(Math.round(level * 2.55f), Color.red(rgb), Color.green(rgb), Color.blue(rgb));
    }

    static Set<String> workSet(Context c) {
        return new HashSet<>(LPrefs.get(c).getStringSet(LPrefs.K_WORK_APPS, new HashSet<String>()));
    }

    /** The work apps to show in their own row at the top of the drawer now (at most n, in name order); empty when the row is off. */
    static List<AppInfo> workRow(Context c, List<AppInfo> all, int n) {
        List<AppInfo> out = new ArrayList<>();
        SharedPreferences p = LPrefs.get(c);
        if (active(c) != WORK && !p.getBoolean(LPrefs.K_WORK_EVERYWHERE, false)) {
            return out;
        }
        Set<String> set = workSet(c);
        if (set.isEmpty()) {
            return out;
        }
        for (AppInfo a : all) {
            if (set.contains(a.cn.flattenToString())) {
                out.add(a);
                if (out.size() >= n) {
                    break;
                }
            }
        }
        return out;
    }

    static String note(Context c) {
        int id = active(c);
        return id == NORMAL ? null : NAMES[id] + (id == NIGHT ? " is on" : " mode is on");
    }

    // ---- switching while the launcher is not showing

    /** Arms a wake-up for the next change of profile, so the launcher is ready when it is next opened. */
    static void scheduleAlarm(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            PendingIntent pi = PendingIntent.getBroadcast(c, 7,
                    new Intent(c, ProfileReceiver.class).setAction(ACTION_TICK),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            am.cancel(pi);
            long ms = millisToSwitch(c);
            if (ms > 0) {
                am.setAndAllowWhileIdle(AlarmManager.RTC, System.currentTimeMillis() + ms, pi);
            }
        } catch (RuntimeException ignored) {
            // the schedule is still checked whenever the launcher is opened
        }
    }
}
