package io.github.bberkay.klaxon;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;

/** Full-screen ringing screen shown over the lock screen; Dismiss stops the service. */
public class AlarmRingActivity extends Activity {

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        if (km != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) km.requestDismissKeyguard(this, null);

        setContentView(R.layout.activity_ring);
        TextView date = findViewById(R.id.date);
        date.setText(new SimpleDateFormat("EEEE, d MMMM", Format.appLocale(this)).format(new Date()));
        Button dismiss = findViewById(R.id.btnDismiss);
        dismiss.setOnClickListener(v -> dismissAlarm());
    }

    private void dismissAlarm() {
        stopService(new Intent(this, AlarmService.class));
        // Explicit dismiss intent as belt-and-braces.
        Intent i = new Intent(this, AlarmService.class).setAction(AlarmService.ACTION_DISMISS);
        try { startService(i); } catch (Exception ignored) {}
        finish();
    }
}
