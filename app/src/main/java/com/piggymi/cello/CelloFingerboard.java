package com.piggymi.cello;

import android.annotation.SuppressLint;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

@SuppressLint("ViewConstructor") // Created in Java with the active theme palette.
final class CelloFingerboard extends View {
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final int text, muted, line, accent, onAccent;
    private final CelloFingering.Position[] positions = new CelloFingering.Position[4];
    private int[] playing = MidiNotes.SILENCE;
    private ValueAnimator pulse;
    private float alert;

    CelloFingerboard(Context context,int text,int muted,int line,int accent,int onAccent) {
        super(context);
        this.text=text; this.muted=muted; this.line=line; this.accent=accent; this.onAccent=onAccent;
        density=getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    String show(int[] notes,boolean animate) {
        if (notes==playing) return null;
        playing=notes;
        java.util.Arrays.fill(positions,null);
        StringBuilder label=new StringBuilder();
        int string=3;
        for (int note:notes) {
            if (string<0) break;
            CelloFingering.Position point=CelloFingering.locate(note,string);
            if (point==null) continue;
            positions[point.string()]=point;
            string=point.string()-1;
            if (label.length()>0) label.append("   /   ");
            label.append(Repertoire.STRINGS[point.string()]).append(" 弦 · ");
            if(point.semitones()==0) label.append("空弦");
            else if (point.finger()==CelloFingering.THUMB) label.append("拇指（换把）");
            else {
                label.append(point.finger()).append(" 指");
                if (point.extended()) label.append("（伸指）");
                if (point.shifted()) label.append("（换把）");
            }
            label.append(" · ").append(Repertoire.name(point.midiNote()));
        }
        if (pulse!=null) pulse.cancel();
        alert=0;
        if (animate && label.length()>0) {
            pulse=ValueAnimator.ofFloat(1,0);
            pulse.setDuration(220);
            pulse.addUpdateListener(animation -> {
                alert=(float)animation.getAnimatedValue();
                invalidate();
            });
            pulse.start();
        }
        invalidate();
        return label.toString();
    }

    @Override protected void onDetachedFromWindow() {
        if (pulse!=null) pulse.cancel();
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.save();
        canvas.scale(density,density);
        float width=getWidth()/density;
        float start=34, end=width-15;
        ink.setTextSize(12);
        ink.setTextAlign(Paint.Align.CENTER);
        ink.setStrokeCap(Paint.Cap.ROUND);
        for (int string=3;string>=0;string--) {
            float y=12+19*(3-string);
            CelloFingering.Position point=positions[string];
            ink.setColor(point==null?muted:text);
            canvas.drawText(Repertoire.STRINGS[string],10,y+4,ink);
            ink.setColor(point==null?line:accent);
            ink.setStrokeWidth(point==null?1+(3-string)*.18f:2);
            canvas.drawLine(start,y,end,y,ink);
            if(point==null) continue;
            float x=start+Math.min(1f,point.distance()/.85f)*(end-start);
            ink.setAlpha((int)(45*alert));
            canvas.drawCircle(x,y,10+3*alert,ink);
            ink.setColor(accent);
            canvas.drawCircle(x,y,8,ink);
            ink.setColor(onAccent);
            String finger=point.finger()==CelloFingering.THUMB?"拇":Integer.toString(point.finger());
            canvas.drawText(finger,x,y+4,ink);
        }
        canvas.restore();
    }
}
