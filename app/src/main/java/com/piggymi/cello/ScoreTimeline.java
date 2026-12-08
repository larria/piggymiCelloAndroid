package com.piggymi.cello;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;

final class ScoreTimeline {
    private static final int PULSES = 480;
    private static final int CELLO_PROGRAM = 42;
    final byte[] midi;
    final int[] barStarts;
    final int firstBar;

    private ScoreTimeline(byte[] midi, int[] barStarts, int firstBar) {
        this.midi = midi;
        this.barStarts = barStarts;
        this.firstBar = firstBar;
    }

    static ScoreTimeline create(Repertoire.Score score, int first, int end, int bpm, int aRef)
            throws IOException {
        int tempo = 60_000_000 * (score.unit() / 4) / bpm;
        ByteArrayOutputStream track = new ByteArrayOutputStream();
        track.write(new byte[]{0, (byte)0xff, 0x51, 3, (byte)(tempo >> 16), (byte)(tempo >> 8), (byte)tempo});
        track.write(new byte[]{0, (byte)0xc0, CELLO_PROGRAM});
        double cents = 1200 * Math.log(aRef / 440.0) / Math.log(2);
        int bend = (int)Math.round(8192 + 8192 * cents / 200);
        track.write(new byte[]{0, (byte)0xe0, (byte)(bend & 127), (byte)(bend >> 7)});
        int[] barStarts = new int[end - first];
        int ticks = 0, pause = 0;
        for (int bar = first; bar < end; bar++) {
            barStarts[bar - first] = (int)(ticks * (long)tempo / (PULSES * 1000));
            for (Repertoire.Note note : score.bars().get(bar)) {
                int duration = (int)Math.round(note.length() * PULSES * 4 / score.unit());
                ticks += duration;
                if (note.midi() < 0) {
                    pause += duration;
                    continue;
                }
                variable(track,pause);
                track.write(new byte[]{(byte)0x90,(byte)note.midi(),82});
                variable(track,duration);
                track.write(new byte[]{(byte)0x80,(byte)note.midi(),0});
                pause=0;
            }
        }
        variable(track,pause);
        track.write(new byte[]{(byte)0xff,0x2f,0});
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(file)) {
            out.writeBytes("MThd");
            out.writeInt(6);
            out.writeShort(0);
            out.writeShort(1);
            out.writeShort(PULSES);
            out.writeBytes("MTrk");
            out.writeInt(track.size());
            track.writeTo(out);
        }
        return new ScoreTimeline(file.toByteArray(),barStarts,first);
    }

    int barAt(int position) {
        int index=Arrays.binarySearch(barStarts,position);
        return firstBar+(index>=0?index:Math.max(0,-index-2));
    }

    private static void variable(ByteArrayOutputStream out,int value) {
        int shift=0;
        while ((value >> (shift+7))>0) shift+=7;
        for (;shift>0;shift-=7) out.write((value>>shift & 0x7f)|0x80);
        out.write(value & 0x7f);
    }
}
