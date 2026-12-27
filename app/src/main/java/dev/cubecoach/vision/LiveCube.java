package dev.cubecoach.vision;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

import static dev.cubecoach.vision.Puzzle.*;
import static dev.cubecoach.vision.LiveGeometry.*;

/** A preview of the captured stickers, including partially observed faces.
 * Neither previewing a frame nor animating a single corner changes state. */
final class LiveCube extends View {
    private static final float EYE=8.6f;
    private static final int AMBER=0xffffc657,MINT=0xff64efc9,ALERT=0xffff7061,DARK=0xff07101d;
    private static final int CORNER_ORBIT_MS=250, WAIT_MS=780, TWIST_MS=1500;
    private final float dp;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final RectF oval=new RectF();
    private final float[] camera=new float[9],target=new float[9],spin=new float[9];
    private final float[] q0=new float[4],q1=new float[4],pt=new float[3],v=new float[3],p=new float[3];
    private final ModelPose tracking=new ModelPose();
    private final ModelPose.Meter draws=new ModelPose.Meter();
    private final int[] diagonal=new int[3];
    private final byte[] colors=new byte[54],preview=new byte[9];
    private final boolean[] placeholder=new boolean[6];
    private final Tile[] tiles=new Tile[54];
    private int n,face=-1,turns,index=-1,dir;
    private int viewing=-1;
    private float roll,cx,cy,scale,progress,lift;
    private long orbitStart=-1,twistStart;
    private boolean stored,hasLive,released,frontVisible,measured;
    private final Tile frame=new Tile();
    private int rear=-1;
    private final float[] liveMatrix=new float[9];
    private boolean overrideBasis;
    private long demoStart;
    // Behind the visible face: tint only the outermost side strip and
    // animate its outline. Do not spin the physical pose for a tutorial.
    void rearHint(int move){
        if(rear==move)return;
        rear=move;demoStart=SystemClock.uptimeMillis();invalidate();
    }
    void followPose(int order,byte[] state,VisualPose v,byte[] live,boolean saved){
        if(v.grip<0||v.source==VisualPose.LOST)return;
        System.arraycopy(v.basis,0,liveMatrix,0,9);
        // A very small illustrative bias near straight-on leaves depth
        // visible. Fade to the measured basis at 25 degrees.
        float bias=Math.max(0,1-v.degrees/25f);
        tilt(liveMatrix,.22f*bias,.19f*bias);
        overrideBasis=true;
        try{track(order,state,v.grip,0,-1,0,live,saved);}
        finally{overrideBasis=false;}
    }

    private static final class Tile {
        final float[] x=new float[4],y=new float[4];
        int ink,hint;
        float depth,bright;
        boolean active,focused,ghost,back;
    }

    LiveCube(Context context) {
        super(context);
        dp=getResources().getDisplayMetrics().density;
        for(int i=0;i<tiles.length;i++)tiles[i]=new Tile();
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }
    private void load(int order,byte[] state){
        n=order;System.arraycopy(state,0,colors,0,6*n*n);
        for(int f=0;f<6;f++){
            boolean empty=index<0&&n==3;
            if(empty)for(int i=0;i<9;i++)if(i!=4&&colors[f*9+i]>=0){empty=false;break;}
            placeholder[f]=empty;
        }
    }
    private static boolean different(byte[] a,byte[] b,int count){
        for(int i=0;i<count;i++)if(a[i]!=b[i])return true;
        return false;
    }
    private void pose(boolean changed,boolean instant) {
        if(instant){
            orbitStart=-1;System.arraycopy(target,0,camera,0,9);
        }else if(changed){
            quaternion(camera,q0);orbitStart=SystemClock.uptimeMillis();
        }
        quaternion(target,q1);
        released=false;invalidate();
    }
    /** turns is the quarter-turn count from canonical sticker order to image order. */
    void scan(int order,byte[] state,int f,byte[] live,int quarterTurns,boolean saved,float radians){
        scan(order,state,f,live,quarterTurns,saved,radians,-1);
    }
    void scan(int order,byte[] state,int f,byte[] live,int quarterTurns,boolean saved,float radians,int edge){
        display(order,state,f,live,quarterTurns,saved,radians,edge,false,0);
    }
    /** A measured camera angle, as opposed to a requested illustration.
     * The canonical cube is copied only; orientation never commits stickers. */
    void track(int order,byte[] state,int grip,float radians,int edge,float amount){
        track(order,state,grip,radians,edge,amount,null,true);
    }
    void track(int order,byte[] state,int grip,float radians,int edge,float amount,byte[] live,boolean saved){
        if(grip<0||grip>=24||edge< -1||edge>3||!Float.isFinite(radians)
                ||edge>=0&&!Float.isFinite(amount))return;
        display(order,state,grip/4,live,grip&3,saved,radians,edge,true,amount);
    }
    private void display(int order,byte[] state,int f,byte[] live,int quarterTurns,boolean saved,
                         float radians,int edge,boolean observed,float amount){
        if((order!=2&&order!=3)||f<0||f>=6||state==null||state.length<6*order*order)return;
        quarterTurns&=3;
        boolean fresh=n!=order||index>=0||released;
        boolean showing=!saved&&live!=null&&live.length>=order*order;
        boolean describe=fresh||face!=f||saved!=stored||showing!=hasLive;
        boolean data=fresh||different(state,colors,6*order*order);
        if(!observed&&!measured&&!describe&&!data&&turns==quarterTurns&&viewing==edge&&
            Math.abs(radians-roll)<.003f&&(!showing||!different(live,preview,n*n)))return;
        index=-1;dir=0;face=f;turns=quarterTurns;stored=saved;hasLive=showing;roll=radians;
        measured=observed;viewing=edge;
        if(data)load(order,state);
        if(showing)System.arraycopy(live,0,preview,0,n*n);
        if(observed&&overrideBasis)System.arraycopy(liveMatrix,0,target,0,9);
        else if(observed)previewBasis(4*f+turns,roll,edge,amount,target);
        else{
            faceBasis(f,turns,roll,edge<0,target);
            if(edge>=0)tilt(target,edge==1?.57f:edge==3?-.57f:.18f,
                edge==0?.54f:edge==2?-.54f:.19f);
        }
        orbitStart=-1;released=false;
        if(fresh){tracking.reset();draws.reset();}
        tracking.sample(target,System.nanoTime());
        invalidate();
        if(describe)setContentDescription(accessDescription(saved,showing));
    }
    int drawFps(){return draws.fps(System.nanoTime());}
    private String accessDescription(boolean saved,boolean showing) {
        return "立体魔方，"+LABEL[face]+"面"+(saved?"已收录":showing?"颜色预览":"未收录");
    }
    /** Clockwise is positive when looking from the selected corner at the core. */
    void corner(int order,byte[] state,int cornerIndex,int direction){
        if((order!=2&&order!=3)||cornerIndex<0||cornerIndex>=8||state==null||state.length<6*order*order)return;
        boolean fresh=n!=order||index<0||released;
        boolean change=fresh||index!=cornerIndex;
        if(!change&&dir==direction&&!different(state,colors,6*n*n))return;
        index=cornerIndex;dir=Integer.signum(direction);face=-1;hasLive=false;
        load(order,state);cornerBasis(index,target,diagonal);
        pose(change,fresh);replay();
        setContentDescription("已标出"+CornerMath.NAME[index]+"角"+(dir==0?"":dir==1?"，顺时针转一百二十度":"，逆时针转一百二十度"));
    }
    void replay(){
        if(index<0||released)return;
        twistStart=-1;
        invalidate();
    }
    void release(){released=true;orbitStart=-1;tracking.reset();draws.reset();}
    private static float smooth(float x){return x*x*(3-2*x);}
    private void tick(){
        long now=SystemClock.uptimeMillis();
        boolean moving=orbitStart>=0&&now-orbitStart<CORNER_ORBIT_MS;
        if(moving)interpolate(q0,q1,smooth((now-orbitStart)/(float)CORNER_ORBIT_MS),camera);
        else {orbitStart=-1;System.arraycopy(target,0,camera,0,9);}
        progress=lift=0;
        if(index>=0&&dir!=0){
            if(twistStart<0)twistStart=Math.max(now,orbitStart+CORNER_ORBIT_MS)+WAIT_MS;
            long elapsed=now-twistStart;
            if(elapsed<0){
                if(!moving&&!released)postInvalidateDelayed(-elapsed);
            }else{
                progress=smooth(Math.min(1,elapsed/(float)TWIST_MS));
                lift=twist(diagonal,n,dir,progress,spin);
                moving|=elapsed<TWIST_MS;
            }
        }
        if(moving&&!released)postInvalidateOnAnimation();
    }

    private void project(int[] a,int[] right,int[] down,float x,float y,boolean rotate,Tile t,int j){
        for(int k=0;k<3;k++)p[k]=a[k]+x*right[k]+y*down[k];
        if(rotate){
            transform(spin,p[0],p[1],p[2],p);
            for(int k=0;k<3;k++)p[k]+=lift*diagonal[k];
        }
        transform(camera,p[0],p[1],p[2],v);
        float z=scale*EYE/(EYE-v[2]);
        t.x[j]=cx+z*v[0];t.y[j]=cy-z*v[1];t.depth+=v[2];
    }
    private int geometry(){
        int count=0;
        frontVisible=false;
        for(int f=0;f<6;f++){
            int[] a=AX[f],right=Puzzle.X[f],down=Puzzle.Y[f];
            transform(camera,a[0],a[1],a[2],pt);
            if(pt[2]*EYE<=1)continue;
            float light=.93f+.075f*pt[1]-.065f*pt[0]+.04f*pt[2];
            if(f==face){
                frontVisible=true;frame.depth=0;
                for(int j=0;j<4;j++)project(a,right,down,j==1||j==2?1:-1,j>=2?1:-1,false,frame,j);
            }
            for(int i=0;i<n*n;i++){
                Tile t=tiles[count];
                t.active=index>=0&&selected(n,f,i,diagonal);
                t.back=false;
                if(index<0&&rear>=0){
                    int[] axis=AX[rear/3];
                    t.back=dot(a,axis)*n+dot(right,axis)*(2*(i%n)+1-n)+
                        dot(down,axis)*(2*(i/n)+1-n)>=n-1;
                }
                t.focused=f==face;
                t.ghost=t.focused&&hasLive;
                int color=colors[f*n*n+i];
                boolean center=placeholder[f]&&i==4;
                t.hint=center?color:-1;
                if(center)color=-1;
                if(t.ghost&&(center||color<0)){
                    color=preview[screenIndex(n,i,turns)];
                    if(color>=0)t.hint=-1;
                }
                t.ink=color;t.depth=0;t.bright=light;
                boolean rotate=t.active&&dir!=0&&progress>0;
                if(rotate){
                    transform(spin,a[0],a[1],a[2],pt);
                    transform(camera,pt[0],pt[1],pt[2],pt);
                    t.bright=.93f+.075f*pt[1]-.065f*pt[0]+.04f*pt[2];
                }
                for(int j=0;j<4;j++){
                    float x=-1+2f*(i%n+(j==1||j==2?1:0))/n;
                    float y=-1+2f*(i/n+(j>=2?1:0))/n;
                    project(a,right,down,x,y,rotate,t,j);
                }
                // Draw the three lifted stickers as one final group.
                if(t.active&&orbitStart<0)t.depth+=20;
                int slot=count++;
                while(slot>0&&tiles[slot-1].depth>t.depth){
                    tiles[slot]=tiles[slot-1];slot--;
                }
                tiles[slot]=t;
            }
        }
        return count;
    }
    private void outline(Tile t,float factor,float radius) {
        float[] x=t.x,y=t.y;
        float mx=(x[0]+x[1]+x[2]+x[3])*.25f,my=(y[0]+y[1]+y[2]+y[3])*.25f;
        path.rewind();
        for(int j=0;j<4;j++){
            int prev=(j+3)%4,next=(j+1)%4;
            float vx=mx+(x[j]-mx)*factor,vy=my+(y[j]-my)*factor;
            float p1=vx+(x[prev]-x[j])*radius,p2=vy+(y[prev]-y[j])*radius;
            if(j==0)path.moveTo(p1,p2);else path.lineTo(p1,p2);
            path.quadTo(vx,vy,vx+(x[next]-x[j])*radius,vy+(y[next]-y[j])*radius);
        }
        path.close();
    }
    private static int shade(int c,float k){
        return Color.rgb(Math.min(255,(int)(Color.red(c)*k)),Math.min(255,(int)(Color.green(c)*k)),
                         Math.min(255,(int)(Color.blue(c)*k)));
    }
    private void stroke(Canvas canvas,int color,float width){
        paint.setColor(color);paint.setStrokeWidth(width);paint.setStyle(Paint.Style.STROKE);
        canvas.drawPath(path,paint);
    }
    private void fill(Canvas canvas,int color){
        paint.setColor(color);paint.setStyle(Paint.Style.FILL);canvas.drawPath(path,paint);
    }
    private void tile(Canvas canvas,Tile t,float size){
        outline(t,1.018f,.052f);fill(canvas,DARK);
        boolean blank=t.ink<0||t.ink>=6;
        int ink=blank?0xff35465c:INK[t.ink];
        boolean dim=index>=0&&!t.active||index<0&&rear>=0&&!t.back;
        float light=t.bright*(dim?.50f:t.ghost?.84f:1);
        outline(t,.923f,.108f);fill(canvas,shade(ink,.63f*light));
        outline(t,.876f,.095f);fill(canvas,shade(ink,light));
        if(t.back){
            float pulse=.5f+.5f*(float)Math.cos((SystemClock.uptimeMillis()-demoStart)*.008);
            stroke(canvas,AMBER,Math.min(size*.14f,dp*(1.2f+1.2f*pulse)));
        }else if(t.active){
            stroke(canvas,DARK,Math.min(dp*4,size*.15f));
            stroke(canvas,dir==0?ALERT:0xffffffff,Math.min(dp*2.2f,size*.084f));
        }else stroke(canvas,dim?0x25ffffff:0x4dffffff,Math.min(.78f*dp,size*.038f));
        if(blank){
            float x=(t.x[0]+t.x[1]+t.x[2]+t.x[3])*.25f,y=(t.y[0]+t.y[1]+t.y[2]+t.y[3])*.25f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(t.hint>=0&&t.hint<6?INK[t.hint]:0x605c7593);
            float area=Math.abs((t.x[1]-t.x[0])*(t.y[3]-t.y[0])-(t.y[1]-t.y[0])*(t.x[3]-t.x[0]));
            canvas.drawCircle(x,y,(float)Math.sqrt(area)*(t.hint>=0?.135f:.076f),paint);
        }
    }
    // Animate a projected wire guide behind the true, unmodified stickers.
    // The moving corner follows the rear face's own right/down basis. A
    // double sweep thus has the same direction as the gold screen arrows.
    private final Tile trace=new Tile();
    private void rearPreview(Canvas canvas){
        int f=rear/3;
        float t=((SystemClock.uptimeMillis()-demoStart)%1900L)/1900f;
        float phase=smooth(Math.min(1,t*1.37f));
        float radians=(float)(Math.PI*.5*phase*(rear%3==1?2:rear%3==2?-1:1));
        float a=(float)Math.cos(radians),b=(float)Math.sin(radians);
        trace.depth=0;
        for(int k=0;k<4;k++){
            float x=k==1||k==2?1.12f:-1.12f,y=k>=2?1.12f:-1.12f;
            project(AX[f],Puzzle.X[f],Puzzle.Y[f],a*x-b*y,b*x+a*y,false,trace,k);
        }
        outline(trace,1,.08f);
        fill(canvas,0x52ffbf52);stroke(canvas,AMBER,1.6f*dp);
        paint.setColor(0xfffff7d3);paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(trace.x[0],trace.y[0],dp*2.2f,paint);
    }
    private void arrow(Canvas canvas,float unit){
        float r=unit*1.14f;
        oval.set(cx-r,cy-r,cx+r,cy+r);
        float thickness=Math.max(1,Math.min(3.3f*dp,unit*.095f));
        path.rewind();path.arcTo(oval,-90,dir*111,true);
        stroke(canvas,DARK,thickness*2);stroke(canvas,AMBER,thickness);
        float a=(float)(Math.PI/180*(-90+dir*120));
        float dx=(float)Math.cos(a),dy=(float)Math.sin(a);
        float x=cx+dx*r,y=cy+dy*r,h=Math.min(3.8f*thickness,r*.29f);
        path.rewind();path.moveTo(x,y);
        path.lineTo(x+dir*dy*h+dx*h*.62f,y-dir*dx*h+dy*h*.62f);
        path.lineTo(x+dir*dy*h-dx*h*.62f,y-dir*dx*h-dy*h*.62f);
        path.close();stroke(canvas,DARK,thickness*.78f);fill(canvas,AMBER);
    }
    @Override protected void onDraw(Canvas canvas){
        if(n==0||getWidth()<8||getHeight()<8||released)return;
        float w=getWidth()-getPaddingLeft()-getPaddingRight(),h=getHeight()-getPaddingTop()-getPaddingBottom();
        if(w<=0||h<=0)return;
        long now=System.nanoTime();
        draws.draw(now);
        if(index>=0)tick();
        else{
            progress=lift=0;
            // A model frame is paced by the display, independent of camera
            // callbacks. Do not spin the draw loop when video has stopped.
            if(tracking.frame(now,camera)||measured&&tracking.recent(now)||rear>=0)
                postInvalidateOnAnimation();
        }
        cx=getPaddingLeft()+w*.5f;cy=getPaddingTop()+h*.5f;
        scale=Math.min(w,h)/3.58f;
        float size=2*scale/n;
        if(index<0&&rear>=0)rearPreview(canvas);
        int count=geometry();
        for(int i=0;i<count;i++)tile(canvas,tiles[i],size);
        if(orbitStart>=0)return;
        if(index>=0){
            if(dir!=0)arrow(canvas,size);
        }else if(frontVisible){
            outline(frame,1.013f,.045f);
            float width=Math.max(1,Math.min(1.8f*dp,.082f*size));
            stroke(canvas,DARK,width*2);
            stroke(canvas,stored?MINT:hasLive?AMBER:0xa9abbcce,width);
        }
    }
}
