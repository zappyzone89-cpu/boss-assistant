package com.boss.assistant;

import android.app.Notification;
import android.content.pm.PackageManager;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/** Announces who sent each new notification. Nothing is stored or sent anywhere. */
public class NotifyReader extends NotificationListenerService {
    private Speaker speaker;
    private String last = "";

    @Override public void onNotificationPosted(StatusBarNotification s) {
        if (!Alarms.prefs(this).getBoolean("read", true)) return;
        Notification n = s.getNotification();
        if (s.isOngoing() || s.getPackageName().equals(getPackageName())) return;
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        CharSequence title = n.extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence body = n.extras.getCharSequence(Notification.EXTRA_TEXT);
        if (title == null) return;
        String key = s.getPackageName() + title + body;
        if (key.equals(last)) return;
        last = key;
        String app = s.getPackageName();
        try {
            PackageManager pm = getPackageManager();
            app = pm.getApplicationLabel(pm.getApplicationInfo(app, 0)).toString();
        } catch (PackageManager.NameNotFoundException ignored) { }
        String text = "बॉस, " + app + " पर " + title + " का नोटिफिकेशन आया है।";
        if (Alarms.prefs(this).getBoolean("body", false) && body != null) text += " " + body;
        if (speaker == null) speaker = new Speaker(this, false);
        speaker.say(text);
    }

    @Override public void onDestroy() {
        if (speaker != null) speaker.close();
        super.onDestroy();
    }
}
