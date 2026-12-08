package com.piggymi.cello;

import android.annotation.SuppressLint;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;

final class StudioAudio {
    interface Listener {
        void pitch(float hz);
        void microphoneError();
        void beat(int index);
        void playbackEnded();
    }

    private static final int OUTPUT_RATE = 24000;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Listener listener;
    private volatile Thread micThread, audioThread;
    private volatile int tempo = 72, beats = 4, division = 1, volume = 72;
    private volatile boolean firstAccent = true;
    private volatile String playing = "";

    StudioAudio(Listener listener) { this.listener = listener; }

    void pulse(int bpm, int count, int subdiv, boolean accent, int loudness) {
        tempo = bpm;
        beats = count;
        division = subdiv;
        firstAccent = accent;
        volume = loudness;
    }

    boolean isPlaying(String kind) { return kind.equals(playing); }
    boolean listening() { return micThread != null; }

    void stopListening() {
        Thread old = micThread;
        micThread = null;
        if (old != null) old.interrupt();
    }

    void stopPlayback() {
        Thread old = audioThread;
        audioThread = null;
        playing = "";
        if (old != null) old.interrupt();
    }

    void stop() { stopListening(); stopPlayback(); }

    void listen() {
        if (listening()) return;
        stopPlayback();
        Thread worker = new Thread(this::capture, "Cello pitch input");
        micThread = worker;
        worker.start();
    }

    @SuppressLint("MissingPermission")
    private void capture() {
        AudioRecord recorder = null;
        Thread current = Thread.currentThread();
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
            int rate = 48000;
            int minSize = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (minSize < 0) {
                rate = 44100;
                minSize = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            }
            recorder = new AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(4096, minSize));
            if (recorder.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException();
            recorder.startRecording();
            PitchDetector detector = new PitchDetector(rate / 2);
            int hop = rate * 53 / 2000;
            float[] frame = new float[detector.sampleCount()];
            short[] block = new short[1536];
            int filled = 0;
            int partialSamples = 0, partialSum = 0;
            float previous = 0;
            while (micThread == current) {
                int count = recorder.read(block, 0, block.length);
                if (count < 0) throw new IllegalStateException();
                for (int i = 0; i < count; i++) {
                    partialSum += block[i];
                    if (++partialSamples != 2) continue;
                    frame[filled++] = partialSum / 65536f;
                    partialSamples = 0;
                    partialSum = 0;
                    if (filled != frame.length) continue;
                    float hz = detector.estimate(frame);
                    if (hz > 0 && previous > 0 && Math.abs(cents(hz, previous)) < 55)
                        hz = .66f * previous + .34f * hz;
                    previous = hz;
                    float measured = hz;
                    ui.post(() -> { if (micThread == current) listener.pitch(measured); });
                    System.arraycopy(frame, hop, frame, 0, frame.length - hop);
                    filled = frame.length - hop;
                }
            }
        } catch (RuntimeException error) {
            ui.post(() -> {
                if (micThread != current) return;
                micThread = null;
                listener.microphoneError();
            });
        } finally {
            if (recorder != null) recorder.release();
        }
    }

    void metronome() {
        play("metronome", new Generator() {
            long sample;
            double next;
            int step;
            int lastBeat = -1;
            long clickStart;
            double frequency;
            double amplitude;
            @Override public boolean fill(short[] output) {
                lastBeat = -1;
                for (int i = 0; i < output.length; i++, sample++) {
                    if (sample >= next) {
                        int subdivisions = division;
                        if (step >= beats * subdivisions) step = 0;
                        boolean main = step % subdivisions == 0;
                        boolean strong = firstAccent && step == 0;
                        int groupSize = beats == 6 || beats == 9 ? 3 : beats;
                        boolean group = firstAccent && main && step % (groupSize * subdivisions) == 0;
                        if (main) lastBeat = step / subdivisions;
                        frequency = strong ? 1580 : group ? 1310 : main ? 1110 : 780;
                        amplitude = (strong ? .88 : group ? .76 : main ? .65 : .42) * volume / 100;
                        clickStart = sample;
                        next += OUTPUT_RATE * 60.0 / (tempo * subdivisions);
                        step++;
                    }
                    long age = sample - clickStart;
                    output[i] = age >= 900 ? 0 : pcm(amplitude * Math.exp(-age / 150.0)
                            * Math.sin(2 * Math.PI * frequency * age / OUTPUT_RATE));
                }
                return true;
            }
            @Override public int beat() { return lastBeat; }
        });
    }

    void reference(double hz, boolean loop) {
        sequence("reference", new double[]{hz}, new double[]{loop ? 3.8 : 2.2}, loop, true);
    }

    void sequence(String kind, double[] hz, double[] seconds, boolean loop, boolean held) {
        play(kind, new Generator() {
            int note;
            int sample;
            @Override public boolean fill(short[] output) {
                for (int i = 0; i < output.length; i++) {
                    if (note == hz.length) {
                        if (!loop) return false;
                        note = 0;
                    }
                    int length = Math.max(1, (int)(seconds[note] * OUTPUT_RATE));
                    double f = hz[note];
                    if (f > 0) {
                        double phase = (2 * Math.PI * f / OUTPUT_RATE) * sample;
                        double attack = Math.min(1, sample / 330.0);
                        double release = Math.max(0, Math.min(1, (length * (held ? 1 : .93) - sample) / 750));
                        double wave = .72 * Math.sin(phase) + .20 * Math.sin(phase * 2) + .08 * Math.sin(phase * 3);
                        output[i] = pcm(wave * .43 * attack * release);
                    }
                    if (++sample >= length) { sample = 0; note++; }
                }
                return true;
            }
        });
    }

    private interface Generator {
        boolean fill(short[] output);
        default int beat() { return -1; }
    }

    private void play(String kind, Generator generator) {
        stop();
        Thread worker = new Thread(() -> stream(generator), "Cello audio output");
        playing = kind;
        audioThread = worker;
        worker.start();
    }

    private void stream(Generator generator) {
        Thread current = Thread.currentThread();
        AudioTrack track = null;
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
            int min = AudioTrack.getMinBufferSize(OUTPUT_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(OUTPUT_RATE)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(Math.max(min, 2048)).build();
            if (android.os.Build.VERSION.SDK_INT >= 26) track.setBufferSizeInFrames(Math.max(min / 2, 1024));
            track.play();
            long submitted = 0;
            boolean more = true;
            short[] buffer = new short[256];
            while (more && current == audioThread) {
                java.util.Arrays.fill(buffer, (short)0);
                more = generator.fill(buffer);
                int beat = generator.beat();
                if (beat >= 0) {
                    long queued = Math.max(0, submitted - Integer.toUnsignedLong(track.getPlaybackHeadPosition()));
                    ui.postDelayed(() -> { if (audioThread == current) listener.beat(beat); },
                            queued * 1000 / OUTPUT_RATE);
                }
                int pos = 0;
                while (pos < buffer.length && current == audioThread) {
                    int count = track.write(buffer, pos, buffer.length - pos, AudioTrack.WRITE_BLOCKING);
                    if (count < 0) throw new IllegalStateException();
                    if (count > 0) pos += count;
                }
                submitted += pos;
            }
            if (!more && current == audioThread) Thread.sleep(140);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException ignored) {
            // The output route can disappear while Android changes audio devices.
        } finally {
            if (track != null) track.release();
            ui.post(() -> {
                if (audioThread != current) return;
                audioThread = null;
                playing = "";
                listener.playbackEnded();
            });
        }
    }

    static double frequency(int midi, int a) { return a * Math.pow(2, (midi - 69) / 12.0); }
    static double cents(double frequency, double reference) {
        return 1200 * Math.log(frequency / reference) / Math.log(2);
    }
    private static short pcm(double signal) { return (short)(32760 * signal); }
}
