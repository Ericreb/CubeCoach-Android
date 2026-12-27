package dev.cubecoach.vision;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Arrays;

/** Standalone 3x3 pose monitor. Local sticker memory provides visual landmarks
 * only. No data goes into six-face capture, the solver or the step matcher. */
public final class TrackActivity extends Ui implements Feed.Listener {
    private final Scan scan=new Scan(3);
    private final CaptureFusion fusion=new CaptureFusion();
    private boolean mapped;
    private final VisualPose pose=new VisualPose();
    private final byte[] colors=new byte[54],sample=new byte[54];
    private final int[] rank=new int[6],votes=new int[6],seenAt=new int[6],level=new int[6];
    private final long[] since=new long[6];
    private final float[] plane=new float[9];
    private int frameNo,faces;
    private long lastText;
    private Feed feed;
    private boolean active,requesting,denied;
    private Lens lens;
    private LiveCube cube;
    private MetricsBar metrics;
    private TextView degrees,memory,message,retry;

    private TextView centered(LinearLayout box,String text,int size,int color,int height){
        TextView v=add(box,label(text,size,color,true),-1,height,0,0);
        v.setGravity(Gravity.CENTER);
        return v;
    }
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        scan.follow=true;
        FrameLayout page=add(root(),new FrameLayout(this),-1,-1,0,0);
        boolean wide=getResources().getConfiguration().orientation==2;
        int h=getResources().getConfiguration().screenHeightDp;
        int strip=wide?Math.min(290,getResources().getConfiguration().screenWidthDp/2):-1;
        lens=new Lens();
        FrameLayout.LayoutParams preview=new FrameLayout.LayoutParams(-1,-1);
        if(wide)preview.setMarginStart(dp(strip));
        page.addView(lens,preview);
        LinearLayout panel=box(false);
        page.addView(panel,new FrameLayout.LayoutParams(wide?dp(strip):-1,-1,Gravity.START));
        panel.setPadding(dp(10),dp(8),dp(10),dp(10));
        LinearLayout top=add(panel,box(false),-1,-2,0,0);
        top.setBackground(shape(0xe10b1627,18));
        top.setPadding(dp(8),dp(7),dp(8),dp(7));
        LinearLayout bar=add(top,box(true),-1,34,0,0);
        add(bar,action("‹ 返回",13,this::finish),56,-1,0,0);
        TextView title=add(bar,label("三阶追踪测试",16,WHITE,true),0,-1,1,0);
        title.setGravity(Gravity.CENTER);
        add(bar,action("重置",13,this::reset),56,-1,0,0);
        int height=wide?Math.max(65,Math.min(150,h-216)):Math.max(88,Math.min(170,h/6));
        LinearLayout row=add(top,box(true),-1,height,0,3);
        LinearLayout left=add(row,box(false),0,-2,1,0);
        centered(left,"倾角",12,MUTED,22);
        degrees=centered(left,"—",21,MINT,32);
        cube=add(row,new LiveCube(this),0,-1,wide?1.7f:2.2f,0);
        LinearLayout right=add(row,box(false),0,-2,1,0);
        centered(right,"已看清",12,MUTED,22);
        memory=centered(right,"0 / 6 面",15,WHITE,32);
        metrics=add(top,new MetricsBar(this,cube),-1,25,0,3);
        add(panel,new View(this),-1,0,1,0);
        LinearLayout bottom=add(panel,box(false),-1,-2,0,4);
        bottom.setBackground(shape(0xe5101e32,18));
        bottom.setPadding(dp(8),dp(6),dp(8),dp(6));
        centered(bottom,"只翻整颗 · 不拧层",16,WHITE,25);
        message=centered(bottom,"",13,MINT,24);
        retry=add(bottom,action("重试",14,this::retry),-1,35,0,4);
        retry.setVisibility(View.GONE);
        reset();
    }
    private void reset(){
        scan.reset();pose.reset();metrics.reset();fusion.reset();mapped=false;
        Arrays.fill(colors,(byte)-1);
        Arrays.fill(rank,0);Arrays.fill(votes,0);
        for(int i=0;i<6;i++)colors[9*i+4]=(byte)i;
        frameNo=faces=0;lastText=0;
        memory.setText("0 / 6 面");degrees.setText("—");
        cube.release();cube.scan(3,colors,2,null,0,false,0);
        if(retry.getVisibility()!=View.VISIBLE)message.setText("露出一面，再慢慢倾斜 · 无需扫齐六面");
    }
    private void retry(){
        if(denied&&!shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)){
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:"+getPackageName())));
        }else{
            denied=false;start();
        }
    }
    private void start(){
        if(!active||feed!=null||requesting)return;
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            if(denied){error("请先允许使用相机");return;}
            requesting=true;
            requestPermissions(new String[]{Manifest.permission.CAMERA},1);
            return;
        }
        denied=false;
        retry.setVisibility(View.GONE);
        message.setText("露出一面，再慢慢倾斜 · 无需扫齐六面");
        feed=new Feed(this,false,false,3,getWindowManager().getDefaultDisplay().getRotation()*90,this);
        feed.start();
    }
    @Override public void onRequestPermissionsResult(int req,String[] p,int[] grants){
        super.onRequestPermissionsResult(req,p,grants);
        if(req!=1)return;
        requesting=false;
        denied=grants.length==0||grants[0]!=PackageManager.PERMISSION_GRANTED;
        start();
    }
    private void stop(){
        if(feed!=null){feed.close();feed=null;}
        metrics.reset();pose.reset();scan.reset();fusion.reset();
        Arrays.fill(votes,0);
        lens.image=null;lens.invalidate();
        degrees.setText("—");
    }
    @Override protected void onResume(){super.onResume();active=true;start();}
    @Override protected void onPause(){active=false;stop();super.onPause();}
    @Override protected void onDestroy(){cube.release();super.onDestroy();}
    @Override public void error(String reason){
        stop();message.setText(reason);
        retry.setText(denied&&!shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)?"打开相机权限设置":"重试");
        retry.setVisibility(View.VISIBLE);
    }
    // Store only complete, consecutive equal measurements. A pair of center
    // colors resolves roll, so it can correct an initially arbitrary top.
    private void keep(byte[] grid,int g,int confidence,long now){
        int f=g/4,start=f*9;
        if(rank[f]>=confidence||grid[4]!=f||Witness.seen(grid)!=9)return;
        boolean same=votes[f]>0&&level[f]==confidence&&seenAt[f]==frameNo-1;
        for(int i=0;i<9;i++){
            byte value=grid[LiveGeometry.screenIndex(3,i,g)];
            if(sample[start+i]!=value)same=false;
            sample[start+i]=value;
        }
        if(!same){votes[f]=0;since[f]=now;}
        level[f]=confidence;seenAt[f]=frameNo;
        if(++votes[f]<3||now-since[f]<90)return;
        System.arraycopy(sample,start,colors,start,9);
        finishFace(f,confidence);
    }
    private void finishFace(int f,int confidence){
        if(rank[f]==0)memory.setText(++faces+" / 6 面");
        rank[f]=confidence;
        // Standalone tracking may learn the six faces in any order. Wait
        // for a unique legal assembly before trusting their relative rolls.
        if(faces==6&&!mapped){
            FaceAlignment assembled=FaceAlignment.find(3,colors);
            if(assembled.legal.size()==1&&assembled.twisted.isEmpty()){
                System.arraycopy(assembled.legal.get(0),0,colors,0,54);mapped=true;
            }
        }
    }
    // A previously unseen face has four possible rolls. Pick the one closest
    // to the continuous orientation, even through the +/-45 degree wrap.
    private int quarter(int f){
        if(pose.grip<0)return 0;
        int first=ScanPose.predict(pose.grip/4,pose.grip&3,f),best=first;
        float score=-4;
        for(int i=0;i<4;i++){
            int t=(first+i)&3;
            LiveGeometry.observedBasis(f*4+t,scan.roll,-1,0,plane);
            float value=0;
            for(int k=0;k<9;k++)value+=plane[k]*pose.basis[k];
            if(value>score+.00001f){score=value;best=t;}
        }
        return best;
    }
    @Override public boolean useTracker(){return false;}
    @Override public void frame(int[] pixels,int w,int h,int[] result,int fps){
        measured(pixels,w,h,result,fps,null,-1);
    }
    @Override public void measured(int[] pixels,int w,int h,int[] result,int fps,Scan prepared,int sensor){
        if(!active||feed==null)return;
        if(lens.image==null||lens.image.getWidth()!=w||lens.image.getHeight()!=h)
            lens.image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        lens.image.setPixels(pixels,0,w,0,0,w,h);
        long now=SystemClock.elapsedRealtime();
        frameNo++;
        scan.push(pixels,w,h,.5f,.5f,.68f,now,prepared);
        Flank flank=scan.edge<0?scan.wide(pixels):null;
        int edge=flank==null?scan.edge:flank.edge;
        float roll=flank==null?scan.roll:flank.roll;
        float tilt=flank==null?scan.tilt:flank.tilt;
        byte[] a=flank==null?scan.cells:flank.front,b=flank==null?scan.neighbor:flank.cells;
        int g=-1;
        boolean exact=false;
        boolean merged=false;
        if(edge<0&&!mapped)merged=fusion.push(scan,pixels,colors,null,now,true);
        else fusion.reset();
        if(edge>=0&&Witness.seen(a)>=6&&Witness.seen(b)>=3){
            g=Witness.pose(a[4],b[4],edge);
            exact=g>=0;
        }else if(edge<0&&scan.located&&a[4]>=0&&
                (mapped||fusion.verifiedGrid||scan.solidGrid)&&
                (scan.optics==null||scan.optics.ridge==null)){
            if(fusion.showing)a=fusion.preview;
            int f=a[4],predicted=quarter(f);
            int match=ScanPose.match(3,colors,f,a,predicted);
            if(!mapped&&fusion.seenTurn>=0)match=fusion.seenTurn;
            exact=match>=0;
            g=4*f+(exact?match:predicted);
        }
        boolean tracked=mapped?
            pose.registered(scan,pixels,colors,flank,now)||
            pose.coast(scan.optics,edge<0&&exact?g:-1,roll,-1,0,now):
            pose.update(scan.optics,g,roll,edge,tilt,exact,now);
        if(tracked){
            boolean direct=g>=0&&pose.grip==g&&(pose.source==VisualPose.GRID||pose.source==VisualPose.PAIR);
            if(!mapped&&direct&&edge>=0){
                keep(a,g,2,now);
                if(!mapped)keep(b,Witness.neighbor(g,edge),2,now);
            }else if(!mapped&&direct&&merged&&fusion.face==g/4){
                System.arraycopy(ScanPose.canonical(3,fusion.preview,g&3),0,colors,9*(g/4),9);
                finishFace(g/4,1);
            }else if(!mapped&&direct&&fusion.rawSafe&&scan.quality==9&&scan.aligned&&(!scan.solid||scan.solidGrid))
                keep(a,g,1,now);
            cube.followPose(3,colors,pose,direct?a:null,rank[pose.grip/4]>0);
        }
        metrics.pose(pose);
        metrics.sample(sensor,scan,flank,tracked,tracked?"跟踪":"寻找中",0);
        if(now-lastText>=145){
            lastText=now;
            degrees.setText(tracked?Math.round(pose.degrees)+"°":"—");
            message.setText(mapped&&pose.source==VisualPose.MODEL?"已匹配 "+pose.model.points+" 格 · 只翻整颗，拧层后请重置":
                fusion.showing&&fusion.partial?"本面已读 "+fusion.verified+"/9 格 · 挪动手指补齐":
                tracked?"转动整颗，观察上方模型 · 灰格还没看清":
                faces>0?"正在重新定位 · 露出中心和格缝":"露出一面，再慢慢倾斜 · 无需扫齐六面");
        }
        lens.invalidate();
    }
    private final class Lens extends View {
        Bitmap image;
        private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
        private final RectF dest=new RectF();
        private float framing;
        Lens(){super(TrackActivity.this);setContentDescription("后置相机实时画面");}
        @Override protected void onDraw(Canvas canvas){
            if(image==null)return;
            float w=getWidth(),h=getHeight(),iw=image.getWidth(),ih=image.getHeight();
            float fit=Math.min(w/iw,h/ih),fill=Math.max(w/iw,h/ih);
            if(framing==0)framing=fill;
            if(scan.oblique)framing=fit;
            else if(scan.located&&scan.side>0){
                float r=.5f*scan.side*(float)(Math.abs(Math.cos(scan.roll))+Math.abs(Math.sin(scan.roll)))+4;
                float rx=r+Math.abs(scan.x+.5f*(scan.side-iw)),ry=r+Math.abs(scan.y+.5f*(scan.side-ih));
                framing=Math.min(framing,Math.min(w*.49f/rx,h*.49f/ry));
            }
            float scale=Math.max(fit,Math.min(fill,framing));
            float x=(w-iw*scale)*.5f,y=(h-ih*scale)*.5f;
            dest.set(x,y,w-x,h-y);
            canvas.drawBitmap(image,null,dest,paint);
        }
    }
}
