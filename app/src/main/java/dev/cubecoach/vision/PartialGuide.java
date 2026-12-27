package dev.cubecoach.vision;

/**
 * Conservative single-face evidence for a mixed 3x3 grid partly hidden by a
 * hand. All known stickers in EACH frame must agree. Votes never accumulate
 * colors between frames, and no rendering hint or motion prediction is read.
 */
final class PartialGuide {
    static final int NONE=0, BEFORE=1, AFTER=2;
    final byte[] cells=new byte[9];
    int visible,grip=-1;
    boolean active,masked;
    private int lastGrip=-1,kind,votes;
    private float x,y,span,roll;
    private long last,start,covered;
    void reset(){
        visible=votes=kind=0;grip=lastGrip=-1;active=masked=false;covered=-1;
    }

    // Center fixes the face. All four rolls remain possible until disproved.
    private static int distance(byte[] a,byte[] state,int g){
        int d=0;
        for(int i=0;i<9;i++)if(a[i]>=0&&a[i]!=state[Witness.index(g,i)]&&++d==2)break;
        return d;
    }

    // A grid can lock onto a sticker one row above the true center. If
    // sliding it one cell describes the previous state equally well on the
    // overlapping region, ask for another view rather than commit a turn.
    private static boolean shifted(byte[] a,byte[] state){
        for(int d=0;d<4;d++){
            int dx=d==0?1:d==1?-1:0,dy=d==2?1:d==3?-1:0;
            int c=a[4-dx-3*dy];
            for(int g=c<0?0:4*c;g<(c<0?24:4*c+4);g++){
                int matched=0;
                for(int i=0;i<9;i++){
                    if(a[i]<0)continue;
                    int col=i%3+dx,row=i/3+dy;
                    if(col<0||col>=3||row<0||row>=3)continue;
                    if(a[i]!=state[Witness.index(g,row*3+col)]){matched=-1;break;}
                    matched++;
                }
                if(matched>=4)return true;
            }
        }
        return false;
    }

    // No inferred center, no single-colored patch and no invisible row or
    // column. At least TWO independent differences must rule out every roll
    // of the competing state and any competing orientation of the winner.
    int classify(Sight b,byte[] a){
        grip=-1;
        if(b.n!=3||b.other>=0||a[4]<0||a[4]>=6)return NONE;
        int n=0,rows=0,cols=0,colors=0;
        for(int k=0;k<9;k++)if(a[k]>=0){
            if(a[k]>=6)return NONE;
            rows|=1<<(k/3);cols|=1<<(k%3);colors|=1<<a[k];n++;
        }
        if(n<6||rows!=7||cols!=7||Integer.bitCount(colors)<2)return NONE;
        Grip.Tracker t=b.tracker;
        int found=NONE,pose=-1;
        for(int g=0;g<24;g++){
            int before=distance(a,t.state,g),after=distance(a,t.after[b.move],g);
            if(before==1||after==1||before+after==0)return NONE;
            if(before==0||after==0){
                if(found!=NONE)return NONE;
                found=before==0?BEFORE:AFTER;
                pose=g;
            }
        }
        if(found==NONE||shifted(a,t.state))return NONE;
        if(found==AFTER){
            if(!t.armed)return NONE;
            for(int m=0;m<18;m++)if(m!=b.move)
                for(int g=0;g<24;g++)if(distance(a,t.after[m],g)<2)return NONE;
        }else if(shifted(a,t.after[b.move]))return NONE;
        grip=pose;
        return found;
    }

    // Count consistent projections, not identical masks. A moving fingertip
    // may uncover one corner while covering another. Whole turns, abrupt
    // jumps, conflicting samples and stale timestamps all end a vote run.
    int update(Sight b,Scan s,int[] pixels,long now){
        active=masked=false;grip=-1;
        visible=VisibleGrid.read(s,pixels,cells);
        if(visible==0||s.oblique||s.solid||!s.located||!s.aligned){
            votes=0;return NONE;
        }
        // Skin sometimes gets a high-confidence orange from the older
        // center-only sampler. A completed turn must never hinge on that
        // hidden sticker. Retain the ordinary path for a fully visible face.
        masked=visible<9||!java.util.Arrays.equals(cells,s.cells);
        int result=classify(b,cells);
        if(result==NONE){votes=0;return NONE;}
        float cx=s.x+s.side*.5f,cy=s.y+s.side*.5f;
        if(votes==0||result!=kind||lastGrip!=grip||now<=last||now-last>165||
           Math.abs(cx-x)>.15f*span||Math.abs(cy-y)>.15f*span||
           Math.abs(s.side-span)>.16f*span||Math.abs(s.roll-roll)>.25f){
            votes=0;kind=result;lastGrip=grip;start=now;covered=-1;
            x=cx;y=cy;span=s.side;roll=s.roll;
        }
        last=now;votes=Math.min(votes+1,1000);
        if(masked||s.seen<9||s.quality<9)covered=now;
        // Preserve a lock across alternating full / partial frames until
        // the standard full-face verifier has time to acquire it again.
        if(covered<0||now-covered>550)return NONE;
        if(result==BEFORE)active=votes>=4&&now-start>=170;
        else active=votes>=6&&now-start>=315;
        return active?result:NONE;
    }
}
