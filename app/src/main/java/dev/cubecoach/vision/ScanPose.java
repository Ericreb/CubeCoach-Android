package dev.cubecoach.vision;

/** Face direction is inferred from centers and saved patterns, never from
 * the scramble. On a new face the smallest rotation from the last face
 * predicts up. FaceAlignment checks these predictions once all sides exist. */
final class ScanPose {
    private final int n;
    private int candidate=-1,repeats;
    int face=-1,turns;
    boolean matching;
    float roll;
    ScanPose(int n){this.n=n;}
    void clear(){face=candidate=-1;turns=repeats=0;matching=false;roll=0;}
    static int above(int face,int turns){
        int[][] axis=(turns&1)==0?Puzzle.Y:Puzzle.X;
        int sign=turns<2?-1:1;
        for(int f=0;f<6;f++)for(int k=0;k<3;k++)
            if(axis[face][k]*sign*Puzzle.AX[f][k]==1)return f;
        return -1;
    }
    static int predict(int old,int steps,int next){
        if(old<0)return 0;
        int up=above(old,steps);
        if(next==up)up=(old+3)%6;
        else if((up+3)%6==next)up=old;
        for(int t=0;t<4;t++)if(above(next,t)==up)return t;
        return 0;
    }
    static int match(int n,byte[] state,int f,byte[] observed,int first){
        for(int t=0;t<4;t++){
            int q=(t+first)&3,i=0;
            for(;i<n*n;i++)if(state[f*n*n+i]<0||state[f*n*n+i]!=observed[LiveGeometry.screenIndex(n,i,q)])break;
            if(i==n*n)return q;
        }
        return -1;
    }
    static byte[] canonical(int n,byte[] data,int turns){
        byte[] dest=new byte[n*n];
        for(int i=0;i<n*n;i++)dest[i]=data[LiveGeometry.screenIndex(n,i,turns)];
        return dest;
    }
    // Never label an already captured 2x2 face as a new one just because
    // it was shown again sideways. Repeated identical faces need a tap.
    int observed(Scan s,byte[] state,int requested){
        if(n==3)return s.target(requested);
        if(match(n,state,requested,s.cells,0)>=0)return requested;
        for(int f=0;f<6;f++)if(match(n,state,f,s.cells,0)>=0)return f;
        return requested;
    }
    boolean update(Scan s,byte[] state,int current){
        boolean usable=s.quality>=n*n-1 && (s.located||s.aligned||s.solid) &&
            (n!=3||s.cells[4]>=0);
        if(!usable){candidate=-1;repeats=0;return false;}
        if(candidate!=current){candidate=current;repeats=0;}
        if(++repeats<2&&face!=current)return false;
        int prediction=n==3?predict(face,turns,current):0;
        int exact=match(n,state,current,s.cells,prediction);
        matching=exact>=0;
        if(face!=current){
            turns=exact>=0?exact:prediction;roll=s.roll;
        }else{
            if(exact>=0)turns=exact;
            else if(s.located&&roll>.52f&&s.roll<-.52f)turns=(turns+1)%4;
            else if(s.located&&roll<-.52f&&s.roll>.52f)turns=(turns+3)%4;
            roll=Math.abs(roll-s.roll)>.48f?s.roll:roll*.48f+s.roll*.52f;
        }
        face=current;return true;
    }
}
