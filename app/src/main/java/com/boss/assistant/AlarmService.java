package com.boss.assistant;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import java.util.Calendar;

/** Speaks the wake-up message every 15 seconds until stopped (max 5 minutes). */
public class AlarmService extends Service {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Speaker speaker;
    private PowerManager.WakeLock lock;
    private int count;

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && "stop".equals(i.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("alarm", "Alarm", NotificationManager.IMPORTANCE_HIGH));
        PendingIntent stop = PendingIntent.getService(this, 2, new Intent(this, AlarmService.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "alarm")
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("उठिए बॉस!")
                .setContentText("बंद करने के लिए दबाएँ")
                .setContentIntent(stop)
                .addAction(new Notification.Action.Builder(null, "बंद करो", stop).build())
                .setOngoing(true).build();
        startForeground(1, n);
        if (speaker == null) {
            lock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "boss:alarm");
            lock.acquire(6 * 60 * 1000L);
            speaker = new Speaker(this, true);
            handler.post(this::repeat);
        }
        return START_NOT_STICKY;
    }

    private void repeat() {
        Calendar now = Calendar.getInstance();
        String task = Alarms.prefs(this).getString("task", "");
        String text = "बॉस, उठिए! " + Alarms.timeText(now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE)) + " हो चुके हैं।";
        if (!task.isEmpty()) text += " याद रखिए: " + task;
        speaker.say(text);
        if (++count < 20) handler.postDelayed(this::repeat, 15000);
        else stopSelf();
    }

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (speaker != null) speaker.close();
        if (lock != null && lock.isHeld()) lock.release();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
