package com.piggymi.cello;

import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

final class MidiNotes {
    private static final int MAX_TRACK_SIZE = 8 * 1024 * 1024;
    private static final int MAX_EVENTS = 150_000;
    static final int[] SILENCE = new int[0];
    private static final int TEMPO = 0, NOTE_ON = 1, NOTE_OFF = 2;
    private record Event(long tick, int kind, int note, int value) {}
    private record Cue(int millis, int[] notes) {}
    private final List<Cue> cues;

    private MidiNotes(List<Cue> cues) { this.cues = cues; }

    static MidiNotes read(InputStream source) throws IOException {
        DataInputStream input = new DataInputStream(source);
        if (input.readInt()!=0x4d546864) throw new IOException("Not a MIDI header");
        int headerSize=input.readInt();
        if (headerSize<6 || headerSize>MAX_TRACK_SIZE) throw new IOException("Invalid MIDI header");
        int format=input.readUnsignedShort(), trackCount=input.readUnsignedShort(), division=input.readUnsignedShort();
        if (format>1 || division==0 || (division&0x8000)!=0) throw new IOException("Unsupported MIDI timing");
        skip(input,headerSize-6);
        List<Event> events=new ArrayList<>();
        for (int track=0;track<trackCount;track++) {
            int type=input.readInt(), length=input.readInt();
            if(length<0 || length>MAX_TRACK_SIZE) throw new IOException("Invalid MIDI track");
            if(type!=0x4d54726b) throw new IOException("Missing MIDI track");
            byte[] data=new byte[length];
            input.readFully(data);
            readTrack(data,events);
        }
        events.sort(Comparator.comparingLong(Event::tick));
        List<Cue> cues=new ArrayList<>();
        int[] active=new int[128];
        long tick=0, micros=0;
        int tempo=500_000;
        for (int i=0;i<events.size();) {
            Event first=events.get(i);
            micros+=(first.tick-tick)*tempo/division;
            tick=first.tick;
            boolean onset=false;
            do {
                Event event=events.get(i++);
                switch(event.kind) {
                    case TEMPO -> tempo=event.value;
                    case NOTE_ON -> { active[event.note]++; onset=true; }
                    case NOTE_OFF -> active[event.note]=Math.max(0,active[event.note]-1);
                    default -> throw new IOException("Unknown MIDI event");
                }
            } while (i<events.size() && events.get(i).tick==tick);
            int[] notes=new int[4];
            int size=0;
            for (int note=CelloFingering.HIGHEST_NOTE;note>=CelloFingering.LOWEST_NOTE && size<4;note--)
                if (active[note]>0) notes[size++]=note;
            notes=Arrays.copyOf(notes,size);
            if (onset || cues.isEmpty() || !Arrays.equals(notes,cues.get(cues.size()-1).notes))
                cues.add(new Cue((int)Math.min(Integer.MAX_VALUE,micros/1000),notes));
        }
        return new MidiNotes(cues);
    }

    int[] at(int millis) {
        int first=0, end=cues.size();
        while(first<end) {
            int middle=(first+end)/2;
            if(cues.get(middle).millis<=millis) first=middle+1; else end=middle;
        }
        return first==0?SILENCE:cues.get(first-1).notes;
    }

    private static void readTrack(byte[] data,List<Event> events) throws IOException {
        Track track=new Track(data);
        long tick=0;
        int status=0;
        while (track.remaining()>0) {
            tick+=track.variable();
            int next=track.read();
            if(next==0xff) {
                int type=track.read(), length=track.variable();
                if(type==0x51 && length==3) {
                    int tempo=(track.read()<<16)|(track.read()<<8)|track.read();
                    if(tempo>0) add(events,new Event(tick,TEMPO,0,tempo));
                } else track.skip(length);
                if(type==0x2f) return;
            } else if(next==0xf0 || next==0xf7) {
                track.skip(track.variable());
                status=0;
            } else {
                int note;
                if (next>=0x80) { status=next; note=track.data(); }
                else note=next;
                if (status<0x80 || status>=0xf0) throw new IOException("Invalid MIDI event");
                int command=status&0xf0;
                int value=(command==0xc0 || command==0xd0)?0:track.data();
                if ((status&0x0f)!=9 && (command==0x90 || command==0x80))
                    add(events,new Event(tick,command==0x90 && value>0?NOTE_ON:NOTE_OFF,note,value));
            }
        }
    }

    private static void add(List<Event> events,Event event) throws IOException {
        if(events.size()>=MAX_EVENTS) throw new IOException("MIDI has too many events to follow");
        events.add(event);
    }

    private static void skip(DataInputStream input,int count) throws IOException {
        for(int left=count;left>0;) {
            int skipped=input.skipBytes(left);
            if(skipped==0) throw new EOFException();
            left-=skipped;
        }
    }

    private static final class Track {
        private final byte[] data;
        private int offset;
        Track(byte[] data) { this.data=data; }
        int remaining() { return data.length-offset; }
        int read() throws IOException {
            if(remaining()<1) throw new EOFException();
            return data[offset++]&0xff;
        }
        int data() throws IOException {
            int value=read();
            if(value>127) throw new IOException("Invalid MIDI data byte");
            return value;
        }
        void skip(int length) throws IOException {
            if(length>remaining()) throw new EOFException();
            offset+=length;
        }
        int variable() throws IOException {
            int value=0;
            for(int i=0;i<4;i++) {
                int next=read();
                value=(value<<7)|(next&0x7f);
                if(next<128) return value;
            }
            throw new IOException("Invalid MIDI variable-length value");
        }
    }
}
