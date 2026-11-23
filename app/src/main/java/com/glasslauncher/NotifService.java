package com.glasslauncher;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.HashMap;
import java.util.Map;

/**
 * Only counts notifications per app, to draw dots on icons. It never reads what a notification says, and
 * nothing it sees leaves the phone. It is only used once notification access is given and "Notification dots" is on.
 */
public class NotifService extends NotificationListenerService {
    @Override
    public void onListenerConnected() {
        recount();
    }

    @Override
    public void onListenerDisconnected() {
        Notifs.publish(new HashMap<>());
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        recount();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        recount();
    }

    private void recount() {
        Map<String, Integer> m = new HashMap<>();
        try {
            StatusBarNotification[] all = getActiveNotifications();
            if (all != null) {
                for (StatusBarNotification n : all) {
                    int f = n.getNotification().flags;
                    boolean summary = (f & android.app.Notification.FLAG_GROUP_SUMMARY) != 0;
                    if (n.isOngoing() || summary) {
                        continue;           // music players, downloads and group headers do not count
                    }
                    Integer cur = m.get(n.getPackageName());
                    m.put(n.getPackageName(), cur == null ? 1 : cur + 1);
                }
            }
        } catch (RuntimeException ignored) {
            // the system can refuse while the service is stopping; the next event recounts
        }
        Notifs.publish(m);
    }
}
