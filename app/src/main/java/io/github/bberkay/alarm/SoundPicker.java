package io.github.bberkay.alarm;

import android.app.Activity;
import android.app.Dialog;
import android.content.ContentUris;
import android.content.Context;
import android.content.res.Resources;
import android.database.Cursor;
import android.media.RingtoneManager;
import android.net.Uri;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ListView;

import java.util.ArrayList;

/**
 * The sheet that offers the built-in beep and the system's alarm sounds, and plays each one
 * as it is tapped. Like the alarm editor it is built the first time it is needed.
 */
public final class SoundPicker {

    private final Activity activity;
    private final Dialog dialog;
    private final ListView list;
    private final ArrayList<String> titles = new ArrayList<>();
    private final ArrayList<Uri> sounds = new ArrayList<>(); // null is the built-in beep
    private final ArrayAdapter<String> adapter;
    private final DualOutputPlayer player = new DualOutputPlayer();
    private boolean loading, loaded;

    /** {@code onChanged} runs after a different sound has been saved. */
    public SoundPicker(Activity activity, Runnable onChanged) {
        this.activity = activity;
        dialog = new Dialog(activity, R.style.Theme_App_Sheet);
        dialog.setContentView(R.layout.sheet_sound);
        dialog.setCanceledOnTouchOutside(true);
        dialog.getWindow().setGravity(Gravity.BOTTOM);
        dialog.setOnDismissListener(d -> player.stop());

        titles.add(activity.getString(R.string.sound_builtin));
        sounds.add(null);
        adapter = new ArrayAdapter<>(dialog.getContext(), R.layout.item_sound, titles);
        list = dialog.findViewById(R.id.sounds);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> player.preview(activity, sounds.get(position)));
        fit();

        dialog.findViewById(R.id.cancel).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.save).setOnClickListener(v -> {
            int picked = list.getCheckedItemPosition();
            if (picked != ListView.INVALID_POSITION) {
                AlarmStore.setSound(activity, sounds.get(picked), titles.get(picked));
                onChanged.run();
            }
            dialog.dismiss();
        });
    }

    public void show() {
        if (!loading) load();
        checkCurrent();
        dialog.show();
    }

    /** Silences a preview, for when the screen goes away with the sheet still open. */
    public void stop() {
        player.stop();
    }

    public void dismiss() {
        dialog.dismiss();
    }

    /** Sizes the sheet: full width on a phone, a column on anything wider, the list at most half the screen. */
    public void fit() {
        Resources res = dialog.getContext().getResources();
        DisplayMetrics screen = res.getDisplayMetrics();
        dialog.getWindow().setLayout(
                Math.min(screen.widthPixels, res.getDimensionPixelSize(R.dimen.sheet_max_width)),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        // Until the sounds arrive, hold the space they will most likely fill, so the sheet doesn't jump.
        int half = screen.heightPixels / 2;
        int rows = titles.size() * res.getDimensionPixelSize(R.dimen.sound_row_height);
        list.getLayoutParams().height = loaded ? Math.min(rows, half) : half;
        list.requestLayout();
    }

    /** Asks the system for its alarm sounds on another thread: the sheet opens at once and fills in. */
    private void load() {
        loading = true;
        Context app = activity.getApplicationContext();
        new Thread(() -> {
            ArrayList<String> foundTitles = new ArrayList<>();
            ArrayList<Uri> foundSounds = new ArrayList<>();
            RingtoneManager manager = new RingtoneManager(app);
            manager.setType(RingtoneManager.TYPE_ALARM);
            try (Cursor c = manager.getCursor()) {
                while (c.moveToNext()) {
                    foundTitles.add(c.getString(RingtoneManager.TITLE_COLUMN_INDEX));
                    foundSounds.add(ContentUris.withAppendedId(
                            Uri.parse(c.getString(RingtoneManager.URI_COLUMN_INDEX)),
                            c.getLong(RingtoneManager.ID_COLUMN_INDEX)));
                }
            } catch (Exception e) {
                // A device that will not list its sounds still has the beep.
            }
            activity.runOnUiThread(() -> {
                titles.addAll(foundTitles);
                sounds.addAll(foundSounds);
                loaded = true;
                adapter.notifyDataSetChanged();
                fit();
                checkCurrent();
            });
        }).start();
    }

    /** Ticks the sound in use. One that has since left the system shows as the beep, which is what would ring. */
    private void checkCurrent() {
        int position = Math.max(0, sounds.indexOf(AlarmStore.getSound(activity)));
        list.setItemChecked(position, true);
        list.setSelection(position);
    }
}
