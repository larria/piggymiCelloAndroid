package com.piggymi.cello;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;
import java.util.List;

final class StudioArt {
    private StudioArt() {}

    static void icon(Canvas canvas, String name, float x, float y, float size, int color) {
        canvas.save();
        canvas.translate(x, y);
        canvas.scale(size / 24, size / 24);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.65f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        switch (name) {
            case "home" -> { path(canvas,p,3,10.5f,12,3,21,10.5f,21,20.5f,15,20.5f,15,14,9,14,9,20.5f,3,20.5f,3,10.5f); }
            case "tune" -> { path(canvas,p,7.3f,3,7.3f,8,8.4f,10.8f,12,13,15.6f,10.8f,16.7f,8,16.7f,3); path(canvas,p,12,13,12,21); path(canvas,p,7.6f,21,16.4f,21); }
            case "metro" -> { path(canvas,p,7.6f,4,16.3f,4,20.5f,21,3.5f,21,7.6f,4); path(canvas,p,12,17,19.5f,7); path(canvas,p,9,17,15.5f,17); }
            case "book" -> { path(canvas,p,12,6,8,4,3,4,3,18,8,18,12,20,16,18,21,18,21,4,16,4,12,6,12,20); path(canvas,p,5.8f,8,8.7f,8); path(canvas,p,15.3f,8,18.2f,8); }
            case "grid" -> { for (int i : new int[]{3,14}) for (int j : new int[]{3,14}) canvas.drawRoundRect(i,j,i+7,j+7,1.5f,1.5f,p); }
            case "next" -> path(canvas,p,9,6,15,12,9,18);
            case "prev" -> path(canvas,p,15,6,9,12,15,18);
            case "fullscreen" -> {
                path(canvas,p,3,9,3,3,9,3); path(canvas,p,15,3,21,3,21,9);
                path(canvas,p,21,15,21,21,15,21); path(canvas,p,9,21,3,21,3,15);
            }
            case "exitFullscreen" -> {
                path(canvas,p,3,9,9,9,9,3); path(canvas,p,15,3,15,9,21,9);
                path(canvas,p,21,15,15,15,15,21); path(canvas,p,9,21,9,15,3,15);
            }
            case "help" -> {
                canvas.drawCircle(12,12,9,p);
                canvas.drawArc(9,6.5f,15,12.5f,180,255,false,p);
                path(canvas,p,12.75f,12.4f,12,13.6f,12,14.5f);
                p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(12,17,1,p);
            }
            case "back" -> { path(canvas,p,12,5,5,12,12,19); path(canvas,p,5,12,20,12); }
            case "rewind" -> { path(canvas,p,5,5,5,19); path(canvas,p,18,5,9,12,18,19,18,5); }
            case "arrow" -> { path(canvas,p,14,6,20,12,14,18); path(canvas,p,4,12,20,12); }
            case "play" -> { p.setStyle(Paint.Style.FILL); path(canvas,p,8,4,20,12,8,20,8,4); }
            case "pause" -> { p.setStyle(Paint.Style.FILL); canvas.drawRoundRect(6,4,10,20,1,1,p); canvas.drawRoundRect(14,4,18,20,1,1,p); }
            case "stop" -> { p.setStyle(Paint.Style.FILL); canvas.drawRoundRect(5,5,19,19,2,2,p); }
            case "mic" -> { canvas.drawRoundRect(9,2.5f,15,13.5f,3,3,p); canvas.drawArc(5.5f,5,18.5f,17,0,180,false,p); path(canvas,p,12,17,12,21); path(canvas,p,8.5f,21,15.5f,21); }
            case "wave" -> { path(canvas,p,2,12,5,12,7,7,10,17,13,4,16,20,19,10,21,12,23,12); }
            case "checkbox" -> canvas.drawRoundRect(4,4,20,20,3,3,p);
            case "check" -> path(canvas,p,5,12,10,17,19,7);
            case "plus" -> { path(canvas,p,12,5,12,19); path(canvas,p,5,12,19,12); }
            case "minus" -> path(canvas,p,5,12,19,12);
            case "star", "starfill" -> {
                if (name.endsWith("fill")) p.setStyle(Paint.Style.FILL);
                path(canvas,p,12,2.7f,14.9f,8.4f,21.2f,9.4f,16.6f,13.8f,17.7f,20.4f,12,17.4f,6.3f,20.4f,7.4f,13.8f,2.8f,9.4f,9.1f,8.4f,12,2.7f);
            }
            case "log" -> { canvas.drawRoundRect(4,5,20,21,2,2,p); path(canvas,p,8,3,8,7); path(canvas,p,16,3,16,7); path(canvas,p,4,10,20,10); path(canvas,p,8,14,10,16,15,12); }
            case "timer" -> { canvas.drawCircle(12,13,8,p); path(canvas,p,12,9,12,13,15,15); path(canvas,p,9,2,15,2); }
            case "note" -> { canvas.drawOval(4,14,11,19,p); path(canvas,p,11,16,11,5,20,3,20,13); canvas.drawOval(13,11,20,16,p); }
            case "hand" -> { path(canvas,p,6,12,5,10,3.5f,11,6,17,9,21,16,21,19,17,19,10,17,9,16,11,16,5,14,4,13,5,13,10,13,3,11,2.5f,10,4,10,10,10,5.5f,8,5,7,6.5f,7,13,6,12); }
            case "import" -> { path(canvas,p,4,13,4,21,20,21,20,13); path(canvas,p,12,3,12,16); path(canvas,p,7,11,12,16,17,11); }
            case "volume" -> { path(canvas,p,3,9,7,9,12,5,12,19,7,15,3,15,3,9); canvas.drawArc(7,7,19,17,-49,98,false,p); canvas.drawArc(4,3.5f,23,20.5f,-50,100,false,p); }
            case "settings" -> { canvas.drawCircle(12,12,3,p); canvas.drawCircle(12,12,7.5f,p); for(int a=0;a<8;a++){canvas.rotate(45,12,12);path(canvas,p,12,2,12,4.4f);} }
            case "search" -> { canvas.drawCircle(10.2f,10.2f,5.7f,p); path(canvas,p,14.3f,14.3f,20.2f,20.2f); }
            case "repeat" -> { path(canvas,p,18,2,21,5,18,8); path(canvas,p,21,5,6,5,3,8,3,10); path(canvas,p,6,22,3,19,6,16); path(canvas,p,3,19,18,19,21,16,21,14); }
            case "trash" -> { path(canvas,p,4,6,20,6); path(canvas,p,9,6,9,3,15,3,15,6); path(canvas,p,6,6,7,21,17,21,18,6); path(canvas,p,10,10,10,17); path(canvas,p,14,10,14,17); }
            default -> canvas.drawCircle(12,12,7,p);
        }
        canvas.restore();
    }

    private static void path(Canvas c, Paint p, float... coordinates) {
        Path path = new Path();
        path.moveTo(coordinates[0], coordinates[1]);
        for (int i = 2; i < coordinates.length; i += 2) path.lineTo(coordinates[i], coordinates[i+1]);
        c.drawPath(path,p);
    }

    static class IconView extends View {
        final String icon;
        final int color, size;
        IconView(Context context, String icon, int color, int size) {
            super(context);
            this.icon = icon;
            this.color = color;
            this.size = size;
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onDraw(Canvas c) {
            float pixels = size * getResources().getDisplayMetrics().density;
            icon(c, icon, (getWidth() - pixels)/2, (getHeight()-pixels)/2,pixels,color);
        }
    }

    static class PulseDot extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String beat;
        private final int base, label, highlight, onHighlight;
        private final float radius;
        private boolean active;

        PulseDot(Context context,int beat,int base,int label,int highlight,int onHighlight) {
            super(context);
            this.beat=Integer.toString(beat); this.base=base; this.label=label;
            this.highlight=highlight; this.onHighlight=onHighlight;
            radius=10*getResources().getDisplayMetrics().density;
            p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            p.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,12,
                    getResources().getDisplayMetrics()));
            p.setTextAlign(Paint.Align.CENTER);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void active(boolean next) {
            if(next==active) return;
            active=next;
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            p.setColor(active?highlight:base);
            c.drawRoundRect(0,0,getWidth(),getHeight(),radius,radius,p);
            p.setColor(active?onHighlight:label);
            c.drawText(beat,getWidth()*.5f,(getHeight()-p.ascent()-p.descent())*.5f,p);
        }
    }

    static class Gauge extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final int lines, muted, positive, accent;
        float value;
        boolean active;
        Gauge(Context context, int lines, int muted, int positive, int accent) {
            super(context);
            this.lines = lines; this.muted = muted; this.positive = positive; this.accent = accent;
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        void update(boolean signal, float cents) {
            active = signal;
            value = Math.max(-50,Math.min(50,cents));
            invalidate();
        }
        @Override protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density;
            float center = getWidth()/2f;
            float width = Math.min(getWidth() - 38*d,360*d);
            float top = 10*d;
            p.setStrokeWidth(d);
            p.setColor(positive);
            c.drawRoundRect(center-width*.052f,top,center+width*.052f,top+37*d,6*d,6*d,p);
            for (int i=-10;i<=10;i++) {
                float x = center + i * width / 20;
                p.setColor(i==0 ? muted : lines);
                float length = i%5==0 ? 23*d : 13*d;
                c.drawLine(x,top+7*d,x,top+7*d+length,p);
            }
            p.setTextSize(12*d);
            p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(muted);
            c.drawText("−50",center-width/2,top+55*d,p);
            c.drawText("0",center,top+55*d,p);
            c.drawText("+50",center+width/2,top+55*d,p);
            if (active) {
                float marker = center + width * value/100;
                p.setColor(Math.abs(value) <= 5 ? muted : accent);
                p.setStrokeWidth(3*d);
                p.setStrokeCap(Paint.Cap.ROUND);
                c.drawLine(marker,top+1*d,marker,top+35*d,p);
                p.setStrokeCap(Paint.Cap.BUTT);
                c.drawCircle(marker,top+36*d,3.6f*d,p);
            }
        }
    }

    static class Staff extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Typeface music;
        private final Repertoire.Score score;
        private final float density;
        private final String title;
        private int perLine;
        private final int first, last;
        private int playingBar = -1, playbackTint;
        private final boolean quiz;
        private final int zoom;
        private final int ink, staffLines, barNumbers, loopTint;
        private final char[] accidentals=new char[64];
        Staff(Context context, Typeface music, Repertoire.Score score, int first, int last, boolean quiz, int zoom,
              int ink, int staffLines, int barNumbers, int loopTint) {
            super(context);
            this.music = music; this.score=score; this.first=first; this.last=last; this.quiz=quiz;
            this.zoom = zoom;
            this.ink = ink;
            this.staffLines = staffLines;
            this.barNumbers = barNumbers;
            this.loopTint = loopTint;
            density = getResources().getDisplayMetrics().density;
            title = quiz ? "低音谱号视奏题" : score.title() + "五线谱，共" + score.bars().size() + "小节";
            setContentDescription(title);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        }
        void playingBar(int bar, int tint) {
            playingBar = bar;
            playbackTint = tint;
            invalidate();
        }

        void revealBar(int bar) {
            if (bar < 0 || perLine == 0) return;
            int height = 110 + zoom * 10;
            int top = Math.round((bar / perLine * height + 7) * density);
            int bottom = Math.min(getHeight(), top + Math.round(height * density));
            if (bottom > top)
                requestRectangleOnScreen(new android.graphics.Rect(0, top, getWidth(), bottom), false);
        }
        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            int normal = width / density >= 660 ? 4 : width / density >= 310 ? 2 : 1;
            perLine = Math.max(1,normal-zoom);
            int rows = (score.bars().size() + perLine - 1) / perLine;
            setMeasuredDimension(width,Math.round((rows*(quiz?118:110+zoom*10) + (quiz ? 4 : 18))*density));
        }

        @Override protected void onDraw(Canvas canvas) {
            canvas.save();
            canvas.scale(density,density);
            float width = getWidth()/density;
            float inset = 15;
            float spacing = 9 + zoom;
            float start = quiz ? 54 : 43 + zoom*2;
            float lineWidth = width - inset;
            for (int i = 0; i < score.bars().size(); i += perLine) {
                int barCount = Math.min(perLine,score.bars().size()-i);
                float top = (quiz?35:37+zoom*2) + (i/perLine)*(110+zoom*10);
                float meterX = inset+33;
                float noteStart = quiz ? width*.41f : i==0 ? meterX+12 : start;
                float span = (lineWidth - noteStart) / perLine;
                for (int bar = 0; bar < barCount; bar++) {
                    int index = i+bar;
                    float left = noteStart + bar*span;
                    if (index == playingBar || (index >= first && index <= last)) {
                        p.setColor(loopTint);
                        canvas.drawRoundRect(left,top-25,left+span,top+spacing*4+21,5,5,p);
                    }
                    if (index == playingBar) {
                        p.setColor(playbackTint);
                        p.setStyle(Paint.Style.STROKE);
                        p.setStrokeWidth(1.4f);
                        canvas.drawRoundRect(left+1,top-25,left+span-1,top+spacing*4+21,5,5,p);
                        p.setStyle(Paint.Style.FILL);
                    }
                }
                float end = quiz ? lineWidth : noteStart + barCount*span;
                p.setColor(staffLines);
                p.setStrokeWidth(.75f);
                for(int line=0;line<5;line++) canvas.drawLine(inset,top+line*spacing,end,top+line*spacing,p);
                glyph(canvas,0xE062,inset+4,top+spacing,spacing*4);
                if (i==0 && !quiz) {
                    glyph(canvas,0xE080+score.beats(),meterX,top+spacing,spacing*3.8f);
                    glyph(canvas,0xE080+score.unit(),meterX,top+spacing*3,spacing*3.8f);
                }
                for (int bar = 0; bar < barCount; bar++) {
                    int index = i+bar;
                    float left = noteStart+bar*span;
                    if (!quiz) {
                        p.setTypeface(Typeface.DEFAULT);
                        p.setTextSize(9);
                        p.setColor(index == playingBar ? ink : barNumbers);
                        canvas.drawText(Integer.toString(index+1),left+4,top-22,p);
                    }
                    List<Repertoire.Note> notes = score.bars().get(index);
                    double weight = 0;
                    for (Repertoire.Note n : notes) weight += Math.sqrt(n.length());
                    float x = left + (quiz ? 10 : 14);
                    float usable = span-16;
                    java.util.Arrays.fill(accidentals,' ');
                    for (Repertoire.Note n : notes) {
                        drawNote(canvas,n,x,top,spacing,score.unit(),accidentals,usable/notes.size());
                        x += usable * Math.sqrt(n.length()) / weight;
                    }
                    if (!quiz) {
                        p.setColor(ink);
                        p.setStrokeWidth(index==score.bars().size()-1?1.6f:.85f);
                        canvas.drawLine(left+span,top,left+span,top+spacing*4,p);
                        if (index==score.bars().size()-1) canvas.drawLine(left+span-4,top,left+span-4,top+spacing*4,p);
                    }
                }
            }
            canvas.restore();
        }

        private void drawNote(Canvas c, Repertoire.Note note, float x, float top, float gap,
                              int unit, char[] previous, float available) {
            double length = note.length()*4/unit;
            boolean dotted = length==.75 || length==1.5 || length==3 || length==6;
            if (dotted) length /= 1.5;
            if (note.midi()<0) {
                int glyph = length>=4 ? 0xE4E3 : length>=2 ? 0xE4E4 : length>=1 ? 0xE4E5 : 0xE4E6;
                glyph(c,glyph,x,top+gap*2,gap*4);
                if (dotted) glyph(c,0xE1E7,x+10,top+gap*1.5f,gap*4);
                return;
            }
            int step = 26 - note.position(); // Bass clef top line is A3.
            float y = top + step*gap/2;
            p.setColor(ink);
            p.setStrokeWidth(.9f);
            float ledger = Math.min(gap,available*.42f);
            for (int s=-2;s>=step;s-=2) c.drawLine(x-ledger*.42f,top+s*gap/2,x+ledger*1.5f,top+s*gap/2,p);
            for (int s=10;s<=step;s+=2) c.drawLine(x-ledger*.42f,top+s*gap/2,x+ledger*1.5f,top+s*gap/2,p);
            char sign = note.accidental(), prior = previous[note.position()];
            if (sign != prior && (sign!=' ' || prior=='#' || prior=='b')) {
                int mark = sign=='#' ? 0xE262 : sign=='b' ? 0xE260 : 0xE261;
                glyph(c,mark,x-8,y,gap*3.6f);
            }
            previous[note.position()] = sign;
            float size = gap*4;
            if (length>=4) glyph(c,0xE1D2,x,y,size);
            else {
                boolean up = step>=4;
                int shape = length>=2 ? 0xE1D3 : length>=1 ? 0xE1D5 : 0xE1D7;
                glyph(c,shape+(up?0:1),x,y,size);
            }
            if (dotted) glyph(c,0xE1E7,x+gap*1.52f,y-(step%2==0 ? gap/2 : 0),size);
        }

        private void glyph(Canvas c, int glyph, float x, float baseline, float size) {
            p.setColor(ink);
            p.setTypeface(music);
            p.setTextSize(size);
            c.drawText(new String(Character.toChars(glyph)),x,baseline,p);
        }
    }
}
