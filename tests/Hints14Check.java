package dev.cubecoach.vision;

import java.util.Arrays;
import java.util.Random;
import static dev.cubecoach.vision.SightCheck.*;
import static dev.cubecoach.vision.Guidance10Check.*;
import static dev.cubecoach.vision.PracticeHints.*;

/** Same camera/UI split as Practice. Time alone cannot authorize a turn. */
public final class Hints14Check {
    private static void handoff(){
        byte[] c=Puzzle.mixed(3,new Random(814));
        int direct=0;
        for(int g=0;g<24;g++)for(int m=0;m<18;m++){
            Sight b=new Sight(3,c,m);
            Guidance guide=new Guidance();
            guide.handoff(b,-1);
            check(guide.phase==Guidance.NONE,"missing grip guessed");
            guide.handoff(b,g);
            boolean hidden=Grip.local(g,m)>=15;
            check((guide.phase==Guidance.SWITCH)==hidden,"spurious or missing handoff");
            check(!guide.offered&&!b.tracker.armed&&b.phase==Sight.SEEK,"armed by handoff");
            if(hidden){
                check(guide.center==Witness.neighbor(g,guide.edge)/4,"wrong center");
                direct++;
            }
        }
        check(direct==72,"missing orientation");
        Guidance u=new Guidance();
        u.handoff(new Sight(2,Puzzle.clean(2),15),8);
        check(u.phase==Guidance.NONE,"inferred center for 2x2");
        System.out.println("PASS 432 handoffs, 72 immediate rear prompts, 360 visible moves unaffected");
    }
    private static Scan measured(byte[] cube,int g){
        Scan s=flat(cube,g);
        s.x=45;s.y=85;s.side=150;s.evidence=100;
        return s;
    }
    private static int[] covered(byte[] c,int g,int k){
        int[] pixels=SightCheck.frame(c,g);
        int x=70+k%3*50,y=110+k/3*50;
        for(int j=y-22;j<=y+22;j++)Arrays.fill(pixels,j*240+x-22,j*240+x+23,0xffd69570);
        return pixels;
    }
    private static void red(boolean baseline){
        int cases=0;
        for(boolean prior:new boolean[]{false,true})for(int fps:new int[]{8,15,30,60})
        for(int finger=0;finger<9;finger++)if(finger!=4){
            if(baseline&&prior)continue;
            int g=Recorded14Check.redGrip();
            Replay p=new Replay(Recorded14Check.redStep());
            byte[] c=p.b.tracker.state;
            Scan s=measured(c,g);
            int[] pixels=covered(c,g,finger);
            if(prior){
                p.ui.handoff(p.b,g);
                check(p.ui.edge==1&&p.ui.center==0,"delayed red-to-white handoff");
            }
            for(int i=0;i<fps*2;i++){
                p.t=1000+Math.round(1000.0*i/fps);
                check(!p.ui.frame(p.f,s,pixels,-1,p.t),"accepted back while hidden");
                check(p.f.partial.masked&&p.f.partial.visible==8,"mask fixture "+finger);
                check(!p.f.partial.active,"indistinguishable rear before/after");
                int cue=p.ui.present(p.f,s,p.b.cue,p.b.pose,false,false,p.t);
                check(cue<0&&!p.ui.offered&&!p.b.tracker.armed,"armed back");
                if(baseline)check(p.ui.phase==Guidance.NONE&&p.ui.center<0,"unexpected baseline prompt");
                else if(prior||i*1000>=500*fps)
                    check(p.ui.phase==Guidance.SWITCH&&p.ui.edge==1&&p.ui.center==0,
                        "silent red face "+finger+" "+fps);
            }
            int h=Witness.neighbor(g,1);
            p.show(flat(c,h),1);
            check(p.ui.edge<0&&p.ui.center<0,"old arrow over a new center");
            p.show(flat(c,h),16);
            check(p.accepted==0&&p.shown==5,"white must show R prime");
            p.show(flat(p.b.tracker.after[p.b.move],h),16);
            check(p.accepted==1,"one actual turn");
            cases++;
        }
        if(baseline){
            System.out.println("REPRO 0.13.0 no rear prompt in "+cases+" / 32 blocked red-face runs");
            return;
        }
        Replay p=new Replay(Recorded14Check.redStep());
        int g=Recorded14Check.redGrip();
        byte[] c=p.b.tracker.state;
        Scan bad=measured(c,g);
        bad.cells[0]=(byte)((bad.cells[0]+1)%6);
        p.show(bad,40);
        check(!p.ui.offered&&p.ui.edge<0,"contradiction generated a direction");
        p.ui.handoff(p.b,g);
        p.show(measured(c,g^1),1);
        check(p.ui.edge<0&&p.ui.center==0,"stale roll direction");
        p.show(measured(c,g^1),20);
        check(p.ui.center==Witness.neighbor(g^1,p.ui.edge)/4&&!p.ui.offered,"rolled direction");
        int target=p.ui.center;
        p.show(new Scan(3),10);
        check(p.ui.phase==Guidance.SWITCH,"short gap erased hint");
        p.show(new Scan(3),10);
        check(p.ui.edge<0&&p.ui.center==target&&p.ui.phase==Guidance.NONE,"stale arrow after long gap");
        p.show(measured(c,g),20);
        check(p.ui.edge==1&&p.ui.center==0&&!p.ui.offered,"failed to relock red");
        System.out.println("PASS "+cases+" red-face occlusion runs at 8-60 fps, roll, misread, regrip and R prime");
    }
    private static void guard(){
        PracticeHints hints=new PracticeHints();
        Follow f=new Follow(Recorded14Check.redStep());
        Scan ok=flat(f.base.tracker.state,Recorded14Check.redGrip());
        Guidance guide=new Guidance();
        for(int t=0;t<=6000;t+=50){
            boolean flash=t%500==150;
            hints.frame(f,ok,null,guide,flash,false,t);
            int expected=t<STALL_MS||flash?NORMAL:NEIGHBOR;
            check(hints.current(t)==expected,"flicker restarted the clock "+t);
        }
        for(int t=6050;t<12000;t+=50){
            hints.frame(f,ok,null,guide,true,false,t);
            check(hints.current(t)==NORMAL,"interrupted real layer instruction");
        }
        check(hints.current(11950+STREAM_MS-1)==NORMAL&&hints.current(11950+STREAM_MS)==PAUSED,
                "silent camera stoppage");
        hints.frame(f,ok,null,guide,false,false,14000);
        check(hints.current(14000)==NORMAL,"stale on resume");
        for(int type=0;type<10;type++){
            hints.reset();guide.reset();f.reset();f.base.phase=Sight.SEEK;
            Scan s=flat(f.base.tracker.state,Recorded14Check.redGrip());
            int expect;int[] pixels=null;
            switch(type){
                case 0:s.located=false;expect=FRAME;break;
                case 1:s.seen=7;expect=UNCOVER;break;
                case 2:s.oblique=true;expect=SQUARE;break;
                case 3:guide.offered=true;expect=CHECK;break;
                case 4:f.movement=Motion.MOVING;expect=HOLD;break;
                case 5:guide.handoff(f.base,Recorded14Check.redGrip());expect=NORMAL;break;
                case 6:expect=NORMAL;break;
                case 7:guide.center=1;expect=NORMAL;break;
                case 8:s.seen=0;pixels=new int[s.w*s.h];expect=FRAME;break;
                default:f.base.phase=Sight.CONFLICT;expect=NEIGHBOR;
            }
            for(int t=0;t<=5000;t+=50){
                hints.frame(f,s,pixels,guide,false,type==6,t);
                if(t<1200)check(hints.current(t)==NORMAL,"premature prompt");
                if(t==1500){
                    check(hints.current(t)==expect,"cause "+type);
                    if(type==8)check(hints.title(expect).contains("补光"),"dark scene");
                }
                if(t==5000){
                    if(type<=2)expect=NEIGHBOR;
                    if(type==9)expect=RETRY;
                    check(hints.current(t)==expect,"sustained "+type);
                }
                check(!f.base.tracker.armed&&f.base.phase!=Sight.ACCEPT,"timer voted");
            }
        }
        for(int k=1;k<=PAUSED;k++)check(!hints.title(k).isEmpty()&&!hints.detail(k,true).isEmpty(),
            "empty help");
        // The blue arrow was already showing when the lens was covered.
        hints.reset();guide.reset();f.reset();
        guide.handoff(f.base,Recorded14Check.redGrip());
        int[] black=new int[240*320];
        Scan blank=new Scan(3);blank.w=240;blank.h=320;
        for(int t=0;t<=5000;t+=50){
            guide.present(f,blank,-1,-1,false,false,t);
            hints.frame(f,blank,black,guide,false,false,t);
            if(t>=STALL_MS)check(hints.current(t)==FRAME&&hints.title(FRAME).contains("补光"),
                "pending blue request masked darkness");
        }
        hints.frame(f,ok,null,guide,false,false,5050);
        check(hints.current(5050)==NORMAL&&guide.center==0,"lost color after dark gap");
        hints.reset();check(hints.current(100000)==NORMAL,"old clock survived reset");
        System.out.println("PASS missing-cue clock, flicker, camera stall/restart, low light, motion and priority");
    }
    private static void preview(){
        int cases=0;
        for(int face:new int[]{0,1,3,4})for(int dir:new int[]{0,2})for(boolean finish:new boolean[]{false,true}){
            int move=face*3+1,quarter=face*3+dir;
            byte[] start=moved(Puzzle.clean(3),move),saved=start.clone();
            PracticeHints hints=new PracticeHints();
            Replay p=new Replay(new Sight(3,start,move));
            p.show(flat(start,8),20);
            byte[] mid=p.b.tracker.after[quarter];
            p.show(flat(mid,8),20);
            check(p.shown==quarter&&p.accepted==0&&hints.preview(p.b,start,false)==mid,"no midpoint");
            for(int i=0;i<20;i++){
                p.show(new Scan(3),1);
                check(p.shown<0&&p.accepted==0&&hints.preview(p.b,start,false)==mid,"midpoint reverted");
            }
            check(Arrays.equals(p.b.tracker.state,saved)&&Arrays.equals(start,saved),"preview changed actual state");
            byte[] result=finish?p.b.tracker.after[move]:start;
            p.show(flat(result,8),20);
            check(p.accepted==(finish?1:0)&&hints.preview(p.b,start,finish)==result&&!hints.midway(),"end or undo");
            hints.reset();check(!hints.midway(),"stale half");
            cases++;
        }
        System.out.println("PASS "+cases+" split half turns, both directions, gaps, undo and acceptance");
    }
    public static void main(String[] args){
        if(args.length>0&&args[0].equals("--baseline-013")){red(true);return;}
        handoff();red(false);guard();preview();
    }
}
