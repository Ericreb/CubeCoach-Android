package dev.cubecoach.vision;

import java.util.Arrays;
import static dev.cubecoach.vision.SightCheck.*;
import static dev.cubecoach.vision.Front90Check.*;

/** Known camera geometry + independent center labels. Exercise the actual
 * VisibleGrid reader, edge samples, temporal verification, and grip logic
 * without requiring a native square detector or Android device. */
public final class Arc13Check {
    static final int WHOLE=1, HIDDEN_CENTER=2, GAP=3, ONE_EDGE=4, CONFLICT=5,
        REVERSE=7, TWO_HIDDEN=8, CLEAN=9, PARTIAL=10, RETURN=11;
    private static void cover(int[] p,int k){
        int x=70+50*(k%3),y=110+50*(k/3);
        for(int j=y-19;j<y+19;j++)Arrays.fill(p,240*j+x-19,240*j+x+19,0xffd69570);
    }
    private static int changes(int g,byte[] start,byte[] end,int skip){
        int result=0;
        for(int k=0;k<9;k++)if(k!=skip&&start[Witness.index(g,k)]!=end[Witness.index(g,k)])result++;
        return result;
    }
    static int trial(int g,int sign,boolean half,int mode,int dt){
        int face=g/4,body=90*(g&3),move=3*face+(half?1:sign>0?0:2);
        Sight b=new Sight(3,START,move);
        b.tracker.armed=true;b.phase=Sight.GUIDE;b.cue=Grip.local(g,move);
        FrontTurn arc=new FrontTurn();
        PartialGuide visible=new PartialGuide();
        int[] ink=new int[8];
        for(int k=0;k<8;k++)ink[k]=color(face,(k&2)==0?-1:1,(k&4)==0?-1:1,(k&1)==0);
        Scan s=Guidance10Check.flat(START,g);
        s.x=45;s.y=85;s.side=150;s.evidence=93;
        int goal=half?180:90;
        int steps=goal/6;
        int pause=half?10:0;
        long now=1200;
        for(int frame=0;frame<=steps+pause+550/dt+2;frame++){
            int part=frame-(frame<=15?0:Math.min(frame-15,pause));
            int angle=6*Math.min(steps,part)*(mode==REVERSE?-sign:sign);
            if(mode==RETURN&&part>=steps)angle=sign*Math.max(0,goal-6*(part-steps));
            boolean end=part>=steps;
            if(frame==steps+pause&&mode==GAP)now+=490;
            now+=dt;
            int[] p=render(face,body,angle,mode==WHOLE?0:mode==ONE_EDGE?1:15,ink);
            int q=Math.round(angle/90f);
            s.roll=(float)Math.toRadians(angle-q*90);
            byte[] labels=view(START,face*4+((g+q)&3));
            System.arraycopy(labels,0,s.cells,0,9);
            if(end&&mode!=CLEAN&&mode!=RETURN){
                cover(p,0);s.cells[0]=4;
                if(mode==TWO_HIDDEN){cover(p,8);s.cells[8]=4;}
                if(mode==HIDDEN_CENTER){cover(p,4);s.cells[4]=4;}
                if(mode==CONFLICT)s.cells[3]=(byte)((labels[3]+1)%6);
            }
            visible.update(b,s,p,now);
            int hit=arc.update(b,s,p,visible,b.cue,g,-1,now);
            if(hit>=0){
                check(end&&hit==g&&Math.abs(angle)==goal,"premature or incorrect grip");
                return (frame-steps-pause)*dt;
            }
        }
        return -1;
    }
    public static void main(String[] args){
        int clean=0,checked=0,negatives=0,two=0,maxDelay=0;
        boolean baseline=args.length>0&&args[0].equals("--baseline-012");
        for(int g=0;g<24;g++)for(int sign:new int[]{1,-1})for(boolean half:new boolean[]{false,true}){
            int m=3*(g/4)+(half?1:sign>0?0:2);
            byte[] end=moved(START,m);
            int dt=g%2==0?17:33;
            int observed=trial(g,sign,half,CLEAN,dt);
            check(observed>=0,"clean "+g+"/"+m);clean++;
            for(int mode:new int[]{WHOLE,HIDDEN_CENTER,GAP,ONE_EDGE,CONFLICT,RETURN,REVERSE}){
                if(mode==REVERSE&&half)continue;
                check(trial(g,sign,half,mode,dt)<0,"false count "+mode+" "+g+"/"+m);negatives++;
            }
            boolean valid=changes(g,START,end,-1)>=4&&changes(g,START,end,0)>=3;
            int held=trial(g,sign,half,PARTIAL,dt);
            check((held>=0)==(valid&&!baseline),"corner "+g+"/"+m+" expected "+valid+" got "+held);
            if(held>=0){checked++;maxDelay=Math.max(held,maxDelay);}
            int twoHeld=trial(g,sign,half,TWO_HIDDEN,dt);
            check((twoHeld>=0)==(valid&&!baseline),"two corners "+g+"/"+m);
            if(twoHeld>=0)two++;
        }
        System.out.println("PASS clean="+clean+" one hidden="+checked+" two hidden="+two+
                " negative controls="+negatives+" max partial delay in synthetic ms="+maxDelay);
    }
}
