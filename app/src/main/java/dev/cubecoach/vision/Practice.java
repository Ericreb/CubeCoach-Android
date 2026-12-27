package dev.cubecoach.vision;

import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static dev.cubecoach.vision.Ui.*;
import static dev.cubecoach.vision.Sight.*;
import static dev.cubecoach.vision.Puzzle.*;

/** Uses InputActivity's existing camera. Pose changes never start another solver
 * job. Matching and UI run on the camera's delivery thread (the main looper);
 * search and first-move comparisons use a separate, cancellable serial queue. */
final class Practice extends FrameLayout {
    private static final int GOLD=0xffffc773;
    private final InputActivity host;
    private final LiveCube model;
    private final Lens lens;
    private final MetricsBar metrics;
    private float[] mainQuad,adjacentQuad;
    private final VisualPose visual=new VisualPose();
    private final PlaneCue supplement=new PlaneCue();
    private boolean fading,detached,repaint,layerPreview;
    private long receiptUntil;
    private final PracticeHints hints=new PracticeHints();
    private boolean watching,streamPaused,needsFrame;
    private boolean halfReceipt;
    private int displayGrip=-1,displayEdge=-1;
    private float displayTilt,displayRoll;
    private final TextView remaining,method,notation,verb,status,hint,comparison,playback;
    private final ExecutorService executor=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final int n;
    private final Scan scan;
    private byte[] state;
    private int[] path;
    private int idx,grip=-1,serial,lastTop=-1,topCount,offer=-1,other=-1;
    private int shown=-1,mode=SEEK;
    private float roll;
    private Sight sight;
    private Follow follow;
    private int[][] routes;
    private int extra;
    private final Guidance guidance=new Guidance();
    private final LinearLayout panel,hud,card;
    private boolean completionVisible;
    private boolean dialog,closed,failed,comparing;
    private String cameraError;
    private Future<?> job;
    private final int[][] choices=new int[6][];
    private final boolean[] searched=new boolean[6];

    Practice(InputActivity activity,int size,byte[] start,int initial,Bundle saved){
        super(activity);host=activity;n=size;state=start.clone();scan=new Scan(n);scan.follow=true;
        setBackgroundColor(BG);
        boolean wide=getResources().getConfiguration().orientation==2;
        int height=getResources().getConfiguration().screenHeightDp;
        boolean small=height<660;
        lens=new Lens();addView(lens,new LayoutParams(-1,-1));
        panel=host.box(false);
        LayoutParams bounds=new LayoutParams(wide?host.dp(220):-1,-1,wide?Gravity.START:Gravity.TOP);
        addView(panel,bounds);
        int inset=wide?9:small?15:19;
        panel.setPadding(d(inset),d(small?7:13),d(inset),d(small?12:22));
        FrameLayout line=host.add(panel,new FrameLayout(host),-1,46,0,0);
        TextView back=host.iconButton("back","返回扫描",this::leave);
        back.setBackground(host.shape(0x80101b2c,22));
        line.addView(back,new LayoutParams(d(44),d(44),Gravity.START|Gravity.CENTER_VERTICAL));
        TextView title=host.label("AR 还原",wide?16:18,WHITE,true);
        title.setGravity(Gravity.CENTER);
        title.setShadowLayer(d(5),0,0,0xe6000000);
        title.setContentDescription("AR 还原，查看操作说明");
        title.setOnClickListener(v->help());
        line.addView(title,new LayoutParams(d(wide?62:86),-1,Gravity.CENTER));
        playback=host.action("3D 还原",14,()->host.endGuide(state,true));
        GradientDrawable glass=host.shape(0x97101b2c,14);
        glass.setStroke(d(1),0x28daebff);
        playback.setBackground(glass);
        line.addView(playback,new LayoutParams(d(wide?66:82),d(42),Gravity.END|Gravity.CENTER_VERTICAL));
        LinearLayout bar=hud=host.add(panel,host.box(true),-1,wide?80:small?84:Math.min(115,height/7),0,7);
        bar.setPadding(d(5),0,d(5),0);
        LinearLayout left=host.add(bar,host.box(false),0,-2,1,0);
        center(left,"剩余",12,MUTED,false,19);
        remaining=center(left,"···",25,WHITE,true,33);
        method=center(left,"计算中",12,MINT,false,20);
        model=host.add(bar,new LiveCube(host),0,-1,wide?1.12f:1.23f,0);
        LinearLayout right=host.add(bar,host.box(false),0,-2,1,0);
        center(right,"动作",12,MUTED,false,19);
        notation=center(right,"—",25,MINT,true,33);
        verb=center(right,"对准一面",13,WHITE,true,20);
        metrics=host.add(panel,new MetricsBar(host,model),-1,23,0,3);
        metrics.setVisibility(GONE);
        host.add(panel,new View(host),-1,0,1,0);

        card=host.add(panel,host.box(false),-1,-2,0,3);
        card.setBackground(host.shape(0xee101e32,19));
        card.setPadding(d(10),d(small?9:13),d(10),d(small?9:13));
        status=center(card,"正在计算还原路线",17,WHITE,true,25);
        hint=center(card,"保持一个面朝向后置镜头",13,MUTED,false,23);
        // The camera overlay contains no tap-to-advance or route controls.
        comparison=center(card,"",13,MINT,false,22);
        comparison.setVisibility(GONE);
        if(saved!=null){
            path=saved.getIntArray("guidePath");idx=saved.getInt("guideIndex");
            initial=saved.getInt("guideGrip",initial);
            extra=saved.getInt("extra");
        }
        preview(initial<0?8:initial,0);
        if(path==null)solve();
        else prepare();
    }
    void save(Bundle b){
        b.putByteArray("guide",state);b.putIntArray("guidePath",path);b.putInt("guideIndex",idx);
        b.putInt("extra",extra);b.putInt("guideGrip",grip);
    }
    private TextView center(LinearLayout parent,String msg,int sp,int color,boolean bold,int height){
        boolean row=parent.getOrientation()==LinearLayout.HORIZONTAL;
        TextView text=host.add(parent,host.label(msg,sp,color,bold),row?0:-1,height,row?1:0,0);
        text.setGravity(Gravity.CENTER);
        text.setShadowLayer(d(4),0,d(1),0xf0000000);return text;
    }
    private int d(int x){return host.dp(x);}
    private int left(){return path==null?-1:path.length-idx;}
    private int next(){return left()>0?path[idx]:-1;}
    private void preview(int g,float radians){
        grip=g;roll=radians;
        if(visual.source!=VisualPose.LOST)model.followPose(n,state,visual,null,true);
        else if(displayGrip==g)model.track(n,state,g,displayRoll,displayEdge,displayTilt);
        else model.scan(n,state,g/4,null,g&3,true,roll);
    }
    private void set(TextView t,String msg){
        if(!msg.contentEquals(t.getText()))t.setText(msg);
    }
    private void solve(){
        if(job!=null)job.cancel(true);
        final int ticket=++serial;
        final byte[] input=state.clone();
        path=null;idx=0;failed=false;routes=null;follow=null;sight=null;extra=0;comparing=false;
        clearReading();preview(grip,0);update();
        job=executor.submit(()->{
            int[] primary=Puzzle.solve(n,input);
            boolean compare=n==3&&primary!=null&&primary.length>8;
            int[][] bank=new int[24][];
            if(compare)ui.post(()->{
                if(closed||ticket!=serial)return;
                comparing=true;update();
            });
            int[] answer=compare?Grip.compare(n,input,primary,bank):primary;
            int[][] plans=compare?Comfort.starts(input,answer,bank):null;
            if(Thread.currentThread().isInterrupted())return;
            ui.post(()->{
                if(closed||ticket!=serial)return;
                if(answer==null||answer.length>0&&answer[0]<0){failed=true;update();return;}
                path=answer;routes=plans;
                prepare(compare?bank:null);
            });
        });
    }
    private void prepare(){prepare(null,-1);}
    private void prepare(int[][] bank){prepare(bank,-1);}
    private void prepare(int[][] bank,int measuredGrip){
        if(job!=null)job.cancel(true);
        final int ticket=++serial;
        Arrays.fill(choices,null);Arrays.fill(searched,false);
        if(idx!=0)routes=null;
        sight=left()>0?Sight.start(n,state,path,idx):null;
        follow=sight==null?null:new Follow(sight);
        clearReading();
        guidance.handoff(sight,measuredGrip);
        preview(grip,0);update();
        // Compare the six starts just once, while the user is exploring.
        // Never make the primary instruction jump during hand movement.
        if(idx!=0||left()<=1||n!=3)return;
        if(bank!=null){
            System.arraycopy(bank,0,choices,0,6);
            Arrays.fill(searched,true);return;
        }
        int first=grip/4;
        final int[] route=path;
        final byte[] base=state.clone();
        job=executor.submit(()->{
            for(int j=0;j<6&&!Thread.currentThread().isInterrupted();j++){
                final int f=(first+j)%6;
                int[] plan=Grip.opening(n,base,f,route);
                ui.post(()->{
                    if(closed||ticket!=serial)return;
                    choices[f]=plan;searched[f]=true;update();
                });
            }
        });
    }
    private void advance(){
        if(left()<=0)return;
        int m=next();
        halfReceipt=m%3==1;
        receiptUntil=SystemClock.elapsedRealtime()+650;
        Puzzle.turn(n,state,m);idx++;
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);prepare(null,sight.pose);
    }
    int[] remainingPath(){return path==null?null:Arrays.copyOfRange(path,idx,path.length);}
    void leave(){if(completionVisible)host.finishToLanding();else host.endGuide(state,false);}
    private void showCompletion(){
        if(completionVisible||closed)return;
        completionVisible=true;
        lens.setVisibility(GONE);
        panel.setVisibility(GONE);
        boolean wide=getResources().getConfiguration().orientation==2;
        boolean small=getResources().getConfiguration().screenHeightDp<660;
        LinearLayout page=host.box(false);
        page.setBackgroundColor(BG);
        page.setPadding(d(20),d(small?5:13),d(20),d(small?13:26));
        FrameLayout top=host.add(page,new FrameLayout(host),-1,46,0,0);
        top.addView(host.iconButton("back","返回首页",host::finishToLanding),
                new LayoutParams(d(44),d(44),Gravity.START|Gravity.CENTER_VERTICAL));
        TextView title=host.label("还原完成",18,WHITE,true);
        title.setGravity(Gravity.CENTER);
        top.addView(title,new LayoutParams(d(110),-1,Gravity.CENTER));
        LinearLayout body=host.add(page,host.box(wide),-1,0,1,0);
        CubeView solved=host.add(body,new CubeView(host),wide?0:-1,wide?-1:0,1,0);
        solved.set(n,state.clone());
        solved.setContentDescription("已还原的魔方");
        LinearLayout footer=host.add(body,host.box(false),wide?0:-1,wide?-1:-2,wide?1:0,0);
        footer.setGravity(Gravity.CENTER);
        center(footer,"六面已还原",28,WHITE,true,42);
        center(footer,(n==3?"三阶":"二阶")+"魔方 · "+(idx>0?idx+" 步完成":"已是整色"),15,MUTED,false,28);
        TextView again=host.add(footer,host.action("再还原一次",16,host::restartAR),-1,small?47:56,0,small?14:25);
        host.selected(again,true);
        host.add(footer,host.action("回到首页",16,host::finishToLanding),-1,small?47:56,0,11);
        addView(page,new LayoutParams(-1,-1));
        // Stop the preview after the final frame has returned to its owner.
        post(()->{if(!closed&&isAttachedToWindow())host.parkSolvedCamera();});
    }
    private void clearReading(){
        layerPreview=false;
        hints.reset();streamPaused=needsFrame=false;
        if(watching)hints.start(SystemClock.elapsedRealtime());
        repaint=fading=detached=false;guidance.reset();supplement.reset();lens.forget();scan.reset();shown=-1;mode=SEEK;other=-1;topCount=0;lastTop=-1;
        mainQuad=adjacentQuad=null;
        if(follow!=null){follow.reset();follow.anchorGrip=grip;}
    }
    void pause(){
        stopWatch();
        lens.image=null;metrics.reset();visual.reset();receiptUntil=0;
        if(layerPreview)model.track(n,state,follow.heldGrip,follow.front.bodyRoll(),-1,0);
        boolean offered=guidance.offered;
        clearReading();
        if(offered&&sight!=null){guidance.offered=true;sight.tracker.armed=true;}
        update();
    }
    // Runs independently of camera deliveries. Never drive a camera vote
    // from this callback. Hide stale arrows until another frame arrives.
    private final Runnable monitor=new Runnable(){
        @Override public void run(){
            if(closed||!watching||dialog)return;
            long delay=hints.streamDelay(SystemClock.elapsedRealtime());
            if(delay==0){
                // Solving can finish after a camera stalls. Keep watching
                // until there is a live step for which we can show help.
                if(left()<0&&!failed){ui.postDelayed(this,PracticeHints.STREAM_MS);return;}
                watching=false;update();return;
            }
            ui.postDelayed(this,delay);
        }
    };
    void watch(){
        if(watching||dialog||closed)return;
        watching=true;hints.start(SystemClock.elapsedRealtime());
        ui.postDelayed(monitor,PracticeHints.STREAM_MS);
    }
    private void stopWatch(){
        watching=false;ui.removeCallbacks(monitor);
    }
    void error(String message){
        cameraError=message;pause();
    }
    void release(){
        stopWatch();
        closed=true;lens.forget();serial++;if(job!=null)job.cancel(true);executor.shutdownNow();
        lens.image=null;model.release();
    }
    // Visual measurements do not advance a step. Keep the last confirmed
    // colors through weak frames, and use the strongest available pose now.
    private boolean track(Flank f,boolean accepted,int[] pixels){
        mainQuad=adjacentQuad=null;
        int g=-1,e=-1;boolean exact=false;
        float angle=scan.roll,tilt=0;
        // A witnessed moving layer should not roll the entire model.
        // Suppress the display-only projected cue during the preview.
        if(n==3&&!accepted&&other<0&&follow!=null&&follow.front.preview()){
            if(!layerPreview){visual.reset();supplement.reset();}
            layerPreview=true;
            model.frontLayer(n,state,follow.heldGrip,follow.front.bodyRoll(),follow.front.radians());
            metrics.layer(follow.front.radians(),follow.front.fresh());
            return follow.front.fresh();
        }
        if(layerPreview){layerPreview=false;visual.reset();}
        // At acceptance the live pixels already show the updated stickers.
        // Fitting them against the old state would rotate the thumbnail
        // a second time on the transition to the next step.
        byte[] displayed=hints.preview(sight,state,accepted);
        boolean fitted=n==3&&visual.registered(scan,pixels,displayed,f,SystemClock.elapsedRealtime());
        if(f!=null||scan.edge>=0){
            int rawEdge=f==null?scan.edge:f.edge;
            byte[] a=f==null?scan.cells:f.front,b=f==null?scan.neighbor:f.cells;
            int raw=Witness.pose(a[4],b[4],rawEdge);
            if(raw<0||Witness.seen(a)<6||Witness.seen(b)<3)return drift(displayed,-1,0,-1,0,false,fitted);
            angle=f==null?scan.roll:f.roll;
            tilt=f==null?scan.tilt:f.tilt;
            boolean swap=follow!=null&&follow.pairGrip>=0&&follow.swapped;
            g=swap?Witness.neighbor(raw,rawEdge):raw;
            e=swap?rawEdge^2:rawEdge;
            if(swap)tilt=(float)(Math.PI/2)-tilt;
            if(follow!=null&&follow.pairGrip==g&&follow.pairEdge==e){
                float[] front=f==null?scan.quad:f.quad,side=f==null?scan.sideQuad:f.sideQuad;
                mainQuad=swap?side:front;adjacentQuad=swap?front:side;
                exact=follow.pairResult==Witness.BEFORE||follow.pairResult>=0;
            }
        }else if(n==3&&follow!=null&&follow.partial.active){
            g=follow.partial.grip;exact=g>=0;
        }else if(scan.located&&scan.quality>=n*n-1){
            if(sight!=null&&sight.pose>=0&&(shown>=0||accepted))g=sight.pose;
            if(g<0)g=Grip.single(Grip.matches(n,displayed,scan.cells));
            exact=g>=0;

        }
        return drift(displayed,g,angle,e,tilt,exact,fitted);
    }
    private boolean drift(byte[] displayed,int g,float angle,int e,float tilt,boolean exact,boolean fitted){
        boolean seen=fitted||(n==3?
            visual.coast(scan.optics,exact?g:-1,angle,e,tilt,SystemClock.elapsedRealtime()):
            visual.update(scan.optics,g,angle,e,tilt,exact,SystemClock.elapsedRealtime()));
        metrics.pose(visual);
        if(seen){
            displayGrip=visual.grip;displayRoll=angle;displayTilt=tilt;displayEdge=e;
            model.followPose(n,displayed,visual,null,true);
        }
        return seen;
    }
    private boolean chooseRoute(int center){
        if(routes==null||center<0||center>5)return false;
        int[] chosen=routes[center];routes=null;
        if(chosen==null||chosen==path)return false;
        extra=chosen.length-path.length;
        path=chosen;sight=Sight.start(n,state,path,0);
        guidance.reset();hints.reset();
        follow=new Follow(sight);follow.anchorGrip=grip;
        return true;
    }
    void frame(int[] pixels,int w,int h,Scan prepared,int sensor){
        if(closed||dialog)return;
        watch();
        if(lens.image==null||lens.image.getWidth()!=w||lens.image.getHeight()!=h)
            lens.image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        lens.image.setPixels(pixels,0,w,0,0,w,h);
        long now=SystemClock.elapsedRealtime();
        scan.push(pixels,w,h,.5f,.5f,.68f,now,prepared);
        if(left()<=0){
            hints.start(now);
            if(cameraError!=null){cameraError=null;update();}
            Flank side=n==3&&scan.edge<0?scan.wide(pixels):null;
            metrics.sample(sensor,scan,side,track(side,false,pixels),left()==0?"完成":"跟踪",0);
            lens.invalidate();return;
        }
        cameraError=null;
        int top=n==3&&scan.located&&scan.quality==9?SideHint.above(scan,pixels):-1;
        if(lastTop==top)topCount++;else{topCount=1;lastTop=top;}
        // Choose once, from the first reliable live grip. The last scanned
        // center is often face down by now. Never replan on a later roll.
        if(routes!=null&&scan.streak>=3&&scan.located&&scan.aligned&&
                !scan.oblique&&scan.quality==9&&Grip.matches(3,state,scan.cells)!=0)
            chooseRoute(scan.cells[4]);
        boolean accepted=guidance.frame(follow,scan,pixels,topCount>=4?top:-1,now);
        // Re-arm only BEFORE the first displayed command. A partially covered
        // view or a reliable pair may be the first dependable starting grip.
        if(routes!=null&&!accepted&&sight.phase==GUIDE&&sight.pose>=0&&
           (follow.partial.active||follow.pairResult==Witness.BEFORE)&&
           chooseRoute(sight.pose/4)){
            supplement.reset();
            accepted=guidance.frame(follow,scan,pixels,topCount>=4?top:-1,now);
        }
        if(sight.cue>=0||accepted)routes=null;
        mode=sight.phase;shown=sight.cue;
        // Keep the last mismatch internally to request its witness view.
        // Its correction cue expires with the supporting frame.
        other=mode==FIX?sight.other:-1;
        boolean measured=track(follow.flank,accepted,pixels);
        if(sight.pose>=0)grip=sight.pose;
        // Only re-display an already armed step. This separate reading is
        // never sent to the confirmation voter or the solver.
        int again=layerPreview?-1:supplement.read(sight,visual,pixels,scan,now);
        boolean candidate=!accepted&&again>=0&&shown<0;
        if(!accepted)shown=guidance.present(follow,scan,candidate?again:shown,
                candidate?supplement.grip:sight.pose,candidate,
                follow.heldCue>=0&&follow.heldCue<15&&!detached&&lens.retained,now);
        repaint=candidate&&shown>=0;
        if(repaint){
            mode=GUIDE;
            mainQuad=supplement.quad;adjacentQuad=null;
            lens.forget();
        }
        fading=false;
        if(shown>=0){
            detached=false;
            if(mode==GUIDE&&!repaint)lens.remember();
        }else if(follow.heldCue>=0&&follow.heldCue<15&&guidance.phase==Guidance.NONE){
            if(visual.moved||visual.source==VisualPose.FOLD&&visual.degrees>24||
                    measured&&visual.grip/4!=follow.heldGrip/4)detached=true;
            if(!detached&&lens.retained){
                fading=true;lens.expireAt(follow.holdUntil);
            }
        }else detached=true;
        String kind=accepted?"已确认":other>=0?"纠正":shown>=0?"锁定":
            follow.movement==Motion.MOVING?"运动":follow.checking?"核对":measured?"跟踪":"读色";
        if(follow.partial.active)kind="可见 "+follow.partial.visible+" 格";
        metrics.sample(sensor,scan,follow.flank,measured,kind,follow.votes);
        if(accepted){advance();return;}
        hints.frame(follow,scan,pixels,guidance,shown>=0||fading,
                layerPreview&&follow.front.midpoint(),now);
        update();
    }
    private String motion(int m){
        if(m<0)return "稍停一下";
        int face=m/3;
        if(face==5)return "换面";
        if(face==2)return m%3==1?"正面半圈":m%3==0?"正面顺时针":"正面逆时针";
        String strip=new String[]{"上排","右列","","下排","左列"}[face];
        if(m%3==1)return strip+"半圈";
        return strip+(m%3==0?new String[]{"向左","向上","","向右","向下"}:
            new String[]{"向右","向下","","向左","向上"})[face];
    }
    private String turnName(int f){
        return n==3?COLORS[f]+"心面":LABEL[Grip.local(grip,3*f)/3]+"面";
    }
    private String measure(){
        if(path==null)return failed?"未找到":"计算中";
        if(left()==0)return "完成";
        return n==2||path.length<=8?"最短解":extra>0?"少换面 +"+extra+"步":"少换面";
    }
    private void update(){
        if(closed)return;
        boolean done=left()==0,ready=shown>=0;
        int label=fading?follow.heldCue:shown;
        boolean wrong=other>=0,half=wrong&&next()%3==1&&other/3==next()/3;
        boolean swap=guidance.phase==Guidance.SWITCH;
        boolean wait=guidance.phase==Guidance.WAIT;
        boolean confirmView=guidance.offered&&!ready&&!fading;
        int target=guidance.center;
        long now=SystemClock.elapsedRealtime();
        boolean midpoint=layerPreview&&follow.front.midpoint();
        int assist=left()>0&&cameraError==null&&!dialog?hints.current(now):PracticeHints.NORMAL;
        streamPaused=assist==PracticeHints.PAUSED;
        needsFrame=assist==PracticeHints.FRAME;
        if(needsFrame)swap=false;
        boolean change=assist==PracticeHints.NEIGHBOR||assist==PracticeHints.CHECK;
        boolean whole=!needsFrame&&(swap||change||target>=0);
        set(remaining,path==null?"···":left()+" 步");
        boolean canPreview=failed||left()>0;
        if(playback.isEnabled()!=canPreview)host.enabled(playback,canPreview);
        set(method,n==2?"二阶":"三阶");
        method.setTextColor(whole?PivotArrow.SKY:MINT);
        verb.setTextColor(streamPaused||wrong?GOLD:whole?PivotArrow.SKY:MINT);
        set(notation,done?"✓":streamPaused?"—":whole?"整颗":label>=0?code(label):"—");
        set(verb,done?"已还原":streamPaused?"画面暂停":needsFrame?"对准一面":swap?guidance.reason():whole?"换面":label>=0?motion(label):
                wait||confirmView?"核对中":"对准一面");
        notation.setTextColor(streamPaused?GOLD:whole?PivotArrow.SKY:wrong?GOLD:MINT);
        String primary,secondary;
        if(cameraError!=null){primary="镜头暂不可用";secondary=cameraError;}
        else if(failed){primary="没有找到解法";secondary="返回录入，核对六面";}
        else if(path==null){primary=comparing?"正在比较六面的起手":"正在计算还原路线";secondary="对准一面，稍等一下";}
        else if(done){primary=path.length==0?"六面已经还原":"六面还原完成";secondary=path.length==0?"无需拧层":"本段完成 "+idx+" 步 · 整颗换面不计步";}
        else if(assist!=PracticeHints.NORMAL){
            primary=hints.title(assist);secondary=hints.detail(assist,guidance.offered);
        }else if(swap){
            primary=PivotArrow.LABEL[guidance.edge]+"  90°";
            String face=target>=0?COLORS[target]+"色中心":"相邻面";
            secondary=guidance.checkingTurn()?face+"朝镜头核对 · 别重复拧":
                    face+"朝镜头 · 不拧层，不计步";
        }else if(fading){
            primary=motion(label)+(label%3==1?"  180°":"  90°");
            secondary="拧过就稍停，别重复拧";
        }else if(midpoint){
            primary="正面半圈 · 已转约 90°";
            secondary="沿刚才的方向再转 90°，转完稍停";
        }else if(wait&&guidance.indistinguishable){
            primary="单面图案无法区分转向";
            secondary="别重复拧 · 若换面仍分不清，请重新录入";
        }else if(hints.midway()&&!ready&&target<0){
            primary="正在核对半圈";
            secondary="转好后稍停，别重复拧";
        }else if(wait){
            primary=confirmView?"正在核对动作":"正在确定朝向";
            secondary=confirmView?"稍停一下，不用重复拧":
                    guidance.waitingForGrid?"让完整一面入镜":"各层不动，停稳一下";
        }else if(wrong&&ready){
            boolean same=next()/3==other/3;
            primary=(half?"半圈还差 ":same?"调整 · ":"先转回 · ")+motion(shown)+(shown%3==1?" 180°":" 90°");
            secondary=half?"沿箭头再转一次，停稳自动核对":same?
                "已识别"+turnName(other/3)+Puzzle.action(other)+" · 按箭头修正":"这层与计划不同 · 跟箭头退回";
        }else if(!ready){
            if(mode==CONFLICT){
                primary="图案与记录不符";secondary="先别拧层 · 让完整一面入镜";
            }else if(target>=0){
                primary="让"+COLORS[target]+"色中心朝向镜头";
                secondary=guidance.checkingTurn()?"核对上一步 · 也可翻到其他邻面":"只翻整颗 · 不拧层";
            }else{
                primary="让一个完整的面朝向镜头";
                secondary=confirmView?"正在核对 · 别重复拧":"露出四角，先别拧层";
            }
        }else{
            primary=motion(shown)+(shown%3==1?"  180°":"  90°");
            secondary="只拧标出的层 · 停稳后自动核对";
        }
        // A receipt never delays the following arrow or masks a warning.
        if(assist==PracticeHints.NORMAL&&!done&&cameraError==null&&!failed&&path!=null&&!wrong&&!swap&&!fading&&
                !confirmView&&mode!=CONFLICT&&target<0&&now<receiptUntil){
            String receipt=halfReceipt?"上一步半圈已确认":"上一步已确认";
            if(!ready)primary=receipt+"  ✓";
            secondary=ready?receipt+" · 按新箭头继续":"先别拧层，保持一面入镜";
        }
        set(status,primary);
        status.setTextColor(streamPaused?GOLD:whole?PivotArrow.SKY:wrong||cameraError!=null||failed?GOLD:done?MINT:WHITE);
        set(hint,secondary);
        offer=-1;
        String info="";
        if(!streamPaused&&ready&&!fading&&!wrong&&idx==0&&n==3&&grip>=0){
            int front=grip/4;
            if(next()/3==front)info="推荐从正面开始  ·  "+left()+" 步";
            else if(left()==1)info="只需转一层  ·  换面不增加步数";
            else if(!searched[front])info="正在比较先转"+turnName(front)+"的路线…";
            else if(choices[front]==null)info="沿用当前路线  ·  换握不计步";
            else{
                offer=front;
                int len=choices[offer].length,diff=len-left();
                info="若先转"+turnName(offer)+"需 "+len+" 步  ·  "+
                    (diff==0?"同样长":diff>0?"多 "+diff+" 步":"少 "+(-diff)+" 步");
            }
        }
        set(comparison,info);
        if(done)showCompletion();
        lens.invalidate();
    }
    private void help(){
        if(dialog||closed)return;
        dialog=true;stopWatch();
        new AlertDialog.Builder(host).setTitle("AR 还原")
            .setMessage("看手机画面，跟着箭头转。相机自动核对，剩余步数减少后再拧下一步。\n\n"+
                "绿色箭头 · 只拧标出的层\nU 上、R 右、F 前、D 下、L 左。′ 表示正对这层逆时针转，2 表示半圈。90° 和 180° 各算一步。\n\n"+
                "蓝色箭头 · 整颗换面\n握住全部层一起翻，不计步。箭头给出推荐方向。你也可以自由换面，看清新握法后指引会跟着调整。\n\n"+
                "没有箭头时\n先看底部提示。若提示整颗换面，把旁边任意一面转到镜头前，保持各层不动。\n\n"+
                "核对中 · 别重复拧\n正面转完后，如果还在核对，可以直接让任一邻面朝镜头。看到新箭头就从当前握法继续，无需翻回来。\n\n"+
                "只拧错一步时，按纠正箭头调整。连续误拧多步，或二阶换面后仍分不清转向，请返回重新录入。\n\n"+
                "3D 还原\n点右上角查看剩余步骤演示，返回后继续当前进度。")
            .setPositiveButton("关闭",null)
            .setOnDismissListener(d->{
                dialog=false;
                // Clear stale motion samples, but keep a previously shown
                // instruction eligible for verification on fresh frames.
                if(!closed){
                    boolean offered=guidance.offered;
                    clearReading();
                    if(offered&&sight!=null){guidance.offered=true;sight.tracker.armed=true;}
                    watch();
                    update();
                }
            }).show();
    }

    private final class Lens extends View {
        private final GuideArrow arrow=new GuideArrow();
        private final PivotArrow pivot=new PivotArrow();
        private boolean ticking;
        private final Runnable shimmer=()->{
            ticking=false;
            if(!closed&&imageVisible()&&isShown()&&!dialog)invalidate();
        };
        private boolean imageVisible(){return image!=null&&!streamPaused&&!needsFrame;}
        private long lightTime(){
            if(!ValueAnimator.areAnimatorsEnabled()||!hasWindowFocus()||!isShown())return 0;
            // Only rendered arrows request a follow-up draw. No polling outside
            // the live guide, no changes to the camera or verification clocks.
            if(!ticking){
                ticking=true;
                postOnAnimationDelayed(shimmer,20);
            }
            return SystemClock.uptimeMillis();
        }
        private float lightPhase(){return ArrowLight.phase(lightTime());}
        @Override protected void onDetachedFromWindow(){
            removeCallbacks(shimmer);ticking=false;
            super.onDetachedFromWindow();
        }
        private float lastX,lastY,lastSpan,lastRoll;
        private final float[] memory=new float[8];
        private boolean retained,project;
        private long expiry;
        private final Runnable timeout=()->{
            if(fading&&!closed&&SystemClock.elapsedRealtime()>=expiry){
                fading=false;detached=true;Practice.this.update();
            }
        };
        void remember(){
            retained=true;project=mainQuad!=null;
            if(project)System.arraycopy(mainQuad,0,memory,0,8);
            lastSpan=scan.side;lastRoll=scan.roll;
            lastX=scan.x+lastSpan*.5f;lastY=scan.y+lastSpan*.5f;
        }
        void forget(){retained=false;expiry=0;removeCallbacks(timeout);}
        void expireAt(long end){
            if(expiry==end)return;
            expiry=end;removeCallbacks(timeout);
            postDelayed(timeout,Math.max(1,end-SystemClock.elapsedRealtime()+1));
        }
        private void held(Canvas c,float x,float y,float scale){
            int cue=follow.heldCue;
            long left=expiry-SystemClock.elapsedRealtime();
            if(left<=0||cue<0)return;
            int alpha=(int)Math.min(216,60+left*.43f);
            int save=c.saveLayerAlpha(0,0,getWidth(),getHeight(),alpha);
            c.translate(x,y);c.scale(scale,scale);
            if(project){
                if(plane.setPolyToPoly(square,0,memory,0,4)){
                    c.concat(plane);arrow.draw(c,500,500,1000,0,n,cue,0);
                }
            }else arrow.draw(c,lastX,lastY,lastSpan,lastRoll,n,cue,0);
            c.restoreToCount(save);
            lightTime();
        }
        private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private final RectF bounds=new RectF();
        private final boolean wide=getResources().getConfiguration().orientation==2;
        private Bitmap image;
        private float framing;
        private int gradientHeight;
        private final Paint shade=new Paint();
        private void vignette(Canvas c,int w,int h){
            if(gradientHeight!=h){
                gradientHeight=h;
                shade.setShader(new LinearGradient(0,0,0,h,new int[]{
                    0xcf07111e,0x8507111e,0x0007111e,0x0007111e,0x9907111e,0xf007111e},
                    new float[]{0,.13f,.28f,.73f,.89f,1},Shader.TileMode.CLAMP));
            }
            c.drawRect(0,0,w,h,shade);
        }
        private final Matrix plane=new Matrix();
        private final float[] square={0,0,1000,0,1000,1000,0,1000};
        private final Path contour=new Path();
        private void outline(Canvas c,float[] quad,int ink,float scale){
            contour.rewind();contour.moveTo(quad[0],quad[1]);
            for(int i=2;i<8;i+=2)contour.lineTo(quad[i],quad[i+1]);
            contour.close();
            pen.setStyle(Paint.Style.STROKE);pen.setStrokeJoin(Paint.Join.ROUND);
            pen.setColor(ink);pen.setStrokeWidth(d(2)/scale);c.drawPath(contour,pen);
        }
        private void projected(Canvas c,float x,float y,float scale){
            int save=c.save();c.translate(x,y);c.scale(scale,scale);
            if(adjacentQuad!=null)outline(c,adjacentQuad,shown<0?PivotArrow.SKY:0x85ffffff,scale);
            outline(c,mainQuad,shown<0?PivotArrow.SKY:0xd6efffff,scale);
            if(shown>=0&&plane.setPolyToPoly(square,0,mainQuad,0,4)){
                c.concat(plane);
                arrow.draw(c,500,500,1000,0,n,shown,lightPhase());
            }
            c.restoreToCount(save);
        }
        Lens(){super(host);setContentDescription("后置相机 · 实物转动指引");}
        @Override protected void onDraw(Canvas c){
            if(image==null||closed)return;
            int w=getWidth(),h=getHeight();
            int gap=wide?d(220):0;
            float iw=image.getWidth(),ih=image.getHeight();
            // Portrait starts edge to edge. Back out when either outer
            // sticker would leave the screen. Retain the widest framing
            // for this session so a brief occlusion cannot pump the zoom.
            float fit=Math.min((w-gap)/iw,h/ih);
            float fill=Math.max((w-gap)/iw,h/ih);
            if(framing==0)framing=wide?fit:fill;
            if(mainQuad!=null)framing=fit;
            else if(scan.located&&scan.side>0||scan.oblique){
                float radius=scan.side*.5f*(float)(Math.abs(Math.cos(scan.roll))+Math.abs(Math.sin(scan.roll)));
                float half=radius+Math.abs(scan.x+scan.side*.5f-iw*.5f)+4;
                float safe=scan.oblique?fit:Math.min((w-gap)*.48f/half,h*.52f/(2*radius));
                framing=Math.min(framing,Math.max(fit,safe));
            }
            float scale=Math.max(fit,Math.min(fill,framing));
            float x=gap+(w-gap-iw*scale)*.5f,y=(h-ih*scale)*.5f;
            bounds.set(x,y,x+iw*scale,y+ih*scale);
            pen.setStyle(Paint.Style.FILL);pen.setColor(WHITE);
            c.drawBitmap(image,null,bounds,pen);
            vignette(c,w,h);
            if(left()==0){c.drawColor(0x46071826);return;}
            if(left()<0||dialog||streamPaused||needsFrame)return;
            if(guidance.phase==Guidance.SWITCH){
                int save=c.save();
                c.clipRect(gap+d(4),wide?d(6):hud.getBottom()+d(6),
                        w-d(4),wide?h-d(6):card.getTop()-d(6));
                float span=scan.located?scan.side:0;
                pivot.draw(c,getResources().getDisplayMetrics().density,
                        x+(scan.x+span*.5f)*scale,y+(scan.y+span*.5f)*scale,
                        span*scale,guidance.edge,lightTime());
                c.restoreToCount(save);
                return;
            }
            if(fading){held(c,x,y,scale);return;}
            if(mainQuad!=null){projected(c,x,y,scale);return;}
            boolean unlocated=scan.oblique||follow!=null&&follow.flank!=null;
            if(unlocated)return;
            float side=scan.located?scan.side:Math.min(iw*.68f,.72f*(w-gap)/scale);
            float cx=scan.located?scan.x+side*.5f:iw*.5f,cy=scan.located?scan.y+side*.5f:ih*.5f;
            cx=cx*scale+x;cy=cy*scale+y;side*=scale;
            // Do not highlight a square that wandered off the known cube.
            if(n==3&&shown<0&&mainQuad==null&&visual.source==VisualPose.MODEL&&
                  (follow==null||follow.edge<0)&&(!scan.located||scan.cells[4]!=visual.grip/4))return;
            if(shown>=0){
                arrow.draw(c,cx,cy,side,scan.roll,n,shown,lightPhase());
            }else{
                int restore=c.save();
                c.translate(cx,cy);c.rotate((float)Math.toDegrees(scan.roll));
                pen.setStyle(Paint.Style.STROKE);pen.setStrokeCap(Paint.Cap.ROUND);
                float a=side/2,b=side*.39f;
                for(int i=0;i<4;i++){
                    for(int stroke=0;stroke<2;stroke++){
                        pen.setColor(stroke==0?0xcc05142a:scan.located?GOLD:WHITE);
                        pen.setStrokeWidth(d(stroke==0?4:2));
                        c.drawLine(-a,-b,-a,-a,pen);c.drawLine(-a,-a,-b,-a,pen);
                    }
                    c.rotate(90);
                }
                c.restoreToCount(restore);
            }
        }
    }
}
