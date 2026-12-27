package dev.cubecoach.vision;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.*;
import android.text.style.*;
import android.view.*;
import android.widget.*;

/** Only chooses the task. Camera access and solving start in the chosen screen. */
public final class LandingActivity extends Ui {
    private ObjectAnimator drift;
    private Bundle workspace;
    private boolean launching;
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        if(saved!=null)workspace=saved.getBundle("workspace");
        int h=getResources().getConfiguration().screenHeightDp;
        boolean wide=getResources().getConfiguration().orientation==2;
        boolean small=h<650;
        LinearLayout outer=root();
        LinearLayout main=add(outer,box(wide),-1,0,1,0);
        int horizontal=Math.min(36,Math.round(getResources().getConfiguration().screenWidthDp*.064f));
        main.setPadding(dp(horizontal),dp(wide?12:small?24:40),dp(horizontal),dp(wide?12:small?26:45));
        LinearLayout display=add(main,box(false),wide?0:-1,wide?-1:0,1,0);
        LinearLayout brand=add(display,box(true),-2,44,0,0);
        ImageView mark=add(brand,new ImageView(this),35,35,0,0);
        mark.setImageResource(R.drawable.mark);
        SpannableString title=new SpannableString("CubeCoach");
        title.setSpan(new ForegroundColorSpan(0xffa1efd7),4,9,0);
        title.setSpan(new StyleSpan(Typeface.BOLD),0,4,0);
        TextView logotype=new TextView(this);logotype.setTextColor(WHITE);
        logotype.setText(title);logotype.setTextSize(25);logotype.setLetterSpacing(-.035f);
        logotype.setGravity(Gravity.CENTER);
        add(brand,logotype,-2,43,0,7);
        FrameLayout hero=add(display,new FrameLayout(this),-1,0,1,0);
        GradientDrawable halo=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xff173846,0xff11253a,BG});
        halo.setGradientType(GradientDrawable.RADIAL_GRADIENT);halo.setGradientRadius(dp(wide?155:215));
        hero.setBackground(halo);
        CubeView cube=new CubeView(this);
        cube.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        cube.setOnTouchListener((view,event)->true);
        hero.addView(cube,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        int padding=dp(wide?3:13);hero.setPadding(padding,dp(9),padding,dp(13));
        byte[] sample=Puzzle.clean(3);
        for(int m:new int[]{3,0,14,2})Puzzle.turn(3,sample,m);
        cube.set(3,sample);cube.view(.64f,.46f);cube.pose(0,.19f);
        drift=ObjectAnimator.ofFloat(cube,View.TRANSLATION_Y,dp(2),-dp(5));
        drift.setRepeatCount(ValueAnimator.INFINITE);drift.setRepeatMode(ValueAnimator.REVERSE);
        drift.setDuration(2900);
        LinearLayout cards=add(main,box(false),wide?0:-1,wide?-1:-2,wide?1.12f:0,wide?15:8);
        cards.setGravity(Gravity.CENTER);
        int height=small?82:Math.max(86,Math.min(101,Math.round(h*.12f)));
        entry(cards,true,height,0);
        entry(cards,false,height,small?12:16);
    }
    private void entry(LinearLayout cards,boolean ar,int height,int gap){
        String title=ar?"AR 还原":"虚拟魔方",summary=ar?"扫描实物，跟着箭头还原":"自由转动，分步查看解法";
        LinearLayout tile=add(cards,box(true),-1,height,0,gap);
        tile.setPadding(dp(17),0,dp(15),0);
        GradientDrawable shell=new GradientDrawable(GradientDrawable.Orientation.TL_BR,ar?
            new int[]{0xff93f2d6,0xff68e8c1,0xff5bdfc5}:new int[]{0xff20324b,0xff19283e});
        shell.setCornerRadius(dp(23));shell.setStroke(1,ar?0xff85f0d5:0x20bfe2ff);
        tile.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(ar?0x28001826:0x25ffffff),shell,null));
        ImageView icon=add(tile,new ImageView(this),46,46,0,0);
        icon.setImageDrawable(new Glyph(ar?"scan":"box",ar?0xff0a5146:0xffb1d6ff,dp(26)));
        icon.setScaleType(ImageView.ScaleType.CENTER);icon.setBackground(shape(ar?0x20084a42:0x1698bfff,15));
        LinearLayout text=add(tile,box(false),0,-2,1,13);
        add(text,label(title,21,ar?0xff072c2c:WHITE,true),-1,30,0,0);
        add(text,label(summary,14,ar?0xff16564c:0xffb6c9df,false),-1,21,0,3);
        ImageView next=add(tile,new ImageView(this),20,20,0,6);
        next.setImageDrawable(new Glyph("forward",ar?0xff15584d:0xffbfd0e6,dp(20)));
        tile.setFocusable(true);tile.setContentDescription(title+"，"+summary);
        tile.setOnClickListener(v->{
            if(launching)return;
            launching=true;v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            if(ar)startActivity(new Intent(this,InputActivity.class).putExtra("n",3)
                    .putExtra("camera",true).putExtra("fromAR",true));
            else startActivityForResult(new Intent(this,HomeActivity.class).putExtra("workspace",workspace),12);
        });
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req==12&&result==RESULT_OK&&data!=null)workspace=data.getBundleExtra("workspace");
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putBundle("workspace",workspace);
    }
    @Override protected void onResume(){
        super.onResume();launching=false;
        if(drift!=null&&ValueAnimator.areAnimatorsEnabled())drift.start();
    }
    @Override protected void onPause(){if(drift!=null)drift.cancel();super.onPause();}
}
