package dev.cubecoach.vision;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Reorients the photographs of fixed faces. Never changes a sticker's
 * color or moves one to another face. Both result lists contain distinct
 * six-face color states, not tuples of turns on symmetric photographs. */
final class FaceAlignment {
    final List<byte[]> legal = new ArrayList<>();
    final List<byte[]> twisted = new ArrayList<>();

    private FaceAlignment() {}

    static FaceAlignment find(int n, byte[] state) {
        FaceAlignment result = new FaceAlignment();
        if ((n != 2 && n != 3) || state == null || state.length != 6*n*n) return result;
        // Missing samples, wrong counts and misplaced centers survive every rotation.
        int error = Puzzle.check(n,state);
        if (error >= 1 && error <= 3) return result;
        Search job = new Search(n,state,result);
        job.visit(0,0);
        result.legal.sort((l,r) -> cost(n,state,l)-cost(n,state,r));
        result.twisted.sort((l,r) -> cost(n,state,l)-cost(n,state,r));
        return result;
    }

    /** Clockwise quarter turns of one photograph. 0 for identical grids,
     * 1 for symmetric grids where either 1 or 3 would work, -1 if impossible. */
    static int turns(int n, byte[] src, byte[] dst, int face) {
        int area = n*n, off = area*face;
        if ((n!=2 && n!=3) || face<0 || face>=6 || src==null || dst==null ||
            src.length!=6*area || dst.length!=6*area) return -1;
        outer: for (int t=0;t<4;t++) {
            for (int i=0;i<area;i++) {
                int at=i;
                for (int j=0;j<t;j++) at=cw(n,at);
                if (src[off+i]!=dst[off+at]) continue outer;
            }
            return t;
        }
        return -1;
    }

    private static int cw(int n,int i) { return i%n*n + (n-1-i/n); }

    // Prioritize fewer changed grids, then prefer quarter turns to half turns.
    // A lower cost is a display preference, not a proof that a state is unique.
    private static int cost(int n,byte[] src,byte[] dst) {
        int score=0;
        for (int f=0;f<6;f++) {
            int t=turns(n,src,dst,f);
            if (t!=0) score+=13+Math.min(t,4-t);
        }
        return score;
    }

    // Each non-reflected ordering of a corner's three colors maps to one bit.
    // Reflections, opposite colors and repeats all map to zero.
    private static final int[] CORNER_BITS = new int[216];
    static {
        for (int i=0;i<8;i++) {
            int[] faces = CornerMath.FACES[i];
            for (int k=0;k<3;k++)
                CORNER_BITS[36*faces[k]+6*faces[(k+1)%3]+faces[(k+2)%3]]=1<<i;
        }
    }

    private static final class Search {
        final int n,area;
        final FaceAlignment results;
        final int[][] cells;
        final byte[] work;
        final byte[][][] variants = new byte[6][4][];
        final int[] count = new int[6];
        // Once the highest numbered face of a corner is placed, all three
        // samples are known and that branch can be pruned immediately.
        final int[] checkAt = new int[8];

        Search(int order,byte[] src,FaceAlignment out) {
            n=order;area=n*n;results=out;work=new byte[6*area];
            cells=new CornerMath(n,src).cells;
            for (int c=0;c<8;c++) for (int p:cells[c])
                checkAt[c]=Math.max(checkAt[c],p/area);
            for (int f=0;f<6;f++) {
                byte[][] grid=variants[f];
                grid[0]=Arrays.copyOfRange(src,f*area,(f+1)*area);
                count[f]=1;
                for (int k=1;k<4;k++) {
                    byte[] next=new byte[area];
                    for (int i=0;i<area;i++) next[cw(n,i)]=grid[k-1][i];
                    if (Arrays.equals(next,grid[0])) break;
                    grid[count[f]++]=next;
                }
            }
        }

        void visit(int face,int used) {
            if (face==6) {
                int code=Puzzle.check(n,work);
                if (code==0) results.legal.add(work.clone());
                // A twist error can mask a flipped or swapped edge. Require
                // a full validation after an independent fix at every corner.
                if (code==5 && new CornerMath(n,work).options.size()==8)
                    results.twisted.add(work.clone());
                return;
            }
            next: for (int k=0;k<count[face];k++) {
                System.arraycopy(variants[face][k],0,work,face*area,area);
                int seen=used;
                for (int c=0;c<8;c++) if (checkAt[c]==face) {
                    int[] p=cells[c];
                    int bit=CORNER_BITS[36*work[p[0]]+6*work[p[1]]+work[p[2]]];
                    if (bit==0 || (bit&seen)!=0) continue next;
                    seen|=bit;
                }
                visit(face+1,seen);
            }
        }
    }
}
