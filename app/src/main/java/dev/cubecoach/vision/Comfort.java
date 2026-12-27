package dev.cubecoach.vision;

import java.util.Arrays;

/**
 * Pick among already solved 3x3 routes. A grip here is just the center facing
 * the camera: rolling the phone or cube rotates both grids equally. This is
 * a cost estimate for presenting instructions, never evidence of a real turn.
 */
final class Comfort {
    private Comfort(){}
    private static final int STRONG=140, SHORT=8;
    // Relative effort, not milliseconds or solver move counts. A visible
    // strip is cheapest. A moving front quarter turn may be provable from
    // the exposed corners. Other ambiguous turns need a second view.
    private static final int TURN=10, FRONT=24, CHECK=42, PIVOT=74, OPEN=30;

    /** Called by the solution worker, never by a camera callback. Score
     * each candidate once for all six starts and keep the original on ties. */
    static int[][] starts(byte[] state,int[] best,int[][] bank){
        return Arrays.copyOf(rank(state,best,bank),6);
    }

    static int[] choose(byte[] state,int[] best,int[][] bank,int face){
        return rank(state,best,bank)[face>=0&&face<6?face:6];
    }

    private static int[][] rank(byte[] state,int[] best,int[][] bank){
        int[][] chosen=new int[7][]; // final slot averages over unknown grips
        Arrays.fill(chosen,best);
        if(state==null||state.length!=54||best==null||best.length<=SHORT||bank==null)return chosen;
        int[] lowest=null;
        for(int j=0;j<bank.length;j++){
            int[] candidate=bank[j];
            if(Thread.currentThread().isInterrupted()){
                Arrays.fill(chosen,best);
                break;
            }
            if(candidate==null||candidate.length<best.length||candidate.length>best.length+2||
                    Arrays.equals(candidate,best))continue;
            // Extended candidate pools share the six manual winners.
            if(j>=6&&j<24&&bank[(j-6)/3]==candidate)continue;
            if(lowest==null){
                lowest=new int[7];
                Plan original=new Plan(state,best,0);
                for(int f=0;f<7;f++)lowest[f]=original.effort(f);
            }
            Plan plan=new Plan(state,candidate,0);
            for(int f=0;f<7;f++){
                int effort=plan.effort(f);
                if(effort<lowest[f]||effort==lowest[f]&&candidate.length<chosen[f].length){
                    chosen[f]=candidate;lowest[f]=effort;
                }
            }
        }
        return chosen;
    }

    /** Only used when the current grip cannot be kept. cube already includes
     * the prefix path[0..index). Never weaken Sight's single-view fallback. */
    static int prefer(byte[] cube,int[] path,int index,int fallback){
        if(index+1>=path.length)return fallback;
        int f=new Plan(cube,path,index).preferred;
        return f>=0?f:fallback;
    }

    // Negative = regrip needed, zero = independent front grid, positive =
    // cost of an extra view. A symmetric starting face has no reliable
    // roll on its own. The live tracker can sometimes do better with a hint.
    private static int view(Sight step,int f,boolean pair){
        // The live guide always changes the grip before a rear move, even
        // when the camera could see a sliver of the adjacent stickers.
        if(step.move/3==(f+3)%6||step.sameStrip(f))return -1;
        if(step.score[f]>=STRONG||pair&&f%3!=step.move/3%3)return 0;
        if(step.score[f]<100){
            byte[] grid=Arrays.copyOfRange(step.tracker.state,9*f,9*f+9);
            if(Grip.single(Grip.matches(3,step.tracker.state,grid))<0)return -1;
        }
        // Use the same test as live guidance: some adjacent grid must
        // separate this action from no turn and the other 17 possibilities.
        // A partial or blurred live measurement may still be inconclusive.
        if(Witness.edge(step,4*f)<0)return -1;
        if(step.move/3==f&&step.move%3!=1){
            int changed=0;
            for(int i=f*9;i<f*9+9;i++)
                if(step.tracker.state[i]!=step.tracker.after[step.move][i])changed++;
            if(changed>=4)return FRONT;
        }
        return CHECK;
    }

    /** Backwards dynamic program. Stay whenever possible. When forced to
     * move, minimize remaining effort among independently verifiable views.
     * Per-face counts let host tests audit the estimate separately from HTM. */
    static final class Plan {
        final int[] pivots=new int[6],tilts=new int[6];
        // Subset of pivots prompted by a hidden layer, never a rear arrow.
        final int[] rear=new int[6],rearHalf=new int[6];
        private final int[] cost=new int[6];
        private int preferred=-1;
        private boolean valid;

        Plan(byte[] cube,int[] path,int index){
            int length=path.length-index;
            int[][] views=new int[length][6],scores=new int[length][];
            byte[] s=cube;
            for(int i=0;i<length;i++){
                int move=path[index+i],last=i+2==length?path[index+i+1]:-1;
                if(move<0||move>=18||last>=18)return;
                Sight step=new Sight(3,s,move,last);
                scores[i]=step.score;
                // Same final pair as Sight: either opposite half turn can go first.
                boolean pair=move%3==1&&last==(move+9)%18;
                for(int f=0;f<6;f++)views[i][f]=view(step,f,pair);
                s=step.tracker.after[move];
            }
            if(!Puzzle.complete(3,s))return;
            valid=true;
            for(int i=length-1;i>=0;i--){
                int best=-1,backup=-1;
                for(int f=0;f<6;f++){
                    int price=views[i][f];
                    if(price<0)continue;
                    cost[f]+=TURN+price+(i==0&&price>0?OPEN:0);
                    if(price>0)tilts[f]++;
                    // A regrip for a hidden layer must end on a side face.
                    if(path[index+i]/3%3!=f%3&&(backup<0||cost[f]<cost[backup]))backup=f;
                    if(scores[i][f]>=STRONG&&(best<0||cost[f]<cost[best]||
                            cost[f]==cost[best]&&scores[i][f]>scores[i][best]))best=f;
                }
                preferred=best;
                int pick=best>=0?best:backup;
                for(int f=0;f<6;f++)if(views[i][f]<0){
                    // No strong view can occur e.g. in a symmetric endgame.
                    // Charge for a regrip even if further checks may be needed.
                    int q=pick>=0?pick:f;
                    cost[f]=cost[q]+PIVOT+(pick<0?TURN+CHECK:0)+(i==0?OPEN:0);
                    pivots[f]=pivots[q]+1;
                    tilts[f]=tilts[q]+(pick<0?1:0);
                    boolean hidden=path[index+i]/3==(f+3)%6;
                    rear[f]=rear[q]+(hidden?1:0);
                    rearHalf[f]=rearHalf[q]+(hidden&&path[index+i]%3==1?1:0);
                }
            }
        }

        int effort(int face){
            if(!valid)return Integer.MAX_VALUE;
            if(face>=0&&face<6)return cost[face];
            int total=0;
            for(int c:cost)total+=c;
            return total; // unknown initial center: equal weight to all six
        }
    }
}
