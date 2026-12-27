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
import static dev.cubecoach.vision.Grip.Tracker.*;
import static dev.cubecoach.vision.Puzzle.*;

/** Uses InputActivity's existing camera. Pose changes never start another solver
 * job. Matching and UI run on the camera's delivery thread (the main looper);
 * search and first-move comparisons use a separate, cancellable serial queue. */
final class Practice extends FrameLayout {
    private static final int GOLD=0xffffc773,GLASS=0xe2111f32;
    private final InputActivity host;
    private final LiveCube model;
    private final Lens lens;
    private final TextView remaining,method,notation,verb,status,hint,comparison,confirm,back;
    private final ExecutorService executor=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final int n;
    private final Scan scan;
    private byte[] state;
    private int[] path;
    private int idx,grip=-1,serial,lastTop=-1,topCount,offer=-1,other=-1;
    private int shown=-1,mode=LOST;
    private float roll;
    private Grip.Tracker track;
    private boolean dialog,closed,failed,compared,shownOnce,faceCheck,comparing;
    private long noticeUntil,lastSeen;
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
        LinearLayout bar=host.add(panel,host.box(true),-1,wide?86:small?99:Math.min(155,height/6),0,7);
        bar.setBackground(host.shape(GLASS,20));bar.setPadding(d(5),0,d(5),0);
        LinearLayout left=host.add(bar,host.box(false),0,-2,1,0);
        center(left,"剩余",12,MUTED,false,19);
        remaining=center(left,"···",25,WHITE,true,33);
        method=center(left,"计算中",12,MINT,false,20);
        model=host.add(bar,new LiveCube(host),0,-1,wide?1.12f:1.58f,0);
        LinearLayout right=host.add(bar,host.box(false),0,-2,1.08f,0);
        center(right,"下一步",12,MUTED,false,19);
        notation=center(right,"—",25,MINT,true,33);
        verb=center(right,"对准一面",13,WHITE,true,20);
        host.add(panel,new View(host),-1,0,1,0);

        LinearLayout card=host.add(panel,host.box(false),-1,-2,0,3);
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
            compared=saved.getBoolean("compared");
        }
        preview(initial<0?8:initial,0);
        if(path==null)solve(-1);
        else prepare();
    }
    void save(Bundle b){
        b.putByteArray("guide",state);b.putIntArray("guidePath",path);b.putInt("guideIndex",idx);
        b.putInt("guideGrip",grip);b.putBoolean("compared",compared);
    }
    private TextView center(LinearLayout parent,String msg,int sp,int color,boolean bold,int height){
        boolean row=parent.getOrientation()==LinearLayout.HORIZONTAL;
        TextView text=host.add(parent,host.label(msg,sp,color,bold),row?0:-1,height,row?1:0,0);
        text.setGravity(Gravity.CENTER);return text;
    }
    private int d(int x){return host.dp(x);}
    private int left(){return path==null?-1:path.length-idx;}
    private int next(){return left()>0?path[idx]:-1;}
    private void preview(int g,float radians){
        grip=g;roll=radians;model.scan(n,state,g/4,null,g&3,true,roll);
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
        path=null;idx=0;failed=false;compared=false;comparing=false;
        clearReading();preview(grip,0);update();
        job=executor.submit(()->{
            int[] primary=Puzzle.solve(n,input);
            boolean compare=n==3&&primary!=null&&primary.length>8;
            int[][] bank=new int[6][];
            if(compare)ui.post(()->{
                if(closed||ticket!=serial)return;
                comparing=true;update();
            });
            int[] answer=compare?Grip.compare(n,input,primary,bank):primary;
            ui.post(()->{
                if(closed||ticket!=serial)return;
                if(answer==null||answer.length>0&&answer[0]<0){failed=true;update();return;}
                path=answer;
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
        track=left()>0?new Grip.Tracker(n,state,next()):null;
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
    }
    int[] remainingPath(){return path==null?null:Arrays.copyOfRange(path,idx,path.length);}
    void leave(){host.endGuide(state,false);}
    private void clearReading(){
        scan.reset();shown=-1;mode=LOST;other=-1;topCount=0;lastTop=-1;shownOnce=faceCheck=false;
        if(track!=null)track.forget();
    }
    void pause(){
        lens.image=null;clearReading();update();
    }
    void error(String message){
        cameraError=message;pause();
    }
    void release(){
        closed=true;serial++;if(job!=null)job.cancel(true);executor.shutdownNow();
        lens.image=null;model.release();
    }
    void frame(int[] pixels,int w,int h){
        if(closed||dialog)return;
        if(lens.image==null||lens.image.getWidth()!=w||lens.image.getHeight()!=h)
            lens.image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        lens.image.setPixels(pixels,0,w,0,0,w,h);
        long now=SystemClock.elapsedRealtime();
        if(left()<=0){
            if(cameraError!=null){cameraError=null;update();}
            lens.invalidate();return;
        }
        cameraError=null;
        scan.push(pixels,w,h,.5f,.5f,.68f,now);
        boolean readable=scan.stable&&scan.located&&scan.aligned&&scan.quality==n*n
                &&(!scan.solid||scan.solidGrid);
        shown=-1;other=-1;mode=LOST;
        if(now-lastSeen>1800)track.forget();
        if(readable){
            int top=n==3?SideHint.above(scan,pixels):-1;
            if(lastTop==top)topCount++;else{topCount=1;lastTop=top;}
            lastSeen=now;
            boolean verified=scan.streak>=6&&scan.elapsed>=(scan.solid?620:330)
                    &&(scan.solid||!scan.weakGrid||scan.evidence>=75);
            mode=track.observe(scan.cells,topCount>=4?top:-1,verified);
            if(mode==EXPECTED){advance(false);return;}
            if(mode==HOLD){
                int old=grip;
                preview(track.grip,scan.roll);shown=Grip.local(grip,next());
                if(shownOnce&&old!=grip){
                    // Turning just the front layer and rolling the whole cube
                    // can produce identical images. Do not repeat a risky cue.
                    faceCheck=old/4==grip/4&&shown/3==2;
                    if(!faceCheck)note("只换了握法 · 仍剩 "+left()+" 步");
                }
                if(faceCheck)shown=-1;
                shownOnce=true;
            }else if(mode==OTHER)other=track.alternate;
        }else{
            topCount=0;
            if(scan.stable&&scan.quality==n*n&&!scan.solid&&!scan.located)mode=CHECK;
        }
        update();
    }
    private String motion(int m){
        if(m<0)return "稍停一下";
        int face=m/3;
        if(face==5)return "翻整颗";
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
        return n==2||path.length<=8?"最短解":"已找到";
    }
    private void update(){
        if(closed)return;
        boolean done=left()==0,ready=shown>=0;
        boolean wrong=other>=0,half=wrong&&next()%3==1&&other/3==next()/3;
        boolean backTurn=ready&&shown/3==5;
        set(remaining,path==null?"···":left()+" 步");
        set(method,measure());
        set(notation,done?"✓":ready&&!backTurn?code(shown):backTurn?"↻":"—");
        set(verb,done?"已还原":motion(shown));
        notation.setTextColor(backTurn?GOLD:MINT);
        String primary,secondary;
        boolean warn=false;
        if(cameraError!=null){primary="镜头暂不可用";secondary=cameraError;warn=true;}
        else if(failed){primary="没有找到解法";secondary="返回录入，核对六面";warn=true;}
        else if(path==null){primary=comparing?"正在比较六面的起手":"正在计算还原路线";secondary="对准一面，稍等一下";}
        else if(done){primary=path.length==0?"六面已经还原":"六面还原完成";secondary=path.length==0?"无需拧层":"本段完成 "+idx+" 步 · 整颗换面不计步";}
        else if(wrong){
            warn=true;
            primary=half?"半圈还差 90°":"检测到另一种转法";
            secondary=half?"同方向再转 90°，然后停稳":"若已拧错可转回，或确认新局面";
        }else if(mode==AMBIGUOUS){
            warn=true;primary="这面看不出朝向";
            secondary=n==3?"整颗换到有不同颜色的一面":"请换个图案不同的面";
        }else if(mode==CHECK){
            warn=true;primary="正在核对变化";secondary="对正停稳，仍未确认就露出相邻面";
        }else if(faceCheck&&mode==HOLD){
            primary="正面已转？请露出相邻面";secondary="先不要再拧，翻整颗核对";warn=true;
        }else if(!ready){
            boolean conflict=scan.stable&&scan.located&&(!scan.solid||scan.solidGrid)&&scan.quality==n*n;
            primary=conflict?"这面与记录不一致":"让一面正对镜头";
            secondary=conflict?"换面核对，或返回录入检查颜色":"露出完整的格子，停稳后出现箭头";
            warn=conflict;
        }else if(backTurn){
            primary="下一步在背面 · 先翻整颗";
            secondary="把相邻面转向镜头，暂时不要拧层";warn=true;
        }else{
            primary=motion(shown)+(shown%3==1?"  180°":"  90°");
            secondary=shown/3==2?"转好后露出相邻面，确认这一步":n==3?
                "转"+turnName(next()/3)+" · 停稳后自动核对":"跟箭头转一层，停稳后自动核对";
        }
        if(left()>0&&SystemClock.elapsedRealtime()<noticeUntil&&!warn)
            secondary=notice;
        set(status,primary);status.setTextColor(warn?GOLD:done?MINT:WHITE);
        set(hint,secondary);
        offer=-1;
        String info="整颗换面不计步  ·  了解计步";
        if(done)info="完成后可返回录入，重新扫描";
        else if(ready&&idx==0&&!compared){
            int front=grip/4;
            if(next()/3==front)info="推荐从正面开始  ·  "+left()+" 步";
            else if(left()==1)info="只需转一层  ·  换面不增加步数";
            else if(!searched[front])info="正在比较先转"+turnName(front)+"的路线…";
            else if(choices[front]==null)info="未找到合适的正面起手  ·  沿用推荐";
            else{
                offer=front;
                int len=choices[front].length,diff=len-left();
                info="先转"+turnName(front)+" "+len+" 步  ·  "+
                    (diff==0?"同样长":diff>0?"多 "+diff+" 步":"少 "+(-diff)+" 步")+"  ›";
            }
        }else if(ready&&n==3)
            info=COLORS[grip/4]+"心朝前  ·  "+COLORS[Grip.world(grip,0)]+"心朝上  ·  换面不计步";
        set(comparison,info);
        comparison.setVisibility(done?GONE:VISIBLE);
        set(confirm,done?"完成":wrong&&!half?"核对并重算":"手动确认");
        host.enabled(confirm,done||left()>0&&!half&&(wrong||track.armed));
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
            .setOnDismissListener(d->{dialog=false;if(!closed){scan.reset();shown=other=-1;mode=LOST;update();}}).show();
    }
    private void action(){
        if(left()==0){host.endGuide(state,true);return;}
        if(left()<0||track==null)return;
        if(other>=0){
            final int actual=other,old=left();
            String what=n==3?"移动了"+COLORS[actual/3]+"心面":"按上次握法移动了"+turnName(actual/3)+"（或等效转法）";
            prompt("按当前实物重算？","画面符合"+what+"，"+Puzzle.action(actual)+"。请确认刚才只拧了一次外层。\n\n确认后会按新局面计算，剩余步数可能增减。若连续拧了多步，请返回重新扫描。","确认并重算",()->{
                Puzzle.turn(n,state,actual);solve(old);
            });return;
        }
        int m=next();
        prompt("手动记下这一步？","请确认已按上次箭头转过"+turnName(m/3)+"，"+Puzzle.action(m)+"。\n\n只翻转整颗时请取消。手动确认会跳过这一步的镜头核对。","确实已转",()->advance(true));
    }
    private void explain(){
        if(offer<0){
            prompt("步数怎样计算？","转一层 90° 或 180° 都算一步。整颗换面只改变箭头和字母，主路线不变。\n\n开头会尝试让眼前这面先转，单独显示找到的路线。约束第一步可能要多走几步。点按可以比较并采用其他起手。\n\n默认路线中，二阶和三阶 8 步以内使用最短解。其余显示已找到的步数，不保证最短。","知道了",null);return;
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
        prompt("用后置镜头跟练","把魔方放在手机背面。让一个完整的面大致正对镜头，箭头按屏幕上的握法显示。上方模型表示当前记录，字母按现在的握法标注。\n\nU 上、R 右、F 前、D 下、L 左、B 后。正对所转的面看，′ 表示逆时针，2 表示半圈。\n\n每次只拧一层，停稳等步数减少。正面转动或图案对称时，翻整颗露出相邻面。若仍无法核对，可以手动确认。\n\n只换握法不消耗步数。点底部说明比较起手。误转可转回，或按提示重算。连续拧了多步需重新扫描。","继续",null);
    }

    private final class Lens extends View {
        private final GuideArrow arrow=new GuideArrow();
        private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private final RectF bounds=new RectF();
        private final boolean wide=getResources().getConfiguration().orientation==2;
        private Bitmap image;
        Lens(){super(host);setContentDescription("后置相机 · 实物转动指引");}
        @Override protected void onDraw(Canvas c){
            if(image==null||closed)return;
            int w=getWidth(),h=getHeight();
            int gap=wide?d(220):0;
            float iw=image.getWidth(),ih=image.getHeight();
            // Preserve the sensor aspect ratio. Show the full short dimension
            // so a cube near the side never loses an outer row to center crop.
            float scale=Math.min((w-gap)/iw,h/ih);
            float x=gap+(w-gap-iw*scale)*.5f,y=(h-ih*scale)*.5f;
            bounds.set(x,y,x+iw*scale,y+ih*scale);
            pen.setStyle(Paint.Style.FILL);pen.setColor(WHITE);
            c.drawBitmap(image,null,bounds,pen);
            if(left()==0){c.drawColor(0x46071826);return;}
            if(left()<0||dialog)return;
            float side=scan.located?scan.side:Math.min(iw,ih)*.68f;
            float cx=scan.located?scan.x+side*.5f:iw*.5f,cy=scan.located?scan.y+side*.5f:ih*.5f;
            cx=cx*scale+x;cy=cy*scale+y;side*=scale;
            if(shown>=0){
                arrow.draw(c,cx,cy,side,scan.roll,n,shown,(SystemClock.uptimeMillis()%1200)/1200f);
                postInvalidateDelayed(35);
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
