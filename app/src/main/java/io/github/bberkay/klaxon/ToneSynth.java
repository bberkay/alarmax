package io.github.bberkay.klaxon;

/** Generates a loud, loopable 16-bit PCM mono ringtone. No audio files needed. */
public final class ToneSynth {

    private ToneSynth() {}

    public static final int SAMPLE_RATE = 44100;

    /**
     * Pattern: beep(200ms) + silence(200ms) + beep(200ms) + silence(400ms), 880 Hz square-ish.
     * Returns loopable samples; start=0, end=length, infinite loop.
     */
    public static short[] generateLoopPattern() {
        int beep = (int) (SAMPLE_RATE * 0.200);
        int gapShort = (int) (SAMPLE_RATE * 0.200);
        int gapLong = (int) (SAMPLE_RATE * 0.400);
        int total = beep + gapShort + beep + gapLong;
        short[] out = new short[total];

        addBeep(out, 0, beep, 880.0);
        addBeep(out, beep + gapShort, beep, 880.0);
        return out;
    }

    private static void addBeep(short[] out, int offset, int length, double freqHz) {
        int fade = Math.max(1, (int) (SAMPLE_RATE * 0.002)); // 2ms anti-click fade
        for (int i = 0; i < length; i++) {
            double t = (double) i / SAMPLE_RATE;
            double sine = Math.sin(2.0 * Math.PI * freqHz * t);
            // Square-ish waveform is perceived louder than pure sine at same peak.
            double wave = sine >= 0 ? 0.95 : -0.95;
            double env = 1.0;
            if (i < fade) env = (double) i / fade;
            else if (i > length - fade) env = (double) (length - i) / fade;
            int sample = (int) (wave * env * Short.MAX_VALUE);
            if (sample > Short.MAX_VALUE) sample = Short.MAX_VALUE;
            if (sample < Short.MIN_VALUE) sample = Short.MIN_VALUE;
            out[offset + i] = (short) sample;
        }
    }
}
