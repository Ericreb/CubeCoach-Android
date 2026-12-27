package dev.cubecoach.vision;

import java.util.Random;
import static dev.cubecoach.vision.SightCheck.*;

/** Replay detector measurements through the real timing gates. All trials
 * keep the same grip and use moves verifiable from this one face. */
public final class OcclusionGuidanceCheck {
    private static final int GRIP=8;
    private static final byte[] START=Puzzle.mixed(3,new Random(221));
    private static final int[] LABEL={1,3,5,2,4,6};
    private enum Gap { CLEAR, COVERED, LONG_COVER, DROPPED, PARTIAL, MISREAD }

    private static Scan sample(byte[] face,boolean weak){
        Scan s=new Scan(3);
        s.w=240;s.h=320;
        if(face==null)return s;
        int[] a=s.measurements;
        for(int i=0;i<9;i++)if(face[i]>=0){
            a[i]=LABEL[face[i]];a[18+i]=0x223344;a[27]++;
        }
        a[28]=a[29]=weak?3:6;
        a[30]=50;a[31]=90;a[32]=140;a[34]=weak?62:100;
        return s;
    }

    private static boolean replay(int move,boolean turned,boolean weak,int fps,Gap gap){
        String tag=Puzzle.code(move)+" turned="+turned+" weak="+weak+" fps="+fps+" "+gap;
        Sight step=new Sight(3,START,move);
        check(step.score[GRIP/4]>=140,"fixture needs another face "+tag);
        Follow follow=new Follow(step);
        Guidance ui=new Guidance();
        Scan scan=new Scan(3);scan.follow=true;
        Scan before=sample(view(START,GRIP),false),blank=sample(null,false);
        byte[] visible=view(START,GRIP);
        // Cover the changing row or column, retaining the center.
        for(int i=0;i<3;i++)visible[move==1?i:2+3*i]=-1;
        Scan partial=sample(visible,weak);
        byte[] end=view(turned?moved(START,move):START,GRIP);
        Scan recovered=sample(end,weak);
        // The lower left corner never changes in these trials. Simulate
        // a green sticker temporarily classified as yellow.
        check(end[6]==2,"green fixture "+tag);
        end[6]=3;
        Scan error=sample(end,weak);
        int duration=gap==Gap.CLEAR?0:gap==Gap.LONG_COVER||gap==Gap.DROPPED?3600:1500;
        int cue=-1,expected=Grip.local(GRIP,move);
        boolean spurious=false;
        for(int i=-fps;;i++){
            long t=Math.round(i*1000.0/fps);
            if(t>=duration+1300)break;
            if(i==0)check(cue==expected&&ui.offered,"no initial cue "+tag);
            Scan input;
            if(t<0)input=before;
            else if(t>=duration)input=recovered;
            // Lose the feed mid-occlusion after the retained arrow expired.
            else if(gap==Gap.DROPPED&&t>=700)continue;
            else if(gap==Gap.PARTIAL)input=t<1100?partial:error;
            else if(gap==Gap.MISREAD)input=error;
            else input=blank;
            long now=2000+t;
            scan.push(null,240,320,.5f,.5f,.68f,now,input);
            if(ui.frame(follow,scan,null,-1,now)){
                check(turned&&t>=duration,"unverified acceptance "+tag+" t="+t);
                return spurious;
            }
            boolean held=follow.heldCue>=0&&follow.heldCue<15;
            cue=ui.present(follow,scan,step.cue,step.pose,false,held,now);
            check(cue<0||cue==expected,"wrong layer "+tag+" t="+t);
            // Test every display update, including the first frames after
            // reacquisition. A later correct cue cannot erase a bad prompt.
            if(ui.phase==Guidance.SWITCH||ui.center>=0)spurious=true;
        }
        check(!turned&&cue==expected,"did not recover "+tag);
        return spurious;
    }

    public static void main(String[] args){
        int total=0,failures=0;
        for(Gap gap:Gap.values()){
            int errors=0;
            for(int move:new int[]{3,4,1}) // R, R2, U2
                for(boolean turned:new boolean[]{false,true})
                    for(boolean weak:new boolean[]{false,true})
                        for(int fps:new int[]{8,15,30,60}){
                            total++;
                            if(replay(move,turned,weak,fps,gap))errors++;
                        }
            if(errors>0)System.err.println(gap+" unexpected regrips: "+errors);
            failures+=errors;
        }
        check(failures==0,failures+"/"+total+" trials requested an unnecessary regrip");
        System.out.println("PASS "+total+" same-grip turn/hold trials, 8-60 fps, no spurious regrips");
    }
}
