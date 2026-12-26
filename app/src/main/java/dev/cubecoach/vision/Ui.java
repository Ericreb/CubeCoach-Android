package dev.cubecoach.vision;

import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

class Ui extends Activity {
    static final int BG=0xff0b1220,PANEL=0xff152236,SOFT=0xff21334b,MUTED=0xffa3b7ce,
            WHITE=0xfff1f7ff,MINT=0xff60e3bd,DARK=0xff092c29,ACTIVE=0xff1a433f;
    int dp(float n){return Math.round(getResources().getDisplayMetrics().density*n);}
    GradientDrawable shape(int c,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(radius));return d;
    }
    LinearLayout box(boolean horizontal) {
        LinearLayout b=new LinearLayout(this);b.setOrientation(horizontal?0:1);
        b.setGravity(horizontal?Gravity.CENTER_VERTICAL:Gravity.CENTER_HORIZONTAL);return b;
    }
    <T extends View> T add(LinearLayout p,T child,int w,int h,float weight,int margin){
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h),weight);
        if(p.getOrientation()==0)params.leftMargin=dp(margin);else params.topMargin=dp(margin);
        p.addView(child,params);return child;
    }
    LinearLayout root(){
        LinearLayout b=box(false);b.setFitsSystemWindows(true);b.setBackgroundColor(BG);
        setContentView(b);return b;
    }
    TextView label(String s,int size,int ink,boolean bold){
        TextView v=new TextView(this);
        v.setText(s);v.setTextSize(size);v.setTextColor(ink);
        v.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
        v.setGravity(Gravity.CENTER_VERTICAL);v.setSingleLine(true);
        v.setIncludeFontPadding(false);v.setAutoSizeTextTypeUniformWithConfiguration(Math.min(size,10),size,1,2);
        return v;
    }
    void style(TextView v,int bg,int ink){v.setBackground(shape(bg,12));v.setTextColor(ink);}
    TextView action(String s,int size,Runnable run){
        TextView b=label(s,size,WHITE,true);
        b.setGravity(Gravity.CENTER);b.setPadding(dp(3),0,dp(3),0);
        style(b,SOFT,WHITE);b.setFocusable(true);
        b.setOnClickListener(v->{v.performHapticFeedback(1);run.run();});
        b.setOnTouchListener((v,e)->{
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN)v.setAlpha(.65f);
            if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL)v.setAlpha(1f);
            return false;
        });
        return b;
    }
    TextView item(LinearLayout row,String s,int size,Runnable f,int gap){
        return add(row,action(s,size,f),0,-1,1,gap);
    }
    void selected(TextView button,boolean active){
        style(button,active?MINT:SOFT,active?DARK:WHITE);
    }
    void enabled(View v,boolean on){v.setEnabled(on);v.setAlpha(on?1f:.42f);}
    void say(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
}
