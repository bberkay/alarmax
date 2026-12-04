package io.github.bberkay.alarm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;

/** Foreground service: wakelock + forced max volume + dual output + vibration + ringing UI. */
public class AlarmService extends Service {

    public static final String ACTION_DISMISS = "io.github.bberkay.alarm.DISMISS";
    private static final String CHANNEL_ID = "alarm_ringing";
    private static final int NOTIF_ID = 1001;

    private AudioManager audioManager;
    private DualOutputPlayer player;
    private Vibrator vibrator;
    private PowerManager.WakeLock wakeLock;
    private AudioFocusRequest focusRequest;
    private int savedAlarmVolume = -1;
    private int savedMusicVolume = -1;
    private boolean ringing;

    @Override public void onCreate() {
        super.onCreate();
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        createChannel();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_DISMISS.equals(intent.getAction())) {
            stopEverything();
            return START_NOT_STICKY;
        }
        startForegroundInternal();
        beginRinging();
        return START_NOT_STICKY;
    }

    private void startForegroundInternal() {
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIF_ID, notification);
        }
    }

    private Notification buildNotification() {
        Intent ring = new Intent(this, AlarmRingActivity.class);
        PendingIntent fullScreen = PendingIntent.getActivity(this, 0, ring,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent dismiss = new Intent(this, AlarmService.class).setAction(ACTION_DISMISS);
        PendingIntent dismissPending = PendingIntent.getService(this, 1, dismiss,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        b.setContentTitle(getString(R.string.app_name))
         .setContentText(getString(R.string.alarm_ringing))
         .setSmallIcon(R.drawable.ic_rooster_mono)
         .setCategory(Notification.CATEGORY_ALARM)
         .setPriority(Notification.PRIORITY_MAX)
         .setOngoing(true)
         .setFullScreenIntent(fullScreen, true)
         .addAction(0, getString(R.string.dismiss), dismissPending);
        return b.build();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, getString(R.string.alarm_ringing), NotificationManager.IMPORTANCE_HIGH);
        channel.setSound(null, null);      // we play our own audio
        channel.enableVibration(false);    // we vibrate ourselves
        channel.setBypassDnd(true);        // alarm category can ring in Do Not Disturb if user allows
        nm.createNotificationChannel(channel);
    }

    private void beginRinging() {
        if (ringing) return;
        ringing = true;

        // 1. Wake the CPU so audio + vibration can't be cut short.
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Alarm:ring");
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire();
        }

        // 2. "Override system sound levels": raise ALARM stream to max (save + restore).
        //    Fallback: if alarm stream can't be raised, raise MEDIA stream and use it instead.
        int usage = AudioAttributes.USAGE_ALARM;
        if (audioManager != null) {
            try {
                int maxAlarm = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM);
                savedAlarmVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM);
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxAlarm, 0);
                if (audioManager.getStreamVolume(AudioManager.STREAM_ALARM) < maxAlarm) {
                    // Alarm stream can't be raised (e.g. DND / policy) -> use media stream.
                    int maxMusic = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                    savedMusicVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
                    try { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxMusic, 0); }
                    catch (SecurityException ignored) {}
                    usage = AudioAttributes.USAGE_MEDIA;
                }
            } catch (SecurityException e) {
                // Notification-policy access missing; alarm stream is usually still audible.
            } catch (Exception ignored) {}

            // 3. Grab audio focus so other apps don't duck/stop us.
            try {
                AudioAttributes attrs = new AudioAttributes.Builder()
                        .setUsage(usage)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build();
                focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                        .setAudioAttributes(attrs)
                        .setWillPauseWhenDucked(false)
                        .setAcceptsDelayedFocusGain(false)
                        .build();
                audioManager.requestAudioFocus(focusRequest);
            } catch (Exception ignored) {}
        }

        // 4. Dual output: speaker + connected earbuds/headset at once (best effort).
        player = new DualOutputPlayer();
        try { player.start(this, audioManager, usage, AlarmStore.getSound(this)); } catch (Exception ignored) {}

        // 5. Strong repeating vibration independent of sound.
        try {
            if (vibrator != null && vibrator.hasVibrator()) {
                long[] pattern = {0, 800, 400};
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, 1));
                } else {
                    vibrator.vibrate(pattern, 1);
                }
            }
        } catch (Exception ignored) {}
    }

    private void stopEverything() {
        if (player != null) { player.stop(); player = null; }
        try { if (vibrator != null) vibrator.cancel(); } catch (Exception ignored) {}
        try {
            if (audioManager != null && focusRequest != null) audioManager.abandonAudioFocusRequest(focusRequest);
        } catch (Exception ignored) {}
        // Restore the user's original volumes.
        try {
            if (audioManager != null && savedAlarmVolume >= 0) {
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, savedAlarmVolume, 0);
            }
            if (audioManager != null && savedMusicVolume >= 0)
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, savedMusicVolume, 0);
        } catch (Exception ignored) {}
        savedAlarmVolume = -1;
        savedMusicVolume = -1;
        if (wakeLock != null && wakeLock.isHeld()) {
            try { wakeLock.release(); } catch (Exception ignored) {}
        }
        wakeLock = null;
        ringing = false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE);
        else stopForeground(true);
        stopSelf();
    }

    @Override public void onDestroy() {
        stopEverything();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

}
