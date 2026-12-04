package io.github.bberkay.klaxon;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.Resources;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.NumberPicker;
import android.widget.TextView;

import java.util.Locale;

/**
 * The sheet that adds or changes one alarm. It is built the first time it is needed,
 * so launching the app never pays for it, and is reused for every edit after that.
 */
public final class AlarmEditor {

    public interface Callback {
        /** {@code alarm} is null when the sheet was opened for a new alarm. */
        void onSave(Alarm alarm, int hour, int minute, int days);
        void onDelete(Alarm alarm);
    }

    private static final int NEW_ALARM_HOUR = 7;

    private final Dialog dialog;
    private final NumberPicker hour, minute, amPm;
    private final TextView repeat;
    private final CheckBox[] dayChips = new CheckBox[7]; // in the device's week order
    private final View delete;
    private final Locale locale;
    private final String[] twoDigits = new String[60];

    private Format format;
    private Alarm alarm;
    private Boolean hourWheelIs24;

    public AlarmEditor(Activity activity, Callback callback) {
        dialog = new Dialog(activity, R.style.Theme_Klaxon_Sheet);
        dialog.setContentView(R.layout.sheet_alarm);
        dialog.setCanceledOnTouchOutside(true);
        dialog.getWindow().setGravity(Gravity.BOTTOM);
        fitWidth();

        hour = dialog.findViewById(R.id.hour);
        minute = dialog.findViewById(R.id.minute);
        amPm = dialog.findViewById(R.id.amPm);
        repeat = dialog.findViewById(R.id.repeat);
        delete = dialog.findViewById(R.id.delete);

        locale = Format.appLocale(activity);
        for (int i = 0; i < 60; i++) twoDigits[i] = String.format(locale, "%02d", i);
        minute.setMaxValue(59);
        minute.setDisplayedValues(twoDigits);
        amPm.setMaxValue(1);

        ViewGroup days = dialog.findViewById(R.id.days);
        LayoutInflater inflater = dialog.getLayoutInflater();
        for (int i = 0; i < 7; i++) {
            CheckBox chip = (CheckBox) inflater.inflate(R.layout.day_chip, days, false);
            chip.setOnCheckedChangeListener((button, checked) -> showRepeat());
            days.addView(chip);
            dayChips[i] = chip;
        }

        delete.setOnClickListener(v -> {
            dialog.dismiss();
            callback.onDelete(alarm);
        });
        dialog.findViewById(R.id.cancel).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.save).setOnClickListener(v -> {
            dialog.dismiss();
            int hour24 = hourWheelIs24 ? hour.getValue() : hour.getValue() % 12 + 12 * amPm.getValue();
            callback.onSave(alarm, hour24, minute.getValue(), days());
        });
    }

    /** Opens the sheet on {@code alarm}, or on a blank new alarm when it is null. */
    public void show(Alarm alarm, Format format) {
        this.alarm = alarm;
        this.format = format;
        int hour24 = alarm != null ? alarm.hour : NEW_ALARM_HOUR;
        int days = alarm != null ? alarm.days : 0;

        setUpHourWheel(format.is24Hour);
        hour.setValue(format.is24Hour ? hour24 : hour24 % 12 == 0 ? 12 : hour24 % 12);
        amPm.setValue(hour24 / 12);
        minute.setValue(alarm != null ? alarm.minute : 0);

        for (int i = 0; i < 7; i++) {
            int day = format.dayAt(i);
            dayChips[i].setText(format.shortDay(day));
            dayChips[i].setContentDescription(format.longDay(day));
            dayChips[i].setChecked((days & Alarm.bit(day)) != 0);
        }
        showRepeat();
        delete.setVisibility(alarm != null ? View.VISIBLE : View.INVISIBLE);
        dialog.show();
    }

    public void dismiss() {
        dialog.dismiss();
    }

    /** Full width on a phone, a centred column on anything wider. Call again when the screen changes. */
    public void fitWidth() {
        Resources res = dialog.getContext().getResources();
        int width = Math.min(res.getDisplayMetrics().widthPixels, res.getDimensionPixelSize(R.dimen.sheet_max_width));
        dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    /** 00-23, or 1-12 beside an AM/PM wheel, following the device's clock setting. */
    private void setUpHourWheel(boolean is24Hour) {
        if (hourWheelIs24 != null && hourWheelIs24 == is24Hour) return;
        hourWheelIs24 = is24Hour;
        int first = is24Hour ? 0 : 1;
        // Keep the labels in counting order. NumberPicker completes what it is told to show to
        // the first label starting with it, so a "12" placed ahead of "1" would be shown for 1.
        String[] labels = new String[is24Hour ? 24 : 12];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = is24Hour ? twoDigits[i] : String.format(locale, "%d", first + i);
        }
        // The labels must be cleared while the range changes, or the picker rejects the mismatch.
        hour.setDisplayedValues(null);
        hour.setMinValue(first);
        hour.setMaxValue(first + labels.length - 1);
        hour.setDisplayedValues(labels);
        amPm.setDisplayedValues(format.amPm());
        amPm.setVisibility(is24Hour ? View.GONE : View.VISIBLE);
    }

    private int days() {
        int days = 0;
        for (int i = 0; i < 7; i++) {
            if (dayChips[i].isChecked()) days |= Alarm.bit(format.dayAt(i));
        }
        return days;
    }

    private void showRepeat() {
        repeat.setText(format.repeat(days()));
    }
}
