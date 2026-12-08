package com.piggymi.cello;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

abstract class StudioUi extends Activity {
    static final String PREFS_NAME = "celloStudio";
    static final String THEME_KEY = "appearance";
    static final int THEME_SYSTEM = 0, THEME_LIGHT = 1, THEME_DARK = 2;
    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    int paper, surface, ink, muted, rule, brick, onBrick, peach, green, greenBg, clay, iconBg;
    boolean dark, wide;
    int panelWidth;
    Typeface headingFont, numberFont, musicFont;
    private final Typeface medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    @Override protected void attachBaseContext(Context base) {
        int theme = base.getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getInt(THEME_KEY, THEME_SYSTEM);
        if (theme == THEME_LIGHT || theme == THEME_DARK) {
            Configuration override = new Configuration();
            override.uiMode = theme == THEME_DARK
                    ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO;
            base = base.createConfigurationContext(override);
        }
        super.attachBaseContext(base);
    }

    void colors() {
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        paper = dark ? 0xff211b18 : 0xfff8f1e8;
        surface = dark ? 0xff302621 : 0xfffffbf5;
        ink = dark ? 0xfff8e8da : 0xff34251f;
        muted = dark ? 0xffd3b7a6 : 0xff695449;
        rule = dark ? 0xff55413a : 0xffe9d8cb;
        brick = dark ? 0xffffb39a : 0xffa4412a;
        onBrick = dark ? 0xff4b2318 : 0xfffffaf5;
        peach = dark ? 0xff4a3028 : 0xfff4ded1;
        green = dark ? 0xffc1d8a9 : 0xff3d6038;
        greenBg = dark ? 0xff343e2d : 0xffe5ebd9;
        clay = dark ? 0xff3f3026 : 0xfff1e5d5;
        iconBg = dark ? 0xff4a3831 : 0xffeddfd3;
    }

    int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    LinearLayout column() { LinearLayout v=new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); return v; }
    LinearLayout row() { LinearLayout v=new LinearLayout(this); v.setGravity(Gravity.CENTER_VERTICAL); return v; }
    TextView text(String label, float sp, int color) { return type(label,sp,color,Typeface.DEFAULT); }
    TextView strong(String label, float sp, int color) { return type(label,sp,color,medium); }
    TextView title(String label, float sp, int color) { return type(label,sp,color,headingFont); }
    TextView digits(String label, float sp, int color) {
        TextView v = type(label,sp,color,numberFont);
        v.setFontFeatureSettings("tnum");
        return v;
    }
    TextView type(String label, float sp, int color, Typeface face) {
        TextView v=new TextView(this);
        v.setText(label);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setTypeface(face);
        v.setIncludeFontPadding(false);
        return v;
    }
    GradientDrawable shape(int color, int radius, int border) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        if (border != 0) d.setStroke(dp(1),border);
        return d;
    }
    void inset(View v, int horizontal, int vertical) { v.setPadding(dp(horizontal),dp(vertical),dp(horizontal),dp(vertical)); }
    void padded(View v, int l, int t, int r, int b) { v.setPadding(dp(l),dp(t),dp(r),dp(b)); }
    void card(View v, int bg, int radius) { v.setBackground(shape(bg,radius,0)); }
    void click(View v, int bg, int radius, int border, Runnable run) {
        int ripple = dark ? 0x35ffd4bb : 0x223e271c;
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple),shape(bg,radius,border),shape(Color.WHITE,radius,0)));
        action(v,run);
    }
    void action(View v,Runnable run) {
        v.setOnClickListener(a -> run.run());
        v.setFocusable(true);
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
    }
    void add(LinearLayout parent, View child) { parent.addView(child,new LinearLayout.LayoutParams(MATCH,WRAP)); }
    void gap(LinearLayout parent, int size) {
        parent.addView(new View(this), parent.getOrientation()==LinearLayout.VERTICAL
                ? new LinearLayout.LayoutParams(1,dp(size)) : new LinearLayout.LayoutParams(dp(size),1));
    }
    void divider(LinearLayout parent) {
        View line=new View(this); line.setBackgroundColor(rule);
        parent.addView(line,new LinearLayout.LayoutParams(MATCH,dp(1)));
    }
    void weight(LinearLayout parent, View child) { parent.addView(child,new LinearLayout.LayoutParams(0,WRAP,1)); }
    void grow(LinearLayout parent) { weight(parent,new View(this)); }
    void header(LinearLayout parent, String label, String description) {
        add(parent,title(label,34,ink));
        if (!description.isEmpty()) {
            gap(parent,8);
            TextView sub=text(description,14,muted);
            sub.setLineSpacing(dp(4),1);
            add(parent,sub);
        }
        gap(parent,22);
    }
    void section(LinearLayout parent, String heading) {
        gap(parent,25);
        add(parent,title(heading,23,ink));
        gap(parent,12);
    }
    LinearLayout box(LinearLayout parent, int background, int pad) {
        LinearLayout v=column(); card(v,background,16); inset(v,pad,pad); add(parent,v); return v;
    }
    TextView center(TextView v) { v.setGravity(Gravity.CENTER); return v; }

    View button(String label, String glyph, int bg, int foreground, Runnable run) {
        LinearLayout v=row();
        v.setGravity(Gravity.CENTER);
        v.setMinimumHeight(dp(48));
        v.setMinimumWidth(dp(48));
        padded(v,10,7,10,7);
        if (glyph!=null) {
            v.addView(new StudioArt.IconView(this,glyph,foreground,18),new LinearLayout.LayoutParams(dp(21),dp(22)));
            if (!label.isEmpty()) gap(v,6);
        }
        TextView tv=strong(label,14,foreground);
        tv.setGravity(Gravity.CENTER);
        if (!label.isEmpty()) v.addView(tv,new LinearLayout.LayoutParams(WRAP,WRAP));
        v.setTag(tv);
        click(v,bg,14,0,run);
        v.setContentDescription(label);
        return v;
    }
    void buttonLabel(View button,String label) {
        ((TextView)button.getTag()).setText(label);
        button.setContentDescription(label);
    }

    View iconButton(String label, String glyph, int bg, int foreground, Runnable run) {
        FrameLayout v=new FrameLayout(this);
        v.setMinimumHeight(dp(48));
        v.setMinimumWidth(dp(48));
        v.addView(new StudioArt.IconView(this,glyph,foreground,22),new FrameLayout.LayoutParams(MATCH,MATCH));
        click(v,bg,14,0,run);
        v.setContentDescription(label);
        return v;
    }
    View linkRow(String heading, String detail, String glyph, int tint, int fg, Runnable run) {
        LinearLayout v=row(); padded(v,12,9,14,9); v.setMinimumHeight(dp(70));
        StudioArt.IconView art=new StudioArt.IconView(this,glyph,fg,22); card(art,tint,12);
        v.addView(art,new LinearLayout.LayoutParams(dp(43),dp(43)));
        gap(v,12);
        LinearLayout copy=column();
        add(copy,strong(heading,16,ink));
        if (!detail.isEmpty()) { gap(copy,5); add(copy,text(detail,12,muted)); }
        weight(v,copy);
        gap(v,8);
        v.addView(new StudioArt.IconView(this,"next",muted,17),new LinearLayout.LayoutParams(dp(18),dp(24)));
        click(v,Color.TRANSPARENT,13,0,run);
        return v;
    }
    ImageView photo(int resource) {
        ImageView image=new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setImageResource(resource);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return image;
    }

    StudioArt.Staff staff(Repertoire.Score score, int first, int last, boolean quiz, int zoom) {
        StudioArt.Staff view = new StudioArt.Staff(this,musicFont,score,first,last,quiz,zoom,
                ink, dark ? 0xffa98c7d : 0xff89776a, muted, dark ? 0xff593d31 : 0xfff4e4cc);
        card(view,dark ? 0xff2a221e : 0xfffffbf3,13);
        return view;
    }
    LinearLayout[] split(LinearLayout in, boolean sideBySide, int spacing) {
        LinearLayout left=column(), right=column();
        if (sideBySide) {
            LinearLayout flex=row();
            flex.setBaselineAligned(false);
            flex.setGravity(Gravity.TOP);
            weight(flex,left);
            gap(flex,spacing);
            weight(flex,right);
            add(in,flex);
        } else { add(in,left); gap(in,spacing); add(in,right); }
        return new LinearLayout[]{left,right};
    }
}
