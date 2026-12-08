package com.piggymi.cello;

final class CelloFingering {
    static final int LOWEST_NOTE = 36;
    static final int HIGHEST_NOTE = 88;
    static final int THUMB = -1;
    private static final int[] OPEN = Repertoire.OPEN_MIDI;

    record Position(int string, int semitones, int finger, boolean extended, boolean shifted) {
        int midiNote() { return pitch(string,semitones); }
        float distance() { return CelloFingering.distance(semitones); }
    }

    static float distance(float semitones) { return (float)(1-Math.pow(2,-semitones/12.0)); }

    static int pitch(int string,int semitones) { return OPEN[string]+semitones; }

    static Position locate(int pitch,int highestString) {
        if(pitch<LOWEST_NOTE || pitch>HIGHEST_NOTE) return null;
        for(int string=highestString;string>=0;string--) {
            int offset=pitch-OPEN[string];
            if (offset>=0 && offset<=6) {
                int finger=offset==0?0:Math.min(4,Math.max(1,offset-1));
                return new Position(string,offset,finger,offset==1 || offset==6,false);
            }
            if (offset>6 && (string==3 || offset<18)) {
                int finger=offset<12?(offset-7)%4+1:switch((offset-12)%5) {
                    case 0 -> THUMB;
                    case 1, 2 -> 1;
                    case 3 -> 2;
                    default -> 3;
                };
                return new Position(string,offset,finger,false,true);
            }
        }
        return null;
    }
}
