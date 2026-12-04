package io.github.bberkay.alarm;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Plays the alarm sound: a system sound the user picked, or the built-in beep.
 *
 * Ringing is a best-effort simultaneous output on the built-in speaker AND any connected
 * headset (wired / USB / Bluetooth), by running one player per output device
 * with setPreferredDevice. Stock Android normally routes to a single output;
 * whether both actually sound at once depends on the phone's audio HAL.
 */
public final class DualOutputPlayer {

    private final List<AudioTrack> tracks = new ArrayList<>();
    private final List<MediaPlayer> players = new ArrayList<>();

    /**
     * Rings until {@link #stop}. sound: the system sound to loop, or null for the built-in beep,
     * which also takes over when the sound cannot be played.
     * usage: AudioAttributes.USAGE_ALARM or USAGE_MEDIA. Returns number of outputs started.
     */
    public int start(Context ctx, AudioManager am, int usage, Uri sound) {
        return play(ctx.getApplicationContext(), usage, sound, collectTargets(am), true);
    }

    /** Plays a sound through once, at the current alarm volume, on whichever output is in use. */
    public void preview(Context ctx, Uri sound) {
        stop();
        play(ctx.getApplicationContext(), AudioAttributes.USAGE_ALARM, sound, new ArrayList<>(), false);
    }

    public void stop() {
        for (AudioTrack t : tracks) {
            try { t.stop(); } catch (Exception ignored) {}
            try { t.release(); } catch (Exception ignored) {}
        }
        tracks.clear();
        releasePlayers();
    }

    private int play(Context app, int usage, Uri sound, List<AudioDeviceInfo> targets, boolean ringing) {
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(usage)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        // Unknown outputs: let Android route normally with one player.
        if (targets.isEmpty()) targets.add(null);

        if (sound != null) {
            int started = 0;
            try { started = startSound(app, sound, attrs, targets, ringing); } catch (Exception ignored) {}
            if (started > 0) return started;
            releasePlayers();
            // A sound that will not play stays silent in a preview. A ringing alarm never does.
            if (!ringing) return 0;
        }
        return startTone(attrs, targets, ringing);
    }

    private int startSound(Context app, Uri sound, AudioAttributes attrs,
                           List<AudioDeviceInfo> targets, boolean ringing) {
        // A MediaPlayer can only be pointed at a device from API 28; before that, use one.
        List<AudioDeviceInfo> outputs = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                ? targets : Collections.<AudioDeviceInfo>singletonList(null);
        for (AudioDeviceInfo d : outputs) {
            MediaPlayer p = buildPlayer(app, sound, attrs, d, ringing);
            if (p != null) players.add(p);
        }
        int started = 0;
        for (MediaPlayer p : players) {
            if (ringing) {
                // A file that breaks mid-ring hands over to the beep.
                p.setOnErrorListener((player, what, extra) -> {
                    stop();
                    startTone(attrs, targets, true);
                    return true;
                });
            }
            try { p.start(); started++; } catch (Exception ignored) {}
        }
        return started;
    }

    private int startTone(AudioAttributes attrs, List<AudioDeviceInfo> targets, boolean ringing) {
        short[] pcm = ToneSynth.generateLoopPattern();
        int frames = pcm.length;
        byte[] data = new byte[frames * 2];
        for (int i = 0; i < frames; i++) {
            data[2 * i] = (byte) (pcm[i] & 0xFF);
            data[2 * i + 1] = (byte) ((pcm[i] >> 8) & 0xFF);
        }

        AudioFormat format = new AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(ToneSynth.SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build();

        // Ringing loops forever; a preview plays the pattern twice.
        int repeats = ringing ? -1 : 1;
        for (AudioDeviceInfo d : targets) {
            AudioTrack t = buildTrack(attrs, format, data, frames, d, repeats);
            if (t != null) tracks.add(t);
        }
        for (AudioTrack t : tracks) {
            try { t.play(); } catch (Exception ignored) {}
        }
        return tracks.size();
    }

    private void releasePlayers() {
        for (MediaPlayer p : players) {
            try { p.release(); } catch (Exception ignored) {}
        }
        players.clear();
    }

    private static MediaPlayer buildPlayer(Context app, Uri sound, AudioAttributes attrs,
                                           AudioDeviceInfo preferred, boolean loop) {
        MediaPlayer player = new MediaPlayer();
        try {
            player.setDataSource(app, sound);
            player.setAudioAttributes(attrs);
            player.setLooping(loop);
            if (preferred != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                player.setPreferredDevice(preferred);
            }
            player.prepare();
            return player;
        } catch (Exception e) {
            player.release();
            return null;
        }
    }

    private static AudioTrack buildTrack(AudioAttributes attrs, AudioFormat format,
                                         byte[] data, int frames, AudioDeviceInfo preferred, int repeats) {
        try {
            int minBuf = AudioTrack.getMinBufferSize(ToneSynth.SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            int bufferSize = Math.max(minBuf, data.length);
            AudioTrack track = new AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(bufferSize)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build();
            track.write(data, 0, data.length);
            track.setLoopPoints(0, frames, repeats);
            if (preferred != null) {
                try { track.setPreferredDevice(preferred); } catch (Exception ignored) {}
            }
            track.setVolume(1.0f);
            return track;
        } catch (Exception e) {
            return null;
        }
    }

    private static List<AudioDeviceInfo> collectTargets(AudioManager am) {
        List<AudioDeviceInfo> speakers = new ArrayList<>();
        List<AudioDeviceInfo> headsets = new ArrayList<>();
        AudioDeviceInfo[] devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
        if (devices == null) return new ArrayList<>();
        for (AudioDeviceInfo d : devices) {
            if (d == null) continue;
            switch (d.getType()) {
                case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER:
                    speakers.add(d);
                    break;
                case AudioDeviceInfo.TYPE_WIRED_HEADSET:
                case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
                case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
                case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:
                case AudioDeviceInfo.TYPE_USB_HEADSET:
                case AudioDeviceInfo.TYPE_USB_DEVICE:
                case AudioDeviceInfo.TYPE_BLE_HEADSET:
                case AudioDeviceInfo.TYPE_BLE_SPEAKER:
                case AudioDeviceInfo.TYPE_HEARING_AID:
                    headsets.add(d);
                    break;
                default:
                    break;
            }
        }
        List<AudioDeviceInfo> out = new ArrayList<>();
        // Speaker first so it always starts; then every connected headset.
        out.addAll(speakers);
        out.addAll(headsets);
        return out;
    }
}
