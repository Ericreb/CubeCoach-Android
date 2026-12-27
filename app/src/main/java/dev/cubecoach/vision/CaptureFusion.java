package dev.cubecoach.vision;

import java.util.Arrays;

/**
 * Short-lived evidence for ONE unrecorded 3x3 face, in screen order.
 * A missing sticker is never a vote. Never mutate Scan or the cube, so
 * direct capture and single-colour verification keep their own checks.
 */
final class CaptureFusion {
    private static final int GAP_MS=185, MAX_AGE_MS=850;
    private final byte[] visible=new byte[9],candidate=new byte[9];
    private final int[] votes=new int[9],counts=new int[6];
    private final long[] first=new long[9],last=new long[9];
    // preview is only valid when showing. A bit in remembered means a
    // previously verified sticker is currently hidden by a finger.
    final byte[] preview=new byte[9];
    int face=-1,verified,remembered;
    boolean showing,partial,rawSafe=true,overflow,verifiedGrid;
    int seenTurn=-1;
    private int frames,ax,ay,span;
    private float angle;
    private long start,latest;

    void reset(){
        clear();
        rawSafe=true;verifiedGrid=false;seenTurn=-1;
    }
    private void clear(){
        face=-1;frames=verified=remembered=0;
        partial=showing=overflow=false;
        Arrays.fill(votes,0);
        Arrays.fill(preview,(byte)-1);
    }
    boolean push(Scan s,int[] pixels,byte[] state,byte[] previous,long now,boolean collect){
        if(s.n!=3||!s.follow||s.oblique||s.solid){
            reset();return false;
        }
        verifiedGrid=false;seenTurn=-1;
        if(!s.located){
            // No reliable location. Keep votes briefly, never sample the
            // default guide or advance the fusion clock from this image.
            rawSafe=true;return gap(now);
        }
        int count=VisibleGrid.read(s,pixels,visible);
        int f=visible[4];
        verifiedGrid=count>=6&&f>=0&&f==s.cells[4];
        // A re-encountered face has more evidence than its center. A
        // displaced box or a square straddling two faces must also explain
        // the other visible stickers under one physical quarter-turn.
        if(verifiedGrid&&s.filled(state,f)){
            int rotations=matchingTurns(state,visible);
            verifiedGrid=rotations!=0;
            if(Integer.bitCount(rotations)==1)seenTurn=Integer.numberOfTrailingZeros(rotations);
        }
        if(!collect||s.nearSolid){clear();rawSafe=true;return false;}
        return sample(s,visible,state,previous,now);
    }
    static int matchingTurns(byte[] state,byte[] visible){
        int result=0;
        if(visible[4]<0)return 0;
        for(int turn=0;turn<4;turn++){
            boolean ok=true;
            for(int k=0;k<9;k++){
                int color=visible[LiveGeometry.screenIndex(3,k,turn)];
                if(color>=0&&color!=state[9*visible[4]+k]){ok=false;break;}
            }
            if(ok)result|=1<<turn;
        }
        return result;
    }
    private boolean gap(long now){
        if(face>=0&&(now<=latest||now-latest>GAP_MS))clear();
        showing=false;
        return false;
    }
    // A single reliable contradiction can indicate a regrip. Restart
    // instead of mixing the two grids and voting away a changed row.
    private boolean continues(Scan s,byte[] observed,long now){
        if(face<0||face!=observed[4]||now<=latest||now-latest>GAP_MS||
                Math.abs(s.side-span)>.15f*span||Math.abs(s.roll-angle)>.29f||
                Math.abs(s.x+s.side/2-ax)>.16f*span||Math.abs(s.y+s.side/2-ay)>.16f*span)return false;
        int overlap=0,palette=0;
        for(int i=0;i<9;i++)if(observed[i]>=0&&votes[i]!=0&&now-last[i]<=MAX_AGE_MS){
            if(candidate[i]!=observed[i])return false;
            overlap++;palette|=1<<observed[i];
        }
        // Two 6/9 observations can share only three positions. In that
        // narrow case all three must agree and include two different hues.
        return overlap>=4||overlap==3&&Integer.bitCount(palette)>=2;
    }
    // Shared by camera and deterministic replay. observed is supplied only
    // by VisibleGrid in production, never by the 3D model or solution.
    boolean sample(Scan s,byte[] observed,byte[] state,byte[] previous,long now){
        int n=0;
        for(byte c:observed)if(c>=0)n++;
        rawSafe=n==9&&Arrays.equals(observed,s.cells);
        int f=observed[4];
        if(f>=0&&face>=0&&face!=f)clear();
        if(n<6||f<0||f!=s.cells[4]||!s.aligned||s.evidence<60)return gap(now);
        if(!s.untouched(state,f)){
            clear();return false;
        }
        if(!continues(s,observed,now)){
            clear();
            face=f;start=now;
            ax=s.x+s.side/2;ay=s.y+s.side/2;span=s.side;angle=s.roll;
        }
        latest=now;frames++;partial|=!rawSafe;
        verified=remembered=0;overflow=false;
        for(int i=0;i<9;i++){
            if(votes[i]!=0&&now-last[i]>MAX_AGE_MS)votes[i]=0;
            if(observed[i]>=0){
                candidate[i]=observed[i];
                if(votes[i]==0)first[i]=now;
                votes[i]=Math.min(255,votes[i]+1);
                last[i]=now;
            }
            boolean solidVote=votes[i]>=3&&last[i]-first[i]>=70;
            if(solidVote){
                verified++;
                if(observed[i]<0)remembered|=1<<i;
            }
            preview[i]=solidVote?candidate[i]:observed[i];
        }
        showing=frames>=2;
        if(verified!=9)return false;
        // No alternative path for uniform or near-uniform faces, including
        // a hidden corner that was visible in just one frame.
        Arrays.fill(counts,0);
        for(byte c:candidate)if(++counts[c]>=8){showing=false;return false;}
        if(Arrays.equals(previous,candidate))return false;
        for(int k=0;k<54;k++)if(k/9!=f&&state[k]>=0&&++counts[state[k]]>9){
            overflow=true;return false;
        }
        // The current frame may still have three occluded stickers. Every
        // stored color came from real observations in the current window.
        return frames>=6&&now-start>=(partial?380:320);
    }
}
