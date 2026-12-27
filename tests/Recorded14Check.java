package dev.cubecoach.vision;

import static dev.cubecoach.vision.Guidance10Check.*;
import static dev.cubecoach.vision.SightCheck.*;

/** Transcribed labels and screen-relative instructions. The frames below
 * are synthetic, including timing; the test does not replay camera pixels. */
public final class Recorded14Check {
    private static final String COLORS="WRGYOB";
    private static final String[] SCANS={
        "YBRYWWOOW","WRGGROOBB","GRYOGGBGO","WWOOYGGRY","YRGBOYBBR","RYWWBWBYR"
    };
    // D2 F | D2 R U L | R' U' L' U2 | R D2 L' U2 D2 R U2 R2
    private static final int[] LOCAL={10,6,10,3,0,12,5,2,14,1,3,10,14,1,10,3,1,4};
    private static final int[] PLAN=new int[LOCAL.length];
    static {
        for(int i=0;i<PLAN.length;i++)
            PLAN[i]=3*Grip.world(grip(i),LOCAL[i]/3)+LOCAL[i]%3;
    }
    private static int grip(int i){
        // Green stays on top through all three leftward whole-cube turns.
        return Witness.pose(i<2?3:i<6?1:i<10?0:4,2,0);
    }
    private static byte[] before(int index){
        byte[] s=Puzzle.clean(3);
        for(int i=PLAN.length-1;i>=index;i--)Puzzle.turn(3,s,Puzzle.inverse(PLAN[i]));
        return s;
    }
    static int redGrip(){return grip(5);} // before the second regrip
    static Sight redStep(){return Sight.start(3,before(6),PLAN,6);}

    private static String labels(byte[] grid){
        StringBuilder out=new StringBuilder();
        for(byte b:grid)out.append(COLORS.charAt(b));
        return out.toString();
    }
    private static void checkScans(byte[] cube){
        check(Puzzle.check(3,cube)==0,"invalid starting cube");
        for(int f=0;f<6;f++){
            int matches=0;
            for(int roll=0;roll<4;roll++)
                if(SCANS[f].equals(labels(view(cube,4*f+roll))))matches++;
            check(matches==1,"scan mismatch at "+COLORS.charAt(f));
        }
    }
    public static void main(String[] args){
        byte[] cube=before(0);
        checkScans(cube);
        int g=grip(0),pivots=0,midpoints=0,confirmedGrip=-1;
        for(int i=0;i<PLAN.length;i++){
            Replay r=new Replay(Sight.start(3,cube,PLAN,i));
            r.ui.handoff(r.b,confirmedGrip);
            if(i==6)check(r.ui.phase==Guidance.SWITCH&&r.ui.edge==1&&r.ui.center==0&&
                !r.ui.offered&&!r.b.tracker.armed,"no immediate white prompt from the previous turn");
            r.show(flat(cube,g),22);
            if(g!=grip(i)){
                check((i==6||i==10)&&r.ui.phase==Guidance.SWITCH&&!r.ui.offered&&r.shown<0,
                    "missing switch at "+i);
                if(i==6){
                    check(g==redGrip()&&labels(view(cube,g)).equals("GYYRRORRB"),"red grip");
                    check(r.ui.edge==1&&r.ui.center==0,"turn left to show the white center");
                }
                g=Witness.neighbor(g,1);pivots++;
                r.show(flat(cube,g),22);
            }
            check(g==grip(i)&&r.accepted==0&&r.shown==LOCAL[i],"bad cue at "+i+" got "+r.shown);
            if(i==13||i==17){
                // U2 and the final R2 were each paused after one quarter.
                int quarter=3*Grip.world(g,r.shown/3);
                Puzzle.turn(3,cube,quarter);
                r.show(flat(cube,g),22);
                check(r.accepted==0&&r.b.other==quarter&&r.shown==LOCAL[i]-1,
                    "missing second quarter at "+i);
                r.show(new Scan(3),5);
                check(r.shown<0&&r.accepted==0,"gap confirmed half turn");
                Puzzle.turn(3,cube,quarter);
                midpoints++;
            }else Puzzle.turn(3,cube,3*Grip.world(g,r.shown/3)+r.shown%3);
            r.show(flat(cube,g),22);
            if(i==1){
                check(r.accepted==0&&r.ui.phase==Guidance.SWITCH&&r.ui.checkingTurn(),
                    "front roll cannot prove a twist");
                g=Witness.neighbor(g,1);pivots++;
                r.show(flat(cube,g),22);
            }
            check(r.accepted==1,"expected exactly one count at "+i);
            confirmedGrip=r.b.pose;
        }
        check(Puzzle.complete(3,cube)&&pivots==3&&midpoints==2,"incomplete replay");
        System.out.println("PASS 54 transcribed stickers, 18 single counts, two split half turns and three regrips");
    }
}
