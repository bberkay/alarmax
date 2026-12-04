package io.github.bberkay.klaxon;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;

/**
 * Keeps one system alarm pointed at whichever alarm rings next, with the strongest
 * exact-alarm API Android offers. However many alarms there are, the system holds one.
 */
public final class AlarmScheduler {

    /** The time the system alarm was set for, so the receiver knows which alarms it stands for. */
    public static final String EXTRA_TRIGGER_AT = "trigger_at";
    /** What {@link #next} returns when no alarm is switched on. */
    public static final long NEVER = Long.MAX_VALUE;

    private static final int REQUEST_CODE = 4242;

    private AlarmScheduler() {}

    /** When the soonest switched-on alarm rings after {@code now}, or {@link #NEVER}. */
    public static long next(Context ctx, long now) {
        Calendar c = Calendar.getInstance();
        long next = NEVER;
        for (Alarm a : AlarmStore.get(ctx)) {
            if (a.enabled) next = Math.min(next, a.nextAfter(now, c));
        }
        return next;
    }

    /** (Re)arms the system alarm from the saved alarms, or cancels it when none is switched on. */
    public static void sync(Context ctx) {
        Context app = ctx.getApplicationContext();
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        long triggerAtMillis = next(app, System.currentTimeMillis());
        Intent intent = new Intent(app, AlarmReceiver.class).putExtra(EXTRA_TRIGGER_AT, triggerAtMillis);
        PendingIntent operation = PendingIntent.getBroadcast(app, REQUEST_CODE, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (triggerAtMillis == NEVER) {
            am.cancel(operation);
            return;
        }

        if (canScheduleExact(app)) {
            // The strongest guarantee: ring like a real alarm clock; exempt from Doze batching.
            PendingIntent showIntent = PendingIntent.getActivity(
                    app, 0, new Intent(app, MainActivity.class),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent), operation);
        } else {
            // Fallback when exact-alarm permission is missing: still wake the device at ~the right time.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation);
        }
    }

    public static boolean canScheduleExact(Context ctx) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true;
        AlarmManager am = (AlarmManager) ctx.getApplicationContext().getSystemService(Context.ALARM_SERVICE);
        return am != null && am.canScheduleExactAlarms();
    }
}
