package dev.cubecoach.vision;

import java.util.Random;
import static dev.cubecoach.vision.SightCheck.*;

/** Pixel scenes through JNI, Scan, VisibleGrid and Follow. A whole roll
 * carries exactly the same moving face. Only the exposed edges differ. */
public final class Front90Check {
    private static final int W=240,H=320,SIDE=150;
    private static final int ALL=15;
    static final byte[] START=Puzzle.mixed(3,new Random(90));
    private final Scan scan=new Scan(3);
    private final int face,roll,sign;
    private final Follow f;
    private long now=1000;
    private int count,drift;
    private boolean pending;
    private final int[] ink=new int[8];

    // Project a middle-depth edge directly onto its two physical facelets.
    // This intentionally doesn't call Witness or the new verifier.
    static int color(int face,int sx,int sy,boolean horizontal){
        for(int a=0;a<6;a++){
            int x=1,y=1,dot=0;
            for(int k=0;k<3;k++){
                int u=sx*Puzzle.X[face][k],v=sy*Puzzle.Y[face][k];
                dot+=Puzzle.AX[a][k]*(horizontal?u:v);
                x+=Puzzle.X[a][k]*(u+v);y+=Puzzle.Y[a][k]*(u+v);
            }
            if(dot==1)return 0xff000000|FlowCheck.COLOR[START[9*a+3*y+x]];
        }
        throw new AssertionError("no edge");
    }
    private int[] frame(int angle,int mask){
        return render(face,roll+drift,angle,mask,ink);
    }
    static int[] render(int face,int body,int angle,int mask,int[] ink){
        int[] p=FlowCheck.frame(START,face,body+angle,120,160,SIDE);
        double c=Math.cos(Math.toRadians(body)),s=Math.sin(Math.toRadians(body));
        for(int j=0;j<H;j++)for(int i=0;i<W;i++){
            if(p[j*W+i]!=0xff503322)continue;
            double u=(c*(i-120)+s*(j-160))/SIDE,v=(c*(j-160)-s*(i-120))/SIDE;
            if(Math.max(Math.abs(u),Math.abs(v))>.465)continue;
            int corner=(u>0?1:0)+(v>0?2:0);
            if((mask&(1<<corner))==0)continue;
            int k=2*corner+(Math.abs(u)>Math.abs(v)?0:1);
            p[j*W+i]=ink[k];
        }
        return p;
    }
    private void send(int[] pixels,int frames){
        for(int i=0;i<frames;i++){
            now+=33;
            scan.push(pixels,W,H,.5f,.5f,.68f,now);
            if(f.frame(scan,pixels,-1,now))count++;
            pending|=f.frontPending();
        }
    }
    Front90Check(int g,int dir,int angle){this(g,dir,angle,false);}
    private Front90Check(int g,int dir,int angle,boolean half){
        scan.follow=true;
        face=g/4;roll=90*(g&3)+angle;sign=dir;
        for(int i=0;i<8;i++)ink[i]=color(face,(i&2)==0?-1:1,(i&4)==0?-1:1,(i&1)==0);
        f=new Follow(new Sight(3,START,face*3+(half?1:dir==1?0:2)));
        send(frame(0,ALL),14);
        check(count==0&&f.base.cue==(half?7:dir==1?6:8),"no F cue "+g+" "+f.base.cue);
    }
    private void spin(int mask){
        for(int a=6;a<90;a+=6)send(frame(sign*a,mask),1);
        check(count==0,"advanced in motion");
    }
    private void end(boolean accept,String why){
        send(frame(sign*90,ALL),16);
        check(count==(accept?1:0),why+" count "+count+" face "+face+" roll "+roll+" dir "+sign);
        check(!f.frontPending(),"stale pending");
        if(accept)check(pending&&f.base.phase==Sight.ACCEPT&&f.base.pose/4==face,"wrong grip");
    }
    private static Front90Check start(){return new Front90Check(8,1,-12);}
    private static void drift(){
        for(int offset:new int[]{6,-6}){
            Front90Check a=start();
            a.drift=offset;
            for(int i=12;i<90;i+=12)a.send(a.frame(i,5),1);
            a.end(true,"only two corners visible with grip drift");
        }
    }
    private static void negatives(){
        Front90Check a=start();a.end(false,"missing arc");
        a=start();a.spin(1);a.end(false,"one edge only");
        a=start();java.util.Arrays.fill(a.ink,0xffd69570);a.spin(ALL);a.end(false,"hand");
        a=start();
        for(int i=0;i<a.ink.length;i++)a.ink[i]=FlowCheck.COLOR[(i+2)%6];
        a.spin(ALL);a.end(false,"wrong edge colors");
        a=start();
        for(int i=6;i<90;i+=6)a.send(a.frame(i,i==42?ALL:0),1);
        a.end(false,"single flash");
        a=start();a.spin(ALL);a.now+=500;a.end(false,"stale");
        a=start();a.spin(ALL);a.send(new int[W*H],8);a.end(false,"cover");
        a=start();a.spin(ALL);a.f.reset();a.end(false,"pause");
        a=start();
        for(int d=0;d<=84;d+=6)a.send(a.frame(d,ALL),1);
        for(int d=78;d>=0;d-=6)a.send(a.frame(d,ALL),1);
        a.send(a.frame(0,ALL),15);
        check(a.count==0&&!a.f.frontPending(),"returned to original");
        a=start();
        for(int d=0;d>=-90;d-=6)a.send(a.frame(d,ALL),1);
        a.send(a.frame(-90,ALL),15);
        check(a.count==0,"inverse turn");
        a=start();a.spin(ALL);
        for(int d=90;d<=180;d+=6)a.send(a.frame(d,ALL),1);
        a.send(a.frame(180,ALL),14);
        check(a.count==0,"overshot to 180");
    }
    // A real F2 in either direction, vs. exactly the same front pixels
    // rolled as a whole. One independently witnessed arc is insufficient.
    static void halves(){
        int tests=0;
        for(int g=0;g<24;g++)for(int dir:new int[]{-1,1}){
            int bias=(g%3-1)*12;
            for(int mode=0;mode<2;mode++){
                Front90Check a=new Front90Check(g,dir,bias,true);
                boolean midpoint=false;
                for(int angle=6;angle<180;angle+=6){
                    a.send(a.frame(dir*angle,mode==0?ALL:0),angle==90?11:1);
                    check(a.count==0,"F2 advanced at "+angle);
                    if(angle==90)midpoint=a.f.front.midpoint();
                    if(a.f.front.preview()){
                        check(mode==0&&Math.abs(Math.toDegrees(a.f.front.radians())-dir*angle)<14,
                                "wrong partial layer");
                    }
                }
                a.send(a.frame(dir*180,ALL),14);
                check(a.count==(mode==0?1:0),"F2 grip="+g+" dir="+dir+" rollOnly="+(mode==1));
                if(mode==0)check(midpoint&&a.f.base.pose==g,"F2 failed to preserve body grip");
                tests++;
            }
        }
        for(int mode=0;mode<7;mode++){
            Front90Check a=new Front90Check(8,1,0,true);
            for(int d=6;d<180;d+=6){
                int mask=mode==0?1:mode==1&&d<90||mode==2&&d>=90?0:ALL;
                if(d==90){
                    if(mode==3)a.now+=600;
                    if(mode==4)a.f.reset();
                    if(mode==5)a.send(new int[W*H],8);
                    if(mode==6){
                        for(int d2=84;d2>=0;d2-=6)a.send(a.frame(d2,ALL),1);
                        break;
                    }
                }
                a.send(a.frame(d,mask),1);
            }
            a.send(a.frame(mode==6?0:180,ALL),16);
            check(a.count==0,"F2 false positive mode="+mode);
        }
        System.out.println("PASS "+tests+" F2 / whole-roll trials with midpoint pauses, plus "+
                "7 controls covering a single edge, missing arcs, loss, reset, cover and reversal");
    }
    // Keep a real turn and an identical whole-cube roll with a finger
    // covering one corner at the endpoint. Test both rotations and F2.
    static void partial13(){
        int accepted=0,negative=0;
        for(int dir:new int[]{1,-1})for(boolean half:new boolean[]{false,true}){
            for(int mode=0;mode<4;mode++){
                Front90Check a=new Front90Check(8,dir,0,half);
                int goal=half?180:90;
                for(int d=6;d<goal;d+=6){
                    a.send(a.frame(dir*d,mode==1?0:ALL),1);
                    check(a.count==0,"advanced mid-arc");
                }
                int[] frame=a.frame(dir*goal,ALL);
                for(int j=92;j<128;j++)for(int i=52;i<88;i++)
                    frame[j*W+i]=0xffd69570;
                if(mode==2){
                    for(int j=142;j<178;j++)for(int i=102;i<138;i++)
                        frame[j*W+i]=0xffd69570;
                }
                if(mode==3)a.now+=550;
                a.send(frame,18);
                if(mode==0){
                    check(a.count==1,"did not confirm occluded endpoint "+dir+"/"+goal);
                    accepted++;
                }else{
                    check(a.count==0,"roll, hidden center or stale history counted");
                    negative++;
                }
            }
        }
        System.out.println("PASS "+accepted+" partial endpoints, "+negative+" controls");
    }
    public static void main(String[] args){
        partial13();
        int total=0;
        for(int g=0;g<24;g++)for(int sign:new int[]{1,-1}){
            int angle=(g%3-1)*12;
            Front90Check yes=new Front90Check(g,sign,angle);
            yes.spin(ALL);yes.end(true,"missed turn");
            Front90Check no=new Front90Check(g,sign,angle);
            no.spin(0);no.end(false,"whole roll");
            total++;
        }
        drift();negatives();
        System.out.println("PASS "+total+" paired JNI front turn vs whole-roll sequences, "+
                "one edge, skin, stale, cover, pause, undo, inverse and overshoot");
    }
}
