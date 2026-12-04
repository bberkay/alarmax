package io.github.bberkay.alarm;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewStub;
import android.widget.BaseAdapter;
import android.widget.CompoundButton;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Calendar;

/** The alarm list: what rings next, one card per alarm, and a button to add another. */
public class MainActivity extends Activity implements AlarmEditor.Callback {

    private static final String POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS";

    private ArrayList<Alarm> alarms;
    private Format format;
    private AlarmEditor editor;
    private SoundPicker soundPicker;
    private Toast toast;

    private ListView list;
    private View header;
    private TextView nextTitle, nextDetail, sound;
    private View banner, btnExact, btnFullscreen, btnNotifications; // null until a permission is missing

    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return alarms.size(); }
        @Override public Alarm getItem(int position) { return alarms.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override public View getView(int position, View view, ViewGroup parent) {
            if (view == null) {
                view = getLayoutInflater().inflate(R.layout.item_alarm, parent, false);
                view.setTag(new Row(view));
            }
            ((Row) view.getTag()).bind(alarms.get(position));
            return view;
        }
    };

    /** An alarm that rang while the list was on screen has changed it behind our back. */
    private final Runnable onAlarmsChanged = this::refresh;

    /** Countdowns and "Today"/"Tomorrow" go stale as the clock moves. */
    private final BroadcastReceiver clock = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (!Intent.ACTION_TIME_TICK.equals(intent.getAction())) format = new Format(MainActivity.this);
            refresh();
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        alarms = AlarmStore.get(this);

        list = findViewById(R.id.list);
        header = getLayoutInflater().inflate(R.layout.header_main, list, false);
        nextTitle = header.findViewById(R.id.nextTitle);
        nextDetail = header.findViewById(R.id.nextDetail);
        sound = header.findViewById(R.id.sound);
        sound.setOnClickListener(v -> pickSound());
        showSound();
        list.addHeaderView(header, null, false);
        list.setItemsCanFocus(true);
        list.setAdapter(adapter);
        fitContentWidth(getResources().getConfiguration());

        findViewById(R.id.fab).setOnClickListener(v -> edit(null));

        // A force-stop wipes the system alarm without telling us; opening the app puts it back.
        // It waits for an idle moment so that it never holds up the first frame.
        Looper.myQueue().addIdleHandler(() -> {
            AlarmScheduler.sync(this);
            return false;
        });

        requestNotificationPermission();
    }

    @Override protected void onStart() {
        super.onStart();
        format = new Format(this);
        AlarmStore.setListener(onAlarmsChanged);
        IntentFilter filter = new IntentFilter(Intent.ACTION_TIME_TICK);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(clock, filter);
        refresh();
    }

    @Override protected void onResume() {
        super.onResume();
        refreshPermissionUi();
    }

    @Override protected void onStop() {
        super.onStop();
        unregisterReceiver(clock);
        AlarmStore.clearListener(onAlarmsChanged);
        if (soundPicker != null) soundPicker.stop();
    }

    @Override protected void onDestroy() {
        if (editor != null) editor.dismiss();
        if (soundPicker != null) soundPicker.dismiss();
        super.onDestroy();
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        fitContentWidth(newConfig);
        if (editor != null) editor.fitWidth();
        if (soundPicker != null) soundPicker.fit();
    }

    @Override public void onSave(Alarm alarm, int hour, int minute, int days) {
        if (alarm == null) {
            alarm = AlarmStore.add(this, hour, minute, days);
        } else {
            alarm.hour = hour;
            alarm.minute = minute;
            alarm.days = days;
            alarm.enabled = true;
            AlarmStore.save(this);
        }
        AlarmScheduler.sync(this);
        refresh();
        list.smoothScrollToPosition(list.getHeaderViewsCount() + alarms.indexOf(alarm));
        announce(alarm);
    }

    @Override public void onDelete(Alarm alarm) {
        AlarmStore.remove(this, alarm);
        AlarmScheduler.sync(this);
        refresh();
    }

    private void edit(Alarm alarm) {
        if (editor == null) editor = new AlarmEditor(this, this);
        editor.show(alarm, format);
    }

    private void pickSound() {
        if (soundPicker == null) soundPicker = new SoundPicker(this, this::showSound);
        soundPicker.show();
    }

    private void showSound() {
        String title = AlarmStore.getSoundTitle(this);
        if (title == null) title = getString(R.string.sound_builtin);
        sound.setText(title);
        sound.setContentDescription(getString(R.string.sound_description, title));
    }

    private void refresh() {
        adapter.notifyDataSetChanged();
        refreshNext();
    }

    private void refreshNext() {
        long now = System.currentTimeMillis();
        long next = AlarmScheduler.next(this, now);
        if (next != AlarmScheduler.NEVER) {
            nextTitle.setText(format.ringsIn(next - now));
            nextDetail.setText(format.dayAndTime(next, now));
        } else if (alarms.isEmpty()) {
            nextTitle.setText(R.string.no_alarms);
            nextDetail.setText(R.string.no_alarms_hint);
        } else {
            nextTitle.setText(R.string.all_off);
            nextDetail.setText(R.string.all_off_hint);
        }
    }

    /** Confirms a freshly armed alarm with the time left until it rings. */
    private void announce(Alarm alarm) {
        long now = System.currentTimeMillis();
        if (toast != null) toast.cancel();
        toast = Toast.makeText(this,
                format.ringsIn(alarm.nextAfter(now, Calendar.getInstance()) - now), Toast.LENGTH_SHORT);
        toast.show();
    }

    /** Wide screens get side margins instead of stretched cards. */
    private void fitContentWidth(Configuration config) {
        int screen = Math.round(config.screenWidthDp * getResources().getDisplayMetrics().density);
        int side = Math.max(getResources().getDimensionPixelSize(R.dimen.screen_margin),
                (screen - getResources().getDimensionPixelSize(R.dimen.content_max_width)) / 2);
        list.setPadding(side, list.getPaddingTop(), side, list.getPaddingBottom());
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{POST_NOTIFICATIONS}, 1);
        }
    }

    private void refreshPermissionUi() {
        boolean needExact = !AlarmScheduler.canScheduleExact(this);

        boolean needFullscreen = false;
        if (Build.VERSION.SDK_INT >= 34) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            needFullscreen = nm != null && !nm.canUseFullScreenIntent();
        }

        boolean needNotif = Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED;

        boolean needAny = needExact || needFullscreen || needNotif;
        if (banner == null) {
            // Nothing missing is the normal case, and then the card is never built.
            if (!needAny) return;
            inflateBanner();
        }
        banner.setVisibility(needAny ? View.VISIBLE : View.GONE);
        btnExact.setVisibility(needExact ? View.VISIBLE : View.GONE);
        btnFullscreen.setVisibility(needFullscreen ? View.VISIBLE : View.GONE);
        btnNotifications.setVisibility(needNotif ? View.VISIBLE : View.GONE);
    }

    private void inflateBanner() {
        banner = ((ViewStub) header.findViewById(R.id.bannerStub)).inflate();
        btnExact = banner.findViewById(R.id.btnExact);
        btnFullscreen = banner.findViewById(R.id.btnFullscreen);
        btnNotifications = banner.findViewById(R.id.btnNotifications);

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
    }

    /** One alarm card: its views and the alarm they are showing. */
    private final class Row implements View.OnClickListener, CompoundButton.OnCheckedChangeListener {
        private final View texts;
        private final TextView time, summary;
        private final Switch toggle;
        private Alarm alarm;

        Row(View view) {
            texts = view.findViewById(R.id.texts);
            time = view.findViewById(R.id.time);
            summary = view.findViewById(R.id.summary);
            toggle = view.findViewById(R.id.toggle);
            view.setOnClickListener(this);
        }

        void bind(Alarm alarm) {
            this.alarm = alarm;
            time.setText(format.time(alarm.hour, alarm.minute));
            toggle.setContentDescription(time.getText());
            // A reused row shows its alarm's state at once: no listener call, no thumb animation.
            toggle.setOnCheckedChangeListener(null);
            toggle.setChecked(alarm.enabled);
            toggle.jumpDrawablesToCurrentState();
            toggle.setOnCheckedChangeListener(this);
            showState();
        }

        private void showState() {
            texts.setActivated(alarm.enabled);
            summary.setText(format.summary(alarm, System.currentTimeMillis()));
        }

        @Override public void onClick(View view) {
            edit(alarm);
        }

        @Override public void onCheckedChanged(CompoundButton button, boolean on) {
            alarm.enabled = on;
            AlarmStore.save(MainActivity.this);
            AlarmScheduler.sync(MainActivity.this);
            // Update just this card: rebinding the list would cut the switch animation short.
            showState();
            refreshNext();
            if (on) announce(alarm);
        }
    }
}
