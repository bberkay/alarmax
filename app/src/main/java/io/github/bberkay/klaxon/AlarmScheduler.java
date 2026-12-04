package io.github.bberkay.klaxon;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;

/** Schedules the single alarm with the strongest exact-alarm API Android offers. */
public final class AlarmScheduler {

    private static final int REQUEST_CODE = 4242;

    private AlarmScheduler() {}

    /** (Re)schedule based on persisted state. No-op when disabled. */
    public static void schedule(Context ctx) {
        Context app = ctx.getApplicationContext();
        if (!AlarmStore.isEnabled(app)) { cancel(app); return; }
        scheduleAt(app, nextOccurrence(AlarmStore.getHour(app), AlarmStore.getMinute(app)));
    }

    public static void cancel(Context ctx) {
        Context app = ctx.getApplicationContext();
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(alarmPendingIntent(app));
    }

    /** Next time-in-millis for hour:minute (today if still ahead, else tomorrow). */
    public static long nextOccurrence(int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        if (c.getTimeInMillis() <= System.currentTimeMillis()) {
            c.add(Calendar.DAY_OF_YEAR, 1);
        }
        return c.getTimeInMillis();
    }

    public static boolean canScheduleExact(Context ctx) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true;
        AlarmManager am = (AlarmManager) ctx.getApplicationContext().getSystemService(Context.ALARM_SERVICE);
        return am != null && am.canScheduleExactAlarms();
    }

    private static void scheduleAt(Context app, long triggerAtMillis) {
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent operation = alarmPendingIntent(app);
        PendingIntent showIntent = PendingIntent.getActivity(
                app, 0, new Intent(app, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        if (canScheduleExact(app)) {
            // The strongest guarantee: ring like a real alarm clock; exempt from Doze batching.
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent), operation);
        } else {
            // Fallback when exact-alarm permission is missing: still wake the device at ~the right time.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation);
        }
    }

    private static PendingIntent alarmPendingIntent(Context app) {
        Intent intent = new Intent(app, AlarmReceiver.class);
        return PendingIntent.getBroadcast(app, REQUEST_CODE, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
