package io.github.bberkay.klaxon;

import android.content.Context;
import android.content.SharedPreferences;

/** Minimal persistent state for the single alarm. */
public final class AlarmStore {
    private static final String PREFS = "simple_alarm";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_HOUR = "hour";
    private static final String KEY_MINUTE = "minute";
    private static final String KEY_REPEAT = "repeat_daily";

    private AlarmStore() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isEnabled(Context ctx) { return prefs(ctx).getBoolean(KEY_ENABLED, false); }
    public static void setEnabled(Context ctx, boolean enabled) { prefs(ctx).edit().putBoolean(KEY_ENABLED, enabled).apply(); }

    public static int getHour(Context ctx) { return prefs(ctx).getInt(KEY_HOUR, 7); }
    public static int getMinute(Context ctx) { return prefs(ctx).getInt(KEY_MINUTE, 0); }
    public static void setTime(Context ctx, int hour, int minute) {
        prefs(ctx).edit().putInt(KEY_HOUR, hour).putInt(KEY_MINUTE, minute).apply();
    }

    public static boolean isRepeatDaily(Context ctx) { return prefs(ctx).getBoolean(KEY_REPEAT, false); }
    public static void setRepeatDaily(Context ctx, boolean repeat) { prefs(ctx).edit().putBoolean(KEY_REPEAT, repeat).apply(); }
}
