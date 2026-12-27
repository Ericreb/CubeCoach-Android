package dev.cubecoach.vision;
import static dev.cubecoach.vision.Grip.Tracker.*;
import java.util.*;

/** Replay physical grip changes, pauses, occlusions and full routes from
 * rendered pixels, not the move history or annotated training photos. */
public final class GuideFlowCheck {
    static void check(boolean pass,String msg){if(!pass)throw new AssertionError(msg);}
    static int packets=0,turns=0,extras=0;
    final Scan scan=new Scan(3);
    long t=2000;
    GuideFlowCheck(){scan.follow=true;}
    int feed(Grip.Tracker tracker,byte[] source,int face,int roll){
        int[] pixels=face<0?new int[240*320]:FlowCheck.frame(source,face,roll,120,160,150);
        int value=LOST;
        for(int i=0;i<10;i++){
            t+=104;
            scan.push(pixels,240,320,.5f,.5f,.68f,t);
            if(!scan.stable||!scan.located||!scan.aligned||scan.quality!=9||
                scan.solid&&!scan.solidGrid)continue;
            boolean settled=scan.streak>=6&&scan.elapsed>=(scan.solid?620:330)
                &&(scan.solid||!scan.weakGrid||scan.evidence>=75);
            value=tracker.observe(scan.cells,-1,settled);
            if(value==EXPECTED||value==OTHER)break;
        }
        packets++;
        return value;
    }
    void run(byte[] input,int[] solution){
        byte[] state=input.clone();
        for(int m:solution){
            scan.reset();
            Grip.Tracker g=new Grip.Tracker(3,state,m);
            check(feed(g,state,-1,0)==LOST,"turned while hidden");
            int start=(m/3+1)%6;
            for(int j=0;j<6&&!g.armed;j++){
                int f=(start+j)%6;
                for(int r=0;r<=90;r+=90){
                    int status=feed(g,state,f,r+6);
                    check(status==HOLD||status==AMBIGUOUS,"changed on a regrip "+status);
                    if(status==HOLD)check(g.grip==f*4+r/90,"wrong orientation");
                }
            }
            check(g.armed,"no visible grip");
            check(feed(g,state,-1,0)==LOST,"changed on a covered lens");
            Puzzle.turn(3,state,m);
            boolean accepted=false;
            for(int j=0;j<6&&!accepted;j++){
                int result=feed(g,state,(start+j)%6,90);
                check(result!=OTHER,"false off-plan warning");
                if(result==EXPECTED){accepted=true;if(j>0)extras++;}
            }
            check(accepted,"could not confirm "+Puzzle.code(m));turns++;
        }
        check(Puzzle.complete(3,state),"invalid route");
    }
    public static void main(String[] args){
        GuideFlowCheck test=new GuideFlowCheck();
        // This projection has single-pixel joints. Resampling to the detector's
        // 96 px tile loses some same-color seams; source grid support is full.
        byte[] example=Puzzle.clean(3);
        for(int m:new int[]{3,0,6,14,2,5})Puzzle.turn(3,example,m);
        int[] preview=FlowCheck.frame(example,2,0,120,160,150);
        Scan input=new Scan(3);input.follow=true;
        for(int j=0;j<10;j++)input.push(preview,240,320,.5f,.5f,.68f,1400+j*108);
        check(input.ready&&input.located&&!input.solid&&Arrays.equals(
                input.cells,Arrays.copyOfRange(example,18,27)),"lost narrow joints");
        Random random=new Random(500);
        List<Long> times=new ArrayList<>();
        int improved=0,base=0,chosen=0;
        for(int m=0;m<18;m++){
            byte[] s=Puzzle.clean(3);
            Puzzle.turn(3,s,m);
            test.run(s,Puzzle.solve(3,s));
        }
        for(int j=0;j<12;j++){
            byte[] s=Puzzle.mixed(3,random);
            int[][] starts=new int[6][];
            long begin=System.nanoTime();
            int[] primary=Puzzle.solve(3,s),route=Grip.compare(3,s,primary,starts);
            times.add((System.nanoTime()-begin)/1000000);
            base+=primary.length;chosen+=route.length;
            if(route.length<primary.length)improved++;
            for(int f=0;f<6;f++)if(starts[f]!=null){
                check(starts[f][0]/3==f&&starts[f].length>=route.length,"wrong comparison");
                byte[] verify=s.clone();for(int m:starts[f])Puzzle.turn(3,verify,m);
                check(Puzzle.complete(3,verify),"unverified start");
            }
            test.run(s,route);
        }
        Collections.sort(times);
        System.out.println("PASS 18 one-turn and 12 multi-turn 3x3 routes, "+turns+" turns, "+
            packets+" frame groups, "+extras+" extra views; comparison improved "+improved+
            "/12 ("+base+" -> "+chosen+" turns total); host warm search including comparisons ms "+times);
    }
}
