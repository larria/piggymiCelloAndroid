package com.piggymi.cello;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Process;

import java.util.Arrays;

/** Four independent strings, rendered together so double stops share one audio clock. */
final class CelloAudio {
    static final AudioAttributes ATTRIBUTES = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    private static final int TABLE_SIZE = 2048;
    private static final float[] BOW_BODY = wave(.70, .31, .36, .18, .20, .07, .09, .035);
    private static final float[] BOW_EDGE = wave(0, 0, .22, -.12, .18, -.12, .09, -.07, .04, -.03);
    private static final float[] PLUCK_BODY = wave(.83, .36, .19);
    private static final float[] PLUCK_ATTACK = wave(0, 0, .18, .30, .18, .10, 0, -.07, -.06);
    private final float[] steps = new float[128];
    private final int rate, blockLength;
    private final Runnable failed;
    private final int[] pluckedNotes = new int[4], bowedNotes = new int[4], strikes = new int[4];
    private final float[] bow = new float[4];
    private int resetCount;
    private Thread worker;

    CelloAudio(int a4, Runnable failed) {
        this.failed = failed;
        int nativeRate = AudioTrack.getNativeOutputSampleRate(android.media.AudioManager.STREAM_MUSIC);
        rate = nativeRate > 0 ? nativeRate : 48000;
        blockLength = Math.max(64, rate / 200);
        for (int note = 0; note < steps.length; note++)
            steps[note] = (float) (a4 * Math.pow(2, (note - 69) / 12.0) * TABLE_SIZE / rate);
    }

    synchronized void start() {
        if (worker != null) return;
        worker = new Thread(this::render, "Cello simulator audio");
        worker.start();
    }

    synchronized void pluck(int string, int midi) {
        pluckedNotes[string] = midi;
        strikes[string]++;
    }

    synchronized void bow(int string, int midi, float pressure) {
        if (pressure > 0) bowedNotes[string] = midi;
        bow[string] = pressure;
    }

    synchronized void stop() {
        worker = null;
        silence();
    }

    synchronized void silence() {
        resetCount++;
        Arrays.fill(strikes, 0);
        Arrays.fill(bow, 0);
    }

    private synchronized boolean readControls(Thread thread, Voice[] voices) {
        if (worker != thread) return false;
        for (int string = 0; string < voices.length; string++) {
            Voice voice = voices[string];
            voice.update(steps[pluckedNotes[string]], steps[bowedNotes[string]], strikes[string], bow[string],
                    resetCount);
        }
        return true;
    }

    private void render() {
        Thread thread = Thread.currentThread();
        AudioTrack track = null;
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
            int minBytes = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            if (minBytes <= 0) throw new IllegalStateException("No PCM output");
            AudioTrack.Builder builder = new AudioTrack.Builder().setAudioAttributes(ATTRIBUTES)
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(Math.max(minBytes, blockLength * 4));
            if (android.os.Build.VERSION.SDK_INT >= 26)
                builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY);
            track = builder.build();
            if (track.getState() != AudioTrack.STATE_INITIALIZED) throw new IllegalStateException("No audio track");
            Voice[] voices = {new Voice(rate), new Voice(rate), new Voice(rate), new Voice(rate)};
            short[] block = new short[blockLength];
            track.play();
            while (readControls(thread, voices)) {
                for (int sample = 0; sample < block.length; sample++) {
                    float mix = 0;
                    for (Voice voice : voices) mix += voice.sample();
                    block[sample] = (short) (24500 * mix / (1 + Math.abs(mix)));
                }
                int written = track.write(block, 0, block.length, AudioTrack.WRITE_BLOCKING);
                if (written != block.length) throw new IllegalStateException("PCM write failed");
            }
        } catch (RuntimeException error) {
            synchronized (this) {
                if (worker == thread) {
                    worker = null;
                    Arrays.fill(strikes, 0);
                    Arrays.fill(bow, 0);
                    failed.run();
                }
            }
        } finally {
            if (track != null) {
                if (track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) track.pause();
                track.flush();
                track.release();
            }
        }
    }

    private static float[] wave(double... harmonics) {
        float[] table = new float[TABLE_SIZE];
        for (int i = 0; i < table.length; i++) {
            double angle = i * 2 * Math.PI / table.length;
            for (int h = 0; h < harmonics.length; h++)
                table[i] += (float) (harmonics[h] * Math.sin(angle * (h + 1)));
        }
        return table;
    }

    private static float read(float[] wave, float phase) {
        int i = (int) phase;
        return wave[i] + (phase - i) * (wave[(i + 1) & (TABLE_SIZE - 1)] - wave[i]);
    }

    private static float advance(float phase, float step) {
        phase += step;
        return phase >= TABLE_SIZE ? phase - TABLE_SIZE : phase;
    }

    private static final class Voice {
        private final float attack, release, tailDecay, edgeDecay;
        private float bowPhase, bowStep, targetStep, bowLevel, targetLevel;
        private float pluckPhase, pluckStep, tail, edge, previous, retriggerTail;
        private int strike, resetSeen, noise = 0x3293a5b1;

        Voice(int rate) {
            attack = 1 - decay(rate, .018);
            release = 1 - decay(rate, .028);
            tailDecay = decay(rate, .32);
            edgeDecay = decay(rate, .075);
        }

        private static float decay(int rate, double seconds) {
            return (float) Math.exp(-1 / (rate * seconds));
        }

        void update(float pluck, float bow, int trigger, float pressure, int reset) {
            if (resetSeen != reset) {
                resetSeen = reset;
                strike = 0;
                tail = edge = retriggerTail = previous = 0;
            }
            if (trigger != strike) {
                strike = trigger;
                retriggerTail = previous;
                pluckStep = pluck;
                pluckPhase = 0;
                tail = .55f;
                edge = .7f;
            }
            if (bowLevel < .0002f) bowStep = bow;
            targetStep = bow;
            targetLevel = pressure;
        }

        float sample() {
            float value = 0;
            if (tail > .0002f) {
                value = read(PLUCK_BODY, pluckPhase) * tail + read(PLUCK_ATTACK, pluckPhase) * edge;
                pluckPhase = advance(pluckPhase, pluckStep);
                tail *= tailDecay;
                edge *= edgeDecay;
            }
            value += retriggerTail;
            retriggerTail *= .985f;
            previous = value;
            bowLevel += (targetLevel - bowLevel) * (targetLevel > bowLevel ? attack : release);
            if (bowLevel > .0002f) {
                bowStep += (targetStep - bowStep) * attack * 5;
                bowPhase = advance(bowPhase, bowStep);
                noise ^= noise << 13;
                noise ^= noise >>> 17;
                noise ^= noise << 5;
                value += bowLevel * (read(BOW_BODY, bowPhase) * .63f
                        + read(BOW_EDGE, bowPhase) * bowLevel * .55f
                        + noise / (float) Integer.MAX_VALUE * .016f);
            }
            return value;
        }
    }
}
