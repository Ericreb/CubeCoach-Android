package dev.cubecoach.vision;

import java.util.Arrays;
import java.util.Random;
import static dev.cubecoach.vision.SightCheck.*;
import static dev.cubecoach.vision.PartialGuide.*;

/** Fresh partial views only. No camera cadence or handset performance claims. */
public final class Partial80Check {
    private static final byte[] START=Puzzle.mixed(3,new Random(80));
    private static final int G=4,MOVE=0;
    private static final int SKIN=0xffd69570,DARK=0xff252322;
    private static int[] cover(byte[] state,int g,int k,int color){
        int[] p=frame(state,g);
        int x=70+k%3*50,y=110+k/3*50;
        for(int j=y-22;j<=y+22;j++)Arrays.fill(p,j*240+x-22,j*240+x+23,color);
        return p;
    }
    private final Scan s=new Scan(3);
    private final Follow f=new Follow(new Sight(3,START,MOVE));
    private long t=1000;
    private int replay(int[] a,int[] b,int frames){
        int count=0;
        for(int j=0;j<frames;j++){
            int[] p=(j&1)==0?a:b;
            t+=50;
            s.push(p,240,320,.5f,.5f,.68f,t);
            if(f.frame(s,p,-1,t))count++;
        }
        return count;
    }
    private void real(int color){
        s.follow=true;
        byte[] end=moved(START,MOVE);
        int[] a=cover(START,G,6,color),b=cover(START,G,7,color);
        int[] c=cover(end,G,6,color),d=cover(end,G,7,color);
        check(replay(c,d,12)==0&&!f.base.tracker.armed,"unarmed");
        check(replay(a,b,12)==0&&f.partial.active&&f.partial.visible==8&&
              f.base.cue==Grip.local(G,MOVE)&&f.base.pose==G,"partial cue");
        check(replay(a,b,15)==0&&f.base.cue==Grip.local(G,MOVE)&&!f.verifying,
              "sustained partial lock");
        check(replay(c,d,4)==0,"short flash");
        check(replay(new int[76800],new int[76800],2)==0,"covered");
        check(replay(c,d,4)==0,"split votes");
        t+=600;
        check(replay(c,d,4)==0,"stale votes");
        check(replay(c,d,13)==1&&f.base.phase==Sight.ACCEPT&&f.partial.active,
              "missed masked turn");
        check(replay(c,d,12)==0&&Arrays.equals(f.base.tracker.state,START),"duplicate turn");
        f.reset();
        check(!f.partial.active&&f.partial.grip<0&&f.partial.visible==0,"reset");
    }
    private void transition(){
        s.follow=true;
        int[] clear=frame(START,G),hand=cover(START,G,6,SKIN);
        check(replay(clear,clear,12)==0&&f.base.cue==0,"clear grip");
        for(int k=0;k<12;k++){
            check(replay(hand,hand,1)==0&&(f.base.cue==0||f.heldCue==0),"hand dropped cue");
        }
        check(replay(hand,clear,12)==0&&f.base.cue==0,"alternating cover");
        check(replay(clear,clear,20)==0&&f.base.cue==0&&!f.partial.active,"return to full");
        int[] wrong=cover(moved(START,MOVE+1),G,6,SKIN);
        check(replay(wrong,wrong,12)==0&&f.base.cue<0&&f.heldCue<0,"wrong turn");
    }
    private static void matrix(){
        PartialGuide p=new PartialGuide();
        int offered=0,proved=0,wrong=0,prior=0,opportunities=0;
        // Every roll, legal one-turn alternative and non-center finger.
        // All masked projections of the target must suppress a second cue.
        for(int m=0;m<18;m++){
            Sight b=new Sight(3,START,m);
            b.tracker.armed=true;
            for(int g=0;g<24;g++){
                for(int actual=0;actual<=18;actual++){
                    byte[] raw=view(actual==18?START:b.tracker.after[actual],g);
                    for(int k=0;k<9;k++){
                        byte save=raw[k];raw[k]=-1;
                        int answer=p.classify(b,raw);
                        raw[k]=save;
                        if(k==4){check(answer==NONE,"invented center");continue;}
                        if(actual==18){
                            prior++;check(answer!=AFTER,"regrip advanced");
                            if(answer==BEFORE){check(p.grip==g,"wrong arrow pose");offered++;}
                        }else if(actual==m){
                            check(answer!=BEFORE,"repeat cue");
                            if(g/4%3!=m/3%3)opportunities++;
                            else check(answer==NONE,"counted front roll / back");
                            if(answer==AFTER){proved++;check(p.grip==g,"wrong accepted pose");}
                        }else{
                            wrong++;check(answer!=AFTER,"wrong move accepted");
                        }
                    }
                }
            }
        }
        check(proved>600&&offered>1100,"insufficient discrimination");
        System.out.println("PASS masked 3x3 projections: "+offered+" cue fits and "+
            proved+" turn proofs in "+opportunities+" adjacent views, 0 false proofs on "+
            wrong+" other-turn and "+prior+" unchanged views");
    }
    private static void veto(){
        Sight b=new Sight(3,START,MOVE);b.tracker.armed=true;
        PartialGuide p=new PartialGuide();
        for(int count=6;count<=7;count++){
            byte[] old=view(START,G),goal=view(b.tracker.after[MOVE],G);
            old[6]=old[8]=goal[6]=goal[8]=-1;
            if(count==6)old[3]=goal[3]=-1;
            check(p.classify(b,old)==BEFORE&&p.classify(b,goal)==AFTER,
                "lost "+count+"-sticker proof");
            old[4]=goal[4]=-1;
            check(p.classify(b,old)==NONE&&p.classify(b,goal)==NONE,"covered center");
        }
        byte[] end=view(b.tracker.after[MOVE],G);
        for(int i=0;i<3;i++)end[i]=-1;
        check(p.classify(b,end)==NONE,"absent row");
        end=view(b.tracker.after[MOVE],G);
        end[0]=end[2]=-1;
        check(p.classify(b,end)==NONE,"lone changed sticker");
        end=view(b.tracker.after[MOVE],G);end[6]=-1;
        check(p.classify(b,end)==AFTER,"fixture");
        b.other=1;
        check(p.classify(b,end)==NONE,"override correction");
        b.other=-1;b.tracker.armed=false;
        check(p.classify(b,end)==NONE,"unarmed expected");
    }
    public static void main(String[] args){
        matrix();veto();new Partial80Check().transition();
        new Partial80Check().real(DARK);new Partial80Check().real(SKIN);
        System.out.println("PASS changing finger masks via JNI, handoff, no split or stale votes, single count");
    }
}
