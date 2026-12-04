package io.github.bberkay.klaxon;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;

import java.util.ArrayList;
import java.util.List;

/**
 * Best-effort simultaneous output on the built-in speaker AND any connected
 * headset (wired / USB / Bluetooth), by running one AudioTrack per output device
 * with setPreferredDevice. Stock Android normally routes to a single output;
 * whether both actually sound at once depends on the phone's audio HAL.
 */
public final class DualOutputPlayer {

    private final List<AudioTrack> tracks = new ArrayList<>();

    /** usage: AudioAttributes.USAGE_ALARM or USAGE_MEDIA. Returns number of outputs started. */
    public int start(Context ctx, AudioManager am, int usage) {
        short[] pcm = ToneSynth.generateLoopPattern();
        int frames = pcm.length;
        byte[] data = new byte[frames * 2];
        for (int i = 0; i < frames; i++) {
            data[2 * i] = (byte) (pcm[i] & 0xFF);
            data[2 * i + 1] = (byte) ((pcm[i] >> 8) & 0xFF);
        }

        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(usage)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        AudioFormat format = new AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(ToneSynth.SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build();

        List<AudioDeviceInfo> targets = collectTargets(am);
        if (targets.isEmpty()) {
            // Unknown outputs: let Android route normally with one track.
            AudioTrack t = buildTrack(attrs, format, data, frames, null);
            if (t != null) tracks.add(t);
        } else {
            for (AudioDeviceInfo d : targets) {
                AudioTrack t = buildTrack(attrs, format, data, frames, d);
                if (t != null) tracks.add(t);
            }
        }

        for (AudioTrack t : tracks) {
            try { t.play(); } catch (Exception ignored) {}
        }
        return tracks.size();
    }

    public void stop() {
        for (AudioTrack t : tracks) {
            try { t.stop(); } catch (Exception ignored) {}
            try { t.release(); } catch (Exception ignored) {}
        }
        tracks.clear();
    }

    private static AudioTrack buildTrack(AudioAttributes attrs, AudioFormat format,
                                         byte[] data, int frames, AudioDeviceInfo preferred) {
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
            track.setLoopPoints(0, frames, -1); // loop forever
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
