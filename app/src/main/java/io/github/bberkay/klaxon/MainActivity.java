package io.github.bberkay.klaxon;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.Switch;
import android.widget.TimePicker;

public class MainActivity extends Activity {

    private TimePicker timePicker;
    private Switch switchEnabled;
    private CheckBox checkRepeatDaily;
    private Button btnExact, btnFullscreen, btnNotifications;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        timePicker = findViewById(R.id.timePicker);
        switchEnabled = findViewById(R.id.switchEnabled);
        checkRepeatDaily = findViewById(R.id.checkRepeatDaily);
        btnExact = findViewById(R.id.btnExact);
        btnFullscreen = findViewById(R.id.btnFullscreen);
        btnNotifications = findViewById(R.id.btnNotifications);

        timePicker.setHour(AlarmStore.getHour(this));
        timePicker.setMinute(AlarmStore.getMinute(this));
        switchEnabled.setChecked(AlarmStore.isEnabled(this));
        checkRepeatDaily.setChecked(AlarmStore.isRepeatDaily(this));

        timePicker.setOnTimeChangedListener((view, hourOfDay, minute) -> {
            AlarmStore.setTime(this, hourOfDay, minute);
            rescheduleIfEnabled();
        });
        switchEnabled.setOnCheckedChangeListener((button, isChecked) -> {
            AlarmStore.setEnabled(this, isChecked);
            rescheduleIfEnabled();
        });
        checkRepeatDaily.setOnCheckedChangeListener((button, isChecked) -> {
            AlarmStore.setRepeatDaily(this, isChecked);
            rescheduleIfEnabled();
        });

        btnExact.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:" + getPackageName())));
                } catch (Exception e) {
                    startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM));
                }
            }
        });
        btnFullscreen.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 34) {
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                            Uri.parse("package:" + getPackageName())));
                } catch (Exception e) { /* ignore */ }
            }
        });
        btnNotifications.setOnClickListener(v -> requestNotificationPermission());

        requestNotificationPermission();
    }

    @Override protected void onResume() {
        super.onResume();
        refreshPermissionUi();
    }

    private void rescheduleIfEnabled() {
        if (AlarmStore.isEnabled(this)) AlarmScheduler.schedule(this);
        else AlarmScheduler.cancel(this);
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
    }

    private void refreshPermissionUi() {
        boolean needExact = !AlarmScheduler.canScheduleExact(this);
        btnExact.setVisibility(needExact ? View.VISIBLE : View.GONE);

        boolean needFullscreen = false;
        if (Build.VERSION.SDK_INT >= 34) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            needFullscreen = nm != null && !nm.canUseFullScreenIntent();
        }
        btnFullscreen.setVisibility(needFullscreen ? View.VISIBLE : View.GONE);

        boolean needNotif = Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED;
        btnNotifications.setVisibility(needNotif ? View.VISIBLE : View.GONE);
    }
}
