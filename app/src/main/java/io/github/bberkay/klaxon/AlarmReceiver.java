package io.github.bberkay.klaxon;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Fired by AlarmManager at alarm time. Reschedule, then start the ringing service. */
public class AlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();

        if (AlarmStore.isEnabled(app)) {
            if (AlarmStore.isRepeatDaily(app)) {
                AlarmScheduler.schedule(app); // arm tomorrow
            } else {
                AlarmStore.setEnabled(app, false); // one-shot
            }
        }

        Intent service = new Intent(app, AlarmService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) app.startForegroundService(service);
        else app.startService(service);
    }
}
