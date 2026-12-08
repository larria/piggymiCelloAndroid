package com.piggymi.cello;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

/** Main-thread playback for local and bundled Standard MIDI files. */
final class ScoreMidiPlayer {
    private final Runnable changed;
    private final Runnable failed;
    private final Runnable speedUnavailable;
    private MediaPlayer player;
    private boolean playing;
    private int duration;
    private float speed = 1f;
    private float appliedSpeed = 1f;
    private boolean allowSpeed;

    ScoreMidiPlayer(Runnable changed, Runnable failed, Runnable speedUnavailable) {
        this.changed = changed;
        this.failed = failed;
        this.speedUnavailable = speedUnavailable;
    }

    boolean loading() { return player != null && duration == 0; }
    boolean playing() { return playing; }
    int duration() { return duration; }
    float speed() { return speed; }

    int position() {
        if (duration == 0) return 0;
        try {
            return Math.max(0, Math.min(duration, player.getCurrentPosition()));
        } catch (IllegalStateException e) {
            fail();
            return 0;
        }
    }

    void seek(int position) {
        if (duration == 0) return;
        try {
            player.seekTo(Math.max(0, Math.min(duration, position)));
        } catch (IllegalStateException e) {
            fail();
        }
    }

    void speed(float value) {
        speed = value;
        if (playing && allowSpeed) applySpeed();
        changed.run();
    }

    private void applySpeed() {
        try {
            player.setPlaybackParams(new android.media.PlaybackParams().setSpeed(speed).setPitch(1f));
            appliedSpeed=speed;
        } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException e) {
            if (speed != 1f) {
                speed = 1f;
                speedUnavailable.run();
            }
        }
    }

    void toggle() {
        if (duration<=0) return;
        try {
            if (playing) {
                player.pause();
                playing = false;
            } else start();
            changed.run();
        } catch (RuntimeException e) {
            fail();
        }
    }

    void open(Context context, String path, File localFile, byte[] preview,
              boolean repeat, boolean autoplay, int initialPosition) {
        close();
        allowSpeed=preview==null;
        MediaPlayer next = new MediaPlayer();
        player = next;
        try {
            next.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            if (preview != null) {
                File temporary=File.createTempFile("preview-",".mid",context.getCacheDir());
                try {
                    try (FileOutputStream out=new FileOutputStream(temporary)) { out.write(preview); }
                    try (FileInputStream input=new FileInputStream(temporary)) { next.setDataSource(input.getFD()); }
                } finally {
                    temporary.delete();
                }
            } else if (localFile != null) {
                next.setDataSource(localFile.getAbsolutePath());
            } else {
                try (AssetFileDescriptor asset = context.getAssets().openFd(path)) {
                    next.setDataSource(asset.getFileDescriptor(), asset.getStartOffset(), asset.getLength());
                }
            }
            next.setOnPreparedListener(current -> {
                if (player != current) return;
                try {
                    duration = current.getDuration();
                    if (duration <= 0) {
                        fail();
                        return;
                    }
                    current.setLooping(repeat);
                    if (initialPosition>0) current.seekTo(Math.min(duration-1,initialPosition));
                    if (autoplay) start();
                    changed.run();
                } catch (RuntimeException e) {
                    fail();
                }
            });
            next.setOnCompletionListener(current -> {
                if (player != current) return;
                playing=false;
                seek(0);
                if (player==current) changed.run();
            });
            next.setOnSeekCompleteListener(current -> {
                if (player==current) changed.run();
            });
            next.setOnErrorListener((current, what, extra) -> {
                if (player == current) fail();
                return true;
            });
            next.prepareAsync();
            changed.run();
        } catch (IOException | RuntimeException e) {
            fail();
        }
    }

    private void start() {
        player.start();
        playing = true;
        if (allowSpeed && speed!=appliedSpeed) applySpeed();
    }

    void close() {
        MediaPlayer previous = player;
        player = null;
        playing = false;
        duration = 0;
        appliedSpeed = 1f;
        if (previous != null) previous.release();
    }

    private void fail() {
        close();
        failed.run();
    }
}
