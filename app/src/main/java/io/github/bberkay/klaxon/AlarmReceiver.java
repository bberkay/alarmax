package io.github.bberkay.klaxon;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;

/** Fired by AlarmManager at alarm time. Start the ringing service, then arm the next alarm. */
public class AlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();

        // Sound first; the bookkeeping below can wait a few milliseconds.
        Intent service = new Intent(app, AlarmService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) app.startForegroundService(service);
        else app.startService(service);

        // This ring stands for every alarm due since the time it was set for, including any
        // that came due while a late delivery was pending. The one-time ones are now spent.
        long now = System.currentTimeMillis();
        long triggerAt = intent.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, now);
        Calendar c = Calendar.getInstance();
        boolean spent = false;
        for (Alarm a : AlarmStore.get(app)) {
            if (a.enabled && a.days == 0 && a.ringsWithin(triggerAt, now, c)) {
                a.enabled = false;
                spent = true;
            }
        }
        if (spent) AlarmStore.save(app);

        AlarmScheduler.sync(app);
        AlarmStore.notifyChanged();
    }
}
