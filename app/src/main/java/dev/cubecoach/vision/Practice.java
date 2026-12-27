package dev.cubecoach.vision;

import android.app.AlertDialog;
import android.graphics.*;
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
    private static final int GOLD=0xffffc773,GLASS=0xe2111f32;
    private final InputActivity host;
    private final LiveCube model;
    private final Lens lens;
    private final MetricsBar metrics;
    private float[] mainQuad,adjacentQuad;
    private final VisualPose visual=new VisualPose();
    private final PlaneCue supplement=new PlaneCue();
    private boolean fading,detached,repaint;
    private int displayGrip=-1,displayEdge=-1;
    private float displayTilt,displayRoll;
    private final TextView remaining,method,notation,verb,status,hint,comparison,confirm,back;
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
    private final Guidance.RearReminder rearReminder=new Guidance.RearReminder();
    private final LinearLayout card;
    private boolean dialog,closed,failed,compared,comparing;
    private long noticeUntil;
    private String notice="",cameraError;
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
        LinearLayout panel=host.box(false);
        LayoutParams bounds=new LayoutParams(wide?host.dp(220):-1,-1,wide?Gravity.START:Gravity.TOP);
        addView(panel,bounds);
        panel.setPadding(d(12),d(7),d(12),d(11));
        LinearLayout line=host.add(panel,host.box(true),-1,34,0,0);
        back=host.add(line,host.action("‹  录入",13,this::leave),58,-1,0,0);
        TextView title=center(line,"实景跟练",16,WHITE,true,-1);
        title.setShadowLayer(d(6),0,0,0xff000000);
        TextView help=host.add(line,host.action("?",17,this::help),36,-1,0,0);
        help.setContentDescription("跟练说明");
        LinearLayout bar=host.add(panel,host.box(true),-1,wide?86:small?90:Math.min(125,height/7),0,7);
        bar.setPadding(d(5),0,d(5),0);
        LinearLayout left=host.add(bar,host.box(false),0,-2,1,0);
        center(left,"剩余",12,MUTED,false,19);
        remaining=center(left,"···",25,WHITE,true,33);
        method=center(left,"计算中",12,MINT,false,20);
        model=host.add(bar,new LiveCube(host),0,-1,wide?1.12f:1.58f,0);
        LinearLayout right=host.add(bar,host.box(false),0,-2,1.08f,0);
        center(right,"动作",12,MUTED,false,19);
        notation=center(right,"—",25,MINT,true,33);
        verb=center(right,"对准一面",13,WHITE,true,20);
        metrics=host.add(panel,new MetricsBar(host,model),-1,23,0,3);
        host.add(panel,new View(host),-1,0,1,0);

        card=host.add(panel,host.box(false),-1,-2,0,3);
        card.setBackground(host.shape(GLASS,19));
        card.setPadding(d(8),d(8),d(8),d(8));
        status=center(card,"正在计算还原路线",16,WHITE,true,25);
        hint=center(card,"保持一个面朝向后置镜头",13,MUTED,false,23);
        comparison=host.add(card,host.action("整颗换面不计步",13,this::explain),-1,small?30:35,0,5);
        host.style(comparison,0xff21384a,MINT);
        LinearLayout actions=host.add(card,host.box(true),-1,small?36:43,0,7);
        host.item(actions,"3D 步骤",14,()->host.endGuide(state,true),0);
        confirm=host.add(actions,host.action("手动确认",14,this::action),0,-1,1.28f,6);
        if(saved!=null){
            path=saved.getIntArray("guidePath");idx=saved.getInt("guideIndex");
            initial=saved.getInt("guideGrip",initial);
            compared=saved.getBoolean("compared");extra=saved.getInt("extra");
        }
        preview(initial<0?8:initial,0);
        if(path==null)solve(-1);
        else prepare();
    }
    void save(Bundle b){
        b.putByteArray("guide",state);b.putIntArray("guidePath",path);b.putInt("guideIndex",idx);
        b.putInt("extra",extra);b.putInt("guideGrip",grip);b.putBoolean("compared",compared);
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
    private void note(String msg){
        notice=msg;noticeUntil=SystemClock.elapsedRealtime()+2000;
    }
    private void set(TextView t,String msg){
        if(!msg.contentEquals(t.getText()))t.setText(msg);
    }
    private void solve(int previous){
        if(job!=null)job.cancel(true);
        final int ticket=++serial;
        final byte[] input=state.clone();
        path=null;idx=0;failed=false;routes=null;follow=null;sight=null;extra=0;compared=false;comparing=false;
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
                if(previous>=0)note("已按实物重算  ·  "+previous+" → "+left()+" 步");
                prepare(compare?bank:null);
            });
        });
    }
    private void prepare(){prepare(null);}
    private void prepare(int[][] bank){
        if(job!=null)job.cancel(true);
        final int ticket=++serial;
        Arrays.fill(choices,null);Arrays.fill(searched,false);
        if(idx!=0||compared)routes=null;
        sight=left()>0?Sight.start(n,state,path,idx):null;
        follow=sight==null?null:new Follow(sight);
        clearReading();
        preview(grip,0);update();
        // Compare the six starts just once, while the user is exploring.
        // Never make the primary instruction jump during hand movement.
        if(idx!=0||left()<=1||compared)return;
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
    private void advance(boolean manual){
        if(left()<=0)return;
        int m=next();
        Puzzle.turn(n,state,m);idx++;
        note(manual?"已手动确认 · 剩 "+left()+" 步":"动作正确 · 剩 "+left()+" 步");
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);prepare();
        if(!manual&&sight!=null)sight.tracker.armed=true;
    }
    int[] remainingPath(){return path==null?null:Arrays.copyOfRange(path,idx,path.length);}
    void leave(){host.endGuide(state,false);}
    private void clearReading(){
        repaint=fading=detached=false;guidance.reset();supplement.reset();lens.forget();scan.reset();shown=-1;mode=SEEK;other=-1;topCount=0;lastTop=-1;
        mainQuad=adjacentQuad=null;
        if(follow!=null){follow.reset();follow.anchorGrip=grip;}
    }
    void pause(){
        lens.image=null;metrics.reset();visual.reset();clearReading();update();
    }
    void error(String message){
        cameraError=message;pause();
    }
    void release(){
        closed=true;lens.forget();serial++;if(job!=null)job.cancel(true);executor.shutdownNow();
        lens.image=null;model.release();
    }
    // Visual measurements do not advance a step. Keep the last confirmed
    // colors through weak frames, and use the strongest available pose now.
    private boolean track(Flank f,boolean accepted,int[] pixels){
        mainQuad=adjacentQuad=null;
        int g=-1,e=-1;boolean exact=false;
        float angle=scan.roll,tilt=0;
        byte[] displayed=other>=0&&!accepted?sight.tracker.after[other]:state;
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
        follow=new Follow(sight);follow.anchorGrip=grip;
        return true;
    }
    void frame(int[] pixels,int w,int h,Scan prepared,int sensor){
        if(closed||dialog)return;
        if(lens.image==null||lens.image.getWidth()!=w||lens.image.getHeight()!=h)
            lens.image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        lens.image.setPixels(pixels,0,w,0,0,w,h);
        long now=SystemClock.elapsedRealtime();
        scan.push(pixels,w,h,.5f,.5f,.68f,now,prepared);
        if(left()<=0){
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
        boolean accepted=follow.frame(scan,pixels,topCount>=4?top:-1,now);
        // Re-arm only BEFORE the first displayed command. A partially covered
        // view or a reliable pair may be the first dependable starting grip.
        if(routes!=null&&!accepted&&sight.phase==GUIDE&&sight.pose>=0&&
           (follow.partial.active||follow.pairResult==Witness.BEFORE)&&
           chooseRoute(sight.pose/4)){
            supplement.reset();
            accepted=follow.frame(scan,pixels,topCount>=4?top:-1,now);
        }
        if(sight.cue>=0||accepted)routes=null;
        mode=sight.phase;shown=sight.cue;
        // Keep the last mismatch internally to request its witness view.
        // Its correction and replan control expire with the supporting frame.
        other=mode==FIX?sight.other:-1;
        boolean measured=track(follow.flank,accepted,pixels);
        if(sight.pose>=0)grip=sight.pose;
        // Only re-display an already armed step. This separate reading is
        // never sent to the confirmation voter or the solver.
        int again=supplement.read(sight,visual,pixels,scan,now);
        repaint=!accepted&&again>=0&&shown<0;
        if(repaint){
            shown=again;mode=GUIDE;
            mainQuad=supplement.quad;adjacentQuad=null;
            lens.forget();
        }
        fading=false;
        if(shown>=0){
            detached=false;
            if(mode==GUIDE&&!repaint)lens.remember();
        }else if(follow.heldCue>=0){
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
        if(accepted){advance(false);return;}
        update();
    }
    private String target(){
        return n==3&&sight!=null&&sight.goal>=0?COLORS[sight.goal]+"心面":"另一面";
    }
    private String motion(int m){
        if(m<0)return "稍停一下";
        int face=m/3;
        if(face==5)return m%3==1?"背层半圈":m%3==0?"背层上沿向左":"背层上沿向右";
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
        if(compared)return "自选起手";
        return n==2||path.length<=8?"最短解":extra>0?"少换面 +"+extra+"步":"少换面";
    }
    private void update(){
        if(closed)return;
        boolean done=left()==0,ready=shown>=0;
        int label=fading?follow.heldCue:shown;
        boolean verify=follow!=null&&!ready&&!fading&&(follow.verifying||follow.heldCue>=0);
        model.rearHint(label>=15&&next()>=0?3*(other>=0?other/3:next()/3)+label%3:-1);
        boolean wrong=other>=0,half=wrong&&next()%3==1&&other/3==next()/3;
        boolean guide=mode==PIVOT||mode==VERIFY||mode==CONFLICT;
        int edge=follow==null||repaint?-1:follow.edge;
        boolean orient=follow!=null&&follow.orient;
        boolean tilt=follow!=null&&!ready&&mainQuad==null&&(orient||follow.checking)&&edge>=0;
        boolean sideView=mainQuad!=null&&!ready;
        boolean paired=sideView&&adjacentQuad!=null;
        int anchor=follow==null?-1:follow.heldGrip;
        if(anchor<0&&sight!=null)anchor=sight.pose;
        guidance.update(n==3&&left()>0&&!ready&&!fading&&(verify||tilt||paired),paired,
            orient,follow!=null&&follow.frontPending(),edge,anchor,
            scan.located&&n==3?scan.cells[4]:-1,SystemClock.elapsedRealtime());
        boolean showTilt=guidance.phase==Guidance.TILT;
        boolean hold=guidance.phase==Guidance.WAIT;
        boolean two=guidance.phase==Guidance.PAIR;
        set(remaining,path==null?"···":left()+" 步");
        set(method,measure());
        set(notation,done?"✓":label>=0?code(label):showTilt?"整颗":guide?"◎":"—");
        set(verb,done?"已还原":label>=0?motion(label):showTilt?"轻倾一下":two?"双面核对":verify||hold?"核对中":guide?target():motion(shown));
        notation.setTextColor(showTilt||two?TiltOverlay.SKY:guide||wrong||label>=15?GOLD:MINT);
        String primary,secondary;
        boolean warn=false;
        if(cameraError!=null){primary="镜头暂不可用";secondary=cameraError;warn=true;}
        else if(failed){primary="没有找到解法";secondary="返回录入，核对六面";warn=true;}
        else if(path==null){primary=comparing?"正在比较六面的起手":"正在计算还原路线";secondary="对准一面，稍等一下";}
        else if(done){primary=path.length==0?"六面已经还原":"六面还原完成";secondary=path.length==0?"无需拧层":"本段完成 "+idx+" 步 · 整颗换面不计步";}
        else if(fading){
            primary=motion(label)+(label%3==1?"  180°":"  90°");
            secondary="暂时遮挡  ·  保留刚才的提示";
        }else if(two){
            primary=follow.more?"再偏一点 · 露出更多格子":"已看到两面 · 保持一下";
            secondary="先别拧层，等新的转动提示";
        }else if(showTilt){
            primary="整颗轻倾 · "+guidance.tip();
            secondary="先别拧层 · "+guidance.reveal();
        }else if(hold){
            primary="正在核对动作";
            secondary="保持当前握法，先别再拧";
        }else if(verify||tilt){
            warn=true;
            primary="核对"+turnName(next()/3)+" · 别重复拧";
            secondary=sight.goal>=0?"整颗换面，让"+target()+"正对镜头":"露出完整的一面，稍停一下";
        }else if(wrong&&ready){
            warn=true;
            boolean same=next()/3==other/3;
            primary=(half?"半圈还差 ":same?"调整 · ":"先转回 · ")+motion(shown)+(shown%3==1?" 180°":" 90°");
            secondary=half?"沿箭头再转一次，停稳自动核对":same?
                "已识别"+turnName(other/3)+Puzzle.action(other)+" · 按箭头修正":"这层与计划不同 · 跟箭头退回";
        }else if(!ready&&follow!=null&&follow.movement!=Motion.IDLE){
            primary=follow.movement==Motion.RETURNED?"已转回 · 步数不变":"正在核对动作";
            secondary="稍停一下，等箭头出现再继续";
        }else if(mode==PIVOT||mode==VERIFY||mode==CONFLICT){
            warn=true;
            boolean check=mode!=PIVOT;
            primary=(check?"核对 · ":"换握法 · ")+target()+"正对镜头";
            if(!wrong&&n==3&&scan.stable&&scan.located&&scan.cells[4]==sight.goal&&
                    Integer.bitCount(sight.tracker.poses)>1){
                primary="图案上下对称 · 先别拧";
                secondary="保持"+target()+"朝前，稍微露出上面的中心色";
            }else if(sight.other>=0)secondary="先别拧 · 停稳后核对刚才的动作";
            else if(mode==CONFLICT)secondary="图案与记录不符 · 先别拧层";
            else if(check)secondary="不要再拧 · 停稳后自动核对";
            else secondary="只翻整颗，不拧层 · 只需拍完整一面";
        }else if(!ready){
            primary=n==3?"让中心和格缝朝向镜头":"把一个完整面朝向镜头";secondary="先不拧层，等箭头出现";
        }else{
            primary=motion(shown)+(shown%3==1?"  180°":"  90°");
            secondary=n==3?"转"+turnName(next()/3)+" · 保持这面，停稳自动核对":"跟箭头转一层，停稳后自动核对";
        }
        if(ready&&edge>=0&&!wrong)
            secondary="转"+turnName(next()/3)+"一次 · 停稳后自动核对";
        else if(ready&&SystemClock.elapsedRealtime()<noticeUntil&&!warn)secondary=notice;
        if(label>=15&&!fading){
            String name=n==3?COLORS[(wrong?other:next())/3]+"心":"";
            primary=(wrong?(half?"补转 · ":"纠正 · "):"")+name+Guidance.rear(label);
            secondary=Guidance.hold(n,label);
        }
        if(ready&&!fading&&!wrong&&follow!=null&&follow.partial.active&&follow.partial.visible<9&&edge<0&&label<15){
            secondary="看清 "+follow.partial.visible+"/9 格 · 转"+turnName(next()/3)+"，停稳核对";
        }
        if(repaint&&label<15)secondary="看清 "+supplement.visible+"/9 格 · 仍是"+turnName(next()/3)+"，拧一次";
        set(status,primary);status.setTextColor(showTilt||two?TiltOverlay.SKY:warn||label>=15?GOLD:done?MINT:WHITE);
        set(hint,secondary);
        offer=-1;
        String rearInfo=rearReminder.update(ready&&!wrong&&n==3?label:-1,edge,SystemClock.elapsedRealtime());
        String info="整颗换面不计步  ·  了解计步";
        if(done)info="完成后可返回录入，重新扫描";
        else if(ready&&edge>=0&&n==3&&!wrong)
            info=label>=15?rearInfo:"转好先停一下 · 等下一条提示";
        else if(wrong)info="纠正动作不另计步 · 可按实物重算";
        else if(guide)info=mode==PIVOT?"等箭头出现再拧  ·  换握不计步":"正在核对  ·  剩余步数暂时不变";
        else if(ready&&idx==0&&!compared){
            int front=grip/4;
            if(next()/3==front)info="推荐从正面开始  ·  "+left()+" 步";
            else if(left()==1)info="只需转一层  ·  换面不增加步数";
            else if(!searched[front])info="正在比较先转"+turnName(front)+"的路线…";
            else if(choices[front]==null)info="沿用当前路线  ·  换握不计步";
            else{
                offer=front;
                int len=choices[front].length,diff=len-left();
                info="先转"+turnName(front)+" "+len+" 步  ·  "+
                    (diff==0?"同样长":diff>0?"多 "+diff+" 步":"少 "+(-diff)+" 步")+"  ›";
            }
        }else if(ready&&n==3)
            info=COLORS[grip/4]+"心朝前  ·  "+COLORS[Grip.world(grip,0)]+"心朝上  ·  换面不计步";
        if(fading){info="上次指令 · "+turnName(next()/3)+" · 已拧过请停";offer=-1;}
        else if(two||showTilt||hold||verify){
            info=two?"保持两个中心入镜 · 等待核对":showTilt?"照蓝色示意轻倾 · 保留正面":
                    hold?"正在比对刚才的动作 · 步数暂时不变":"等核对完成再继续  ·  步数暂时不变";
            if(showTilt&&SystemClock.elapsedRealtime()-guidance.since>2900)
                info="还没确认？让同一侧再多露出一些";
            offer=-1;
        }else if(ready&&!wrong&&noticeUntil-SystemClock.elapsedRealtime()>1150){
            info=notice;offer=-1;
        }
        if(repaint){info="按当前握法显示 · 停稳后核对";offer=-1;}
        set(comparison,info);
        comparison.setVisibility(done?GONE:VISIBLE);
        set(confirm,done?"完成":wrong&&!half?"核对并重算":"手动确认");
        host.enabled(confirm,done||left()>0&&!fading&&!half&&(wrong||mode!=PIVOT&&sight.tracker.armed&&sight.other<0));
        if(confirm.isSelected()!=done||confirm.getTag()==null){
            confirm.setSelected(done);confirm.setTag("styled");host.selected(confirm,done);
        }
        lens.invalidate();
    }
    private void prompt(String title,String message,String yes,Runnable action){
        if(dialog||closed)return;
        dialog=true;
        AlertDialog.Builder builder=new AlertDialog.Builder(host).setTitle(title).setMessage(message);
        if(action!=null)builder.setNegativeButton("取消",null);
        builder.setPositiveButton(yes,(d,i)->{if(!closed&&action!=null)action.run();})
            .setOnDismissListener(d->{dialog=false;if(!closed){clearReading();update();}}).show();
    }
    private void action(){
        if(left()==0){host.endGuide(state,true);return;}
        if(left()<0||sight==null)return;
        if(other>=0){
            final int actual=other,old=left();
            String what=n==3?"移动了"+COLORS[actual/3]+"心面":"按上次握法移动了"+turnName(actual/3)+"（或等效转法）";
            prompt("按当前实物重算？","画面符合"+what+"，"+Puzzle.action(actual)+"。请确认刚才只拧了一次外层。\n\n确认后会按新局面计算，剩余步数可能增减。若连续拧了多步，请返回重新扫描。","确认并重算",()->{
                Puzzle.turn(n,state,actual);solve(old);
            });return;
        }
        int m=next();
        boolean rear=shown>=15||follow!=null&&follow.verifying&&follow.heldGrip>=0&&Grip.local(follow.heldGrip,m)>=15;
        String action=rear?"从屏幕看，"+Guidance.rear(m):Puzzle.action(m);
        prompt("手动记下这一步？","请确认已按上次箭头转过"+turnName(m/3)+"，"+action+"。\n\n只翻转整颗时请取消。手动确认会跳过这一步的镜头核对。","确实已转",()->advance(true));
    }
    private void explain(){
        if(offer<0){
            prompt("步数怎样计算？","转一层 90° 或 180° 都算一步。整颗换面只改变箭头和字母，主路线不变。三阶长路线按起手握法尽量少拧背层、少换面，最多比候选里最短的多拧两步。\n\n开头会尝试让眼前这面先转，单独显示找到的路线。约束第一步可能要多走几步。点按可以比较并采用其他起手。\n\n默认路线中，二阶和三阶 8 步以内使用最短解。其余显示已找到的步数，不保证最短。","知道了",null);return;
        }
        final int[] plan=choices[offer];
        final int was=left(),f=offer;
        String why=plan.length>was?"限定先转这个面，这条路线需要多 "+(plan.length-was)+" 步。":
            plan.length<was?"比较不同起手时，搜索到了更短的路线。":"两条路线长度相同，可以选顺手的。";
        prompt("先转"+turnName(f)+"？","当前路线 "+was+" 步。先转"+turnName(f)+" "+Puzzle.action(plan[0])+"，找到 "+plan.length+" 步的路线。\n\n"+why+"整颗翻转本身不计步。","改走 "+plan.length+" 步",()->{
            path=plan;compared=true;idx=0;note("已选正面起手 · "+was+" → "+plan.length+" 步");prepare();
        });
    }
    private void help(){
        prompt("用后置镜头跟练","把魔方放在手机背面。让一个完整的面大致正对镜头，箭头按屏幕上的握法显示。上方模型表示当前记录，字母按现在的握法标注。\n\nU 上、R 右、F 前、D 下、L 左、B 后。正对所转的面看，′ 表示逆时针，2 表示半圈。\n\n出现箭头后只转一次。金色弧线表示最远的背层。按住前面的层，看手机画面，B 将背层上沿向左推，B′ 向右推，B2 向任一边转半圈。小模型会侧过来演示。\n\n正面拧完先停一下。看到浅蓝色示意时，握住整颗，让标出的边靠近镜头，露出相邻面的中心和格缝。保持两个中心入镜即可。仍无法确认时可以把相邻面转向镜头。核对时别重复拧。\n\n三阶允许手指挡住部分格子。小模型用已录配色追踪方向。只有实拍能区分转动前后，才会记步。看到「拟合」表示模型与画面正在比对。\n\n监测条依次显示相机、分析、姿态更新、绘制的每秒帧数。姿态包括光流估计，不会据此记步。点一下查看镜头目标、读到的格数和连续核对帧数。角度是较正的面偏离镜头的估计值。再点返回。\n\n只换握法不消耗步数。点底部说明比较起手。如果偏离一步，跟纠正箭头转回，或按提示重算。连续拧了多步需重新扫描。","继续",null);
    }

    private final class Lens extends View {
        private final GuideArrow arrow=new GuideArrow();
        private final TiltOverlay tiltOverlay=new TiltOverlay(getResources().getDisplayMetrics().density);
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
                    c.concat(plane);arrow.draw(c,500,500,1000,0,n,cue,.5f);
                }
            }else arrow.draw(c,lastX,lastY,lastSpan,lastRoll,n,cue,.5f);
            c.restoreToCount(save);
            postInvalidateOnAnimation();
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
            if(adjacentQuad!=null)outline(c,adjacentQuad,shown<0?TiltOverlay.SKY:0x85ffffff,scale);
            outline(c,mainQuad,shown<0?TiltOverlay.SKY:0xd6efffff,scale);
            if(shown>=0&&plane.setPolyToPoly(square,0,mainQuad,0,4)){
                c.concat(plane);
                arrow.draw(c,500,500,1000,0,n,shown,(SystemClock.uptimeMillis()%1200)/1200f);
                postInvalidateOnAnimation();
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
            if(left()<0||dialog)return;
            if(fading){held(c,x,y,scale);return;}
            if(mainQuad!=null){projected(c,x,y,scale);return;}
            boolean unlocated=scan.oblique||follow!=null&&follow.flank!=null;
            if(unlocated&&guidance.phase!=Guidance.TILT)return;
            float side=scan.located?scan.side:Math.min(iw*.68f,.72f*(w-gap)/scale);
            float cx=scan.located?scan.x+side*.5f:iw*.5f,cy=scan.located?scan.y+side*.5f:ih*.5f;
            cx=cx*scale+x;cy=cy*scale+y;side*=scale;
            // Do not highlight a square that wandered off the known cube.
            if(n==3&&shown<0&&mainQuad==null&&visual.source==VisualPose.MODEL&&
                  (follow==null||follow.edge<0)&&(!scan.located||scan.cells[4]!=visual.grip/4))return;
            if(guidance.phase==Guidance.TILT){
                tiltOverlay.draw(c,guidance,scan.located&&!unlocated,cx,cy,side,scan.roll,
                    gap+d(4),w-d(4),wide?d(6):metrics.getBottom()+d(6),
                    wide?h-d(6):card.getTop()-d(6),SystemClock.elapsedRealtime());
                postInvalidateOnAnimation();return;
            }
            if(shown>=0){
                arrow.draw(c,cx,cy,side,scan.roll,n,shown,(SystemClock.uptimeMillis()%1200)/1200f);
                postInvalidateOnAnimation();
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
