package com.glasslauncher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;

import java.util.HashMap;
import java.util.Map;

/** How many notifications each app has showing, for the dots on icons. */
final class Notifs {
    private Notifs() { }

    private static volatile Map<String, Integer> counts = new HashMap<>();
    private static volatile Runnable listener;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static int count(String pkg) {
        Integer n = counts.get(pkg);
        return n == null ? 0 : n;
    }

    /** Called by the home screen to hear about changes (null to stop). */
    static void setListener(Runnable r) {
        listener = r;
    }

    static void publish(Map<String, Integer> fresh) {
        counts = fresh;
        final Runnable r = listener;
        if (r != null) {
            MAIN.post(r);
        }
    }

    static boolean hasAccess(Context c) {
        String flat = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        if (TextUtils.isEmpty(flat)) {
            return false;
        }
        for (String s : flat.split(":")) {
            ComponentName cn = ComponentName.unflattenFromString(s);
            if (cn != null && cn.getPackageName().equals(c.getPackageName())) {
                return true;
            }
        }
        return false;
    }

    static Intent accessSettings() {
        return new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
}
