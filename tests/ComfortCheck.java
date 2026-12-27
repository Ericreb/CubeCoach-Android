package dev.cubecoach.vision;

import java.util.Arrays;
import java.util.Random;

/** Route estimates on exact facelets. These are not camera measurements. */
public final class ComfortCheck {
    private static void check(boolean ok,String what){
        if(!ok)throw new AssertionError(what);
    }
    private static boolean solves(byte[] cube,int[] path){
        byte[] s=cube.clone();
        for(int move:path)Puzzle.turn(3,s,move);
        return Puzzle.complete(3,s);
    }
    private static byte[] grid(byte[] cube,int grip){
        byte[] out=new byte[9];
        for(int i=0;i<9;i++)out[LiveGeometry.screenIndex(3,i,grip)]=cube[grip/4*9+i];
        return out;
    }

    // Independently check the edge recommended on each roll. The projected
    // pair must exclude no turn and all 17 other turns.
    private static boolean sideProof(Sight step,int grip){
        byte[] target=step.tracker.after[step.move],front=grid(target,grip);
        int edge=Witness.edge(step,grip);
        if(edge<0)return false;
        int face=Grip.world(grip,edge<2?edge:edge+1);
        int side=4*face+ScanPose.predict(grip/4,grip&3,face);
        byte[] neighbor=grid(target,side);
        if(Sight.joint(step.tracker.state,front,neighbor,edge)!=0)return false;
        int mask=0;
        for(int m=0;m<18;m++)
            if(Sight.joint(step.tracker.after[m],front,neighbor,edge)!=0)mask|=1<<m;
        return mask==1<<step.move;
    }
    private static void field(){
        byte[] cube=RedCaseCheck.initial();
        int[][] bank=new int[6][];
        int[] best=Grip.compare(3,cube,Puzzle.solve(3,cube),bank);
        int[] path=Comfort.choose(cube,best,bank,4); // orange
        Comfort.Plan plan=new Comfort.Plan(cube,path,0);
        check(solves(cube,path)&&path.length<=best.length+2,"field path");
        check(plan.pivots[4]==0,"a fixed orange start is possible");
        for(int grip=16;grip<20;grip++){
            int tilts=0;
            byte[] s=cube;
            for(int i=0;i<path.length;i++){
                Sight step=new Sight(3,s,path[i]);
                check(Grip.single(Grip.matches(3,s,grid(s,grip)))==grip,"starting roll");
                if(grip==16&&i+1<path.length){
                    int preferred=Comfort.prefer(s,path,i,-1);
                    check(preferred<0||step.score[preferred]>=140,"unsafe fallback");
                    Comfort.Plan suffix=new Comfort.Plan(s,path,i);
                    for(int f=0;f<6;f++)if(step.score[f]>=140)
                        check(preferred>=0&&suffix.effort(preferred)<=suffix.effort(f),"inferior fallback");
                }
                if(step.score[4]<140){
                    check(sideProof(step,grip),"missing side evidence #"+i);
                    tilts++;
                }
                s=step.tracker.after[path[i]];
            }
            check(tilts==plan.tilts[4],"tilt count");
        }
        int[] bad=path.clone();bad[0]=(bad[0]+1)%18;
        int[] longPath=Arrays.copyOf(best,best.length+3);
        check(Comfort.choose(cube,best,new int[][]{bad,longPath,null},4)==best,"invalid alternative");
        check(Comfort.choose(Puzzle.clean(2),best,bank,4)==best,"2x2");
        int[] shortPath={0,4,7,11,17,12,10,8};
        check(Comfort.choose(cube,shortPath,bank,4)==shortPath,"short solution");
        check(Comfort.prefer(cube,new int[]{0},0,3)==3,"single step");
        byte[] pair=Puzzle.clean(3);
        Puzzle.turn(3,pair,1);Puzzle.turn(3,pair,10);
        Comfort.Plan end=new Comfort.Plan(pair,new int[]{1,10},0);
        check(end.pivots[2]==0&&end.tilts[2]==0,"opposite half turns");
        System.out.println("PASS orange start, "+best.length+" -> "+path.length+
                " moves, each of four rolls gives "+plan.tilts[4]+" full adjacent-grid proofs and no forced pivot");
    }
    /** Exact sticker sequences skip camera fitting and motion. Drive the live
     * state machine with what a separate cube shows after following its cues.
     * This also covers opposite-half-turn endings where either order works. */
    private static final class Replay {
        long now=1000;
        int moves,tilts,pivots;
        int show(Follow f,byte[] physical,int grip,int edge){
            Scan sample=new Scan(3);
            sample.stable=sample.aligned=true;
            sample.located=edge<0;sample.oblique=edge>=0;sample.edge=edge;
            sample.seen=sample.quality=9;
            System.arraycopy(grid(physical,grip),0,sample.cells,0,9);
            sample.solid=sample.solidGrid=true;
            for(byte c:sample.cells)if(c!=grip/4)sample.solid=sample.solidGrid=false;
            if(edge>=0)System.arraycopy(grid(physical,Witness.neighbor(grip,edge)),0,sample.neighbor,0,9);
            int accepted=0;
            for(int j=0;j<9;j++){
                now+=101;
                if(f.frame(sample,null,-1,now))accepted++;
            }
            return accepted;
        }
        void solve(byte[] cube,int[] path,Comfort.Plan plan,int grip){
            int face=grip/4,initialP=pivots,initialT=tilts;
            byte[] physical=cube.clone();
            for(int i=0;i<path.length;i++){
                Sight step=Sight.start(3,cube,path,i);
                Follow f=new Follow(step);
                if(i>0)step.tracker.armed=true;
                check(show(f,physical,grip,-1)==0,"premature advance");
                if(step.cue<0&&step.goal>=0){
                    grip=step.goal*4+(grip&3);pivots++;
                    check(show(f,physical,grip,-1)==0,"counted a regrip");
                }
                check(step.cue>=0,"missing arrow #"+i);
                int edge=f.edge;
                Puzzle.turn(3,physical,Grip.world(grip,step.cue/3)*3+step.cue%3);
                moves++;
                int confirmed=show(f,physical,grip,-1);
                if(confirmed==0){
                    check(edge>=0,"missing edge #"+i);
                    confirmed=show(f,physical,grip,edge);tilts++;
                }
                check(confirmed==1,"confirmation #"+i);
                cube=step.tracker.after[step.move];
            }
            check(Puzzle.complete(3,physical),"arrows did not solve the independent cube");
            check(plan.pivots[face]==pivots-initialP&&plan.tilts[face]==tilts-initialT,"estimate mismatch");
        }
    }
    private static void trials(int count){
        Random rng=new Random(60);
        Replay replay=new Replay();
        int p=0,t=0,l=0,p2=0,t2=0,l2=0;
        for(int k=0;k<count;k++){
            byte[] cube=Puzzle.mixed(3,rng),snapshot=cube.clone();
            int[][] bank=new int[6][];
            int[] best=Grip.compare(3,cube,Puzzle.solve(3,cube),bank);
            int[][] starts=Comfort.starts(cube,best,bank);
            check(starts.length==6,"six initial grips");
            Comfort.Plan before=new Comfort.Plan(cube,best,0);
            for(int f=-1;f<6;f++){
                int[] route=f<0?Comfort.choose(cube,best,bank,f):starts[f];
                if(f>=0&&k==0)check(route==Comfort.choose(cube,best,bank,f),"batch planning");
                Comfort.Plan after=new Comfort.Plan(cube,route,0);
                check(solves(cube,route)&&route.length<=best.length+2,"replay");
                check(after.effort(f)<=before.effort(f),"increased cost");
                if(f<0)continue;
                for(int roll=0;roll<4;roll++)replay.solve(cube,route,after,4*f+roll);
                p+=before.pivots[f];t+=before.tilts[f];l+=best.length;
                p2+=after.pivots[f];t2+=after.tilts[f];l2+=route.length;
            }
            check(Arrays.equals(cube,snapshot),"mutated input");
        }
        System.out.println("PASS "+(24*count)+" exact-grid replays, "+replay.moves+" moves, "+
                replay.pivots+" pivots, "+replay.tilts+" tilts");
        System.out.println("PASS "+count+" fixed-seed cubes x six starts. Estimated sums on exact grids, pivots "+
                p+" -> "+p2+", tilts "+t+" -> "+t2+", moves "+l+" -> "+l2);
    }
    public static void main(String[] args){
        field();
        trials(args.length==0?4:Integer.parseInt(args[0]));
    }
}
