package dev.cubecoach.vision;

/**
 * Evaluate a shallow two-face view within one frame. Centers pin the grip;
 * unknown stickers are ignored, never filled from the expected solution.
 * Results are in cube coordinates, even if the user rolled the cube.
 */
final class Witness {
    static final int BEFORE=18, UNKNOWN=-1, TIE=-2;
    int pose=-1, margin, changed;
    static int neighbor(int g,int edge){
        int face=Grip.world(g,edge<2?edge:edge+1);
        return face*4+ScanPose.predict(g/4,g&3,face);
    }
    // Two equally wide faces can exchange roles frame to frame. Canonicalize
    // BOTH face and edge, preserving roll and distinguishing different pairs.
    static int pairKey(int g,int edge){
        return Math.min(4*g+edge,4*neighbor(g,edge)+(edge^2));
    }
    static int pose(int front,int side,int edge){
        if(front<0||side<0||front>5||side>5||edge<0||edge>3)return -1;
        for(int g=front*4;g<front*4+4;g++)if(neighbor(g,edge)/4==side)return g;
        return -1;
    }
    static int index(int g,int k){return 9*(g/4)+LiveGeometry.screenIndex(3,k,-g);}
    private static int misses(byte[] a,byte[] state,int g){
        int d=0;
        for(int k=0;k<9;k++)if(a[k]>=0&&a[k]!=state[index(g,k)])d++;
        return d;
    }
    static int seen(byte[] a){
        int count=0;
        for(byte c:a)if(c>=0&&c<6)count++;
        return count;
    }
    int read(Sight step,byte[] a,byte[] b,int edge){
        pose=pose(a[4],b[4],edge);
        if(pose<0||seen(a)<7||seen(b)<4)return UNKNOWN;
        int h=neighbor(pose,edge);
        Grip.Tracker t=step.tracker;
        changed=misses(a,t.state,pose)+misses(b,t.state,h);
        if(changed==0)return BEFORE;
        int found=UNKNOWN;
        margin=changed;
        for(int m=0;m<18;m++){
            byte[] s=t.after[m];
            int distance=misses(a,s,pose)+misses(b,s,h);
            if(distance==0){
                if(found>=0)return TIE;
                found=m;
            }else margin=Math.min(margin,distance);
        }
        // A lone color at a foreshortened edge must not authorize a move.
        if(found>=0&&margin<2&&seen(a)+seen(b)<18)return TIE;
        return found;
    }
    // Rank all four edges by their separation from every competing outcome.
    // Prefer showing a side at hand level when the information is identical.
    static int edge(Sight step,int g){
        byte[] end=step.tracker.after[step.move];
        int best=0,pick=-1;
        for(int e=0;e<4;e++){
            int h=neighbor(g,e),gap=19,diff=0;
            for(int m=0;m<=18;m++)if(m!=step.move){
                byte[] other=m==BEFORE?step.tracker.state:step.tracker.after[m];
                int d=0;
                for(int k=0;k<9;k++){
                    if(end[9*(h/4)+k]!=other[9*(h/4)+k])d++;
                    if(end[9*(g/4)+k]!=other[9*(g/4)+k])d++;
                }
                if(m==BEFORE)diff=d;
                gap=Math.min(gap,d);
            }
            if(gap==0)continue;
            int rank=gap*100+diff*4+(e==1?3:e==3?2:e==0?1:0);
            if(rank>best){best=rank;pick=e;}
        }
        return pick;
    }
}
