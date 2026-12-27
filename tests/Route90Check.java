package dev.cubecoach.vision;

import java.util.Arrays;
import java.util.Random;

/**
 * Exact-state planning audit. Counts describe the selected routes and the
 * planner's predicted forced regrips, not measured camera confirmations.
 * Pass 120 to repeat the larger comparison against 0.8.0 (3a8a511).
 */
public final class Route90Check {
    private static void check(boolean ok,String why){
        if(!ok)throw new AssertionError(why);
    }
    private static void replay(byte[] input,int[] route){
        byte[] cube=input.clone();
        for(int m:route){
            check(m>=0&&m<18,"invalid move");
            Puzzle.turn(3,cube,m);
        }
        check(Puzzle.complete(3,cube),"route does not solve cube");
    }
    public static void main(String[] args){
        int count=args.length==0?4:Integer.parseInt(args[0]);
        int turns=0,back=0,half=0,pivots=0,tilts=0,reused=0;
        Random rng=new Random(90);
        int[][] bank=new int[24][];
        for(int trial=0;trial<count;trial++){
            byte[] cube=Puzzle.mixed(3,rng),original=cube.clone();
            int[] main=Puzzle.solve(3,cube);
            int[] best=Grip.compare(3,cube,main,bank);
            for(int i=0;i<bank.length;i++)if(bank[i]!=null){
                int[] plan=bank[i];
                replay(cube,plan);
                if(i<6)check(plan[0]/3==i,"wrong manual face");
                else{
                    check(plan[0]==i-6,"wrong opening");
                    check(bank[plan[0]/3].length<=plan.length,"lost manual winner");
                }
            }
            int[][] plans=Comfort.starts(cube,best,bank);
            for(int f=0;f<6;f++){
                int[] path=plans[f];
                replay(cube,path);
                check(path.length>=best.length&&path.length<=best.length+2,"move budget");
                if(path!=bank[path[0]/3])reused++;
                Comfort.Plan p=new Comfort.Plan(cube,path,0);
                check(p.effort(f)<Integer.MAX_VALUE,"invalid plan");
                if(p.pivots[f]==0){
                    int b=0,h=0;
                    for(int m:path)if(Grip.local(4*f,m)/3==5){
                        b++;
                        if(m%3==1)h++;
                    }
                    check(p.rear[f]==b&&p.rearHalf[f]==h,"rear accounting");
                }
                turns+=path.length;back+=p.rear[f];half+=p.rearHalf[f];
                pivots+=p.pivots[f];tilts+=p.tilts[f];
            }
            check(Arrays.equals(original,cube),"input mutated");
        }
        if(count>=4)check(reused>0,"no runner-up ever selected");
        // Same seed, six grips per cube. The baseline used only the
        // shortest winner per face and the old dynamic-programming costs.
        if(count==120){
            check(back<1669&&half<625,"rear exposure regression");
            check(pivots<=65&&tilts<=4383,"view changes increased");
            check(turns<=14984+6*count,"mean increased by over one turn");
        }
        System.out.println("PASS "+(6*count)+" solved routes, "+reused+" runners-up, "+
            turns+" moves, estimated rear "+back+" including "+half+" half turns, "+
            pivots+" pivots and "+tilts+" tilts");
    }
}
