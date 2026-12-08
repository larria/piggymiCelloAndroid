package com.piggymi.cello;

import java.util.ArrayList;
import java.util.List;

final class Repertoire {
    static final String[] LEVELS = {"启蒙", "初级", "中级", "进阶", "高级"};
    static final String[] SKILLS = {"空弦与长弓", "一把位与换弦", "连贯乐句与音程", "换把与复合拍", "舞曲与音乐表现"};
    static final int IMPORTED = LEVELS.length;
    static final String[] STRINGS = {"C", "G", "D", "A"};
    static final int[] OPEN_MIDI = {36, 43, 50, 57};
    static final String[] LETTERS = {"C", "C♯", "D", "E♭", "E", "F", "F♯", "G", "A♭", "A", "B♭", "B"};

    record Note(int midi, int position, char accidental, double length) {}
    record Score(String id, String title, String author, int level, String skill, String tip,
                 int beats, int unit, int bpm, List<List<Note>> bars, String pdf) {
        boolean isPdf() { return pdf != null; }
        boolean isMidi() { return id.startsWith("midi-"); }
        boolean isImported() { return id.startsWith("local-"); }
    }

    record Movement(String title, String asset, int pdfPage) {}

    static List<Movement> movements(String id) {
        String stem = switch (id) {
            case "suite1" -> "bwv1007";
            case "suite2" -> "bwv1008";
            case "suite3" -> "cellosuite3";
            default -> "";
        };
        if (stem.isEmpty()) return java.util.Collections.emptyList();
        String[] names = id.equals("suite3")
                ? new String[]{"前奏曲", "阿勒曼德舞曲", "库朗特舞曲", "萨拉班德舞曲", "布列舞曲 I / II", "吉格舞曲"}
                : new String[]{"前奏曲", "阿勒曼德舞曲", "库朗特舞曲", "萨拉班德舞曲", "小步舞曲 I", "小步舞曲 II", "吉格舞曲"};
        // Opening pages in the corresponding bundled Mutopia PDF editions (zero-based).
        int[] pages = switch (id) {
            case "suite1" -> new int[]{0,2,3,4,4,5,5};
            case "suite2" -> new int[]{0,1,2,3,4,4,5};
            default -> new int[]{0,2,3,4,4,5};
        };
        List<Movement> tracks = new ArrayList<>(names.length);
        for (int i = 0; i < names.length; i++) {
            tracks.add(new Movement(names[i], "scores/midi/" + stem + (i == 0 ? "" : "-" + i) + ".mid", pages[i]));
        }
        return tracks;
    }

    static Score midi(String id, String title) {
        return new Score(id, title, "本机导入", IMPORTED, "MIDI", "",
                0, 0, 0, java.util.Collections.emptyList(), null);
    }

    static final List<Score> SCORES = java.util.Arrays.asList(
        score("strings", "四根弦旅行", "原创练习", 0, "空弦 · 长弓",
                "从最粗的 C 弦出发。每个音拉四拍，尽量让弓跟琴桥平行。",
                4, 4, 60, "C2:4 | G2:4 | D3:4 | A3:4 | A3:4 | D3:4 | G2:4 | C2:4"),
        score("open-duet", "小火车出发", "原创练习", 0, "空弦 · 两拍与一拍",
                "在 D、A 两根弦之间换弓。第二遍把每一拍拉得一样稳。",
                4, 4, 68, "D3 D3 A3:2 | D3 D3 A3:2 | A3 A3 D3 D3 | D3:4"),
        score("mary", "玛丽有只小羊羔", "传统童谣 · Cello 改编", 1, "D 弦 · 一把位",
                "D 和 A 是空弦。D 弦的 E 用 1 指，F♯ 用 3 指。先练第 4 小节换到 A 弦。",
                4, 4, 76, "F#3 E3 D3 E3 | F#3 F#3 F#3:2 | E3 E3 E3:2 | F#3 A3 A3:2 | F#3 E3 D3 E3 | F#3 F#3 F#3 F#3 | E3 E3 F#3 E3 | D3:4"),
        score("twinkle", "小星星", "法国传统曲调 · Cello 改编", 1, "D 大调 · 换弦",
                "在 D 弦和 A 弦之间换弦。先用慢速拉前两小节，B 用 A 弦 1 指。",
                4, 4, 72, "D3 D3 A3 A3 | B3 B3 A3:2 | G3 G3 F#3 F#3 | E3 E3 D3:2 | A3 A3 G3 G3 | F#3 F#3 E3:2 | A3 A3 G3 G3 | F#3 F#3 E3:2 | D3 D3 A3 A3 | B3 B3 A3:2 | G3 G3 F#3 F#3 | E3 E3 D3:2"),
        score("ode", "欢乐颂", "贝多芬 · 第九交响曲主题改编", 1, "一把位 · 连贯运弓",
                "数好两拍长音。先拉得均匀，再给每四小节做一个小呼吸。",
                4, 4, 80, "F#3 F#3 G3 A3 | A3 G3 F#3 E3 | D3 D3 E3 F#3 | F#3:1.5 E3:.5 E3:2 | F#3 F#3 G3 A3 | A3 G3 F#3 E3 | D3 D3 E3 F#3 | E3:1.5 D3:.5 D3:2"),
        score("frere", "两只老虎", "法国传统曲调 · Cello 改编", 2, "八分音符 · 句尾换弦",
                "第 5、6 小节的八分音符先慢练。最后的 D–A–D 可以跨弦完成。",
                4, 4, 76, "D3 E3 F#3 D3 | D3 E3 F#3 D3 | F#3 G3 A3:2 | F#3 G3 A3:2 | A3:.5 B3:.5 A3:.5 G3:.5 F#3 D3 | A3:.5 B3:.5 A3:.5 G3:.5 F#3 D3 | D3 A2 D3:2 | D3 A2 D3:2"),
        score("scarborough", "斯卡布罗集市", "英格兰传统民谣 · Cello 改编", 2, "三拍子 · 小调乐句",
                "每小节第一拍轻轻落弓。遇到跨弦的长音，先把左右手动作分开练。",
                3, 4, 74, "D3 D3 A3 | A3:2 E3 | F3 E3 D3 | R D3 A3 | C4 D4 C4 | A3 B3 G3 | A3:3 | R:3 | D4 D4 D4 | C4 A3 A3 | G3 F3 E3 | C3:2 D3 | F3 G3 A3 | G3 F3 E3 | D3:3 | R:3"),
        score("shift", "山谷的回声", "原创练习", 3, "6/8 · 一把位到四把位",
                "先请老师标好换把指法。每小节有两个大拍，慢练跨到高音的距离。",
                6, 8, 112, "D3:3 A3:3 | B3 C4 D4 E4:3 | F#4 E4 D4 A3:3 | B3 A3 G3 D3:3 | A3 B3 C4 D4:3 | E4 F#4 G4 E4:3 | D4 C4 B3 A3:3 | D3:6"),
        pdf("suite1", "第一号大提琴组曲", "J. S. 巴赫 · BWV 1007", 3, "G 大调 · 无伴奏",
                "从前奏曲开头开始，按和声分组练，先连贯再提速。", "bach-suite1.pdf"),
        pdf("suite2", "第二号大提琴组曲", "J. S. 巴赫 · BWV 1008", 4, "D 小调 · 无伴奏",
                "先分段练前奏曲，听清持续音与和声的走向，再连接舞曲。", "bach-suite2.pdf"),
        pdf("suite3", "第三号大提琴组曲", "J. S. 巴赫 · BWV 1009", 4, "C 大调 · 无伴奏",
                "前奏曲的音阶与分解和弦先按动机分组。布列舞曲可练清楚的分弓和重音。", "bach-suite3.pdf")
    );

    static Score score(String id, String title, String author, int level, String skill, String tip,
                       int beats, int unit, int bpm, String music) {
        List<List<Note>> bars = new ArrayList<>();
        for (String bar : music.split("\\|")) {
            List<Note> notes = new ArrayList<>();
            for (String token : bar.trim().split(" +")) {
                if (!token.isEmpty()) notes.add(note(token));
            }
            bars.add(java.util.Collections.unmodifiableList(notes));
        }
        return new Score(id, title, author, level, skill, tip, beats, unit, bpm, java.util.Collections.unmodifiableList(bars), null);
    }

    static Score pdf(String id, String title, String author, int level, String skill, String tip, String path) {
        return new Score(id, title, author, level, skill, tip, 4, 4, 72, java.util.Arrays.asList(), path);
    }

    static Note note(String token) {
        String[] pair = token.split(":");
        String pitch = pair[0];
        double length = pair.length == 1 ? 1 : Double.parseDouble(pair[1]);
        if (pitch.equals("R")) return new Note(-1, 0, ' ', length);
        int degree = "CDEFGAB".indexOf(pitch.charAt(0));
        int octave = pitch.charAt(pitch.length() - 1) - '0';
        char acc = pitch.length() == 3 ? pitch.charAt(1) : ' ';
        int[] offsets = {0, 2, 4, 5, 7, 9, 11};
        int midi = (octave + 1) * 12 + offsets[degree] + (acc == '#' ? 1 : acc == 'b' ? -1 : 0);
        return new Note(midi, octave * 7 + degree, acc, length);
    }

    static String name(int midi) { return LETTERS[Math.floorMod(midi, 12)] + (midi / 12 - 1); }
    static int nearest(double hz, int a) { return (int)Math.round(69 + 12 * Math.log(hz / a) / Math.log(2)); }

    static List<Note> scale(String name) {
        String text = switch (name) {
            case "C 大调" -> "C2 D2 E2 F2 G2 A2 B2 C3";
            case "G 大调" -> "G2 A2 B2 C3 D3 E3 F#3 G3";
            case "A 小调" -> "A2 B2 C3 D3 E3 F3 G3 A3";
            default -> "D3 E3 F#3 G3 A3 B3 C#4 D4";
        };
        List<Note> notes = new ArrayList<>();
        for (String token : text.split(" ")) notes.add(note(token));
        for (int i = 6; i >= 0; i--) notes.add(notes.get(i));
        return notes;
    }
}
