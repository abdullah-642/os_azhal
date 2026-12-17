package io.azhal.launcher;

import android.app.Notification;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts waiting notifications per app for the red badges on the home screen.
 * Needs notification access: Settings, or
 * adb shell cmd notification allow_listener io.azhal.launcher/io.azhal.launcher.Notes
 */
public class Notes extends NotificationListenerService {
    static final Map<String, Integer> counts = new ConcurrentHashMap<>();
    static volatile Runnable listener;

    @Override public void onListenerConnected() { refresh(); }
    @Override public void onNotificationPosted(StatusBarNotification sbn) { refresh(); }
    @Override public void onNotificationRemoved(StatusBarNotification sbn) { refresh(); }

    @Override
    public void onListenerDisconnected() {
        counts.clear();
        ping();
    }

    private void refresh() {
        Map<String, Integer> next = new HashMap<>();
        try {
            for (StatusBarNotification s : getActiveNotifications()) {
                Notification n = s.getNotification();
                if (s.isOngoing() || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
                next.merge(s.getPackageName(), Math.max(1, n.number), Integer::sum);
            }
        } catch (RuntimeException ignored) {
            // not connected yet
        }
        counts.clear();
        counts.putAll(next);
        ping();
    }

    private static void ping() {
        Runnable r = listener;
        if (r != null) r.run();
    }
}
