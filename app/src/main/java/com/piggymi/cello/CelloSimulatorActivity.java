package com.piggymi.cello;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class CelloSimulatorActivity extends StudioUi {
    private FrameLayout root, fullscreenButton;
    private TextView pizzicato, arco, position, hint, notes;
    private View previous, next;
    private SimulatorFingerboard instrument;
    private CelloAudio audio;
    private AudioManager manager;
    private AudioFocusRequest focusRequest;
    private android.window.OnBackInvokedCallback backCallback;
    private boolean fullscreen, bowed, focusHeld, canPlay, resumed, audioFailed, tapPreview;
    private int bank;
    private SharedPreferences preferences;
    private final AudioManager.OnAudioFocusChangeListener focusListener = change -> {
        if (!focusHeld) return;
        canPlay = change == AudioManager.AUDIOFOCUS_GAIN;
        if (!canPlay) instrument.reset();
        if (change == AudioManager.AUDIOFOCUS_LOSS) abandonFocus();
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        colors();
        headingFont = Typeface.createFromAsset(getAssets(), "fonts/NotoSerifSC.ttf");
        preferences = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        bowed = preferences.getBoolean("simulatorArco", false);
        tapPreview = preferences.getBoolean("simulatorTapPreview", true);
        if (state != null) {
            fullscreen = state.getBoolean("fullscreen");
            bowed = state.getBoolean("bowed", bowed);
            bank = state.getInt("bank");
        }
        manager = getSystemService(AudioManager.class);
        if (Build.VERSION.SDK_INT >= 26) {
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(CelloAudio.ATTRIBUTES)
                    .setWillPauseWhenDucked(true)
                    .setOnAudioFocusChangeListener(focusListener).build();
        }
        audio = new CelloAudio(preferences.getInt("aRef", 440), () -> runOnUiThread(() -> {
            audioFailed = true;
            instrument.reset();
            notes.setText("音频不可用，触弦重试");
            abandonFocus();
        }));
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        if (preferences.getBoolean("keepScreen", true))
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        configureWindow();
        buildInterface();
        applyFullscreen();
    }

    @SuppressWarnings("deprecation")
    private void configureWindow() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowManager.LayoutParams attrs = getWindow().getAttributes();
            attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            getWindow().setAttributes(attrs);
        }
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) getWindow().setNavigationBarContrastEnforced(false);
    }

    private void buildInterface() {
        Configuration configuration = getResources().getConfiguration();
        boolean compact = configuration.screenHeightDp <= 460;
        boolean beside = configuration.screenWidthDp >= (compact ? 520 : 620)
                && (compact || configuration.screenWidthDp > configuration.screenHeightDp);
        boolean compactRail = compact && beside;
        root = new FrameLayout(this);
        root.setBackgroundColor(paper);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                int type = WindowInsets.Type.displayCutout();
                if (!fullscreen) type |= WindowInsets.Type.systemBars() | WindowInsets.Type.mandatorySystemGestures();
                android.graphics.Insets safe = insets.getInsets(type);
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            } else {
                view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        LinearLayout shell = column();
        padded(shell, compact ? 12 : 16, compactRail ? 0 : compact ? 2 : 8,
                compact ? 12 : 16, compactRail ? 0 : compact ? 4 : 10);
        int maxWidth = beside ? 870 : 570;
        int shellWidth = configuration.screenWidthDp <= maxWidth ? MATCH : dp(maxWidth);
        root.addView(shell, new FrameLayout.LayoutParams(shellWidth, MATCH, Gravity.CENTER));

        LinearLayout header = row();
        View back = iconButton("返回", "back", Color.TRANSPARENT, ink, this::goBack);
        header.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        gap(header, 5);
        TextView heading = title("大提琴模拟器", compact ? 21 : 25, ink);
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        heading.setSingleLine(true);
        heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (compactRail) header.addView(new View(this), new LinearLayout.LayoutParams(0, 0, 1));
        else weight(header, heading);
        View help = iconButton("演奏说明", "help", Color.TRANSPARENT, muted, this::showHelp);
        header.addView(help, new LinearLayout.LayoutParams(dp(48), dp(48)));
        fullscreenButton = (FrameLayout) iconButton("", "fullscreen", clay, brick, this::toggleFullscreen);
        header.addView(fullscreenButton, new LinearLayout.LayoutParams(dp(48), dp(48)));
        if (!compactRail) {
            add(shell, header);
            gap(shell, compact ? 2 : 8);
        }

        LinearLayout controls = column();
        notes = center(strong("触弦试试", compact ? 16 : 19, brick));
        notes.setSingleLine(true);
        notes.setEllipsize(android.text.TextUtils.TruncateAt.END);
        notes.setMinHeight(dp(compact ? 25 : 31));
        hint = text("", 13, muted);
        hint.setGravity(beside ? Gravity.START : Gravity.CENTER);
        hint.setLineSpacing(dp(3), 1);

        LinearLayout modes = row();
        modes.setBaselineAligned(false);
        pizzicato = mode("拨弦");
        arco = mode("拉弓");
        weight(modes, pizzicato);
        gap(modes, 5);
        weight(modes, arco);
        add(controls, modes);
        gap(controls, compact ? 2 : 6);
        LinearLayout range = row();
        range.setBaselineAligned(false);
        previous = iconButton("移向低音指位", "prev", Color.TRANSPARENT, brick, () -> shift(-1));
        next = iconButton("移向高音指位", "next", Color.TRANSPARENT, brick, () -> shift(1));
        range.addView(previous, new LinearLayout.LayoutParams(dp(48), dp(48)));
        position = center(strong("", 14, ink));
        position.setMinimumHeight(dp(48));
        click(position, surface, 12, rule, this::choosePosition);
        weight(range, position);
        range.addView(next, new LinearLayout.LayoutParams(dp(48), dp(48)));
        add(controls, range);

        instrument = new SimulatorFingerboard(this, audio, this::requestSound, this::showNotes);
        boolean compactStacked = compact && !beside;
        instrument.setCompact(compact, compactRail);
        if (beside) {
            LinearLayout layout = row();
            layout.setBaselineAligned(false);
            layout.setGravity(Gravity.CENTER);
            LinearLayout rail = column();
            if (compactRail) {
                add(rail, header);
                padded(heading, 4, 0, 0, 0);
                add(rail, heading);
                gap(rail, 12);
            }
            notes.setGravity(Gravity.CENTER_VERTICAL);
            add(rail, notes);
            gap(rail, compact ? 3 : 9);
            add(rail, controls);
            if (!compact || configuration.screenHeightDp >= 320) {
                gap(rail, 7);
                add(rail, hint);
            }
            layout.addView(rail, new LinearLayout.LayoutParams(
                    dp(Math.min(255, Math.max(192, configuration.screenWidthDp / 3))), WRAP));
            gap(layout, 20);
            layout.addView(instrument, new LinearLayout.LayoutParams(0, MATCH, 1));
            shell.addView(layout, new LinearLayout.LayoutParams(MATCH, 0, 1));
        } else {
            add(shell, controls);
            gap(shell, compactStacked ? 2 : 8);
            shell.addView(instrument, new LinearLayout.LayoutParams(MATCH, 0, 1));
            add(shell, notes);
            if (!compactStacked) add(shell, hint);
        }
        setContentView(root);
        refreshControls();
    }

    private TextView mode(String label) {
        TextView button = center(strong(label, 15, ink));
        button.setMinHeight(dp(48));
        return button;
    }

    private void refreshControls() {
        for (TextView view : new TextView[]{pizzicato, arco}) {
            boolean active = (view == arco) == bowed;
            click(view, active ? brick : surface, 12, active ? 0 : rule, () -> {
                boolean nextMode = view == arco;
                if (bowed == nextMode) return;
                bowed = nextMode;
                preferences.edit().putBoolean("simulatorArco", bowed).apply();
                refreshControls();
            });
            view.setTextColor(active ? onBrick : ink);
            view.setSelected(active);
        }
        position.setText(SimulatorFingerboard.RANGES[bank]);
        position.setContentDescription("选择指位，当前 " + SimulatorFingerboard.RANGES[bank]);
        enableArrow(previous, bank > 0);
        enableArrow(next, bank < SimulatorFingerboard.RANGES.length - 1);
        hint.setText(bowed ? "在琴桥下方左右滑动。另一指按弦可换音。"
                : tapPreview ? "点音名可试听，也可按住指位，再拨下方琴弦。" : "按住指位，再点按或横扫下方琴弦。");
        instrument.setTapPreview(tapPreview);
        instrument.configure(bowed, bank);
    }

    private void enableArrow(View arrow, boolean enabled) {
        arrow.setEnabled(enabled);
        arrow.setAlpha(enabled ? 1f : .35f);
    }

    private void shift(int step) {
        bank += step;
        refreshControls();
    }

    private void choosePosition() {
        instrument.reset();
        new AlertDialog.Builder(this).setTitle("选择指位")
                .setSingleChoiceItems(SimulatorFingerboard.RANGES, bank, (dialog, choice) -> {
                    if (choice != bank) shift(choice - bank);
                    dialog.dismiss();
                }).setNegativeButton("取消", null).show();
    }

    private void showHelp() {
        instrument.reset();
        new AlertDialog.Builder(this).setTitle("怎样演奏")
                .setMessage("拨弦\n一指按住音名，再点下方同一根弦。横扫可连拨多根弦。打开点按试听后，点指板也能发声。\n\n"
                        + "拉弓\n在琴桥下方选一根弦左右滑动。滑得越快，声音越强。另一指按弦可改变音高，停下或松手就收音。"
                        + "两指分别在两根弦上滑动，可以拉双音。\n\n"
                        + "指位\n点 C2、G2、D3、A3 试听空弦。箭头切换不同的指位范围，数字表示比空弦高几个半音。")
                .setNeutralButton(tapPreview ? "关闭点按试听" : "开启点按试听", (dialog, which) -> {
                    tapPreview = !tapPreview;
                    preferences.edit().putBoolean("simulatorTapPreview", tapPreview).apply();
                    refreshControls();
                })
                .setPositiveButton("开始演奏", null).show();
    }

    private boolean requestSound() {
        if (!resumed || !hasWindowFocus()) return false;
        if (!focusHeld) {
            int result = Build.VERSION.SDK_INT >= 26 ? manager.requestAudioFocus(focusRequest)
                    : manager.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
            focusHeld = canPlay = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
            if (!canPlay) notes.setText("音频被占用，请稍后重试");
        }
        if (canPlay && audioFailed) {
            audioFailed = false;
            audio.start();
        }
        return canPlay;
    }

    private void showNotes(String label) {
        notes.setText(label.isEmpty() ? (audioFailed ? "音频不可用，触弦重试" : "触弦试试") : label);
    }

    @SuppressWarnings("deprecation")
    private void abandonFocus() {
        if (!focusHeld) return;
        focusHeld = canPlay = false;
        if (Build.VERSION.SDK_INT >= 26) manager.abandonAudioFocusRequest(focusRequest);
        else manager.abandonAudioFocus(focusListener);
    }

    private void toggleFullscreen() {
        fullscreen = !fullscreen;
        instrument.reset();
        applyFullscreen();
    }

    @SuppressWarnings("deprecation")
    private void applyFullscreen() {
        String label = fullscreen ? "退出全屏" : "进入全屏";
        fullscreenButton.removeAllViews();
        fullscreenButton.addView(new StudioArt.IconView(this,
                fullscreen ? "exitFullscreen" : "fullscreen", brick, 22),
                new FrameLayout.LayoutParams(MATCH, MATCH));
        fullscreenButton.setContentDescription(label);
        View decor = getWindow().getDecorView();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(dark ? 0 : light, light);
                controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                if (fullscreen) controller.hide(WindowInsets.Type.systemBars());
                else controller.show(WindowInsets.Type.systemBars());
            }
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (!dark) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            if (fullscreen) flags |= View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            decor.setSystemUiVisibility(flags);
        }
        if (Build.VERSION.SDK_INT >= 33) {
            if (fullscreen && backCallback == null) {
                backCallback = this::goBack;
                getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                        android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
            } else if (!fullscreen && backCallback != null) {
                getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
                backCallback = null;
            }
        }
        root.requestApplyInsets();
    }

    private void goBack() { if (fullscreen) toggleFullscreen(); else finish(); }

    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { goBack(); }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (instrument == null) return;
        if (hasFocus) applyFullscreen();
        else instrument.reset();
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        audioFailed = false;
        audio.start();
    }

    @Override protected void onPause() {
        resumed = false;
        instrument.reset();
        audio.stop();
        abandonFocus();
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (Build.VERSION.SDK_INT >= 33 && backCallback != null)
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
        super.onDestroy();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("fullscreen", fullscreen);
        state.putBoolean("bowed", bowed);
        state.putInt("bank", bank);
    }
}
