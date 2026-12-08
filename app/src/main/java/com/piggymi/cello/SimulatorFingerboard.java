package com.piggymi.cello;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.util.SparseArray;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import java.util.Arrays;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

@SuppressLint("ViewConstructor") // The playing surface uses the simulator's audio and theme.
final class SimulatorFingerboard extends ViewGroup {
    static final String[] RANGES = {"一把位 · 1–5", "指位 · 6–10", "指位 · 11–15", "指位 · 16–20", "指位 · 21–24"};
    private static final long BOW_TIMEOUT = 105, PLUCK_HIGHLIGHT = 950;
    private static final int STRINGS = 4, ROWS = 5;
    private static final int OPEN = 0, BRIDGE = ROWS + 1;
    private static final int FINGER = 0, STROKE = 1, PREVIEW = 2;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final CelloAudio audio;
    private final BooleanSupplier requestSound;
    private final Consumer<String> noteLabel;
    private final float d, nameSize, smallSize;
    private final Typeface medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final int[] stringColor = {0xfff2c79c, 0xffd9c1a6, 0xffdccfc6, 0xfff7ded3};
    private final View[][] keys = new View[ROWS + 2][STRINGS];
    private final SparseArray<Touch> touches = new SparseArray<>();
    private final int[] finger = new int[STRINGS], sounding = new int[STRINGS], plucked = new int[STRINGS];
    private final long[] ringing = new long[STRINGS];
    private final float[] pressure = new float[STRINGS], contact = new float[STRINGS], direction = new float[STRINGS];
    private final float[] boundaries = new float[ROWS + 1];
    private final int[] lastShown = {-1, -1, -1, -1};
    private boolean bowed, compact, compactRail, tapPreview = true, framePending;
    private int bank;
    private float left, right, nut, bridge, end, lane;
    private Shader wood;

    SimulatorFingerboard(StudioUi context, CelloAudio audio, BooleanSupplier requestSound, Consumer<String> noteLabel) {
        super(context);
        this.audio = audio;
        this.requestSound = requestSound;
        this.noteLabel = noteLabel;
        d = getResources().getDisplayMetrics().density;
        nameSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13, getResources().getDisplayMetrics());
        smallSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11, getResources().getDisplayMetrics());
        Arrays.fill(sounding, -1);
        setWillNotDraw(false);
        setMotionEventSplittingEnabled(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        for (int row = OPEN; row <= BRIDGE; row++) {
            for (int string = 0; string < STRINGS; string++) {
                final int r = row, s = string;
                View key = new View(context);
                key.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
                context.action(key, () -> accessibleTap(r, s));
                key.setOnFocusChangeListener((view, focused) -> invalidate());
                keys[row][string] = key;
                addView(key);
            }
        }
    }

    void setCompact(boolean compact, boolean compactRail) {
        this.compact = compact;
        this.compactRail = compactRail;
    }
    void setTapPreview(boolean enabled) { tapPreview = enabled; }

    void configure(boolean bowed, int bank) {
        reset();
        this.bowed = bowed;
        this.bank = bank;
        for (int row = OPEN; row <= BRIDGE; row++) {
            for (int string = 0; string < STRINGS; string++) {
                View key = keys[row][string];
                key.setVisibility(row == ROWS && bank == RANGES.length - 1 ? GONE : VISIBLE);
                String label = Repertoire.STRINGS[string] + " 弦，";
                if (row == OPEN) label += "试听空弦 " + note(string, 0);
                else if (row == BRIDGE) label += (bowed ? "试听拉弓 " : "拨弦 ") + note(string, 0);
                else label += note(string, offset(row)) + "，" + (bank == 0 ? fingerLabel(row)
                        : "比空弦高 " + offset(row) + " 个半音");
                key.setContentDescription(label);
            }
        }
        requestLayout();
        invalidate();
    }

    private String note(int string, int offset) { return Repertoire.name(CelloFingering.pitch(string, offset)); }
    private int offset(int row) { return bank * ROWS + row; }
    private int rowCount() { return bank == RANGES.length - 1 ? 4 : ROWS; }
    private String fingerLabel(int row) { return row == 1 ? "伸指" : (row - 1) + " 指"; }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec), height = MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(width, height);
        float boardWidth = Math.min(width, 510 * d);
        left = (width - boardWidth) / 2;
        right = left + boardWidth;
        lane = boardWidth / STRINGS;
        nut = Math.min((compactRail ? 48 : compact ? 35 : 50) * d, height * .19f);
        end = Math.max(nut, compactRail ? height : height - 1.5f * d);
        bridge = Math.max(nut, end - Math.min((compactRail ? 48 : compact ? 65 : 111) * d, height * .30f));
        layoutRows();
        for (int r = OPEN; r <= BRIDGE; r++) {
            int h = Math.max(0, Math.round(rowBottom(r) - rowTop(r)));
            for (View key : keys[r])
                key.measure(MeasureSpec.makeMeasureSpec(Math.round(lane), MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        }
        if (wood == null || width != getWidth()) {
            wood = new LinearGradient(left, 0, Math.max(left + 1, right), 0,
                    new int[]{0xff3a2824, 0xff4b342d, 0xff3c2a26}, null, Shader.TileMode.CLAMP);
        }
    }

    private void layoutRows() {
        int rows = rowCount();
        float start = CelloFingering.distance(offset(1) - .5f);
        float finish = CelloFingering.distance(offset(rows) + .5f);
        for (int i = 0; i <= rows; i++) {
            float point = CelloFingering.distance(offset(1) + i - .5f);
            float fraction = compactRail ? (float) i / rows : (point - start) / (finish - start);
            boundaries[i] = nut + (bridge - nut) * fraction;
        }
    }

    private float rowTop(int row) {
        if (row == OPEN) return 0;
        if (row == BRIDGE) return bridge;
        return boundaries[Math.min(row, rowCount()) - 1];
    }

    private float rowBottom(int row) {
        if (row == OPEN) return nut;
        if (row == BRIDGE) return end;
        return boundaries[Math.min(row, rowCount())];
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        for (int row = OPEN; row <= BRIDGE; row++) {
            for (int string = 0; string < STRINGS; string++)
                keys[row][string].layout(Math.round(left + lane * string), Math.round(rowTop(row)),
                        Math.round(left + lane * (string + 1)), Math.round(rowBottom(row)));
        }
    }

    private float x(int string) { return left + (string + .5f) * lane; }
    private float y(int row) { return (rowTop(row) + rowBottom(row)) * .5f; }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (lane <= 0 || end <= nut) return;
        long now = SystemClock.uptimeMillis();
        boolean showFingerNumbers = lane >= 72 * d;
        float radius = 16 * d;
        paint.setColor(Color.WHITE);
        paint.setShader(wood);
        canvas.drawRoundRect(left, 0, right, end, radius, radius, paint);
        paint.setShader(null);
        paint.setColor(0xff624439);
        canvas.drawRoundRect(left + 2 * d, 2 * d, right - 2 * d, nut + 3 * d, 14 * d, 14 * d, paint);
        paint.setColor(0xff39241e);
        canvas.drawRoundRect(left + 2 * d, bridge - 3 * d, right - 2 * d, end - 2 * d, 14 * d, 14 * d, paint);
        line(canvas, left + 8 * d, nut, right - 8 * d, nut, 0xffad8067, 2);
        line(canvas, left + 8 * d, bridge, right - 8 * d, bridge, 0xffb6856c, 2.5f);

        for (int row = 1; row <= rowCount(); row++) {
            if (row < rowCount()) line(canvas, left + 10 * d, rowBottom(row), right - 10 * d,
                    rowBottom(row), 0xff745549, .75f);
        }
        float bridgeY = bridge + (end - bridge) * .63f;
        float actionSize = Math.min(smallSize, (end - bridge) * .19f);
        label(canvas, bowed ? "左右滑动拉弓" : "点按或横扫拨弦", (left + right) / 2,
                bridge + (end - bridge) * .19f, actionSize, 0xffffddc5, Paint.Align.CENTER, medium);
        paint.setColor(0xff50372f);
        float bandHalf = (end - bridge) * .20f;
        canvas.drawRoundRect(left + 9 * d, bridgeY - bandHalf, right - 9 * d, bridgeY + bandHalf,
                9 * d, 9 * d, paint);

        for (int s = 0; s < STRINGS; s++) {
            float cx = x(s);
            boolean playing = sounding[s] >= 0;
            int stringTone = playing ? 0xffffad7d : stringColor[s];
            float thickness = 2.9f - .5f * s;
            line(canvas, cx, nut, cx, bridge, stringTone, playing ? thickness + 1.6f : thickness);
            line(canvas, cx, bridge + (end - bridge) * .34f, cx, end - 8 * d, stringTone, thickness);
            boolean open = playing && sounding[s] == CelloFingering.pitch(s, 0);
            pill(canvas, note(s, 0), cx, y(OPEN), Math.min(nameSize, nut * .46f), open, false, 0xff51382e);
            for (int row = 1; row <= rowCount(); row++) {
                int position = offset(row);
                boolean held = finger[s] == position;
                boolean lit = playing && sounding[s] == CelloFingering.pitch(s, position);
                float font = Math.min(nameSize, (rowBottom(row) - rowTop(row)) * .49f);
                pill(canvas, note(s, position), cx, y(row), font, lit, held, 0xff4b352f);
                if (s == 0 && showFingerNumbers) {
                    float markerSize = Math.min(smallSize, lane * .12f);
                    label(canvas, bank == 0 ? (row == 1 ? "伸" : Integer.toString(row - 1))
                                    : Integer.toString(position),
                            left + 8 * d, y(row), markerSize, 0xffe5ba9f, Paint.Align.LEFT, medium);
                }
            }
            if (playing) {
                float strength = bowed && pressure[s] > 0 ? pressure[s]
                        : Math.max(0, (ringing[s] - now) / (float) PLUCK_HIGHLIGHT);
                paint.setColor(Color.argb(65 + (int) (strength * 80), 255, 164, 116));
                canvas.drawCircle(cx, bridgeY, (10 + 10 * strength) * d, paint);
            }
            paint.setColor(playing ? 0xffffc39e : 0xffcda488);
            canvas.drawCircle(cx, bridgeY, (playing ? 5 : 3) * d, paint);
            if (pressure[s] > 0) {
                float center = Math.max(left + 15 * d, Math.min(right - 15 * d, contact[s]));
                line(canvas, center - 13 * d, bridgeY, center + 13 * d, bridgeY, 0xffffddc5, 2);
                float tip = center + direction[s] * 13 * d;
                line(canvas, tip, bridgeY, tip - direction[s] * 5 * d, bridgeY - 4 * d, 0xffffddc5, 2);
                line(canvas, tip, bridgeY, tip - direction[s] * 5 * d, bridgeY + 4 * d, 0xffffddc5, 2);
            }
        }
        for (View[] row : keys) {
            for (View key : row) {
                if (!key.hasFocus()) continue;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2 * d);
                paint.setColor(0xffffd4ac);
                canvas.drawRoundRect(key.getLeft() + 3 * d, key.getTop() + 2 * d,
                        key.getRight() - 3 * d, key.getBottom() - 2 * d, 7 * d, 7 * d, paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }
    }

    private void pill(Canvas canvas, String value, float x, float y, float size,
                      boolean active, boolean held, int fill) {
        if (size < 2) return;
        paint.setTypeface(medium);
        paint.setTextSize(size);
        float halfWidth = Math.min(lane * .46f, Math.max(18 * d, paint.measureText(value) * .5f + 6 * d));
        float halfHeight = size * .83f;
        paint.setColor(active ? 0xffffc299 : fill);
        canvas.drawRoundRect(x - halfWidth, y - halfHeight, x + halfWidth, y + halfHeight, 9 * d, 9 * d, paint);
        if (held && !active) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.5f * d);
            paint.setColor(0xffffc299);
            canvas.drawRoundRect(x - halfWidth, y - halfHeight, x + halfWidth, y + halfHeight, 9 * d, 9 * d, paint);
            paint.setStyle(Paint.Style.FILL);
        }
        label(canvas, value, x, y, size, active ? 0xff41251e : 0xffffeee0, Paint.Align.CENTER, medium);
    }

    private void label(Canvas canvas, String value, float x, float center, float size,
                       int color, Paint.Align align, Typeface face) {
        paint.setTextAlign(align);
        paint.setTypeface(face);
        paint.setTextSize(size);
        paint.setColor(color);
        canvas.drawText(value, x, center - (paint.ascent() + paint.descent()) * .5f, paint);
    }

    private void line(Canvas canvas, float x, float y, float x2, float y2, int color, float width) {
        paint.setColor(color);
        paint.setStrokeWidth(width * d);
        canvas.drawLine(x, y, x2, y2, paint);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) { return true; }

    @SuppressLint("ClickableViewAccessibility") // Each note has its own clickable accessibility target.
    @Override public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked(), index = event.getActionIndex(), id = event.getPointerId(index);
        switch (action) {
            case MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN ->
                    touchDown(id, event.getX(index), event.getY(index), event.getEventTime());
            case MotionEvent.ACTION_MOVE -> {
                for (int h = 0; h < event.getHistorySize(); h++)
                    move(event, h, event.getHistoricalEventTime(h));
                move(event, -1, event.getEventTime());
            }
            case MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                touches.remove(id);
                update(SystemClock.uptimeMillis());
            }
            case MotionEvent.ACTION_CANCEL -> reset();
            default -> { }
        }
        return true;
    }

    private boolean onBoard(float x, float y) { return x >= left && x < right && y >= 0 && y < end; }

    private void touchDown(int id, float x, float y, long time) {
        if (!onBoard(x, y)) return;
        int string = stringAt(x);
        int kind = y < nut ? PREVIEW : y >= bridge ? STROKE : FINGER;
        Touch touch = new Touch(kind, string, x, time);
        touches.put(id, touch);
        if (kind == PREVIEW) pluck(string, 0);
        if (kind == FINGER) {
            touch.offset = pointAt(y);
            if (!bowed && tapPreview) pluck(string, touch.offset);
        }
        if (kind == STROKE && !bowed) pluck(string, finger[string]);
        update(SystemClock.uptimeMillis());
    }

    private int stringAt(float x) { return Math.max(0, Math.min(STRINGS - 1, (int) ((x - left) / lane))); }

    private int pointAt(float y) {
        if (y < nut) return 0;
        int row = 1;
        while (row < rowCount() && y >= boundaries[row]) row++;
        return offset(row);
    }

    private void move(MotionEvent event, int history, long time) {
        for (int pass = FINGER; pass <= STROKE; pass++) {
            for (int index = 0; index < event.getPointerCount(); index++) {
                Touch touch = touches.get(event.getPointerId(index));
                if (touch == null || touch.kind != pass) continue;
                float x = history < 0 ? event.getX(index) : event.getHistoricalX(index, history);
                float y = history < 0 ? event.getY(index) : event.getHistoricalY(index, history);
                if (pass == FINGER) moveFinger(touch, x, y);
                else if (bowed) moveBow(touch, x, time);
                else movePluck(touch, x, y);
            }
            if (pass == FINGER) readFingers();
        }
        update(SystemClock.uptimeMillis());
    }

    private void moveFinger(Touch touch, float x, float y) {
        if (onBoard(x, y) && y < bridge) {
            // A narrow dead band keeps a held note from flickering at a row boundary.
            int oldRow = touch.offset - bank * ROWS;
            boolean stay = oldRow >= 1 && oldRow <= rowCount()
                    && y >= rowTop(oldRow) - 2 * d && y < rowBottom(oldRow) + 2 * d;
            if (!stay) touch.offset = pointAt(y);
            touch.string = stringAt(x);
        } else touch.offset = 0;
    }

    private void movePluck(Touch touch, float x, float y) {
        if (!onBoard(x, y) || y < bridge) return;
        int string = stringAt(x);
        int step = Integer.signum(string - touch.string);
        while (touch.string != string) {
            touch.string += step;
            pluck(touch.string, finger[touch.string]);
        }
    }

    private void moveBow(Touch touch, float x, long time) {
        float dx = (x - touch.x) / d;
        long dt = Math.max(4, time - touch.time);
        if (Math.abs(dx) < .35f) return;
        float speed = Math.abs(dx) / dt;
        float strength = Math.min(1, .22f + speed * .94f);
        if (touch.lastStroke == 0 && !requestSound.getAsBoolean()) return;
        touch.amount = strength;
        touch.direction = Math.signum(dx);
        touch.lastStroke = time;
        touch.time = time;
        touch.x = x;
    }

    private void accessibleTap(int row, int string) {
        if (row == BRIDGE && bowed) {
            if (!requestSound.getAsBoolean()) return;
            long now = SystemClock.uptimeMillis();
            Touch stroke = new Touch(STROKE, string, x(string), now);
            stroke.amount = .64f;
            stroke.direction = 1;
            stroke.lastStroke = now;
            stroke.holdUntil = now + 480;
            touches.put(-1 - string, stroke);
        } else pluck(string, row == OPEN || row == BRIDGE ? 0 : offset(row));
        update(SystemClock.uptimeMillis());
    }

    private void pluck(int string, int offset) {
        if (!requestSound.getAsBoolean()) return;
        int midi = CelloFingering.pitch(string, offset);
        audio.pluck(string, midi);
        ringing[string] = SystemClock.uptimeMillis() + PLUCK_HIGHLIGHT;
        plucked[string] = midi;
    }

    private void readFingers() {
        Arrays.fill(finger, 0);
        for (int i = 0; i < touches.size(); i++) {
            Touch touch = touches.valueAt(i);
            if (touch.kind == FINGER) finger[touch.string] = Math.max(finger[touch.string], touch.offset);
        }
    }

    private void update(long now) {
        readFingers();
        Arrays.fill(pressure, 0);
        for (int i = touches.size() - 1; i >= 0; i--) {
            Touch touch = touches.valueAt(i);
            if (touch.kind != STROKE || !bowed || touch.lastStroke == 0) continue;
            long quietFor = now - Math.max(touch.lastStroke, touch.holdUntil);
            if (quietFor >= BOW_TIMEOUT) {
                touch.lastStroke = 0;
                touch.time = now;
                if (touch.holdUntil != 0) touches.removeAt(i);
                continue;
            }
            int s = touch.string;
            float strength = touch.amount * Math.min(1f, (BOW_TIMEOUT - quietFor) / 63f);
            if (strength <= pressure[s]) continue;
            pressure[s] = strength;
            contact[s] = touch.x;
            direction[s] = touch.direction;
        }
        boolean active = false;
        for (int s = 0; s < STRINGS; s++) {
            int midi = CelloFingering.pitch(s, finger[s]);
            audio.bow(s, midi, pressure[s]);
            sounding[s] = pressure[s] > 0 ? midi : ringing[s] > now ? plucked[s] : -1;
            active |= sounding[s] >= 0;
        }
        reportNotes();
        invalidate();
        if (active && !framePending) {
            framePending = true;
            postOnAnimation(nextFrame);
        }
    }

    private final Runnable nextFrame = () -> {
        framePending = false;
        update(SystemClock.uptimeMillis());
    };

    private void reportNotes() {
        if (Arrays.equals(sounding, lastShown)) return;
        System.arraycopy(sounding, 0, lastShown, 0, STRINGS);
        StringBuilder label = new StringBuilder();
        for (int value : sounding) {
            if (value < 0) continue;
            if (label.length() > 0) label.append("   ·   ");
            label.append(Repertoire.name(value));
        }
        noteLabel.accept(label.toString());
    }

    void reset() {
        touches.clear();
        Arrays.fill(ringing, 0);
        removeCallbacks(nextFrame);
        framePending = false;
        audio.silence();
        update(SystemClock.uptimeMillis());
    }

    private static final class Touch {
        final int kind;
        int string, offset;
        float x, amount, direction;
        long time, lastStroke, holdUntil;
        Touch(int kind, int string, float x, long time) {
            this.kind = kind;
            this.string = string;
            this.x = x;
            this.time = time;
        }
    }
}
