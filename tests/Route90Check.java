package dev.cubecoach.vision;

import java.util.Arrays;
import java.util.Random;

/**
 * Exact-state planning audit. Counts describe the selected routes and the
 * planner's predicted forced regrips, not measured camera confirmations.
 * Pass 120 to repeat the larger comparison with tests/routes-ab.sh.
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
                check(p.rearHalf[f]<=p.rear[f]&&p.rear[f]<=p.pivots[f],"hidden layer without regrip");
                if(Grip.local(4*f,path[0])>=15)check(p.rear[f]>0,"ignored first rear move");
                if(p.pivots[f]==0)for(int m:path)
                    check(Grip.local(4*f,m)<15,"hidden layer on a fixed grip");
                turns+=path.length;back+=p.rear[f];half+=p.rearHalf[f];
                pivots+=p.pivots[f];tilts+=p.tilts[f];
            }
            check(Arrays.equals(original,cube),"input mutated");
        }
        if(count>=4)check(reused>0,"no runner-up ever selected");
        System.out.println("PASS "+(6*count)+" solved routes, "+reused+" runners-up, "+
            turns+" moves, estimated regrips before hidden layers "+back+" including "+half+" half turns, "+
            pivots+" total pivots and "+tilts+" extra views");
    }
}
