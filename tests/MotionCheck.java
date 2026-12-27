package dev.cubecoach.vision;

import java.util.Arrays;
import static dev.cubecoach.vision.Motion.*;

/** Orthographic projection of a rotating outside layer, independent of the
 * image matching code. Test the cue evidence, not a replacement state check. */
public final class MotionCheck {
    private static final int W=240,H=320;
    private static final int[] COLOR={0xf0f0ee,0xe22037,0x19bf65,0xfcd122,0xe46415,0x214fcf};
    private static final String MIXED="501213342";
    private final int[] frame=new int[W*H];
    private final Motion watch=new Motion();
    private Scan scan;
    private long now;
    private int samples,turns;
    private int n,cue,f,size,tilt;
    private boolean pure,whole;
    private StringBuilder events;
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    private void render(double degrees,int dx,int dy,double roll){
        double a=Math.toRadians(Math.abs(degrees)),c=Math.cos(a),s=Math.sin(a);
        int sign=(degrees<0?-1:1)*(f==0||f==1?-1:1);
        double cr=Math.cos(Math.toRadians(roll)),sr=Math.sin(Math.toRadians(roll));
        boolean column=f==1||f==4;
        int active=f==0||f==4?0:n-1;
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            double u=((x-120-dx)*cr+(y-160-dy)*sr)/size;
            double v=((y-160-dy)*cr-(x-120-dx)*sr)/size;
            int color=0x453527;
            boolean edge=false;
            if(f==2){
                if(Math.max(Math.abs(u),Math.abs(v))<=.5)color=0x262628;
                double old=u;
                u=c*u+sign*s*v;
                v=c*v-sign*s*old;
            }else if(f<5){
                double along=column?v:u,across=column?u:v;
                if((whole||(int)Math.floor((across+.5)*n)==active)&&s>0){
                    double t=(along-sign*s*.5)/c;
                    if(Math.abs(t)>.5){
                        t=(along+sign*c*.5)/(sign*s);
                        edge=true;
                    }
                    if(column)v=t;else u=t;
                }
            }
            if(Math.abs(u)<.5&&Math.abs(v)<.5){
                double a1=Math.min(n-1e-6,(u+.5)*n),b1=Math.min(n-1e-6,(v+.5)*n);
                double px=Math.max(0,Math.abs(a1-(int)a1-.5)-.36);
                double py=Math.max(0,Math.abs(b1-(int)b1-.5)-.36);
                int label=pure?1:MIXED.charAt((int)b1*n+(int)a1)-48;
                color=px*px+py*py>.011?0x14141a:COLOR[(label+(edge?3:0))%6];
            }
            frame[y*W+x]=0xff000000|color;
        }
    }
    private int send(int action){
        now+=80;
        scan.push(frame,W,H,.5f,.5f,.68f,now);
        samples++;
        int event=watch.push(scan,frame,action,now);
        events.append(' ').append(event).append('/').append(watch.direction)
            .append('@').append(scan.located?Math.round(Math.toDegrees(scan.roll)):99);
        return event;
    }
    void begin(int order,int local,int side,int angle,boolean solid){
        watch.reset();whole=false;
        n=order;cue=local;f=local/3;size=side;tilt=angle;pure=solid;
        scan=new Scan(n);scan.follow=true;
        events=new StringBuilder();
        render(0,0,0,tilt);
        for(int k=0;k<5;k++)check(send(k==4?cue:-1)==IDLE,"false start");
    }
    void one(int order,int local,int size,int roll,boolean solid,int direction,boolean wobble){
        begin(order,local,size,roll,solid);
        int det=0,reverse=0;
        int sign=direction*(local%3==2?-1:1);
        for(int deg:new int[]{10,20,30,40,50,60,70,80,90}){
            render(sign*deg,wobble?(deg/10)%3-1:0,wobble?(deg/10)%4-2:0,tilt);
            int event=send(-1);
            if(event==ROLLED||event==MOVING||event==REVERSE){
                int expected=local%3==1?1:direction;
                int type=f==2?ROLLED:expected==1?MOVING:REVERSE;
                if(watch.direction!=expected||event!=type)reverse++;
                else det++;
            }
        }
        check(det>0&&reverse==0,"miss n="+n+" move="+local+" dir="+direction+" size="+size+" tilt="+roll+" solid="+solid+" wrong="+reverse+events);
        turns++;
    }
    void retreat(int local,boolean solid){
        begin(3,local,150,0,solid);
        int back=0;
        for(int deg:new int[]{10,20,30,40,30,20,10,0,0}){
            render(deg,0,0,tilt);
            if(send(-1)==RETURNED)back++;
        }
        check(back==1,"return "+local+" solid="+solid+events);
    }

    private void exclusions(){
        begin(3,3,150,0,false);
        for(int i=0;i<12;i++){
            render(0,i-6,(i*3)%11-5,0);
            check(send(cue)==IDLE,"camera pan treated as layer"+events);
        }
        Arrays.fill(frame,0xff121212);
        int lost=0;
        for(int i=0;i<6;i++){
            int e=send(-1);
            if(e==LOST)lost++;
            else check(e==IDLE,"occlusion generated a cue"+events);
        }
        check(lost>0,"occlusion undetected");
        begin(3,0,150,0,false);
        render(15,0,0,0);
        check(send(-1)==IDLE,"single-frame trigger");
        now+=600;
        render(30,0,0,0);
        check(send(-1)==LOST,"timing gap");
        begin(3,3,150,0,false);
        for(int i=6;i<=42;i+=6){
            render(0,0,0,i);
            int e=send(-1);
            check((e==IDLE||e==ROLLED)&&watch.direction==0,"whole roll as strip"+events);
        }
        begin(3,15,150,0,false);
        for(int i=6;i<=36;i+=6){
            render(0,0,0,i);
            check(send(cue)==IDLE,"cannot see back");
        }
    }

    private void lateral(){
        begin(3,0,150,0,false);
        whole=true;
        for(int i=5;i<=75;i+=5){
            render(i,0,0,0);
            int e=send(-1);
            check(e!=MOVING&&e!=REVERSE,"whole yaw as strip"+events);
        }
        begin(3,3,150,0,false);
        boolean detected=false;
        for(int i=10;i<=40;i+=10){
            render(i,0,0,0);
            // A moving column can temporarily break the full-grid detector.
            now+=80;samples++;
            scan.quality=6;scan.aligned=false;scan.located=false;
            int e=watch.push(scan,frame,-1,now);
            if(e==MOVING)detected=true;
            else check(e==IDLE,"dropped grid");
        }
        check(detected,"missed R with partial grid");
        watch.reset();
        check(send(-1)==IDLE,"reset retained old cue");
    }

    private void slowFront(){
        // During a pure-colour front turn, rolling the entire cube would be
        // observationally identical. A ROLLED hint must stay ambiguous.
        begin(3,6,150,0,true);
        boolean full=false;
        for(int angle=6;angle<=90;angle+=6){
            render(angle,0,0,0);
            int e=send(-1);
            check(e==IDLE||e==ROLLED&&watch.direction==1,"wrong roll"+events);
            if(angle==90&&e==ROLLED)full=true;
        }
        check(full,"did not unwrap quarter turn"+events);
        check(send(-1)==IDLE,"stationary cube kept moving");
    }

    public static void main(String[] args){
        MotionCheck t=new MotionCheck();
        for(int f=0;f<5;f++){
            for(int dir:new int[]{1,-1}){
                t.one(3,f*3,150,0,false,dir,false);
                t.one(3,f*3+2,135,12,false,dir,true);
                t.one(2,f*3,132,0,false,dir,false);
            }
            t.one(3,f*3+1,150,0,false,-1,false);
            t.one(3,f*3,150,0,true,1,false);
            t.retreat(f*3,false);
            t.retreat(f*3,true);
        }
        t.exclusions();
        t.lateral();
        t.slowFront();
        System.out.println("Motion OK: "+t.turns+" simulated turns, 10 returns, pan, "+
            "occlusion, whole roll, time gap and pure front ("+t.samples+" frames)");
    }
}
