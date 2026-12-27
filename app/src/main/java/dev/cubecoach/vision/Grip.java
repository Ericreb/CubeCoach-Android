package dev.cubecoach.vision;

import java.util.Arrays;

/** A grip is a visible face and the clockwise roll of its saved grid on screen.
 * Keep plans in cube coordinates. Only the displayed move changes on a regrip. */
final class Grip {
    private Grip(){}
    static int world(int grip,int local){
        int f=grip/4,t=grip&3;
        int a=local%3==2?f:ScanPose.above(f,(t+(local%3==1?3:0))&3);
        return local<3?a:(a+3)%6;
    }
    static int local(int grip,int move){
        if(grip<0||move<0)return -1;
        for(int i=0;i<6;i++)if(world(grip,i)==move/3)return i*3+move%3;
        throw new IllegalArgumentException();
    }
    static int matches(int n,byte[] state,byte[] seen){
        int bits=0,area=n*n;
        if(seen==null||seen.length!=area)return 0;
        for(int g=0;g<24;g++){
            int off=g/4*area;
            if(n==3&&seen[4]!=state[off+4])continue;
            int i=0;
            for(;i<area;i++)if(state[off+i]!=seen[LiveGeometry.screenIndex(n,i,g)])break;
            if(i==area)bits|=1<<g;
        }
        return bits;
    }
    static int withTop(int bits,int top){
        if(top<0)return bits;
        int match=0;
        for(int g=0;g<24;g++)if((bits&(1<<g))!=0&&world(g,0)==top)match|=1<<g;
        return match;
    }
    static int single(int bits){
        return Integer.bitCount(bits)==1?Integer.numberOfTrailingZeros(bits):-1;
    }

    /** Explanatory alternatives are optional. Solve from the state AFTER the
     * required opening turn. Discard solutions that immediately undo that
     * requirement even if separated by commuting turns of the opposite face. */
    static int[] opening(int n,byte[] state,int f,int[] main){
        return opening(n,state,f,main,null);
    }
    private static int[] opening(int n,byte[] state,int f,int[] main,int[][] bank){
        int[] best=main.length>0&&main[0]/3==f?main:null;
        if(main.length<=1||best!=null)return best;
        for(int t=0;t<3;t++){
            if(Thread.currentThread().isInterrupted())break;
            byte[] s=state.clone();
            int move=3*f+t;
            Puzzle.turn(n,s,move);
            int[] tail=Puzzle.solve(n,s);
            if(tail==null||tail.length==0||tail[0]<0)continue;
            boolean waste=false;
            for(int m:tail){
                if(m/3%3!=f%3)break;
                if(n==2||m/3==f){waste=true;break;}
            }
            int slot=6+move;
            boolean keep=bank!=null&&slot<bank.length;
            if(waste||!keep&&best!=null&&best.length<=1+tail.length)continue;
            int[] plan=new int[1+tail.length];plan[0]=move;
            System.arraycopy(tail,0,plan,1,tail.length);
            for(int m:tail)Puzzle.turn(n,s,m);
            if(Puzzle.complete(n,s)){
                // The presenter can prefer a different turn of this same face.
                // Reuse the search above, including runners-up, at no solver cost.
                if(keep)bank[slot]=plan;
                if(best==null||plan.length<best.length)best=plan;
            }
        }
        return best;
    }

    /** Bounded comparisons run once, never from a camera callback. The
     * first winner survives ties, so neither grip nor frame rate affects it. */
    static int[] compare(int n,byte[] state,int[] route,int[][] choices){
        int[] best=route;
        // Entries 0..5 remain the shortest per face for manual selection.
        if(choices.length>6)java.util.Arrays.fill(choices,6,choices.length,null);
        for(int f=0;f<6;f++){
            if(Thread.currentThread().isInterrupted())return best;
            int[] plan=opening(n,state,f,route,choices);
            choices[f]=plan;
            if(plan!=null&&plan.length<best.length)best=plan;
        }
        return best;
    }

    /** A turn that looks like a regrip must never update the internal cube.
     * Equivalent opposite-layer turns of a 2x2 differ by a whole rotation. */
    static final class Tracker {
        final int n;
        final byte[][] after=new byte[18][];
        final byte[] state;
        int grip=-1,move=-1,alternate=-1,choices,poses;
        boolean armed,unchanged;
        private int lastGroup,lastFace=-1;
        Tracker(int order,byte[] s,int next){
            n=order;state=s.clone();move=next;
            for(int m=0;m<18;m++){
                after[m]=state.clone();Puzzle.turn(n,after[m],m);
            }
        }
        private int group(int m){return n==2?m%9:m;}
        int candidates(byte[] image){
            int mask=0;
            for(int m=0;m<18;m++)if(matches(n,after[m],image)!=0)mask|=1<<group(m);
            return mask;
        }
        void forget(){lastGroup=0;lastFace=-1;alternate=-1;}
        static final int LOST=0, HOLD=1, AMBIGUOUS=2, EXPECTED=3, OTHER=4, CHECK=5;
        int observe(byte[] image,int top,boolean settled){
            poses=matches(n,state,image);
            alternate=-1;choices=0;unchanged=poses!=0;
            if(unchanged){
                // An unchanged view is always safer than a move with the same projection.
                forget();
                int hints=withTop(poses,n==3?top:-1);
                if(single(hints)>=0)poses=hints;
                grip=single(poses);
                if(grip<0&&n==2&&move>=0){
                    // Some 2x2 patterns (notably one half turn from solved)
                    // cannot define an absolute top. All consistent grips must
                    // permit exactly the same action up to an opposite layer.
                    int common=-1;
                    for(int g=0;g<24;g++)if((poses&(1<<g))!=0){
                        int action=local(g,move);
                        if(common<0)common=action%9;
                        if(common!=action%9){grip=-1;return AMBIGUOUS;}
                        if(grip<0||local(grip,move)>=15)grip=g;
                    }
                }
                if(grip<0)return AMBIGUOUS;
                armed=true;return HOLD;
            }
            if(!armed)return LOST;
            choices=candidates(image);
            if(choices==0){forget();return LOST;}
            if(!settled)return CHECK;
            // Disambiguate identical changed strips using another center. Both
            // views must contradict every grip of the current state.
            if(n==3){
                if(lastGroup!=0&&lastFace!=image[4]&&(lastGroup&choices)!=0)choices&=lastGroup;
                lastGroup=choices;lastFace=image[4];
            }
            int best=single(choices);
            if(best<0)return CHECK;
            if(best==group(move))return EXPECTED;
            alternate=best;
            if(n==2&&move>=9&&group(move)/3==best/3)alternate+=9;
            return OTHER;
        }
    }

    // A scanned photo may be compatible with several legal reconstructions.
    // Compare only a face with a known up neighbor and only accept a unique match.
    static byte[] distinguish(FaceAlignment pending,byte[] seen,int top){
        if(pending==null||top<0||seen.length!=9)return null;
        byte[] found=null;
        for(java.util.List<byte[]> group:Arrays.asList(pending.legal,pending.twisted)){
            for(byte[] choice:group)if(withTop(matches(3,choice,seen),top)!=0){
                if(found!=null)return null;
                found=choice;
            }
        }
        return found;
    }
}
