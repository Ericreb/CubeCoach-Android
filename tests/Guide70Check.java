package dev.cubecoach.vision;

import java.util.Arrays;
import static dev.cubecoach.vision.SightCheck.*;

/** Exact-grid replay, not a raw video benchmark. The fixture reproduces
 * the red / blue / orange face patterns in the 0.6.1 four-move endgame. */
public final class Guide70Check {
    private static final int RED=7,BLUE=23,ORANGE=19,GREEN=11,MOVE=4;
    private static final byte[] BEFORE=Puzzle.clean(3);
    static {
        for(int m:new int[]{10,16,13,4})Puzzle.turn(3,BEFORE,m);
    }
    private static final byte[] AFTER=moved(BEFORE,MOVE);
    private static Scan flat(byte[] state,int g){
        int n=state.length==54?3:2;
        Scan s=new Scan(n);
        s.seen=s.quality=n*n;s.located=s.aligned=s.stable=true;
        s.side=140;s.x=50;s.y=90;s.w=240;s.h=320;
        System.arraycopy(view(state,g),0,s.cells,0,s.seen);
        return s;
    }
    private static int stream(Follow f,Scan s,long t,int frames){
        int accepted=0;
        for(int k=0;k<frames;k++)if(f.frame(s,null,-1,t+k*50))accepted++;
        return accepted;
    }
    private static String colors(byte[] state,int grip){
        StringBuilder result=new StringBuilder();
        for(byte c:view(state,grip))result.append("WRGYOB".charAt(c));
        return result.toString();
    }
    private static Follow initial(){
        Follow f=new Follow(new Sight(3,BEFORE,MOVE));
        check(stream(f,flat(BEFORE,RED),1000,10)==0&&f.base.cue==7,"initial F2");
        return f;
    }
    private static void hand(){
        Follow f=initial();
        Scan hand=flat(BEFORE,RED);
        hand.cells[1]=-1;hand.quality=hand.seen=8;
        for(int t=1500;t<1900;t+=50){
            check(!f.frame(hand,null,-1,t)&&f.base.cue<0,"held cue became a decision");
            check(f.heldCue==7&&f.heldGrip==RED&&!f.verifying&&f.holdUntil==1900,"short cover");
        }
        check(stream(f,flat(BEFORE,RED),1890,10)==0&&f.base.cue==7,"unchanged recovery");
        check(stream(f,new Scan(3),2400,12)==0&&f.heldCue<0&&f.verifying,"long cover");
        check(stream(f,flat(BEFORE,RED),3000,10)==0&&f.base.cue<0,"blind reissue");
        check(stream(f,flat(BEFORE,0),3500,10)==0&&f.base.cue>=0,"could not retry");
        f.reset();
        check(!f.verifying&&f.heldCue<0&&f.heldGrip<0,"reset");
        f=initial();
        check(!f.frame(flat(AFTER,RED),null,-1,1500)&&f.heldCue<0&&f.verifying,"rotated grid");
        f=initial();
        check(!f.frame(flat(BEFORE,ORANGE),null,-1,1500)&&f.heldCue<0,"regrip");
        f=initial();
        Scan rolled=flat(BEFORE,RED);rolled.roll=.52f;
        check(!f.frame(rolled,null,-1,1500)&&f.heldCue<0,"roll");
        for(int n=2;n<=3;n++){
            byte[] start=n==2?Puzzle.mixed(2,new java.util.Random(70)):BEFORE;
            f=new Follow(new Sight(n,start,MOVE));
            int face=0;
            while(face<24&&f.base.cue<0){
                stream(f,flat(start,face),1000+500*face,10);face++;
            }
            int arrow=f.base.cue;
            check(arrow>=0&&!f.frame(new Scan(n),null,-1,1000+500*face)&&
                f.heldCue==arrow&&f.base.cue<0,"short cover order "+n);
        }
    }
    private static void endgame(){
        check(colors(BEFORE,RED).equals("ORRORROOR")&&colors(AFTER,RED).equals("ROORRORRO")&&
              colors(AFTER,BLUE).equals("BGGGBBGBB")&&colors(BEFORE,ORANGE).equals("RROROOROO")&&
              colors(BEFORE,GREEN).equals("BBGGGBBBG"),"recorded grid fixture");
        Follow f=initial();
        check(f.base.tracker.candidates(view(AFTER,BLUE))==((1<<4)|(1<<13)),"R2/L2 ambiguity");
        long now=1500;
        for(int g:new int[]{RED,BLUE,ORANGE,GREEN,RED}){
            Scan v=flat(AFTER,g);
            for(int k=0;k<15;k++,now+=50){
                check(!f.frame(v,null,-1,now),"unproven advance");
                check(f.base.cue<0&&f.heldCue<0&&f.verifying,"repeat turn on regrip "+g);
            }
            check(f.base.goal==0||f.base.goal==3,"need a white or yellow witness");
        }
        check(stream(f,flat(AFTER,0),now,20)==1,"missed or double-counted turn");
        check(Arrays.equals(f.base.tracker.state,BEFORE),"corrupt original");
        f=initial();
        check(stream(f,flat(AFTER,RED),1500,10)==0,"blind count");
        check(stream(f,Tilt61Check.pair(AFTER,RED,0,40),2000,15)==1,"two-face proof");
    }
    public static void main(String[] args){
        hand();endgame();
        System.out.println("PASS 450ms display-only hold, 2x2 and 3x3, release, roll, retry, "+
            "red R2 endgame regrips, white single-face and red/blue pair proofs");
    }
}
