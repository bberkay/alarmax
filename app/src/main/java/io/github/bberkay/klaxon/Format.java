package io.github.bberkay.klaxon;

import android.content.Context;
import android.text.format.DateFormat;

import java.text.DateFormatSymbols;
import java.util.Calendar;
import java.util.Locale;

/**
 * Words for times, days and countdowns. Names and digits use the language the app's strings
 * are written in, so a screen never mixes two languages; the 12/24-hour clock and the first
 * day of the week follow the device. It snapshots those settings (and the time zone), so make
 * a new one when they may have changed.
 */
public final class Format {

    private static final long MINUTE = 60_000;

    public final boolean is24Hour;

    private final Context ctx;
    private final Locale locale;
    private final int firstDay;
    private final Calendar calendar = Calendar.getInstance();
    // Looked up on first use: a 24-hour list of daily alarms never needs any of them.
    private String[] shortDays, longDays, amPm;

    public Format(Context ctx) {
        this.ctx = ctx;
        locale = appLocale(ctx);
        is24Hour = DateFormat.is24HourFormat(ctx);
        firstDay = calendar.getFirstDayOfWeek();
    }

    /** The language of the string resources in use, which is not always the device's. */
    public static Locale appLocale(Context ctx) {
        return Locale.forLanguageTag(ctx.getString(R.string.language));
    }

    /** "07:00" or "7:00 AM". */
    public String time(int hour, int minute) {
        if (is24Hour) return String.format(locale, "%02d:%02d", hour, minute);
        return String.format(locale, "%d:%02d %s", hour % 12 == 0 ? 12 : hour % 12, minute, amPm()[hour / 12]);
    }

    /** "Today, 07:00", "Tomorrow, 07:00" or "Monday, 07:00". */
    public String dayAndTime(long when, long now) {
        calendar.setTimeInMillis(when);
        String time = time(calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE));
        return text(R.string.day_and_time, day(when, now), time);
    }

    private String day(long when, long now) {
        calendar.setTimeInMillis(now);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        calendar.add(Calendar.DAY_OF_YEAR, 1);
        if (when < calendar.getTimeInMillis()) return ctx.getString(R.string.today);
        calendar.add(Calendar.DAY_OF_YEAR, 1);
        if (when < calendar.getTimeInMillis()) return ctx.getString(R.string.tomorrow);
        calendar.setTimeInMillis(when);
        return longDay(calendar.get(Calendar.DAY_OF_WEEK));
    }

    /** "Rings in 7 h 32 min", rounded up to the minute like the clock the user is watching. */
    public String ringsIn(long millis) {
        if (millis < MINUTE) return ctx.getString(R.string.rings_soon);
        long minutes = (millis + MINUTE - 1) / MINUTE;
        long hours = minutes / 60;
        long days = hours / 24;
        StringBuilder span = new StringBuilder();
        if (days > 0) span.append(text(R.string.span_days, days));
        if (hours % 24 > 0) span.append(' ').append(text(R.string.span_hours, hours % 24));
        // Minutes are noise when the alarm is days away.
        if (days == 0 && minutes % 60 > 0) span.append(' ').append(text(R.string.span_minutes, minutes % 60));
        return text(R.string.rings_in, span.toString().trim());
    }

    /** "Once", "Every day", "Weekdays", "Weekends", or the chosen days in the device's week order. */
    public String repeat(int days) {
        if (days == 0) return ctx.getString(R.string.once);
        if (days == Alarm.EVERY_DAY) return ctx.getString(R.string.every_day);
        if (days == Alarm.WEEKDAYS) return ctx.getString(R.string.weekdays);
        if (days == Alarm.WEEKEND) return ctx.getString(R.string.weekends);
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            int day = dayAt(i);
            if ((days & Alarm.bit(day)) == 0) continue;
            if (names.length() > 0) names.append(", ");
            names.append(shortDay(day));
        }
        return names.toString();
    }

    /** The line under an alarm's time: the day a one-time alarm will ring, else how it repeats. */
    public String summary(Alarm alarm, long now) {
        if (alarm.days != 0 || !alarm.enabled) return repeat(alarm.days);
        return day(alarm.nextAfter(now, calendar), now);
    }

    /** The Calendar.DAY_OF_WEEK shown at position {@code i} (0-6) of the device's week. */
    public int dayAt(int i) {
        return (firstDay - 1 + i) % 7 + 1;
    }

    /** "Mon" for Calendar.MONDAY. */
    public String shortDay(int dayOfWeek) {
        if (shortDays == null) loadNames();
        return shortDays[dayOfWeek];
    }

    /** "Monday" for Calendar.MONDAY. */
    public String longDay(int dayOfWeek) {
        if (longDays == null) loadNames();
        return longDays[dayOfWeek];
    }

    /** The AM and PM markers, in that order. */
    public String[] amPm() {
        if (amPm == null) loadNames();
        return amPm;
    }

    private void loadNames() {
        DateFormatSymbols symbols = DateFormatSymbols.getInstance(locale);
        shortDays = symbols.getShortWeekdays();
        longDays = symbols.getWeekdays();
        amPm = symbols.getAmPmStrings();
    }

    private String text(int id, Object... args) {
        return String.format(locale, ctx.getString(id), args);
    }
}
