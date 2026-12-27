package dev.cubecoach.vision;

import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.TextView;

/** Counts actual delivered frames and accepted display observations independently.
 * Sensor timestamps live on the camera thread, and onDraw owns the third meter. */
final class MetricsBar extends TextView {
    private final LiveCube model;
    private final ModelPose.Meter analysis=new ModelPose.Meter(),poses=new ModelPose.Meter();
    private long last,refresh,started;
    private int sensor=-1;
    private String poseInfo="",fitInfo="";
    private int requested;
    void layer(float radians,boolean fresh){
        if(System.nanoTime()-refresh<185_000_000L)return;
        fitInfo="";
        poseInfo=fresh?"转层 "+Math.round(Math.abs(Math.toDegrees(radians)))+"°":"转层待核";
    }
    void pose(VisualPose v){
        if(System.nanoTime()-refresh<185_000_000L)return;
        fitInfo=v.source==VisualPose.MODEL?"  匹配 "+v.model.points+" 格  得分 "+v.model.confidence+"  "+millis(v.model.nanos):"";
        poseInfo=v.source==VisualPose.LOST?"重定位":v.name()+" "+Math.round(v.degrees)+"°";
    }
    private static String millis(long ns){
        long tenth=(ns+50000)/100000;
        return (tenth/10)+"."+(tenth%10)+"ms";
    }
    private String phase="等待画面",details="";
    private boolean expanded;
    private final Runnable watchdog=new Runnable(){
        public void run(){
            if(last==0||!isShown())return;
            if(System.nanoTime()-last>1_100_000_000L){
                setText("相机 —    分析 0    绘制 "+value(model.drawFps())+" FPS    ·    等待画面");
                return;
            }
            postDelayed(this,500);
        }
    };
    MetricsBar(Ui host,LiveCube cube){
        super(host);model=cube;
        setSingleLine(true);setIncludeFontPadding(false);setGravity(Gravity.CENTER);
        setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        setAutoSizeTextTypeUniformWithConfiguration(8,12,1,2);
        setBackground(host.shape(0xeb0c1826,10));setTextColor(Ui.MINT);
        setPadding(host.dp(3),0,host.dp(3),0);
        setOnClickListener(v->{expanded=!expanded;report(System.nanoTime());});
        reset();
    }
    void reset(){
        removeCallbacks(watchdog);
        sensor=-1;poseInfo=fitInfo="";requested=0;analysis.reset();poses.reset();started=last=refresh=0;
        phase="等待画面";details="";setText("相机 —    分析 —    姿态 —    绘制 — FPS    ·    等待画面");
    }
    @Override protected void onDetachedFromWindow(){reset();super.onDetachedFromWindow();}
    static String value(int v){return v<0?"—":Integer.toString(v);}
    private void report(long now){
        refresh=now;
        int p=poses.fps(now);
        if(p<0&&started>0&&now-started>1_000_000_000L&&phase.equals("找框"))p=0;
        String text=expanded?
            "目标 "+(requested>0?requested:"自动")+"  ·  "+phase+"  ·  "+details:
            "相机 "+value(sensor)+"  分析 "+value(analysis.fps(now))+"  姿态 "+value(p)+"  绘制 "+value(model.drawFps())+"  ·  "+(poseInfo.isEmpty()?phase:poseInfo);
        if(!text.contentEquals(getText()))setText(text);
    }
    void sample(int cameraRate,Scan s,Flank f,boolean tracked,String state,int votes){
        long now=System.nanoTime();
        if(last==0||now-last>1_100_000_000L){
            removeCallbacks(watchdog);postDelayed(watchdog,500);
            started=now;refresh=0;
        }
        last=now;sensor=cameraRate;requested=s.requestedFps;
        analysis.draw(now);
        if(tracked)poses.draw(now);
        if(now-refresh<185_000_000L)return;
        boolean pair=s.edge>=0||f!=null;
        if(pair){
            float tilt=f==null?s.tilt:f.tilt;
            int deg=Math.round((float)Math.toDegrees(tilt));
            int seen=f==null?Witness.seen(s.cells)+Witness.seen(s.neighbor):Witness.seen(f.front)+Witness.seen(f.cells);
            phase="双面 "+Math.min(deg,90-deg)+"°"+(tracked?"":" 待核");
            details=seen+"/18 格  "+state+(votes>0?" "+votes+" 帧":"");
        }else{
            phase=s.oblique?"斜面待核":s.located?"单面 "+state:s.follow?"找框":"固定框";
            details=s.quality+"/"+s.cells.length+" 格  "+state;
        }
        if(!fitInfo.isEmpty())details=fitInfo.trim()+"  "+state;
        if(s.cameraNanos>0)phase="找框 "+millis(s.cameraNanos);
        report(now);
    }
}
