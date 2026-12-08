package com.piggymi.cello;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfRenderer;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.ByteArrayInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

public final class MainActivity extends StudioUi implements StudioAudio.Listener {
    private static final String[] NAV = {"练习", "调音", "节拍", "乐谱", "更多"};
    private static final String[] DEST = {"home", "tuner", "metro", "library", "more"};
    private static final String[] NAV_ART = {"home", "tune", "metro", "book", "grid"};
    private static final String[] CHECKS = {"拉空弦，把声音拉稳", "用节拍器慢练一小段", "完整拉一遍喜欢的曲子"};
    private static final String[] DAY_NAMES = {"日", "一", "二", "三", "四", "五", "六"};
    private static final int MIC_TUNER = 101, MIC_RECORD = 102, PICK_SCORE = 103;
    private static final String PDF_NIGHT_KEY = "pdfNightPaper";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private SharedPreferences prefs;
    private StudioAudio audio;
    private ScoreMidiPlayer midiPlayer;
    private FrameLayout root;
    private ScrollView scroller;
    private LinearLayout body;
    private TextView notice, pitchNote, pitchDetail, pitchState, bpmView, timerView, recordTime, tapsLabel;
    private SeekBar tempoSlider;
    private View tempoDisplay, rhythmPad;
    private StudioArt.PulseDot[] beatDots;
    private StudioArt.Gauge gauge;
    private StudioArt.Staff scoreStaff;
    private TextView scorePosition, midiTime;
    private View midiPlay, midiPause, midiReplay, midiSpeed;
    private View quickPlay, quickPause, metronomeShortcut;
    private LinearLayout playbackDock;
    private CelloFingerboard fingerboard;
    private TextView fingeringLabel;
    private ScoreTimeline preview;
    private MidiNotes midiNotes;
    private String scoreSource;
    private int pendingScorePosition;
    private boolean scoreAutoplay, scorePlaybackFailed;
    private final Runnable followPlayback = this::updateMidiProgress;
    private SeekBar midiProgress;
    private boolean scrubbingMidi, builtInPlayback, fingeringUnavailable;
    private int currentScoreBar = -1;

    private String page = "home", journalUp = "home", scoreId = "", query = "", scaleName = "D 大调";
    private int bpm = 72, beats = 4, division = 1, volume = 72, aRef = 440, target = -1, currentBeat = -1;
    private boolean accent = true, favoritesOnly, chromatic;
    private int level = -1, pdfPage, zoom, playBpm, loopStart, loopEnd;
    private boolean loop;
    private boolean keepScreen;
    private long finishAt, remaining, startedAt, lastTap;
    private final ArrayList<Long> taps = new ArrayList<>();
    private int planMinutes = 10, listenQuestion = -1, noteQuestion = -1, quizMode = 0;
    private int answers, correct;
    private boolean answered;
    private MediaRecorder recorder;
    private MediaPlayer player;
    private String playingFile = "";
    private long recordStarted;
    private File recordTemp;
    private boolean importing;
    private float lastPitch;
    private boolean foreground;
    private boolean resumeMetronome;
    private android.window.OnBackInvokedCallback backCallback;
    private boolean customBackRegistered;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (isFinishing() || isDestroyed()) return;
            if (finishAt != 0 && remainingTime() == 0) {
                finishTimer(true);
            } else if (timerView != null) {
                timerView.setText(duration(remainingTime(), true));
            }
            if (recordTime != null && recorder != null)
                recordTime.setText(duration(SystemClock.elapsedRealtime() - recordStarted, false));
            handler.postDelayed(this, 250);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        audio = new StudioAudio(this);
        midiPlayer = new ScoreMidiPlayer(this::updateMidiControls, () -> {
            scorePlaybackFailed=true;
            updateMidiControls();
            if (foreground) flash("无法播放这份乐谱，请重试。");
        }, () -> { if (foreground) flash("此设备的 MIDI 播放器暂不支持变速。"); });
        headingFont = Typeface.createFromAsset(getAssets(),"fonts/NotoSerifSC.ttf");
        numberFont = Typeface.createFromAsset(getAssets(),"fonts/InstrumentSerif.ttf");
        musicFont = Typeface.createFromAsset(getAssets(),"fonts/Bravura.otf");
        bpm = prefs.getInt("tempo",72); beats = prefs.getInt("beats",4);
        division = prefs.getInt("division",1); accent = prefs.getBoolean("accent",true);
        volume = prefs.getInt("volume",72); aRef = prefs.getInt("aRef",440);
        planMinutes = prefs.getInt("planMinutes",10);
        chromatic = prefs.getBoolean("chromatic",false);
        keepScreen = prefs.getBoolean("keepScreen",true);
        restoreTimer();
        if (state != null) {
            page = state.getString("page","home"); scoreId = state.getString("scoreId","");
            target = state.getInt("target",-1); level = state.getInt("level",-1);
            pdfPage = state.getInt("pdfPage"); zoom = state.getInt("zoom"); playBpm = state.getInt("playBpm");
            pendingScorePosition = state.getInt("scoreTime");
            loop = state.getBoolean("loop"); loopStart = state.getInt("loopStart"); loopEnd = state.getInt("loopEnd");
            journalUp = state.getString("journalUp","home"); query = state.getString("query","");
            favoritesOnly = state.getBoolean("favoritesOnly"); answers = state.getInt("answers");
            correct = state.getInt("correct"); scaleName = state.getString("scale","D 大调");
            exportFile = state.getString("exportFile","");
            if (state.getBoolean("resumeMetronome")) {
                audio.pulse(bpm,beats,division,accent,volume);
                audio.metronome();
            }
        }
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        render(false);
        handler.post(tick);
    }

    @Override public void onSaveInstanceState(Bundle bundle) {
        super.onSaveInstanceState(bundle);
        bundle.putString("page",page); bundle.putString("scoreId",scoreId); bundle.putInt("target",target);
        bundle.putInt("level",level); bundle.putInt("pdfPage",pdfPage); bundle.putInt("zoom",zoom);
        bundle.putInt("playBpm",playBpm); bundle.putBoolean("loop",loop);
        bundle.putInt("scoreTime",midiPlayer.duration()>0?midiPlayer.position():pendingScorePosition);
        bundle.putInt("loopStart",loopStart); bundle.putInt("loopEnd",loopEnd);
        bundle.putString("journalUp",journalUp); bundle.putString("query",query);
        bundle.putBoolean("favoritesOnly",favoritesOnly); bundle.putInt("answers",answers);
        bundle.putInt("correct",correct); bundle.putString("scale",scaleName);
        bundle.putString("exportFile",exportFile);
        bundle.putBoolean("resumeMetronome",resumeMetronome
                || (isChangingConfigurations() && audio.isPlaying("metronome")));
    }

    @Override protected void onStart() { super.onStart(); foreground = true; }
    @Override protected void onStop() {
        foreground = false;
        if (isChangingConfigurations()) resumeMetronome |= audio.isPlaying("metronome");
        audio.stop();
        closeScorePlayer(midiPlayer.duration()>0?midiPlayer.position():pendingScorePosition,false);
        lastPitch = 0;
        currentBeat = -1;
        if (recorder != null) stopRecording(false);
        stopPlayer();
        resetRhythm();
        super.onStop();
    }

    @Override protected void onRestart() { super.onRestart(); render(true); }
    @Override protected void onDestroy() {
        if(Build.VERSION.SDK_INT>=33 && customBackRegistered)
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @android.annotation.SuppressLint("GestureBackNavigation") // API 33+ uses the platform dispatcher below.
    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (page.equals("home")) super.onBackPressed(); else navigateBack();
    }

    private void navigateBack() {
        String next = switch(page) {
            case "score" -> "library";
            case "timer" -> "home";
            case "journal" -> journalUp;
            case "scales","fingers","quiz","rhythm","recordings","care","settings" -> "more";
            case "home" -> "";
            default -> "home";
        };
        if (!next.isEmpty()) open(next);
    }

    private void updateBackCallback() {
        if(Build.VERSION.SDK_INT<33) return;
        boolean child=!page.equals("home");
        if(child==customBackRegistered) return;
        if(child) {
            if(backCallback==null) backCallback=this::navigateBack;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,backCallback);
        } else getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
        customBackRegistered=child;
    }

    private void open(String name) {
        if (page.equals(name)) return;
        if (page.equals("score")) closeScorePlayer(0,false);
        if (page.equals("recordings")) {
            if (recorder != null) stopRecording(false);
            stopPlayer();
        }
        if (!audio.isPlaying("metronome")) audio.stopPlayback();
        if (page.equals("rhythm")) resetRhythm();
        if (!name.equals("tuner")) { audio.stopListening(); lastPitch = 0; }
        if (name.equals("journal")) journalUp=page;
        page = name;
        render(false);
    }

    private void render(boolean keepScroll) {
        int scroll = keepScroll && scroller != null ? scroller.getScrollY() : 0;
        timerView = recordTime = notice = pitchNote = pitchDetail = pitchState = bpmView = tapsLabel = null;
        tempoSlider = null; tempoDisplay = rhythmPad = null;
        gauge = null; beatDots = null;
        scoreStaff = null; scorePosition = null;
        midiPlay = midiPause = midiReplay = midiSpeed = null;
        quickPlay = quickPause = metronomeShortcut = null;
        fingerboard = null; fingeringLabel = null;
        midiProgress = null; midiTime = null; scrubbingMidi = false;
        colors();
        int width = getResources().getConfiguration().screenWidthDp;
        wide = width >= 600;
        panelWidth = Math.min(1120, width - (wide?120:0));
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!dark) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) getWindow().setNavigationBarContrastEnforced(false);
        if (keepScreen && (page.equals("tuner") || page.equals("metro") || page.equals("score") || page.equals("timer"))) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        root = new FrameLayout(this);
        root.setBackgroundColor(paper);
        root.setOnApplyWindowInsetsListener((v,insets) -> {
            int left,top,right,bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets safe = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                left=safe.left; top=safe.top; right=safe.right; bottom=safe.bottom;
            } else {
                left=insets.getSystemWindowInsetLeft(); top=insets.getSystemWindowInsetTop();
                right=insets.getSystemWindowInsetRight(); bottom=insets.getSystemWindowInsetBottom();
            }
            v.setPadding(left,top,right,bottom);
            return insets;
        });

        LinearLayout shell = wide ? row() : column();
        shell.setGravity(Gravity.TOP);
        root.addView(shell,new FrameLayout.LayoutParams(MATCH,MATCH));
        if (wide) shell.addView(navigation(),new LinearLayout.LayoutParams(dp(105),MATCH));
        LinearLayout main = column();
        shell.addView(main,wide ? new LinearLayout.LayoutParams(0,MATCH,1)
                : new LinearLayout.LayoutParams(MATCH,0,1));
        add(main, topBar());
        scroller = new ScrollView(this);
        scroller.setFillViewport(false);
        scroller.setVerticalScrollBarEnabled(false);
        main.addView(scroller,new LinearLayout.LayoutParams(MATCH,0,1));
        playbackDock=column();
        add(main,playbackDock);
        FrameLayout flow = new FrameLayout(this);
        scroller.addView(flow,new ScrollView.LayoutParams(MATCH,WRAP));
        body = column();
        padded(body,wide?24:18,wide?18:5,wide?24:18,24);
        flow.addView(body,new FrameLayout.LayoutParams(dp(panelWidth),WRAP,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        if (!wide) add(shell,navigation());

        switch(page) {
            case "tuner" -> tuner();
            case "metro" -> metronome();
            case "library" -> library();
            case "score" -> score();
            case "more" -> more();
            case "timer" -> timer();
            case "journal" -> journal();
            case "settings" -> settings();
            case "care" -> care();
            case "scales" -> scales();
            case "fingers" -> fingers();
            case "quiz" -> quiz();
            case "rhythm" -> rhythm();
            case "recordings" -> recordings();
            default -> home();
        }

        setContentView(root);
        updateBackCallback();
        root.requestApplyInsets();
        if (scroll > 0) scroller.post(() -> scroller.scrollTo(0,scroll));
    }

    private View topBar() {
        LinearLayout bar=row();
        padded(bar,wide?24:18,3,wide?24:18,3);
        bar.setMinimumHeight(dp(60));
        boolean primary = java.util.Arrays.asList(DEST).contains(page);
        if (!primary) {
            bar.addView(iconButton("返回","back",Color.TRANSPARENT,ink,this::navigateBack),
                    new LinearLayout.LayoutParams(dp(48),dp(48)));
            gap(bar,5);
            String label = switch (page) {
                case "score" -> "乐谱速查";
                case "timer" -> "今日练习";
                case "journal" -> "练习记录";
                case "settings" -> "设置";
                default -> "练琴工具";
            };
            if (page.equals("score")) {
                scorePosition = title(label,21,ink);
                weight(bar,scorePosition);
                FrameLayout transport=new FrameLayout(this);
                quickPlay=iconButton("播放乐谱","play",peach,brick,this::toggleScore);
                quickPause=iconButton("暂停播放乐谱","pause",peach,brick,this::toggleScore);
                transport.addView(quickPlay,new FrameLayout.LayoutParams(MATCH,MATCH));
                transport.addView(quickPause,new FrameLayout.LayoutParams(MATCH,MATCH));
                quickPlay.setVisibility(View.GONE);
                quickPause.setVisibility(View.GONE);
                bar.addView(transport,new LinearLayout.LayoutParams(dp(48),dp(48)));
            } else addTitleToBar(bar,label);
        } else {
            if (!wide) {
                ImageView face=photo(R.drawable.mi_portrait);
                card(face,peach,12);
                face.setClipToOutline(true);
                bar.addView(face,new LinearLayout.LayoutParams(dp(35),dp(35)));
                gap(bar,10);
            }
            addTitleToBar(bar,"咪猪头的大提琴");
        }
        if (audio.isPlaying("metronome") && !page.equals("metro")) {
            metronomeShortcut=iconButton("节拍器正在播放，打开节拍器","metro",peach,brick,() -> open("metro"));
            bar.addView(metronomeShortcut,new LinearLayout.LayoutParams(dp(48),dp(48)));
        } else if (page.equals("home")) {
            bar.addView(iconButton("练习记录","log",Color.TRANSPARENT,brick,() -> open("journal")),
                    new LinearLayout.LayoutParams(dp(48),dp(48)));
        }
        return bar;
    }

    private void addTitleToBar(LinearLayout bar, String label) { weight(bar,title(label,21,ink)); }

    private View navigation() {
        boolean compactRail=wide && getResources().getConfiguration().screenHeightDp<460;
        LinearLayout nav=wide ? column() : row();
        nav.setBackgroundColor(surface);
        padded(nav,wide?10:4,wide&&!compactRail?18:5,wide?10:4,wide&&!compactRail?10:6);
        if (wide && !compactRail) {
            ImageView face=photo(R.drawable.mi_portrait);
            card(face,peach,14); face.setClipToOutline(true);
            LinearLayout.LayoutParams logo=new LinearLayout.LayoutParams(dp(52),dp(52));
            logo.gravity=Gravity.CENTER_HORIZONTAL;
            nav.addView(face,logo);
            gap(nav,22);
        }
        String selected = switch(page) {
            case "timer","journal" -> "home";
            case "score" -> "library";
            case "scales","fingers","quiz","rhythm","recordings","care","settings" -> "more";
            default -> page;
        };
        for (int i=0;i<NAV.length;i++) {
            String dest=DEST[i];
            boolean checked=selected.equals(dest);
            LinearLayout item=column(); item.setGravity(Gravity.CENTER);
            padded(item,1,3,1,4);
            StudioArt.IconView icon=new StudioArt.IconView(this,NAV_ART[i],checked?brick:muted,21);
            if (checked) card(icon,peach,17);
            item.addView(icon,new LinearLayout.LayoutParams(dp(51),dp(compactRail?26:31)));
            gap(item,compactRail?2:4);
            add(item,center(strong(NAV[i],12,checked?brick:muted)));
            item.setSelected(checked);
            click(item,Color.TRANSPARENT,14,0,() -> open(dest));
            item.setContentDescription(NAV[i]);
            if (wide) {
                nav.addView(item,new LinearLayout.LayoutParams(MATCH,dp(compactRail?56:65)));
                gap(nav,compactRail?3:5);
            } else nav.addView(item,new LinearLayout.LayoutParams(0,WRAP,1));
        }
        if (compactRail) {
            ScrollView scroll=new ScrollView(this);
            scroll.setFillViewport(true);
            scroll.addView(nav,new ScrollView.LayoutParams(MATCH,WRAP));
            return scroll;
        }
        return nav;
    }

    private void home() {
        boolean columns = panelWidth >= 760;
        LinearLayout[] panels = split(body,columns,20);
        LinearLayout first=panels[0], second=panels[1];
        add(first,hero());
        gap(first,23);
        add(first,title("练琴工具",24,ink));
        gap(first,12);
        LinearLayout quick=row();
        weight(quick,quickTool("调音器","听四根弦的音高","tune",greenBg,green,"tuner"));
        gap(quick,10);
        weight(quick,quickTool("节拍器","找到稳定的拍子","metro",peach,brick,"metro"));
        add(first,quick);
        gap(first,11);
        LinearLayout library=box(first,surface,3);
        add(library,linkRow("分级乐谱","从空弦到巴赫，也可导入老师的谱","book",clay,brick,() -> open("library")));

        LinearLayout label=row();
        weight(label,title("今日练习清单",24,ink));
        int done = Integer.bitCount(todayChecks());
        label.addView(strong(done+" / "+CHECKS.length,14,brick));
        add(second,label);
        gap(second,12);
        LinearLayout list=box(second,surface,4);
        for (int i=0;i<CHECKS.length;i++) {
            if (i>0) divider(list);
            int index=i;
            boolean checked=(todayChecks()&(1<<i))!=0;
            LinearLayout item=row();
            padded(item,12,8,13,8);
            item.setMinimumHeight(dp(56));
            StudioArt.IconView check=new StudioArt.IconView(this,checked?"check":"checkbox",checked?green:muted,20);
            card(check,checked?greenBg:clay,10);
            item.addView(check,new LinearLayout.LayoutParams(dp(41),dp(41)));
            gap(item,12);
            weight(item,strong(CHECKS[i],15,ink));
            click(item,checked?greenBg:Color.TRANSPARENT,12,0,() -> {
                prefs.edit().putInt("check-"+day(),todayChecks()^(1<<index)).apply();
                render(true);
            });
            item.setContentDescription(CHECKS[i]);
            item.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host,info);
                    info.setClassName(android.widget.CheckBox.class.getName());
                    info.setCheckable(true);
                    info.setChecked(checked);
                }
            });
            add(list,item);
        }
        section(second,"从这里开始");
        LinearLayout song=box(second,clay,3);
        add(song,linkRow("四根弦旅行","空弦长弓 · 可以慢速试听","note",surface,brick,() -> openScore(findScore("strings"))));
    }

    private View hero() {
        FrameLayout hero=new FrameLayout(this);
        card(hero,0xff38211c,17);
        hero.setClipToOutline(true);
        ImageView image=photo(R.drawable.mi_portrait);
        int usable=panelWidth-(wide?48:36);
        int heroWidth=panelWidth>=760?(usable-20)/2:usable;
        int assetWidth=Math.round(heroWidth*.61f);
        int heroHeight=210+Math.round(Math.max(0,getResources().getConfiguration().fontScale-1)*103);
        FrameLayout.LayoutParams photo=new FrameLayout.LayoutParams(dp(assetWidth),dp(heroHeight),Gravity.END|Gravity.CENTER_VERTICAL);
        hero.addView(image,photo);
        View glaze=new View(this);
        glaze.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xff38211c,0xec38211c,0xaf38211c,0x0038211c}));
        int blendWidth=Math.round(assetWidth*.63f);
        FrameLayout.LayoutParams blend=new FrameLayout.LayoutParams(dp(blendWidth+1),dp(heroHeight),Gravity.END|Gravity.CENTER_VERTICAL);
        blend.rightMargin=dp(assetWidth-blendWidth);
        hero.addView(glaze,blend);
        LinearLayout copy=column();
        copy.setGravity(Gravity.CENTER_VERTICAL);
        padded(copy,17,22,4,22);
        copy.setMinimumHeight(dp(heroHeight));
        add(copy,title("今天练什么？",heroWidth<325?23:27,0xfffff1e1));
        gap(copy,11);
        TextView subtitle=text("从一根弦开始，\n慢慢拉出喜欢的声音。",13,0xfff5d8c4);
        subtitle.setLineSpacing(dp(4),1);
        add(copy,subtitle);
        gap(copy,17);
        View start=button(startedAt!=0?"继续练习":"开始练习","play",0xffefd0b7,0xff542b21,() -> open("timer"));
        copy.addView(start,new LinearLayout.LayoutParams(WRAP,WRAP));
        hero.addView(copy,new FrameLayout.LayoutParams(dp(Math.round(heroWidth*.63f)),WRAP,Gravity.START|Gravity.CENTER_VERTICAL));
        return hero;
    }

    private View quickTool(String heading, String detail, String icon, int bg, int fg, String dest) {
        LinearLayout tile=column();
        padded(tile,14,13,13,14);
        LinearLayout art=row();
        art.addView(new StudioArt.IconView(this,icon,fg,26),new LinearLayout.LayoutParams(dp(29),dp(29)));
        grow(art);
        art.addView(new StudioArt.IconView(this,"arrow",fg,18),new LinearLayout.LayoutParams(dp(21),dp(25)));
        add(tile,art);
        gap(tile,12);
        add(tile,title(heading,21,ink));
        gap(tile,4);
        add(tile,text(detail,12,muted));
        click(tile,bg,15,0,() -> open(dest));
        return tile;
    }

    private void tuner() {
        header(body,"调音器","在安静的地方，一次拉响一个音。");
        LinearLayout[] panels=split(body,panelWidth>=780,20);
        LinearLayout meter=box(panels[0],surface,15);
        LinearLayout label=row();
        weight(label,strong("当前音高",13,muted));
        label.addView(strong("A4 = "+aRef+" Hz",12,green));
        add(meter,label);
        gap(meter,7);
        pitchNote=center(digits("—",75,ink)); pitchNote.setMinHeight(dp(82));
        pitchNote.setContentDescription("当前音高，等待声音");
        add(meter,pitchNote);
        pitchDetail=center(text("等待琴声",13,muted)); add(meter,pitchDetail);
        gap(meter,12);
        gauge=new StudioArt.Gauge(this,dark?0xff987d6d:0xffa38c7c,green,greenBg,brick);
        meter.addView(gauge,new LinearLayout.LayoutParams(MATCH,dp(69)));
        pitchState=center(strong("打开麦克风开始调音",14,ink));
        pitchState.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(meter,pitchState);
        gap(meter,14);
        boolean listen=audio.listening();
        add(meter,button(listen?"停止聆听":"开始调音",listen?"stop":"mic",green,dark?0xff283522:Color.WHITE,() -> {
            if (audio.listening()) { audio.stopListening(); lastPitch=0; render(true); }
            else requestMic(MIC_TUNER);
        }));
        pitch(lastPitch);

        LinearLayout controls=panels[1];
        LinearLayout mode=row();
        weight(mode,title(chromatic?"半音调音":"选择空弦",22,ink));
        mode.addView(button(chromatic?"空弦模式":"切换半音",null,clay,ink,() -> {
            chromatic=!chromatic;
            prefs.edit().putBoolean("chromatic",chromatic).apply();
            render(true);
        }));
        add(controls,mode);
        gap(controls,8);
        LinearLayout strings=row();
        weight(strings,button("自动",null,target<0?greenBg:surface,target<0?green:ink,() -> chooseString(-1)));
        for (int i=0;i<4;i++) {
            gap(strings,7);
            int index=i;
            weight(strings,button(Repertoire.STRINGS[i],null,target==i?greenBg:surface,target==i?green:ink,() -> chooseString(index)));
        }
        if (!chromatic) add(controls,strings);
        else textBlock(controls,"自动识别最接近的音名，可检查音阶和按弦的音高。",13);
        gap(controls,14);
        LinearLayout references=box(controls,surface,13);
        LinearLayout refTitle=row();
        weight(refTitle,strong("听标准音",15,ink));
        boolean ref=audio.isPlaying("reference");
        if (ref) refTitle.addView( strong("播放中",12,green));
        add(references,refTitle);
        gap(references,8);
        LinearLayout sounds=row();
        for (int i=0;i<4;i++) {
            if (i>0) gap(sounds,7);
            int index=i;
            String name=Repertoire.name(Repertoire.OPEN_MIDI[i]);
            View tone=button(name,null,clay,ink,() -> {
                if (audio.isPlaying("reference") && referenceString==index) audio.stopPlayback();
                else {
                    referenceString=index;
                    lastPitch=0;
                    audio.reference(StudioAudio.frequency(Repertoire.OPEN_MIDI[index],aRef),false);
                }
                render(true);
            });
            tone.setContentDescription("播放 "+name+" 标准音");
            weight(sounds,tone);
        }
        add(references,sounds);
        gap(controls,10);
        add(controls,button("基准音 A4 · "+aRef+" Hz","settings",Color.TRANSPARENT,brick,this::tuningDialog));
        gap(controls,7);
        add(controls,text("指针向左表示偏低，向右表示偏高。需要调弦时，请家长或老师帮忙。",13,muted));
    }

    private int referenceString = -1;
    private void chooseString(int index) { target=index; render(true); }

    @Override public void pitch(float hz) {
        lastPitch=hz;
        if (pitchNote==null) return;
        if (hz<=0) {
            pitchNote.setText((target<0||chromatic) ? "—" : Repertoire.name(Repertoire.OPEN_MIDI[target]));
            pitchNote.setContentDescription("等待琴声");
            pitchDetail.setText(target<0||chromatic?"等待琴声":String.format(Locale.US,"目标 %.1f Hz",StudioAudio.frequency(Repertoire.OPEN_MIDI[target],aRef)));
            String message = audio.listening()?(chromatic?"正在聆听，请拉响一个音":"正在聆听，请拉响空弦"):"打开麦克风开始调音";
            if (!message.contentEquals(pitchState.getText())) pitchState.setText(message);
            pitchState.setTextColor(muted);
            gauge.update(false,0);
            return;
        }
        int chosen=target;
        if (chosen<0) {
            double distance=Double.MAX_VALUE;
            for(int i=0;i<Repertoire.OPEN_MIDI.length;i++){
                double delta=Math.abs(StudioAudio.cents(hz,StudioAudio.frequency(Repertoire.OPEN_MIDI[i],aRef)));
                if(delta<distance){distance=delta; chosen=i;}
            }
        }
        int nearest=Repertoire.nearest(hz,aRef);
        int note=chromatic ? nearest : Repertoire.OPEN_MIDI[chosen];
        float cents=(float)StudioAudio.cents(hz,StudioAudio.frequency(note,aRef));
        boolean valid=Math.abs(cents)<250;
        String message=!valid ? "听到 "+Repertoire.name(nearest)+"，请拉响 "+Repertoire.name(note)+" 弦"
                : Math.abs(cents)<=5 ? "音准了" : cents<0 ? "音偏低" : "音偏高";
        pitchNote.setText(Repertoire.name(note));
        pitchNote.setContentDescription((chromatic?"当前音高 ":"目标空弦 ")+Repertoire.name(note));
        pitchDetail.setText(valid?String.format(Locale.US,"%.1f Hz   ·   %+.0f 音分",hz,cents):String.format(Locale.US,"检测到 %.1f Hz",hz));
        if (!message.contentEquals(pitchState.getText())) pitchState.setText(message);
        pitchState.setTextColor(valid&&Math.abs(cents)<=5?green:ink);
        gauge.update(valid,cents);
    }

    @Override public void microphoneError() {
        lastPitch=0;
        render(true);
        flash("无法打开麦克风。请检查系统麦克风开关，或关闭其他录音应用后重试。");
    }

    private void requestMic(int request) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) micAllowed(request);
        else requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},request);
    }

    private void micAllowed(int request) {
        if (request==MIC_TUNER && page.equals("tuner")) { audio.listen(); render(true); }
        if (request==MIC_RECORD && page.equals("recordings")) startRecording();
    }

    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(request,permissions,results);
        if (results.length>0 && results[0]==PackageManager.PERMISSION_GRANTED) micAllowed(request);
        else new AlertDialog.Builder(this).setTitle("需要麦克风权限")
                .setMessage("麦克风只在调音或录音时使用。你可以在系统设置里打开权限。")
                .setPositiveButton("去设置",(d,w) -> startActivity(new Intent("android.settings.APPLICATION_DETAILS_SETTINGS",
                        Uri.fromParts("package",getPackageName(),null))))
                .setNegativeButton("稍后",null).show();
    }

    private void tuningDialog() {
        numberDialog("基准音 A4","设置为 430–450 Hz，默认 440 Hz",aRef,430,450,v -> {
            aRef=v;
            prefs.edit().putInt("aRef",aRef).apply();
            if (audio.isPlaying("reference")) audio.stopPlayback();
            render(true);
        });
    }

    private void metronome() {
        header(body,"节拍器","先把每一拍拉稳，再慢慢加速。");
        LinearLayout[] panels=split(body,panelWidth>=780,20);
        LinearLayout work=box(panels[0],surface,15);
        boolean playing=audio.isPlaying("metronome");
        LinearLayout readout=row();
        View less=iconButton("降低 1 BPM","minus",clay,brick,() -> setTempo(bpm-1,true));
        View more=iconButton("提高 1 BPM","plus",clay,brick,() -> setTempo(bpm+1,true));
        readout.addView(less,new LinearLayout.LayoutParams(dp(49),dp(49)));
        LinearLayout display=column();
        bpmView=center(digits(Integer.toString(bpm),77,ink));
        add(display,bpmView);
        add(display,center(strong("BPM · 每分钟拍数",12,muted)));
        action(display,() -> numberDialog("设置速度","范围为 30–250 BPM",bpm,30,250,v -> setTempo(v,true)));
        display.setContentDescription(bpm+" BPM，点击输入速度");
        weight(readout,display);
        readout.addView(more,new LinearLayout.LayoutParams(dp(49),dp(49)));
        add(work,readout);

        tempoDisplay=display;
        SeekBar seek=new SeekBar(this);
        tempoSlider=seek;
        seek.setMinimumHeight(dp(49));
        seek.setMax(220); seek.setProgress(bpm-30);
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(brick));
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(brick));
        seek.setContentDescription("节拍速度，30 到 250 BPM");
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int value,boolean user){ if(user) setTempo(value+30,false); }
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        });
        add(work,seek);
        LinearLayout beatStrip=row(); beatStrip.setGravity(Gravity.CENTER);
        beatStrip.setContentDescription(beats+" 拍，播放时亮起当前拍");
        beatDots=new StudioArt.PulseDot[beats];
        for (int i=0;i<beats;i++) {
            if(i>0) gap(beatStrip,Math.min(9,48/beats));
            boolean accented=accent&&(i==0||((beats==6||beats==9)&&i%3==0));
            StudioArt.PulseDot dot=new StudioArt.PulseDot(this,i+1,accented?peach:clay,accented?brick:muted,brick,onBrick);
            beatStrip.addView(dot,new LinearLayout.LayoutParams(dp(beats>7?21:32),dp(36)));
            beatDots[i]=dot;
        }
        add(work,beatStrip);
        beat(currentBeat);
        gap(work,16);
        add(work,button(playing?"停止节拍":"开始节拍",playing?"stop":"play",brick,onBrick,() -> {
            if (audio.isPlaying("metronome")) { audio.stopPlayback(); currentBeat=-1; }
            else { setPulse(); audio.metronome(); }
            render(true);
        }));
        gap(work,9);
        add(work,button("点按测速","hand",clay,ink,this::tapTempo));
        tapsLabel=center(text("",12,muted));
        tapsLabel.setPadding(0,dp(7),0,0);
        add(work,tapsLabel);
        updateTapStatus();

        LinearLayout config=panels[1];
        add(config,title("拍号与细分",22,ink));
        gap(config,12);
        add(config,choiceRow(new String[]{"2/4","3/4","4/4","6/8","9/8"},new int[]{2,3,4,6,9},beats,v -> {
            beats=v; currentBeat=-1; setPulse(); render(true);
        }));
        gap(config,12);
        add(config,choiceRow(new String[]{"一拍一下","八分细分","三连音","四等分"},new int[]{1,2,3,4},division,v -> {
            division=v; setPulse(); render(true);
        }));
        gap(config,12);
        LinearLayout sounds=box(config,surface,14);
        add(sounds,button(accent?"首拍重音  ·  开":"首拍重音  ·  关","check",accent?peach:clay,ink,() -> {
            accent=!accent; setPulse(); render(true);
        }));
        gap(sounds,13);
        LinearLayout volumeRow=row();
        weight(volumeRow,strong("节拍音量",14,ink));
        TextView volumeText=text(volume+"%",12,muted);
        volumeRow.addView(volumeText);
        add(sounds,volumeRow);
        SeekBar loudness=new SeekBar(this);
        loudness.setMax(100); loudness.setProgress(volume);
        loudness.setMinimumHeight(dp(48));
        loudness.setContentDescription("节拍器音量");
        loudness.setProgressTintList(android.content.res.ColorStateList.valueOf(brick));
        loudness.setThumbTintList(android.content.res.ColorStateList.valueOf(brick));
        loudness.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int value,boolean user){ if(user) { volume=value; volumeText.setText(value+"%"); setPulse(); } }
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        });
        add(sounds,loudness);
    }

    private void setPulse() {
        audio.pulse(bpm,beats,division,accent,volume);
        prefs.edit().putInt("tempo",bpm).putInt("beats",beats).putInt("division",division)
                .putBoolean("accent",accent).putInt("volume",volume).apply();
    }

    private void setTempo(int next,boolean redraw) {
        bpm=Math.max(30,Math.min(250,next));
        setPulse();
        if (redraw) render(true);
        else if(bpmView!=null) {
            bpmView.setText(String.format(Locale.ROOT,"%d",bpm));
            if (tempoSlider.getProgress()!=bpm-30) tempoSlider.setProgress(bpm-30);
            tempoDisplay.setContentDescription(bpm+" BPM，点击输入速度");
        }
    }

    private void tapTempo() {
        long now=SystemClock.elapsedRealtime(), delta=now-lastTap;
        lastTap=now;
        if(delta>2000) taps.clear();
        else if(delta>=240) { taps.add(delta); if(taps.size()>5) taps.remove(0); }
        if (!taps.isEmpty()) {
            long total=0;
            for (long time:taps) total+=time;
            setTempo(Math.round(60000f*taps.size()/total),false);
        }
        updateTapStatus();
    }

    private void updateTapStatus() {
        boolean fresh=lastTap>0 && SystemClock.elapsedRealtime()-lastTap<2000;
        tapsLabel.setVisibility(fresh?View.VISIBLE:View.GONE);
        if(fresh) tapsLabel.setText(getString(R.string.tap_sample_count,taps.size()+1));
    }

    @Override public void beat(int index) {
        currentBeat=index;
        if(beatDots==null) return;
        boolean playing=audio.isPlaying("metronome");
        for(int i=0;i<beatDots.length;i++) beatDots[i].active(i==index&&playing);
    }

    @Override public void playbackEnded() {
        currentBeat=-1;
        if (page.equals("rhythm") && rhythmStage==1) rhythmStage=2;
        if (foreground) render(true);
    }

    interface Picked { void choose(int value); }
    private View choiceRow(String[] labels,int[] values,int selected,Picked picked) {
        HorizontalScrollView scroll=new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout line=row();
        for(int i=0;i<labels.length;i++) {
            if(i>0) gap(line,8);
            int value=values[i];
            boolean active=selected==value;
            View choice=button(labels[i],null,active?peach:surface,active?brick:ink,() -> picked.choose(value));
            choice.setSelected(active);
            line.addView(choice,new LinearLayout.LayoutParams(WRAP,WRAP));
        }
        scroll.addView(line,new FrameLayout.LayoutParams(WRAP,WRAP));
        return scroll;
    }

    private void numberDialog(String title,String hint,int value,int min,int max,Picked choice) {
        EditText field=new EditText(this);
        field.setText(Integer.toString(value));
        field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        field.setSelectAllOnFocus(true);
        LinearLayout layout=column(); inset(layout,22,5); add(layout,field);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setMessage(hint).setView(layout)
                .setNegativeButton("取消",null).setPositiveButton("确定",null).create();
        dialog.setOnShowListener(x -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int next;
            try { next=Integer.parseInt(field.getText().toString()); }
            catch (NumberFormatException e) { field.setError("请输入数字"); return; }
            if (next<min||next>max) { field.setError("请输入 "+min+" 到 "+max); return; }
            dialog.dismiss();
            choice.choose(next);
        }));
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        field.requestFocus();
        dialog.show();
    }

    private void library() {
        LinearLayout headline=row();
        weight(headline,title("分级乐谱",34,ink));
        headline.addView(button("导入乐谱","import",peach,brick,this::pickScore));
        add(body,headline);
        gap(body,8);
        add(body,text("从空弦练习到经典组曲，也可导入 PDF 和 MIDI。",14,muted));
        gap(body,15);
        LinearLayout search=row();
        card(search,surface,14); padded(search,12,1,9,1);
        search.addView(new StudioArt.IconView(this,"search",muted,21),new LinearLayout.LayoutParams(dp(24),dp(48)));
        EditText field=new EditText(this);
        field.setSingleLine(true);
        field.setTextSize(14);
        field.setBackgroundColor(Color.TRANSPARENT);
        field.setTextColor(ink); field.setHintTextColor(muted);
        field.setHint("搜索曲名、作曲家或技巧");
        field.setText(query);
        field.setContentDescription("搜索乐谱");
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        field.setOnEditorActionListener((v,id,event) -> {
            if(id!=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) return false;
            ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(field.getWindowToken(),0);
            field.clearFocus();
            return true;
        });
        weight(search,field);
        add(body,search);
        gap(body,9);
        add(body,choiceRow(new String[]{"全部","启蒙","初级","中级","进阶","高级","我的导入"},
                new int[]{-1,0,1,2,3,4,Repertoire.IMPORTED},level,v -> { level=v; render(true); }));
        gap(body,6);
        LinearLayout control=row();
        weight(control,strong("曲库",16,ink));
        View favorite=button("仅看收藏",favoritesOnly?"starfill":"star",favoritesOnly?peach:Color.TRANSPARENT,brick,() -> {
            favoritesOnly=!favoritesOnly; render(true);
        });
        favorite.setSelected(favoritesOnly);
        control.addView(favorite);
        add(body,control);
        LinearLayout list=column();
        add(body,list);
        fillLibrary(list);
        body.setFocusableInTouchMode(true);
        body.requestFocus();
        field.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            public void onTextChanged(CharSequence s,int st,int before,int count){ query=s.toString(); fillLibrary(list); }
            public void afterTextChanged(Editable e){}
        });
        if (importing) flash("正在打开并保存乐谱…");
    }

    private void fillLibrary(LinearLayout list) {
        list.removeAllViews();
        String match=query.trim().toLowerCase(Locale.ROOT);
        Set<String> saved=favorites();
        List<Repertoire.Score> whole=allScores();
        boolean empty=true;
        for (int i=0;i<=Repertoire.IMPORTED;i++) {
            if (level!=-1&&level!=i) continue;
            ArrayList<Repertoire.Score> shown=new ArrayList<>();
            for(Repertoire.Score score : whole) {
                String searchable=(score.title()+" "+score.author()+" "+score.skill()).toLowerCase(Locale.ROOT);
                if (score.level()==i && (!favoritesOnly||saved.contains(score.id())) && searchable.contains(match))
                    shown.add(score);
            }
            if(shown.isEmpty()) continue;
            if (!empty) gap(list,16);
            empty=false;
            LinearLayout rank=row();
            weight(rank,strong(i==Repertoire.IMPORTED?"我的导入":Repertoire.LEVELS[i]+" · "+Repertoire.SKILLS[i],13,muted));
            rank.addView(text(shown.size()+" 首",12,muted));
            padded(rank,2,6,2,9);
            add(list,rank);
            LinearLayout group=box(list,surface,4);
            for(int n=0;n<shown.size();n++) {
                if(n>0) divider(group);
                Repertoire.Score item=shown.get(n);
                String kind=item.isPdf()?"PDF":item.skill();
                add(group,linkRow(item.title(),item.author()+" · "+kind,
                        saved.contains(item.id())?"starfill":"note",i==0?greenBg:clay,i==0?green:brick,() -> openScore(item)));
            }
        }
        if(empty) {
            LinearLayout card=box(list,surface,18);
            add(card,strong(favoritesOnly?"没有符合条件的收藏":"没有找到乐谱",16,ink));
            gap(card,8);
            add(card,text(level==Repertoire.IMPORTED?"点「导入乐谱」添加 PDF 或 MIDI。":"试试不同的等级或搜索词。",14,muted));
        }
    }

    private Set<String> favorites() { return new TreeSet<>(prefs.getStringSet("favorites",java.util.Collections.emptySet())); }
    private List<Repertoire.Score> allScores() {
        List<Repertoire.Score> scores=new ArrayList<>(Repertoire.SCORES);
        for (String key : new String[]{"pdfs","midis"}) {
            JSONArray imports=stored(key);
            for(int i=imports.length()-1;i>=0;i--) {
                JSONObject obj=imports.optJSONObject(i);
                if(obj==null) continue;
                String id=obj.optString("id"), name=obj.optString("name");
                if(key.equals("midis") && midiFile(id).isFile()) scores.add(Repertoire.midi(id,name));
                if(key.equals("pdfs") && pdfFile(id).isFile())
                    scores.add(Repertoire.pdf(id,name,"本机导入",Repertoire.IMPORTED,"",
                            "可翻页和放大缩小。会记住上次停留的页码。",id));
            }
        }
        return scores;
    }

    private Repertoire.Score findScore(String id) {
        for (Repertoire.Score s:allScores()) if(s.id().equals(id)) return s;
        return null;
    }

    private void openScore(Repertoire.Score score) {
        if(score==null) return;
        scoreId=score.id();
        pdfPage=prefs.getInt("page-"+scoreId,0);
        zoom=0;
        loop=false;
        loopStart=1;
        loopEnd=Math.min(4,score.bars().size());
        playBpm=score.bpm();
        open("score");
    }

    private void score() {
        Repertoire.Score item=findScore(scoreId);
        if(item==null) {
            header(body,"找不到乐谱","这份乐谱可能已从本机移除。");
            add(body,button("返回曲库","book",brick,onBrick,() -> open("library")));
            return;
        }
        LinearLayout heading=row();
        weight(heading,title(item.title(),30,ink));
        Set<String> saved=favorites();
        boolean starred=saved.contains(scoreId);
        heading.addView(iconButton(starred?"取消收藏":"收藏乐谱",starred?"starfill":"star",peach,brick,() -> {
            if(!saved.add(item.id())) saved.remove(item.id());
            prefs.edit().putStringSet("favorites",saved).apply();
            render(true);
        }),new LinearLayout.LayoutParams(dp(48),dp(48)));
        add(body,heading);
        gap(body,5);
        String detail = item.level()==Repertoire.IMPORTED ? (item.isMidi()?"MIDI":"PDF")
                : Repertoire.LEVELS[item.level()] + "  /  " + item.skill();
        add(body,text(item.author()+"  ·  "+detail,13,muted));
        gap(body,17);
        List<Repertoire.Movement> movements=Repertoire.movements(item.id());
        if (item.isMidi() || !movements.isEmpty()) midiControls(item,movements);
        if (item.isPdf()) pdfScore(item);
        else if (item.isMidi())
            add(body,button("移除此 MIDI","trash",Color.TRANSPARENT,brick,() -> deleteImportedScore(item)));
        else liveScore(item);
    }

    private void liveScore(Repertoire.Score score) {
        LinearLayout controls=box(body,surface,12);
        playbackControls(controls,true);
        gap(controls,8);
        LinearLayout secondary=row();
        weight(secondary,button(loop?"循环 "+loopStart+"–"+loopEnd+" 小节":"选择循环小节","repeat",loop?peach:clay,loop?brick:ink,
                () -> loopDialog(score)));
        gap(secondary,8);
        secondary.addView(iconButton("缩小谱面","minus",clay,muted,() -> setZoom(zoom-1,true)),new LinearLayout.LayoutParams(dp(48),dp(48)));
        gap(secondary,8);
        secondary.addView(iconButton("放大谱面","plus",clay,muted,() -> setZoom(zoom+1,true)),new LinearLayout.LayoutParams(dp(48),dp(48)));
        add(controls,secondary);
        gap(body,13);
        scoreStaff=staff(score,loop?loopStart-1:-1,loop?loopEnd-1:-1,false,zoom);
        scoreStaff.playingBar(currentScoreBar,brick);
        add(body,scoreStaff);
        try {
            int first=loop?loopStart-1:0, end=loop?loopEnd:score.bars().size();
            String key=score.id()+"/"+first+"/"+end+"/"+playBpm+"/"+aRef;
            if (!key.equals(scoreSource)) preview=ScoreTimeline.create(score,first,end,playBpm,aRef);
            loadScore(key,null,null,preview.midi,loop);
        } catch (IOException e) {
            scorePlaybackFailed=true;
        }
        practiceTip(score.tip());
    }

    private void midiControls(Repertoire.Score item,List<Repertoire.Movement> movements) {
        LinearLayout controls=box(body,surface,12);
        File localFile=item.isMidi()?midiFile(item.id()):null;
        String asset=null;
        if (!movements.isEmpty()) {
            String preference="movement-"+item.id();
            int selected=Math.max(0, Math.min(movements.size()-1,prefs.getInt(preference,0)));
            asset=movements.get(selected).asset();
            CharSequence[] labels=new CharSequence[movements.size()];
            for (int i=0;i<labels.length;i++) labels[i]=movements.get(i).title();
            add(controls,button("乐章 · "+labels[selected],"note",clay,ink,() -> {
                new AlertDialog.Builder(this).setTitle("选择 MIDI 乐章")
                        .setSingleChoiceItems(labels,selected,(dialog,index) -> {
                            dialog.dismiss();
                            if (selected==index) return;
                            pdfPage=movements.get(index).pdfPage();
                            prefs.edit().putInt(preference,index).putInt("page-"+item.id(),pdfPage).apply();
                            closeScorePlayer(0,midiPlayer.playing());
                            render(false);
                        }).setNegativeButton("取消",null).show();
            }));
            gap(controls,8);
        }
        playbackControls(controls,false);
        loadScore(item.id()+"/"+asset,asset,localFile,null,false);
        gap(body,12);
    }

    private void playbackControls(LinearLayout controls,boolean builtIn) {
        builtInPlayback=builtIn;

        LinearLayout transport=row();
        FrameLayout playPause=new FrameLayout(this);
        midiPlay=button(builtIn?"试听乐谱":"播放 MIDI","play",brick,onBrick,this::toggleScore);
        midiPause=button(builtIn?"暂停试听":"暂停 MIDI","pause",brick,onBrick,this::toggleScore);
        playPause.addView(midiPlay,new FrameLayout.LayoutParams(MATCH,WRAP));
        playPause.addView(midiPause,new FrameLayout.LayoutParams(MATCH,WRAP));
        weight(transport,playPause);
        gap(transport,8);
        midiReplay=iconButton("回到开头","rewind",clay,ink,() -> midiPlayer.seek(0));
        transport.addView(midiReplay,new LinearLayout.LayoutParams(dp(48),dp(48)));
        gap(transport,8);
        midiSpeed=button(builtIn?scoreBpmLabel():midiSpeedLabel(),null,clay,ink,
                builtIn?this::scoreTempoDialog:this::midiSpeedDialog);
        transport.addView(midiSpeed);
        add(controls,transport);
        midiProgress=new SeekBar(this);
        midiProgress.setMinimumHeight(dp(48));
        midiProgress.setContentDescription(builtIn?"乐谱播放进度":"MIDI 播放进度");
        midiProgress.setProgressTintList(ColorStateList.valueOf(brick));
        midiProgress.setThumbTintList(ColorStateList.valueOf(brick));
        midiProgress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) { scrubbingMidi=true; }
            @Override public void onProgressChanged(SeekBar bar,int progress,boolean fromUser) {
                if (!fromUser) return;
                showMidiTime(progress);
                showFingering(progress,false);
                if (!scrubbingMidi) midiPlayer.seek(progress);
            }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                scrubbingMidi=false;
                midiPlayer.seek(bar.getProgress());
            }
        });
        addFingerboard(midiProgress);
        updateMidiControls();
    }

    private void updateMidiControls() {
        if (midiProgress==null) return;
        boolean playing=midiPlayer.playing(), loading=midiPlayer.loading(), ready=midiPlayer.duration()>0;
        midiPlay.setVisibility(playing?View.GONE:View.VISIBLE);
        midiPause.setVisibility(playing?View.VISIBLE:View.GONE);
        buttonLabel(midiPlay,loading?"正在打开…":scorePlaybackFailed?"重试":
                builtInPlayback?"试听乐谱":"播放 MIDI");
        quickPlay.setVisibility(ready && !playing?View.VISIBLE:View.GONE);
        quickPause.setVisibility(playing?View.VISIBLE:View.GONE);
        midiPlay.setEnabled(!loading);
        midiPlay.setAlpha(loading?.6f:1f);
        midiReplay.setEnabled(ready);
        midiReplay.setAlpha(ready?1f:.45f);
        if (!builtInPlayback) {
            buttonLabel(midiSpeed,midiSpeedLabel());
            midiSpeed.setContentDescription(getString(R.string.score_midi_speed_accessibility,midiSpeedLabel()));
        }
        midiProgress.setEnabled(ready);
        midiProgress.setMax(Math.max(1,midiPlayer.duration()));
        updateMidiProgress();
    }

    private String midiSpeedLabel() {
        float rate=midiPlayer.speed();
        return getString(R.string.score_midi_speed,rate==1f?"1":Float.toString(rate));
    }

    private void midiSpeedDialog() {
        float[] rates={.5f,.75f,1f,1.25f};
        CharSequence[] labels={"0.5×","0.75×","1× 原速","1.25×"};
        int selected=2;
        for (int i=0;i<rates.length;i++) if (rates[i]==midiPlayer.speed()) selected=i;
        new AlertDialog.Builder(this).setTitle("MIDI 播放速度")
                .setSingleChoiceItems(labels,selected,(dialog,index) -> {
                    dialog.dismiss();
                    midiPlayer.speed(rates[index]);
                }).setNegativeButton("取消",null).show();
    }

    private void updateMidiProgress() {
        handler.removeCallbacks(followPlayback);
        if (midiProgress==null) return;
        boolean playing=midiPlayer.playing();
        if (!scrubbingMidi) {
            int position=midiPlayer.position();
            if (midiProgress.getProgress()/1000!=position/1000) midiProgress.setProgress(position);
            showMidiTime(position);
            showFingering(position,playing);
            if (builtInPlayback && preview!=null && scoreStaff!=null && midiPlayer.duration()>0) {
                int current=preview.barAt(position);
                if (currentScoreBar!=current || !playing) {
                    currentScoreBar=current;
                    scoreStaff.playingBar(current,brick);
                    if (playing) scoreStaff.revealBar(current);
                }
                String label=playing?getString(R.string.score_playing_bar,current+1):"乐谱速查";
                if (!label.contentEquals(scorePosition.getText())) scorePosition.setText(label);
            }
        }
        if (playing) handler.postDelayed(followPlayback,45);
    }

    private void showMidiTime(int position) {
        int total=midiPlayer.duration();
        String label=getString(R.string.score_midi_time,duration(position,false),total>0?duration(total,false):"--:--");
        if (!label.contentEquals(midiTime.getText())) midiTime.setText(label);
    }

    private String scoreBpmLabel() {
        return getString(R.string.score_bpm,playBpm);
    }

    private void scoreTempoDialog() {
        Repertoire.Score item=findScore(scoreId);
        if(item==null) return;
        numberDialog("试听速度","每分钟 "+(item.unit()==8?"八分":"四分")+"音符数量",playBpm,30,250,v -> {
            if (v==playBpm) return;
            int position=(int)(midiPlayer.position()*(double)playBpm/v);
            playBpm=v;
            reloadScore(position);
        });
    }

    private void toggleScore() {
        if (scorePlaybackFailed) {
            closeScorePlayer(0,true);
            render(true);
            return;
        }
        if (!midiPlayer.playing() && midiPlayer.duration()>0) {
            audio.stop();
            if(metronomeShortcut!=null) metronomeShortcut.setVisibility(View.GONE);
        }
        midiPlayer.toggle();
    }

    private void closeScorePlayer(int position,boolean autoplay) {
        midiPlayer.close();
        handler.removeCallbacks(followPlayback);
        scoreSource=null;
        midiNotes=null;
        fingeringUnavailable=false;
        currentScoreBar=-1;
        scorePlaybackFailed=false;
        pendingScorePosition=position;
        scoreAutoplay=autoplay;
    }

    private void reloadScore(int position) {
        closeScorePlayer(position,midiPlayer.playing() || scoreAutoplay);
        render(true);
    }

    private void loadScore(String key,String asset,File file,byte[] generated,boolean repeat) {
        if (key.equals(scoreSource)) {
            updateMidiControls();
            return;
        }
        scoreSource=key;
        midiNotes=null;
        fingeringUnavailable=false;
        int position=pendingScorePosition;
        pendingScorePosition=0;
        boolean autoplay=scoreAutoplay;
        scoreAutoplay=false;
        midiPlayer.open(this,asset,file,generated,repeat,autoplay,position);
        new Thread(() -> {
            MidiNotes timeline=null;
            try(InputStream input=generated!=null?new ByteArrayInputStream(generated):
                    file!=null?new FileInputStream(file):getAssets().open(asset)) {
                timeline=MidiNotes.read(input);
            } catch(IOException ignored) {
                // The Android player can still play some files whose timing the fingerboard cannot follow.
            }
            MidiNotes result=timeline;
            runOnUiThread(() -> {
                if (isDestroyed() || !key.equals(scoreSource)) return;
                midiNotes=result;
                fingeringUnavailable=result==null;
                updateMidiProgress();
            });
        },"Read MIDI fingering").start();
    }

    private void addFingerboard(SeekBar progress) {
        boolean pinned=getResources().getConfiguration().screenHeightDp>=420;
        LinearLayout panel=box(pinned?playbackDock:body,surface,10);
        if (pinned) {
            LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)panel.getLayoutParams();
            lp.gravity=Gravity.CENTER_HORIZONTAL;
            lp.width=dp(Math.max(200,panelWidth-(wide?48:36)));
            lp.bottomMargin=dp(6);
            panel.setLayoutParams(lp);
        } else gap(body,8);
        LinearLayout status=row();
        weight(status,strong("四弦指法参考",13,ink));
        midiTime=text("",13,muted);
        status.addView(midiTime);
        add(panel,status);
        add(panel,progress);
        fingerboard=new CelloFingerboard(this,ink,muted,dark?0xff8a7165:0xffa59083,brick,onBrick);
        panel.addView(fingerboard,new LinearLayout.LayoutParams(MATCH,dp(82)));
        fingeringLabel=text("播放时显示弦和左手指位",12,muted);
        fingeringLabel.setLines(wide?1:2);
        fingeringLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
        add(panel,fingeringLabel);
    }

    private void showFingering(int position,boolean animate) {
        if(fingerboard==null) return;
        int[] pitches=midiNotes==null?MidiNotes.SILENCE:midiNotes.at(position);
        String label=fingerboard.show(pitches,animate);
        if (fingeringUnavailable) label="此文件可播放，暂无同步指法";
        else if (label!=null && label.isEmpty()) label="等待下一个音";
        if (label!=null && !label.contentEquals(fingeringLabel.getText())) fingeringLabel.setText(label);
    }

    private void sequence(String kind,List<Repertoire.Note> notes,int bpm,boolean repeat) {
        double[] frequencies=new double[notes.size()], durations=new double[notes.size()];
        for (int i=0;i<notes.size();i++) {
            Repertoire.Note n=notes.get(i);
            frequencies[i]=n.midi()<0?0:StudioAudio.frequency(n.midi(),aRef);
            durations[i]=60.0*n.length()/bpm;
        }
        audio.sequence(kind,frequencies,durations,repeat,false);
    }

    private void loopDialog(Repertoire.Score item) {
        int max=item.bars().size();
        LinearLayout fields=column(); inset(fields,24,4);
        EditText start=loopField(fields,"开始小节",loopStart);
        EditText end=loopField(fields,"结束小节",loopEnd);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("练习指定小节")
                .setMessage("选择第 1 到 "+max+" 小节之间的一段。")
                .setView(fields).setNegativeButton("取消",null)
                .setNeutralButton("关闭循环",(d,w) -> {
                    loop=false;
                    reloadScore(0);
                })
                .setPositiveButton("开启循环",null).create();
        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(ok -> {
            int a=readNumber(start), b=readNumber(end);
            if(a<1||a>max){start.setError("填写 1 到 "+max);return;}
            if(b<a||b>max){end.setError("填写 "+a+" 到 "+max);return;}
            loop=true; loopStart=a; loopEnd=b;
            dialog.dismiss();
            reloadScore(0);
        }));
        dialog.show();
    }

    private EditText loopField(LinearLayout fields,String description,int value) {
        add(fields,text(description,14,ink));
        EditText edit=new EditText(this);
        edit.setTextColor(ink);
        edit.setContentDescription(description); edit.setText(Integer.toString(value));
        edit.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        edit.setSelectAllOnFocus(true);
        add(fields,edit);
        return edit;
    }

    private int readNumber(EditText field) {
        try { return Integer.parseInt(field.getText().toString()); }
        catch(NumberFormatException e) { return -1; }
    }

    private void practiceTip(String message) {
        gap(body,14);
        LinearLayout tip=box(body,clay,14);
        add(tip,strong("怎么练",14,ink));
        gap(tip,6);
        TextView info=text(message,14,muted); info.setLineSpacing(dp(4),1); add(tip,info);
    }

    private void setZoom(int value,boolean keep) {
        int newZoom=Math.max(0,Math.min(2,value));
        if(newZoom!=zoom) { zoom=newZoom; render(keep); }
    }

    private File pdfFile(String name) { return new File(getFilesDir(),"scores/"+name+".pdf"); }
    private File midiFile(String name) { return new File(getFilesDir(),"scores/"+name+".mid"); }
    private File ensurePdf(Repertoire.Score item) throws IOException {
        File file=pdfFile(item.id());
        if (!file.isFile() && !item.isImported()) {
            File dir=file.getParentFile();
            if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory()) throw new IOException();
            File temporary=File.createTempFile("asset-",".pdf",dir);
            try {
                try(InputStream content=getAssets().open("scores/"+item.pdf())) { copy(content,temporary); }
                if(!temporary.renameTo(file)) throw new IOException();
            } finally { temporary.delete(); }
        }
        return file;
    }

    private static void copy(InputStream input,File file) throws IOException {
        if(input==null) throw new IOException();
        try(FileOutputStream out=new FileOutputStream(file)) {
            byte[] chunk=new byte[32768];
            int count, size=0;
            while((count=input.read(chunk))!=-1) {
                size+=count;
                if(size>50*1024*1024) throw new IOException("large");
                out.write(chunk,0,count);
            }
        }
    }

    private void pdfScore(Repertoire.Score item) {
        LinearLayout loader=box(body,surface,15);
        add(loader,text("正在打开乐谱…",14,muted));
        final LinearLayout owner=body;
        final int wantedPage=pdfPage, wantedZoom=zoom;
        final int baseWidth=Math.min(920,Math.max(260,panelWidth-(wide?48:36)));
        new Thread(() -> {
            try(PdfRenderer reader=new PdfRenderer(ParcelFileDescriptor.open(ensurePdf(item),ParcelFileDescriptor.MODE_READ_ONLY))) {
                int total=reader.getPageCount();
                int index=Math.max(0,Math.min(wantedPage,total-1));
                try(PdfRenderer.Page pdf=reader.openPage(index)) {
                    int displayWidth=(int)(baseWidth*(1+.28*wantedZoom));
                    float ratio=(float)pdf.getHeight()/pdf.getWidth();
                    int bitmapWidth=Math.max(1,Math.min(Math.min(1850,dp(displayWidth)),(int)(2650/ratio)));
                    Bitmap rendered=Bitmap.createBitmap(bitmapWidth,Math.max(1,(int)(bitmapWidth*ratio)),Bitmap.Config.ARGB_8888);
                    rendered.eraseColor(Color.WHITE);
                    pdf.render(rendered,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    runOnUiThread(() -> {
                        if(owner!=body||isDestroyed()) { rendered.recycle(); return; }
                        pdfPage=index;
                        loader.setVisibility(View.GONE);
                        pdfControls(owner,item,total,displayWidth,ratio,rendered);
                    });
                }
            } catch(IOException|RuntimeException e) {
                runOnUiThread(() -> {
                    if(owner!=body||isDestroyed()) return;
                    loader.removeAllViews();
                    add(loader,text("无法打开这份乐谱。请检查是否为有效且未加密的 PDF。",14,ink));
                    if(item.isImported()) add(loader,button("移除此 PDF","trash",clay,brick,() -> deleteImportedScore(item)));
                });
            }
        },"Read score PDF").start();
    }

    private void pdfControls(LinearLayout owner,Repertoire.Score item,int count,int displayWidth,float ratio,Bitmap bitmap) {
        LinearLayout tools=row();
        View previous=iconButton("上一页","back",clay,ink,() -> turnPage(item,-1,count));
        previous.setEnabled(pdfPage>0); previous.setAlpha(pdfPage>0?1:.38f);
        tools.addView(previous,new LinearLayout.LayoutParams(dp(48),dp(48)));
        gap(tools,8);
        View next=iconButton("下一页","arrow",clay,ink,() -> turnPage(item,1,count));
        next.setEnabled(pdfPage<count-1); next.setAlpha(pdfPage<count-1?1:.38f);
        tools.addView(next,new LinearLayout.LayoutParams(dp(48),dp(48)));
        weight(tools,button((pdfPage+1)+"/"+count,null,surface,ink,() -> numberDialog("跳到指定页","共 "+count+" 页",pdfPage+1,1,count,v ->
            turnPage(item,v-pdfPage-1,count))));
        tools.addView(iconButton("缩小 PDF","minus",clay,ink,() -> setZoom(zoom-1,false)),new LinearLayout.LayoutParams(dp(48),dp(48)));
        gap(tools,8);
        tools.addView(iconButton("放大 PDF","plus",clay,ink,() -> setZoom(zoom+1,false)),new LinearLayout.LayoutParams(dp(48),dp(48)));
        add(owner,tools);
        gap(owner,10);
        HorizontalScrollView pan=new HorizontalScrollView(this);
        pan.setFillViewport(true);
        FrameLayout imageArea=new FrameLayout(this);
        ImageView image=new ImageView(this);
        image.setImageBitmap(bitmap); image.setScaleType(ImageView.ScaleType.FIT_XY);
        image.setContentDescription(item.title()+"，第 "+(pdfPage+1)+" 页");
        if (dark) {
            ColorMatrixColorFilter nightPaper = pdfNightPaper();
            Switch paperMode = new Switch(this);
            paperMode.setText("夜读纸面");
            paperMode.setTextColor(ink);
            paperMode.setMinimumHeight(dp(48));
            padded(paperMode,12,4,12,4);
            card(paperMode,surface,13);
            boolean enabled = prefs.getBoolean(PDF_NIGHT_KEY,true);
            paperMode.setChecked(enabled);
            if (enabled) image.setColorFilter(nightPaper);
            paperMode.setOnCheckedChangeListener((button,checked) -> {
                image.setColorFilter(checked ? nightPaper : null);
                prefs.edit().putBoolean(PDF_NIGHT_KEY,checked).apply();
            });
            add(owner,paperMode);
            gap(owner,10);
        }
        imageArea.addView(image,new FrameLayout.LayoutParams(dp(displayWidth),dp(Math.min(3200,displayWidth*ratio)),Gravity.CENTER_HORIZONTAL));
        pan.addView(imageArea,new FrameLayout.LayoutParams(WRAP,WRAP));
        add(owner,pan);
        practiceTip(item.tip());
        if(item.isImported()) add(owner,button("移除此 PDF","trash",Color.TRANSPARENT,brick,() -> deleteImportedScore(item)));
    }

    private ColorMatrixColorFilter pdfNightPaper() {
        int nightPaper = 0xff2a221e;
        int[] foreground = {Color.red(ink), Color.green(ink), Color.blue(ink)};
        int[] background = {Color.red(nightPaper), Color.green(nightPaper), Color.blue(nightPaper)};
        float[] matrix = new float[20];
        for (int channel = 0; channel < 3; channel++) {
            float slope = (background[channel]-foreground[channel])/255f;
            int row = channel*5;
            matrix[row] = slope*.2126f;
            matrix[row+1] = slope*.7152f;
            matrix[row+2] = slope*.0722f;
            matrix[row+4] = foreground[channel];
        }
        matrix[18] = 1;
        return new ColorMatrixColorFilter(matrix);
    }

    private void turnPage(Repertoire.Score item,int delta,int total) {
        pdfPage=Math.max(0,Math.min(total-1,pdfPage+delta));
        prefs.edit().putInt("page-"+item.id(),pdfPage).apply();
        render(false);
    }

    private void pickScore() {
        if (importing) return;
        Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.setType("*/*");
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{
                "application/pdf","audio/midi","audio/x-midi","application/midi","application/x-midi",
                "application/octet-stream"
        });
        try { startActivityForResult(pick,PICK_SCORE); }
        catch(android.content.ActivityNotFoundException e){ flash("找不到系统文件选择器。"); }
    }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null) return;
        if(request==EXPORT_RECORDING) { exportRecording(data.getData(),exportFile); return; }
        if(request!=PICK_SCORE) return;
        importing=true;
        flash("正在打开并保存乐谱…");
        Uri uri=data.getData();
        new Thread(() -> importScore(uri),"Import score file").start();
    }

    private void importScore(Uri uri) {
        File temporary=null;
        try {
            File dir=new File(getFilesDir(),"scores");
            if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory()) throw new IOException();
            String name="导入的乐谱";
            try(Cursor cursor=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
                if(cursor!=null && cursor.moveToFirst() && cursor.getString(0)!=null)
                    name=cursor.getString(0).replaceFirst("(?i)\\.(pdf|mid|midi)$","").trim();
            }
            if(name.isEmpty()) name="导入的乐谱";
            if(name.length()>120) name=name.substring(0,120);
            temporary=File.createTempFile("import-",".tmp",dir);
            try(InputStream input=getContentResolver().openInputStream(uri)) { copy(input,temporary); }
            boolean midi;
            try(FileInputStream input=new FileInputStream(temporary)) {
                midi=input.read()=='M' && input.read()=='T' && input.read()=='h' && input.read()=='d';
            }
            if(midi) requirePlayableMidi(temporary);
            else {
                try(PdfRenderer reader=new PdfRenderer(ParcelFileDescriptor.open(temporary,ParcelFileDescriptor.MODE_READ_ONLY))) {
                    if(reader.getPageCount()<1) throw new IOException();
                }
            }
            String id=(midi?"midi-":"local-")+UUID.randomUUID();
            JSONObject entry=new JSONObject().put("id",id).put("name",name);
            if (!temporary.renameTo(midi?midiFile(id):pdfFile(id))) throw new IOException();
            runOnUiThread(() -> {
                importing=false;
                append(midi?"midis":"pdfs",entry);
                if(isDestroyed()) return;
                if(page.equals("library")) {
                    level=Repertoire.IMPORTED; query=""; favoritesOnly=false;
                    openScore(findScore(id));
                } else flash("乐谱已保存到「我的导入」。");
            });
        } catch(Exception e) {
            runOnUiThread(() -> {
                importing=false;
                if(!isDestroyed()) flash("导入失败。请选择有效的 .mid、.midi 或未加密的 PDF（最大 50 MB）。");
            });
        } finally {
            if(temporary!=null) temporary.delete();
        }
    }

    private void requirePlayableMidi(File file) throws IOException {
        MediaPlayer probe=new MediaPlayer();
        try (FileInputStream input=new FileInputStream(file)) {
            probe.setDataSource(input.getFD());
            probe.prepare();
            if(probe.getDuration()<=0) throw new IOException();
        } finally {
            probe.release();
        }
    }

    private void deleteImportedScore(Repertoire.Score item) {
        new AlertDialog.Builder(this).setTitle("移除这份乐谱？")
                .setMessage("会删除 App 内保存的副本。")
                .setNegativeButton("取消",null)
                .setPositiveButton("移除",(d,w) -> {
                    boolean midi=item.isMidi();
                    File file=midi?midiFile(item.id()):pdfFile(item.id());
                    if(file.exists()&&!file.delete()) { flash("无法删除这份乐谱，请重试。"); return; }
                    removeStored(midi?"midis":"pdfs",item.id());
                    Set<String> saved=favorites(); saved.remove(item.id());
                    prefs.edit().putStringSet("favorites",saved).remove("page-"+item.id()).apply();
                    open("library");
                    flash("已移除乐谱。");
                }).show();
    }

    private void timer() {
        header(body,"练琴计时","咪猪头，今天就练到比昨天熟悉一点。");
        LinearLayout[] panels=split(body,panelWidth>=780,20);
        LinearLayout clock=box(panels[0],surface,16);
        timerView=center(digits(duration(remainingTime(),true),78,ink));
        add(clock,timerView);
        gap(clock,3);
        add(clock,center(text(finishAt!=0?"练习中":startedAt>0?"已暂停":"准备好了就开始",13,muted)));
        gap(clock,18);
        LinearLayout tools=row();
        weight(tools,button(finishAt==0?(startedAt>0?"继续":"开始"):"暂停",finishAt==0?"play":"pause",brick,onBrick,() -> {
            if(finishAt!=0) {
                remaining=remainingTime();
                finishAt=0;
            } else {
                if(remaining<=0) remaining=planMinutes*60000L;
                if(startedAt==0) startedAt=System.currentTimeMillis();
                finishAt=SystemClock.elapsedRealtime()+remaining;
            }
            checkpointTimer();
            render(true);
        }));
        gap(tools,8);
        weight(tools,button(startedAt==0?"重置":"结束并记录",startedAt==0?null:"check",peach,brick,() -> {
            if (startedAt>0) finishTimer(false);
            else { remaining=planMinutes*60000L; render(true); }
        }));
        add(clock,tools);

        LinearLayout settings=panels[1];
        add(settings,title("练习时长",22,ink));
        gap(settings,10);
        add(settings,choiceRow(new String[]{"5 分钟","10 分钟","15 分钟","20 分钟","30 分钟"},
                new int[]{5,10,15,20,30},planMinutes,v -> {
                    if(startedAt>0) { flash("请先结束这次练习，再改时长。"); return; }
                    planMinutes=v;
                    remaining=planMinutes*60000L;
                    prefs.edit().putInt("planMinutes",v).apply();
                    checkpointTimer();
                    render(true);
                }));
        section(settings,"练琴顺序");
        LinearLayout instructions=box(settings,surface,16);
        for(int i=0;i<CHECKS.length;i++) {
            if(i>0) { gap(instructions,9); divider(instructions); gap(instructions,9); }
            add(instructions,text((i+1)+".  "+CHECKS[i],14,ink));
        }
        gap(settings,12);
        add(settings,button("打开练习记录","log",clay,ink,() -> open("journal")));
    }

    private void restoreTimer() {
        remaining=prefs.getLong("timerRemaining",planMinutes*60000L);
        finishAt=prefs.getLong("timerFinish",0);
        startedAt=prefs.getLong("timerStarted",0);
        if(finishAt!=0 && SystemClock.elapsedRealtime()<prefs.getLong("timerCheckpoint",0)) {
            long wallTime=prefs.getLong("timerWall",System.currentTimeMillis())-System.currentTimeMillis();
            finishAt=SystemClock.elapsedRealtime()+Math.max(0,Math.min(remaining,wallTime));
        }
    }

    private void checkpointTimer() {
        SharedPreferences.Editor edit=prefs.edit().putLong("timerRemaining",remaining)
                .putLong("timerStarted",startedAt).putLong("timerFinish",finishAt)
                .putLong("timerCheckpoint",SystemClock.elapsedRealtime());
        if(finishAt!=0) edit.putLong("timerWall",System.currentTimeMillis()+remainingTime());
        else edit.remove("timerWall");
        edit.apply();
    }

    private long remainingTime() {
        return finishAt==0 ? remaining : Math.max(0,finishAt-SystemClock.elapsedRealtime());
    }

    private void finishTimer(boolean completed) {
        long used=planMinutes*60000L-remainingTime();
        finishAt=0; startedAt=0; remaining=planMinutes*60000L;
        boolean saved=used>=1000;
        if(saved) addRecord("",used);
        checkpointTimer();
        if (foreground) {
            render(true);
            if (completed) {
                if (!audio.isPlaying("metronome") && !audio.listening() && recorder==null && player==null)
                    audio.sequence("done",new double[]{523.25,659.25},new double[]{.22,.42},false,true);
                flash("时间到！这次练习已记下。");
            } else flash(saved?"这次练习已记下。":"从开始计时到结束不足一秒。");
        }
    }

    private void addRecord(String note,long elapsed) {
        try {
            append("journal",new JSONObject().put("id",UUID.randomUUID().toString())
                    .put("at",System.currentTimeMillis()).put("elapsed",elapsed).put("note",note));
        } catch(org.json.JSONException error) { throw new IllegalStateException(error); }
    }

    private void journal() {
        header(body,"练习记录","回头看看，已经练会了哪些小事。");
        JSONArray records=stored("journal");
        long total=0;
        Set<String> dates=new TreeSet<>();
        SimpleDateFormat dayFormat=new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT);
        for(int i=0;i<records.length();i++) {
            JSONObject e=records.optJSONObject(i);
            if(e!=null) { total+=e.optLong("elapsed"); dates.add(dayFormat.format(new Date(e.optLong("at")))); }
        }
        LinearLayout summary=box(body,peach,16);
        LinearLayout numbers=row();
        LinearLayout minutes=column();
        add(minutes,digits(Long.toString(total/60000),42,brick));
        add(minutes,strong("累计分钟",13,ink));
        weight(numbers,minutes);
        LinearLayout days=column();
        add(days,digits(Integer.toString(dates.size()),42,brick));
        add(days,strong("记录天数",13,ink));
        weight(numbers,days);
        add(summary,numbers);
        gap(summary,16);
        add(summary,week(dates));
        gap(body,10);
        add(body,button("写一条练琴笔记","plus",brick,onBrick,this::newJournalEntry));
        section(body,"练习日记");
        if(records.length()==0) {
            LinearLayout empty=box(body,surface,16);
            add(empty,text("从练习计时开始，或记下老师今天教的一件事。",14,muted));
            return;
        }
        LinearLayout list=box(body,surface,12);
        SimpleDateFormat label=new SimpleDateFormat("M 月 d 日  HH:mm",Locale.ROOT);
        for(int i=records.length()-1;i>=0;i--) {
            JSONObject e=records.optJSONObject(i);
            if(e==null) continue;
            if(i<records.length()-1) { gap(list,8); divider(list); gap(list,8); }
            LinearLayout item=row(); item.setMinimumHeight(dp(52));
            LinearLayout details=column();
            add(details,strong(label.format(new Date(e.optLong("at"))),14,ink));
            String note=e.optString("note"), time=elapsedLabel(e.optLong("elapsed"));
            gap(details,4);
            add(details,text(note.isEmpty()?"完成计时 · "+time:(e.optLong("elapsed")>0?time+"  ·  ":"")+note,14,muted));
            weight(item,details);
            item.addView(iconButton("删除这条记录","trash",Color.TRANSPARENT,muted,() ->
                new AlertDialog.Builder(this).setTitle("删除这条练习记录？").setNegativeButton("取消",null)
                        .setPositiveButton("删除",(d,w) -> {removeStored("journal",e.optString("id"));render(true);}).show()),
                    new LinearLayout.LayoutParams(dp(48),dp(48)));
            add(list,item);
        }
    }

    private View week(Set<String> active) {
        LinearLayout strip=row();
        java.util.Calendar weekday=java.util.Calendar.getInstance();
        weekday.add(java.util.Calendar.DAY_OF_YEAR,-6);
        SimpleDateFormat stamp=new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT);
        for(int i=0;i<7;i++){
            if(i>0) gap(strip,5);
            int d=weekday.get(java.util.Calendar.DAY_OF_WEEK)-1;
            boolean used=active.contains(stamp.format(weekday.getTime()));
            TextView mark=center(strong(DAY_NAMES[d],12,used?green:muted));
            mark.setMinimumHeight(dp(34));
            mark.setContentDescription("周"+DAY_NAMES[d]+(used?"有练习记录":"没有练习记录"));
            card(mark,used?greenBg:surface,8);
            weight(strip,mark);
            weekday.add(java.util.Calendar.DAY_OF_YEAR,1);
        }
        return strip;
    }

    private void newJournalEntry() {
        LinearLayout fields=column(); inset(fields,22,6);
        EditText note=new EditText(this);
        note.setHint("例如：今天学会了慢慢换弦");
        note.setTextColor(ink); note.setHintTextColor(muted);
        note.setMaxLines(5);
        note.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(300)});
        add(fields,note); gap(fields,10);
        add(fields,text("练了几分钟？可以留空。",13,muted));
        EditText minutes=new EditText(this);
        minutes.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        minutes.setContentDescription("练习分钟"); minutes.setTextColor(ink);
        add(fields,minutes);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("记下今天的一点进步")
                .setView(fields).setNegativeButton("取消",null).setPositiveButton("保存",null).create();
        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b -> {
            String copy=note.getText().toString().trim();
            int time=minutes.length()==0?0:readNumber(minutes);
            if(time<0||time>600){minutes.setError("请输入 0 到 600 分钟");return;}
            if(time==0&&copy.isEmpty()){note.setError("写点想记下的内容");return;}
            addRecord(copy,time*60000L);
            dialog.dismiss(); render(true);
        }));
        dialog.show();
    }

    private int todayChecks() { return prefs.getInt("check-"+day(),0); }
    private String day() { return new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date()); }
    private String duration(long ms,boolean countdown) {
        long s=(ms+(countdown?999:0))/1000;
        return String.format(Locale.ROOT,"%02d:%02d",s/60,s%60);
    }
    private String elapsedLabel(long ms) {
        long seconds=ms/1000;
        return seconds<60?seconds+" 秒":seconds%60==0?seconds/60+" 分钟":seconds/60+" 分 "+seconds%60+" 秒";
    }

    private void more() {
        header(body,"练琴工具箱","练耳、认谱、听回放，把每一小步练扎实。");
        LinearLayout[] panels=split(body,panelWidth>=780,20);
        LinearLayout learning=box(panels[0],surface,4);
        add(learning,linkRow("大提琴模拟器","四弦指板 · 拨弦、拉弓与全屏演奏","wave",peach,brick,
                () -> startActivity(new Intent(this,CelloSimulatorActivity.class))));
        divider(learning);
        add(learning,linkRow("音阶与长音","四组常用音阶 · 可试听和播放持续音","note",greenBg,green,() -> open("scales")));
        divider(learning);
        add(learning,linkRow("一把位指板","四根弦的音名、指法与示范音","hand",clay,brick,() -> open("fingers")));
        divider(learning);
        add(learning,linkRow("练耳与识谱","听辨空弦 · 读低音谱号","wave",peach,brick,() -> open("quiz")));
        divider(learning);
        add(learning,linkRow("节奏跟练","先听示范，再敲出长短音","metro",clay,brick,() -> open("rhythm")));
        divider(learning);
        add(learning,linkRow("练习录音","拉一遍、听一遍，找想改的地方","mic",peach,brick,() -> open("recordings")));

        LinearLayout family=box(panels[1],surface,4);
        add(family,linkRow("坐姿与护琴","坐姿、持弓、琴弓收纳和安全调弦","book",clay,brick,() -> open("care")));
        divider(family);
        add(family,linkRow("练习日记","练习时长、笔记和最近七天","log",greenBg,green,() -> open("journal")));
        divider(family);
        add(family,linkRow("设置","应用主题、调音基准和屏幕常亮","settings",clay,brick,() -> open("settings")));
        gap(panels[1],16);
        familyNotes(panels[1]);
    }

    private void familyNotes(LinearLayout container) {
        LinearLayout letters=box(container,clay,13);
        add(letters,title("家里的陪练小队",21,ink));
        gap(letters,13);
        familyMember(letters,R.drawable.dad_portrait,"大猪头","我们一起数拍子。先慢拉一遍，等手和耳朵都准备好了再加速。");
        gap(letters,13); divider(letters); gap(letters,13);
        familyMember(letters,R.drawable.mom_portrait,"小黄鱼","试试拉一个稳稳的长音。练完记得放松小手。");
    }

    private void familyMember(LinearLayout list,int asset,String name,String note) {
        LinearLayout line=row();
        ImageView avatar=photo(asset); card(avatar,peach,12); avatar.setClipToOutline(true);
        line.addView(avatar,new LinearLayout.LayoutParams(dp(52),dp(52)));
        gap(line,11);
        LinearLayout words=column();
        add(words,strong(name,15,ink)); gap(words,4);
        TextView copy=text(note,13,muted); copy.setLineSpacing(dp(3),1); add(words,copy);
        weight(line,words); add(list,line);
    }

    private void settings() {
        header(body,"设置","");
        LinearLayout appearance=box(body,surface,12);
        add(appearance,strong("应用主题",16,ink));
        gap(appearance,5);
        add(appearance,themeOptions());
        gap(body,12);
        LinearLayout pref=box(body,surface,4);
        add(pref,linkRow("基准音 A4",aRef+" Hz","tune",greenBg,green,this::tuningDialog));
        divider(pref);
        add(pref,linkRow("练琴时保持屏幕常亮",keepScreen?"已开启 · 调音、节拍、乐谱、计时、模拟器":"已关闭",
                "timer",clay,brick,() -> {
                    keepScreen=!keepScreen;
                    prefs.edit().putBoolean("keepScreen",keepScreen).apply();
                    render(true);
                }));
        section(body,"乐谱来源");
        LinearLayout detail=box(body,surface,15);
        textBlock(detail,"App 里的级别按练习难度划分。启蒙和初级练习包含原创谱与传统旋律改编。",14);
        gap(detail,10);
        textBlock(detail,"巴赫组曲 PDF 和 MIDI 来自 Mutopia Project。第一组曲由 Andreas Scherer 制谱，属公有领域。第二组曲由 Hajo Dezelski 制谱，采用 CC BY-SA 3.0。第三组曲由 Stelios Samelis 制谱，属公有领域。原文件与许可信息随 App 一并提供。",14);
        gap(detail,8);
        add(detail,button("查看 Mutopia Project","book",clay,brick,() -> external("https://www.mutopiaproject.org/")));
        section(body,"本机数据");
        LinearLayout local=box(body,clay,15);
        textBlock(local,"麦克风只用于调音与练习录音。录音、导入的 PDF 和 MIDI、收藏及笔记保存在此设备。",14);
    }

    private View themeOptions() {
        RadioGroup group = new RadioGroup(this);
        group.setOrientation(LinearLayout.HORIZONTAL);
        String[] labels = {"跟随系统","浅色","深色"};
        int[] choices = {THEME_SYSTEM,THEME_LIGHT,THEME_DARK};
        int current = prefs.getInt(THEME_KEY,THEME_SYSTEM);
        ColorStateList radioTint = new ColorStateList(new int[][]{
                {android.R.attr.state_checked}, {}
        },new int[]{brick,muted});
        for (int i = 0; i < choices.length; i++) {
            RadioButton option = new RadioButton(this);
            option.setId(View.generateViewId());
            option.setTag(choices[i]);
            option.setText(labels[i]);
            option.setTextColor(ink);
            option.setTextSize(14);
            option.setMinimumHeight(dp(48));
            option.setButtonTintList(radioTint);
            group.addView(option,new RadioGroup.LayoutParams(0,WRAP,1));
            if (choices[i] == current) group.check(option.getId());
        }
        group.setOnCheckedChangeListener((view,id) -> {
            RadioButton selected = group.findViewById(id);
            if (selected == null) return;
            resumeMetronome = audio.isPlaying("metronome");
            prefs.edit().putInt(THEME_KEY,(int)selected.getTag()).apply();
            recreate();
        });
        return group;
    }

    private void external(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url))); }
        catch(android.content.ActivityNotFoundException e){ flash("这台设备没有可用的浏览器。"); }
    }

    private void care() {
        header(body,"坐姿与护琴","拉得舒服，才能慢慢拉得稳。");
        String[][] reminders={
                {"坐得稳","找一把高度合适的椅子。坐在椅前方，双脚平放，背自然挺直，看谱时放松肩膀。"},
                {"琴放好","先请老师调整尾针。琴稳定地靠着身体，琴头在左耳附近，双膝轻轻扶住琴身。"},
                {"让弓在弦上走直","弓毛在琴桥和指板之间走。放松大拇指和手腕，用镜子看看弓和琴桥能不能保持平行。"},
                {"练完收拾","先松弓毛，用干净的软布轻轻擦掉松香，再把琴放回琴盒，避开直晒和热源。"},
                {"调弦请大人陪同","刚开始习惯只用微调，琴轴交给爸爸妈妈或老师。弦太紧时先停手。"}
        };
        for(String[] entry:reminders) {
            LinearLayout block=box(body,surface,16);
            add(block,title(entry[0],21,ink)); gap(block,9);
            textBlock(block,entry[1],15);
            gap(body,9);
        }
    }

    private void textBlock(LinearLayout view,String message,int size) {
        TextView copy=text(message,size,muted);
        copy.setLineSpacing(dp(4),1);
        add(view,copy);
    }

    private void scales() {
        header(body,"音阶与长音","先听主音，跟着音阶把每个音拉清楚。");
        String[] scales={"C 大调","G 大调","D 大调","A 小调"};
        int active=java.util.Arrays.asList(scales).indexOf(scaleName);
        add(body,choiceRow(scales,new int[]{0,1,2,3},active,v -> {
            audio.stopPlayback(); scaleName=scales[v]; render(true);
        }));
        gap(body,12);
        List<Repertoire.Note> notes=Repertoire.scale(scaleName);
        boolean scale=audio.isPlaying("scale"), drone=audio.isPlaying("drone");
        LinearLayout tools=box(body,surface,14);
        LinearLayout controls=row();
        weight(controls,button(scale?"停止音阶":"试听音阶",scale?"stop":"play",brick,onBrick,() -> {
            if(audio.isPlaying("scale")) audio.stopPlayback(); else sequence("scale",notes,64,false);
            render(true);
        }));
        gap(controls,9);
        weight(controls,button(drone?"停止长音":"播放主音","wave",drone?greenBg:clay,drone?green:ink,() -> {
            if(audio.isPlaying("drone")) audio.stopPlayback();
            else audio.sequence("drone",new double[]{StudioAudio.frequency(notes.get(0).midi(),aRef)},new double[]{8},true,true);
            render(true);
        }));
        add(tools,controls);
        gap(tools,13);
        textBlock(tools,"按「播放主音」可以持续听主音，也可以一起拉长弓，比较琴声和参考音。",13);
        gap(body,16);

        List<List<Repertoire.Note>> bars=new ArrayList<>();
        for(int i=0;i<notes.size();i+=4) {
            List<Repertoire.Note> group=new ArrayList<>(notes.subList(i,Math.min(i+4,notes.size())));
            if(group.size()==3) {
                Repertoire.Note last=group.get(2);
                group.set(2,new Repertoire.Note(last.midi(),last.position(),last.accidental(),2));
            }
            bars.add(group);
        }
        Repertoire.Score staffScore=new Repertoire.Score("scale",scaleName,"",0,"","",4,4,64,bars,null);
        add(body,staff(staffScore,-1,-1,false,0));
    }

    private void fingers() {
        header(body,"一把位指板","0 是空弦。点任意音看音高、听参考音。");
        String[][] strings={{"C2","D2","Eb2","E2","F2"},{"G2","A2","Bb2","B2","C3"},
                {"D3","E3","F3","F#3","G3"},{"A3","B3","C4","C#4","D4"}};
        for(int i=0;i<4;i++) {
            LinearLayout string=box(body,i%2==0?surface:clay,11);
            LinearLayout top=row();
            weight(top,title(Repertoire.STRINGS[i]+" 弦",21,ink));
            top.addView(text(i==0?"最低音弦":i==3?"最高音弦":"",12,muted));
            add(string,top);
            gap(string,8);
            LinearLayout keys=row();
            for(int key=0;key<5;key++) {
                if(key>0) gap(keys,5);
                Repertoire.Note note=Repertoire.note(strings[i][key]);
                String name=Repertoire.name(note.midi());
                int finger=key;
                LinearLayout cell=column();
                cell.setGravity(Gravity.CENTER);
                padded(cell,1,8,1,8); cell.setMinimumHeight(dp(54));
                add(cell,center(strong(name,14,key==0?green:ink)));
                gap(cell,4);
                add(cell,center(text(key==0?"空弦":Integer.toString(key),11,muted)));
                click(cell,key==0?greenBg:paper,10,0,() -> {
                    double freq=StudioAudio.frequency(note.midi(),aRef);
                    audio.reference(freq,false);
                    flash(String.format(Locale.US,"%s · %s · %.1f Hz",name,finger==0?"空弦":finger+" 指",freq));
                });
                cell.setContentDescription(name+"，"+(finger==0?"空弦":finger+" 指")+"，播放参考音");
                weight(keys,cell);
            }
            add(string,keys);
            gap(body,9);
        }
        textBlock(body,"半音位置与伸张指法请跟老师确认。先听准音，再按稳手指。",14);
    }

    private static final String[] BASS_NOTES={"C2","G2","A2","B2","C3","D3","E3","F3","G3","A3","B3","C4"};
    private int quizSelection=-1;
    private int[] readingOptions;
    private void quiz() {
        header(body,"练耳与识谱","从四根空弦和低音谱号开始。");
        add(body,choiceRow(new String[]{"听辨空弦","认识低音谱"},new int[]{0,1},quizMode,v -> {
            if(quizMode==v) return;
            quizMode=v; audio.stopPlayback(); nextQuestion();
        }));
        gap(body,13);
        if(listenQuestion<0 || noteQuestion<0) setQuestion();
        LinearLayout card=box(body,surface,16);
        add(card,strong("答对 "+correct+" / "+answers,13,brick));
        gap(card,11);
        add(card,title(quizMode==0?"听到的是哪根弦？":"这个音怎么读？",24,ink));
        gap(card,12);
        if(quizMode==0) {
            add(card,button("播放题目","volume",brick,onBrick,() ->
                    audio.reference(StudioAudio.frequency(Repertoire.OPEN_MIDI[listenQuestion],aRef),false)));
        } else {
            Repertoire.Score note=Repertoire.score("quiz","低音谱号","",0,"","",4,4,72,BASS_NOTES[noteQuestion]);
            add(card,staff(note,-1,-1,true,0));
        }
        gap(card,12);
        LinearLayout options=row();
        int answer=quizMode==0?listenQuestion:noteQuestion;
        for(int i=0;i<4;i++){
            if(i>0) gap(options,8);
            int candidate=quizMode==0?i:readingOptions[i];
            String option=quizMode==0?Repertoire.STRINGS[i]+" 弦":BASS_NOTES[candidate];
            int color=answered&&candidate==answer?greenBg:answered&&candidate==quizSelection?peach:clay;
            View choice=button(option,null,color,ink,() -> {
                if(answered) return;
                quizSelection=candidate; answered=true; answers++;
                if(candidate==answer) correct++;
                render(true);
            });
            choice.setSelected(answered&&candidate==quizSelection);
            weight(options,choice);
        }
        add(card,options);
        if(answered) {
            gap(card,13);
            String actual=quizMode==0?Repertoire.STRINGS[answer]+" 弦":BASS_NOTES[answer];
            TextView result=strong(quizSelection==answer?"答对了！就是 "+actual+"。":"这一题的答案是 "+actual+"。",14,quizSelection==answer?green:brick);
            result.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            add(card,result);
            gap(card,10);
            add(card,button("下一题","arrow",greenBg,green,this::nextQuestion));
        } else if(quizMode==0) {
            gap(card,13);
            textBlock(card,"可以听多次。最粗的 C 弦最低，最细的 A 弦最高。",13);
        }
    }

    private void nextQuestion() { setQuestion(); render(true); }
    private void setQuestion() {
        int last=listenQuestion;
        do { listenQuestion=random.nextInt(4); } while(listenQuestion==last);
        last=noteQuestion;
        do { noteQuestion=random.nextInt(BASS_NOTES.length); } while(noteQuestion==last);
        ArrayList<Integer> options=new ArrayList<>();
        options.add(noteQuestion);
        while(options.size()<4) {
            int next=random.nextInt(BASS_NOTES.length);
            if(!options.contains(next)) options.add(next);
        }
        java.util.Collections.shuffle(options,random);
        readingOptions=new int[4];
        for(int i=0;i<4;i++) readingOptions[i]=options.get(i);
        quizSelection=-1; answered=false;
    }

    private static final String[] RHYTHM_NAMES = {"四分音符", "四分和八分", "半音符延长"};
    private static final double[][] RHYTHMS = {{1,1,1,1}, {1,.5,.5,1,.5,.5}, {2,1,.5,.5,1,1,2}};
    private static final int RHYTHM_BPM = 72;
    private int rhythmIndex, rhythmStage, timedHits;
    private final List<Long> rhythmTaps = new ArrayList<>();

    private void rhythm() {
        header(body,"节奏跟练","先听一遍，结束后用手指敲出同样的节奏。");
        add(body,choiceRow(RHYTHM_NAMES,new int[]{0,1,2},rhythmIndex,i -> {
            audio.stopPlayback(); rhythmIndex=i; resetRhythm(); render(true);
        }));
        gap(body,13);
        LinearLayout exercise=box(body,surface,16);
        TextView pattern=title(rhythmPattern(),22,ink);
        pattern.setLineSpacing(dp(6),1);
        add(exercise,pattern);
        gap(exercise,9);
        textBlock(exercise,RHYTHM_BPM+" BPM · 每个数字表示音符占几拍",13);
        gap(exercise,15);
        add(exercise,button(rhythmStage==1?"停止示范":"听节奏示范",
                rhythmStage==1?"stop":"volume",rhythmStage==0?brick:clay,rhythmStage==0?onBrick:ink,() -> {
                    if(rhythmStage==1){audio.stopPlayback();resetRhythm();}
                    else playRhythm();
                    render(true);
                }));
        if(rhythmStage==1) {gap(exercise,13); textBlock(exercise,"示范结束后会出现跟敲按钮。",14);}
        if(rhythmStage==2 || rhythmStage==3) {
            gap(exercise,12);
            rhythmPad=button(rhythmTapLabel(),"hand",brick,onBrick,this::tapRhythm);
            rhythmPad.setMinimumHeight(dp(79));
            add(exercise,rhythmPad);
            gap(exercise,8);
            add(exercise,button("重新开始跟敲","repeat",clay,ink,() -> {
                rhythmTaps.clear(); rhythmStage=2; render(true);
            }));
        }
        if(rhythmStage==4) {
            gap(exercise,13);
            int count=RHYTHMS[rhythmIndex].length-1;
            add(exercise,strong("敲准 "+timedHits+" / "+count+" 个间隔",15,timedHits==count?green:brick));
            gap(exercise,7);
            textBlock(exercise,timedHits==count?"这次的长短拍都很稳。":"再听一遍，试着在心里把一拍拆成两下。",14);
            gap(exercise,12);
            add(exercise,button("再敲一次","repeat",peach,brick,() -> {
                rhythmTaps.clear(); rhythmStage=2; render(true);
            }));
        }
    }

    private String rhythmPattern() {
        StringBuilder result=new StringBuilder();
        for(double beat:RHYTHMS[rhythmIndex]) {
            if(result.length()>0) result.append("   ");
            result.append(beat==.5?"½":Integer.toString((int)beat));
        }
        return result.toString();
    }

    private void playRhythm() {
        rhythmTaps.clear();
        rhythmStage=1;
        double[] pattern=RHYTHMS[rhythmIndex];
        double[] notes=new double[pattern.length*2];
        double[] times=new double[notes.length];
        for(int i=0;i<pattern.length;i++) {
            notes[i*2]=i==0?784:587.33;
            times[i*2]=.11;
            times[i*2+1]=60.0/RHYTHM_BPM*pattern[i]-.11;
        }
        audio.sequence("rhythm",notes,times,false,false);
    }

    private String rhythmTapLabel() { return "跟敲  "+rhythmTaps.size()+" / "+RHYTHMS[rhythmIndex].length; }

    private void tapRhythm() {
        rhythmTaps.add(SystemClock.elapsedRealtime());
        rhythmStage=3;
        double[] pattern=RHYTHMS[rhythmIndex];
        if(rhythmTaps.size()==pattern.length) {
            timedHits=0;
            for(int i=1;i<pattern.length;i++) {
                double expected=60000.0/RHYTHM_BPM*pattern[i-1];
                long actual=rhythmTaps.get(i)-rhythmTaps.get(i-1);
                if(Math.abs(actual-expected)<=Math.max(115,expected*.24)) timedHits++;
            }
            rhythmStage=4;
            render(true);
        } else if(rhythmPad!=null) buttonLabel(rhythmPad,rhythmTapLabel());
    }

    private void resetRhythm() { rhythmStage=0; rhythmTaps.clear(); }

    private File recordingsDir() { return new File(getFilesDir(),"recordings"); }
    private static final int EXPORT_RECORDING=104;
    private String exportFile="";

    private void recordings() {
        header(body,"练习录音","拉一段，然后听听自己的音准和节奏。");
        LinearLayout top=box(body,recorder!=null?peach:surface,16);
        recordTime=center(digits(recorder==null?"00:00":duration(SystemClock.elapsedRealtime()-recordStarted,false),69,ink));
        add(top,recordTime);
        gap(top,8);
        add(top,center(text(recorder==null?"准备录音":"录音进行中",14,muted)));
        gap(top,16);
        add(top,button(recorder==null?"开始录音":"结束并保存",recorder==null?"mic":"stop",brick,onBrick,() -> {
            if(recorder==null) requestMic(MIC_RECORD);
            else stopRecording(true);
        }));
        section(body,"已保存");
        JSONArray files=stored("recordings");
        if(files.length()==0) {
            LinearLayout empty=box(body,surface,16);
            textBlock(empty,"先录一小段熟悉的旋律，录音会保存在这台设备。",14);
            return;
        }
        SimpleDateFormat date=new SimpleDateFormat("M 月 d 日  HH:mm:ss",Locale.ROOT);
        LinearLayout list=box(body,surface,11);
        for(int i=files.length()-1;i>=0;i--){
            JSONObject record=files.optJSONObject(i);
            if(record==null) continue;
            String id=record.optString("id");
            boolean playing=id.equals(playingFile);
            LinearLayout line=row();
            View play=iconButton(playing?"停止录音回放":"播放录音",playing?"stop":"play",peach,brick,() -> {
                if(recorder!=null){flash("请先结束正在进行的录音。");return;}
                if(id.equals(playingFile)){stopPlayer();render(true);}
                else playRecording(id);
            });
            line.addView(play,new LinearLayout.LayoutParams(dp(48),dp(48)));
            gap(line,10);
            LinearLayout copy=column();
            add(copy,strong(date.format(new Date(record.optLong("at"))),14,ink));
            gap(copy,4);
            add(copy,text(elapsedLabel(record.optLong("elapsed")),12,muted));
            weight(line,copy);
            line.addView(iconButton("录音操作","settings",Color.TRANSPARENT,muted,() ->
                new AlertDialog.Builder(this).setTitle("录音操作").setItems(new String[]{"导出音频","删除录音"},(dialog,option) -> {
                    if(option==0) exportRecording(id,record.optLong("at"));
                    else deleteRecording(id);
                }).show()),new LinearLayout.LayoutParams(dp(48),dp(48)));
            add(list,line);
            if(i>0){gap(list,7);divider(list);gap(list,7);}
        }
    }

    private void startRecording() {
        if(recorder!=null) return;
        stopPlayer(); audio.stop();
        File dir=recordingsDir();
        if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory()){flash("无法建立录音目录。");return;}
        MediaRecorder newRecorder=null;
        try {
            newRecorder=Build.VERSION.SDK_INT>=31?new MediaRecorder(this):new MediaRecorder();
            recordTemp=File.createTempFile("take-",".m4a",dir);
            newRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            newRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            newRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            newRecorder.setAudioSamplingRate(44100);
            newRecorder.setAudioEncodingBitRate(96000);
            newRecorder.setOutputFile(recordTemp.getAbsolutePath());
            newRecorder.setMaxDuration(30*60*1000);
            newRecorder.setOnInfoListener((r,what,extra) -> {
                if(r==recorder&&what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) stopRecording(true);
            });
            newRecorder.prepare(); newRecorder.start();
            recorder=newRecorder; recordStarted=SystemClock.elapsedRealtime();
            render(true);
        } catch(IOException|RuntimeException e) {
            if(newRecorder!=null) newRecorder.release();
            if(recordTemp!=null) recordTemp.delete();
            recordTemp=null;
            flash("录音无法开始。请检查麦克风权限和可用空间。");
        }
    }

    private void stopRecording(boolean showFeedback) {
        MediaRecorder current=recorder;
        if(current==null) return;
        recorder=null;
        long elapsed=SystemClock.elapsedRealtime()-recordStarted;
        File take=recordTemp;
        recordTemp=null;
        boolean saved=false;
        try {
            current.stop();
            if(elapsed>=1000&&take!=null&&take.length()>0) {
                append("recordings",new JSONObject().put("id",take.getName())
                        .put("at",System.currentTimeMillis()-elapsed).put("elapsed",elapsed));
                saved=true;
            }
        } catch(Exception ignored) {
            // Android rejects audio captured for less than one complete encoded frame.
        } finally { current.release(); }
        if(!saved&&take!=null) take.delete();
        if(showFeedback) {
            render(true);
            flash(saved?"录音已保存。":elapsed<1000?"录音太短，请至少录一秒。":"录音未能保存，请重试。");
        }
    }

    private void playRecording(String id) {
        stopPlayer(); audio.stop();
        MediaPlayer playback=new MediaPlayer();
        try {
            playback.setDataSource(new File(recordingsDir(),id).getAbsolutePath());
            playback.setOnPreparedListener(m -> { if(player==m) m.start(); });
            playback.setOnCompletionListener(m -> { if(player==m) {stopPlayer();render(true);} });
            playback.setOnErrorListener((p,a,b) -> {
                if(player==p){stopPlayer();render(true);flash("无法播放这段录音。");}
                return true;
            });
            player=playback;
            playingFile=id;
            playback.prepareAsync();
            render(true);
        } catch(IOException|RuntimeException e) {
            if(player==playback) stopPlayer(); else playback.release();
            flash("无法播放这段录音。");
        }
    }

    private void stopPlayer() {
        if(player!=null){ player.release(); player=null; }
        playingFile="";
    }

    private void deleteRecording(String id) {
        new AlertDialog.Builder(this).setTitle("删除这段练习录音？").setNegativeButton("取消",null)
                .setPositiveButton("删除",(d,w) -> {
                    if(id.equals(playingFile)) stopPlayer();
                    File file=new File(recordingsDir(),id);
                    if(file.exists()&&!file.delete()){flash("无法删除录音，请重试。");return;}
                    removeStored("recordings",id); render(true);
                }).show();
    }

    private void exportRecording(String id,long at) {
        exportFile=id;
        Intent create=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("audio/mp4").addCategory(Intent.CATEGORY_OPENABLE);
        create.putExtra(Intent.EXTRA_TITLE,"咪猪头练习-"+new SimpleDateFormat("yyyyMMdd-HHmmss",Locale.ROOT).format(new Date(at))+".m4a");
        try { startActivityForResult(create,EXPORT_RECORDING); }
        catch(android.content.ActivityNotFoundException e){flash("找不到系统文件选择器。");}
    }

    private void exportRecording(Uri uri,String file) {
        new Thread(() -> {
            boolean success=false;
            if(!file.isEmpty()) {
                try(InputStream source=new java.io.FileInputStream(new File(recordingsDir(),file));
                    java.io.OutputStream output=getContentResolver().openOutputStream(uri)) {
                    if(output==null) throw new IOException();
                    byte[] buffer=new byte[32768];
                    int count;
                    while((count=source.read(buffer))!=-1) output.write(buffer,0,count);
                    success=true;
                } catch(IOException|RuntimeException ignored) {}
            }
            String result=success?"录音已导出。":"没有导出录音，请重试。";
            runOnUiThread(() -> {if(!isDestroyed())flash(result);});
        },"Export recording").start();
    }

    private JSONArray stored(String key) {
        try {return new JSONArray(prefs.getString(key,"[]"));}
        catch(org.json.JSONException e){return new JSONArray();}
    }

    private void append(String key,JSONObject value) {
        JSONArray array=stored(key);
        array.put(value);
        prefs.edit().putString(key,array.toString()).apply();
    }

    private void removeStored(String key,String id) {
        JSONArray old=stored(key), updated=new JSONArray();
        for(int i=0;i<old.length();i++) {
            JSONObject row=old.optJSONObject(i);
            if(row!=null&&!id.equals(row.optString("id"))) updated.put(row);
        }
        prefs.edit().putString(key,updated.toString()).apply();
    }

    private void flash(String message) {
        if(root==null) return;
        FrameLayout current=root;
        if(notice!=null) current.removeView(notice);
        TextView label=strong(message,14,0xffffeadb);
        notice=label;
        padded(label,13,12,13,12);
        card(label,0xff463027,13);
        label.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        FrameLayout.LayoutParams placement=new FrameLayout.LayoutParams(MATCH,WRAP,Gravity.BOTTOM);
        placement.setMargins(dp(wide?125:16),0,dp(16),dp(wide?16:75));
        current.addView(label,placement);
        label.announceForAccessibility(message);
        handler.postDelayed(() -> { current.removeView(label); if(notice==label) notice=null; },3800);
    }
}
