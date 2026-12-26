package dev.cubecoach.vision;
import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.WindowManager;
import android.view.Gravity;
import android.view.View;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.widget.*;

public final class CoachActivity extends Activity implements Feed.Listener {
    private Feed feed;
    private Stage stage;
    private Button sample,camera,two,three,left,right,aux;
    private boolean demo=true,front=false,live,won,failed;
    private int order=3,turn=1;
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private LinearLayout bar(LinearLayout parent,int size) {
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(row,new LinearLayout.LayoutParams(-1,dp(size)));
        return row;
    }
    private void title(LinearLayout row,String s,int size){
        TextView t=new TextView(this);t.setText(s);t.setTextColor(Stage.INK);
        t.setTextSize(size);t.setTypeface(Typeface.DEFAULT_BOLD);t.setSingleLine();
        t.setAutoSizeTextTypeUniformWithConfiguration(12,size,1,2);
        row.addView(t,new LinearLayout.LayoutParams(0,dp(35),1));
    }
    private Button button(LinearLayout row,String s,int width,int height,Runnable action){
        Button b=new Button(this);b.setText(s);b.setAllCaps(false);
        b.setTextSize(14);b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setMaxLines(1);b.setPadding(dp(3),0,dp(3),0);b.setMinimumWidth(0);b.setMinWidth(0);
        b.setStateListAnimator(null);b.setMinHeight(0);b.setMinimumHeight(0);b.setElevation(0);
        b.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,2);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(width),dp(height),width==0?1:0);
        p.leftMargin=dp(5);row.addView(b,p);
        b.setOnClickListener(v->{v.performHapticFeedback(1);action.run();});
        return b;
    }
    private void color(Button b,boolean selected) {
        GradientDrawable d=new GradientDrawable();d.setColor(selected?Stage.MINT:0xff202d41);
        d.setCornerRadius(dp(13));b.setBackground(d);
        b.setTextColor(selected?0xff092923:0xffdce7f5);
    }
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        if(saved!=null){
            order=saved.getInt("size",3);demo=saved.getBoolean("sample",true);front=saved.getBoolean("front");
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xff0c1320);root.setFitsSystemWindows(true);
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
        root.addView(content,new LinearLayout.LayoutParams(-1,-1));
        content.setPadding(dp(14),dp(4),dp(14),dp(9));
        boolean wide=getResources().getConfiguration().orientation==2;
        LinearLayout first=bar(content,wide?42:52);
        ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.mark);
        first.addView(icon,new LinearLayout.LayoutParams(dp(30),dp(30)));
        title(first,"  CubeCoach",20);
        sample=button(first,"演示",54,34,()->{if(!demo){demo=true;start();}});
        camera=button(first,"相机",54,34,this::requestVideo);
        LinearLayout second=bar(content,wide?40:53);
        title(second,"单面转向练习",19);
        Button help=button(second,"?",34,34,this::help);
        color(help,false); help.setContentDescription("练习说明");
        two=button(second,"二阶",54,34,()->setOrder(2));
        three=button(second,"三阶",54,34,()->setOrder(3));
        stage=new Stage(this);
        content.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bottom=bar(content,wide?49:60);
        left=button(bottom,"逆时针",0,42,()->{
            if(won){reset(true);return;}
            if(demo){if(feed!=null && stage.ready()) feed.rotate(-1);}
            else{front=!front;start();}
        });
        aux=button(bottom,"遮挡",0,42,()->{
            if(won){help();return;}
            if(demo){if(feed!=null)feed.obscure();}
            else if(failed)requestVideo();
            else{stage.guide=!stage.guide;stage.invalidate();buttons();}
        });
        right=button(bottom,"顺时针",0,42,()->{
            if(won){reset(false);return;}
            if(demo){if(feed!=null && stage.ready())feed.rotate(1);}
            else reset(true);
        });
        setContentView(root);
    }
    private void help(){
        new android.app.AlertDialog.Builder(this).setTitle("怎样练习单面转向")
            .setMessage("1   选择二阶或三阶。演示可直接用底部按钮转动，也可模拟遮挡。\n\n2   实拍时把手机靠稳，展示一个打乱的面。尽量正对镜头，让方格占画面的三分之一到三分之二。无需对齐提示框。\n\n3   静止片刻，先核对当前色块。保持其他层不动，只转朝向镜头的一层，以屏幕方向为准。前置画面未镜像。\n\n4   图案不符时，换一个光线均匀的位置，点重新识别。此版只核对一面，整颗旋转也可能匹配。\n\n视频仅在手机上处理，不保存、不上传。")
            .setPositiveButton("开始练习",null).show();
    }
    private void setOrder(int n){if(n!=order){order=n;start();}}
    private void requestVideo(){
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.CAMERA},2);
        }else {demo=false;start();}
    }
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] grants){
        super.onRequestPermissionsResult(code,p,grants);
        if(code==2){
            demo=grants.length==0 || grants[0]!=PackageManager.PERMISSION_GRANTED;
            if(demo) Toast.makeText(this,"未开启相机权限，演示仍可使用。可在系统设置中授权。",Toast.LENGTH_LONG).show();
            start();
        }
    }
    private void buttons(){
        color(sample,demo);color(camera,!demo);color(two,order==2);color(three,order==3);
        color(left,false);color(aux,false);color(right,true);
        left.setText(won?"重新开始":demo?"逆时针 90°":front?"切到后置":"切到前置");
        
        aux.setText(won?"练习说明":demo?"模拟遮挡":failed?"重试":stage.guide?"隐藏提示框":"显示提示框");
        right.setText(won?"下一题  →":demo?"顺时针 90°":"重新识别");
    }
    private void reset(boolean restart){
        if(failed){requestVideo();return;}
        turn=restart?1:turn==1?3:turn==3?2:1;
        won=false;stage.clear(demo,order);buttons();
        if(feed!=null)feed.reset(turn,restart);
    }
    private void start(){
        if(!live)return;
        if(feed!=null)feed.close();
        if(!demo && checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)demo=true;
        won=failed=false;turn=1;stage.clear(demo,order);buttons();
        feed=new Feed(this,demo,front,order,getWindowManager().getDefaultDisplay().getRotation()*90,this);
        feed.start();
    }
    @Override public void frame(int[] pixels,int w,int h,int[] result,int fps){
        stage.update(pixels,w,h,result,fps);
        if(won!=(result[32]!=0)){won=result[32]!=0;buttons();if(won)stage.announceForAccessibility("图案匹配，练习完成");}
    }
    @Override public void error(String message){failed=true;won=false;stage.error=message;stage.invalidate();buttons();}
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putBoolean("sample",demo);b.putInt("size",order);b.putBoolean("front",front);
    }
    @Override protected void onResume(){super.onResume();live=true;start();}
    @Override protected void onPause(){live=false;if(feed!=null){feed.close();feed=null;}super.onPause();}
}
