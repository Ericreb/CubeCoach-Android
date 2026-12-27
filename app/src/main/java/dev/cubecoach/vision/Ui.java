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
        v.setIncludeFontPadding(false);v.setAutoSizeTextTypeUniformWithConfiguration(Math.min(size-1,10),size,1,2);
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
    TextView iconButton(String key,String desc,Runnable run){
        TextView b=action("",14,run);
        b.setContentDescription(desc);b.setPadding(0,0,0,0);
        b.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x35d6eaff),null,shape(WHITE,22)));
        b.setForeground(new Glyph(key,WHITE,dp(22)));b.setForegroundGravity(Gravity.CENTER);
        return b;
    }
    void accent(TextView b){
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff92f1d5,0xff64e6bf,0xff54dcbb});
        d.setCornerRadius(dp(17));b.setBackground(d);b.setTextColor(DARK);
    }
    android.app.Dialog showMenu(String title,String[] labels,Runnable[] actions){
        android.app.Dialog dialog=new android.app.Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout body=box(false);
        body.setPadding(dp(21),dp(12),dp(21),dp(24));
        GradientDrawable panel=shape(0xff152236,0);
        float r=dp(25);panel.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});
        body.setBackground(panel);
        LinearLayout bar=add(body,box(true),-1,46,0,0);
        add(bar,label(title,19,WHITE,true),0,-1,1,0);
        add(bar,iconButton("close","关闭",dialog::dismiss),42,42,0,0);
        for(int i=0;i<labels.length;i++){
            final int k=i;
            if(i>0){View divider=new View(this);divider.setBackgroundColor(0x14c8e3ff);
                body.addView(divider,new LinearLayout.LayoutParams(-1,1));}
            TextView option=action(labels[i],16,()->{dialog.dismiss();actions[k].run();});
            option.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
            String t=labels[i];boolean danger=t.startsWith("清空")||t.startsWith("重新扫描")||t.startsWith("恢复六面");
            option.setBackgroundColor(Color.TRANSPARENT);option.setTextColor(danger?0xffffa6aa:WHITE);
            option.setTypeface(Typeface.DEFAULT);
            option.setCompoundDrawablesWithIntrinsicBounds(null,null,new Glyph("forward",MUTED,dp(16)),null);
            add(body,option,-1,54,0,0);
        }
        ScrollView scroller=new ScrollView(this);
        scroller.addView(body,new FrameLayout.LayoutParams(-1,-2));
        dialog.setContentView(scroller);dialog.setCanceledOnTouchOutside(true);
        Window window=dialog.getWindow();
        window.setGravity(Gravity.BOTTOM);
        window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        window.setDimAmount(.55f);
        window.setWindowAnimations(android.R.style.Animation_Dialog);
        dialog.show();
        int width=Math.min(getResources().getDisplayMetrics().widthPixels,dp(540));
        window.setLayout(width,WindowManager.LayoutParams.WRAP_CONTENT);
        return dialog;
    }
}
