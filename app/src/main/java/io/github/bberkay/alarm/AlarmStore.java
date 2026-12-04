package io.github.bberkay.alarm;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import java.util.ArrayList;

/**
 * The saved alarms, read from disk once per process and kept ordered by time of day.
 * The activity and the receivers share this one list, all on the main thread.
 */
public final class AlarmStore {
    private static final String PREFS = "alarms";
    private static final String KEY_ALARMS = "alarms";
    private static final String KEY_SOUND = "sound";
    private static final String KEY_SOUND_TITLE = "sound_title";

    private static ArrayList<Alarm> alarms;
    private static Runnable listener;

    private AlarmStore() {}

    public static ArrayList<Alarm> get(Context ctx) {
        if (alarms == null) alarms = parse(prefs(ctx).getString(KEY_ALARMS, ""));
        return alarms;
    }

    /** Adds a new alarm, switched on, and saves. */
    public static Alarm add(Context ctx, int hour, int minute, int days) {
        Alarm alarm = new Alarm();
        alarm.hour = hour;
        alarm.minute = minute;
        alarm.days = days;
        alarm.enabled = true;
        get(ctx).add(alarm);
        save(ctx);
        return alarm;
    }

    public static void remove(Context ctx, Alarm alarm) {
        get(ctx).remove(alarm);
        save(ctx);
    }

    /** Call after changing an alarm: puts the list back in order and writes it to disk. */
    public static void save(Context ctx) {
        ArrayList<Alarm> list = get(ctx);
        list.sort((a, b) -> (a.hour * 60 + a.minute) - (b.hour * 60 + b.minute));
        StringBuilder out = new StringBuilder(list.size() * 12);
        for (Alarm a : list) {
            out.append(a.hour).append(' ').append(a.minute).append(' ')
               .append(a.days).append(' ').append(a.enabled ? 1 : 0).append(';');
        }
        prefs(ctx).edit().putString(KEY_ALARMS, out.toString()).apply();
    }

    /** The system sound alarms ring with, or null for the built-in beep. */
    public static Uri getSound(Context ctx) {
        String sound = prefs(ctx).getString(KEY_SOUND, null);
        return sound == null ? null : Uri.parse(sound);
    }

    /** That sound's name, saved beside it so that showing it never costs a media lookup. */
    public static String getSoundTitle(Context ctx) {
        return prefs(ctx).getString(KEY_SOUND_TITLE, null);
    }

    /** {@code sound} null goes back to the built-in beep. */
    public static void setSound(Context ctx, Uri sound, String title) {
        prefs(ctx).edit()
                .putString(KEY_SOUND, sound == null ? null : sound.toString())
                .putString(KEY_SOUND_TITLE, sound == null ? null : title)
                .apply();
    }

    /** The visible screen registers here to hear about changes made behind its back. */
    public static void setListener(Runnable onChanged) { listener = onChanged; }

    public static void clearListener(Runnable onChanged) {
        if (listener == onChanged) listener = null;
    }

    public static void notifyChanged() {
        if (listener != null) listener.run();
    }

    /** Reads "hour minute days enabled;" entries. A damaged entry is dropped, never thrown at ring time. */
    private static ArrayList<Alarm> parse(String saved) {
        ArrayList<Alarm> list = new ArrayList<>();
        for (String entry : saved.split(";")) {
            String[] fields = entry.split(" ");
            if (fields.length != 4) continue;
            try {
                Alarm a = new Alarm();
                a.hour = Integer.parseInt(fields[0]);
                a.minute = Integer.parseInt(fields[1]);
                a.days = Integer.parseInt(fields[2]) & Alarm.EVERY_DAY;
                a.enabled = fields[3].equals("1");
                if (a.hour >= 0 && a.hour < 24 && a.minute >= 0 && a.minute < 60) list.add(a);
            } catch (NumberFormatException ignored) {}
        }
        return list;
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
