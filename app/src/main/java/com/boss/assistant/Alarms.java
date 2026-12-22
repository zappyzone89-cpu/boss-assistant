package com.boss.assistant;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.util.Calendar;

/** One daily wake-up alarm. */
class Alarms {
    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("boss", Context.MODE_PRIVATE);
    }

    static void save(Context c, int hour, int minute, String task) {
        prefs(c).edit().putInt("hour", hour).putInt("minute", minute).putString("task", task).putBoolean("on", true).apply();
        schedule(c);
    }

    static void schedule(Context c) {
        SharedPreferences p = prefs(c);
        if (!p.getBoolean("on", false)) return;
        Calendar next = Calendar.getInstance();
        next.set(Calendar.HOUR_OF_DAY, p.getInt("hour", 5));
        next.set(Calendar.MINUTE, p.getInt("minute", 0));
        next.set(Calendar.SECOND, 0);
        next.set(Calendar.MILLISECOND, 0);
        if (next.getTimeInMillis() <= System.currentTimeMillis()) next.add(Calendar.DAY_OF_MONTH, 1);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (android.os.Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) return;
        PendingIntent show = PendingIntent.getActivity(c, 1, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        am.setAlarmClock(new AlarmManager.AlarmClockInfo(next.getTimeInMillis(), show), fire(c));
    }

    static void cancel(Context c) {
        prefs(c).edit().putBoolean("on", false).apply();
        c.getSystemService(AlarmManager.class).cancel(fire(c));
    }

    private static PendingIntent fire(Context c) {
        return PendingIntent.getBroadcast(c, 0, new Intent(c, AlarmReceiver.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static String timeText(int h, int m) {
        String part = h < 4 ? "रात के" : h < 12 ? "सुबह के" : h < 16 ? "दोपहर के" : h < 20 ? "शाम के" : "रात के";
        int h12 = h % 12 == 0 ? 12 : h % 12;
        return part + " " + h12 + " बजकर " + m + " मिनट";
    }
}
