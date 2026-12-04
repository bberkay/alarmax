package io.github.bberkay.klaxon;

import java.util.Calendar;

/** One alarm: a time of day, the weekdays it repeats on, and whether it is switched on. */
public final class Alarm {

    public static final int EVERY_DAY = 0x7F;
    public static final int WEEKDAYS = bit(Calendar.MONDAY) | bit(Calendar.TUESDAY) | bit(Calendar.WEDNESDAY)
            | bit(Calendar.THURSDAY) | bit(Calendar.FRIDAY);
    public static final int WEEKEND = bit(Calendar.SATURDAY) | bit(Calendar.SUNDAY);

    int hour;
    int minute;
    /** One {@link #bit} per weekday it repeats on; 0 means it rings once and switches itself off. */
    int days;
    boolean enabled;

    /** The bit that stands for a Calendar.DAY_OF_WEEK value in {@link #days}. */
    public static int bit(int dayOfWeek) {
        return 1 << (dayOfWeek - 1);
    }

    /** The first moment after {@code after} at which this alarm rings. {@code c} is scratch space. */
    public long nextAfter(long after, Calendar c) {
        c.setTimeInMillis(after);
        while (true) {
            // Set the time again for each day: a clock change can shift it on the day it happens.
            c.set(Calendar.HOUR_OF_DAY, hour);
            c.set(Calendar.MINUTE, minute);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            long time = c.getTimeInMillis();
            if (time > after && (days == 0 || (days & bit(c.get(Calendar.DAY_OF_WEEK))) != 0)) return time;
            c.add(Calendar.DAY_OF_YEAR, 1);
        }
    }

    /** Whether this alarm was meant to ring between {@code from} and {@code until}, both included. */
    public boolean ringsWithin(long from, long until, Calendar c) {
        return nextAfter(from - 1, c) <= until;
    }
}
