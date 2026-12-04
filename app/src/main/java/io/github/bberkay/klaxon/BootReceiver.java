package io.github.bberkay.klaxon;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Android clears alarms on reboot / time changes; re-arm from saved state. */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        AlarmScheduler.schedule(context.getApplicationContext());
    }
}
