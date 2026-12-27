package dev.cubecoach.vision;

import static dev.cubecoach.vision.LiveGeometry.*;

/**
 * Register the already scanned 54 stickers to current pixels. The previous
 * continuous pose and the current image detector are independent proposals.
 * A proposal must explain the visible surfaces together. Geometry can position a display cue but
 * never substitutes for actual pixels or goes into move confirmation.
 */
final class CubeRegistration {
    final float[] fit=new float[17];
    private final float[] prev=new float[17],local=new float[17],seed=new float[17];
    private final float[] scratch=new float[9],q=new float[4];
    private final byte[] part=new byte[9];
    long nanos;
    int grip=-1,confidence,points;
    private long last=-1000;
    private int proposed=-1,repeats;
    void reset(){last=-1000;grip=proposed=-1;confidence=points=repeats=0;}
    private static float similarity(float[] a,float[] b){
        float trace=0;
        for(int i=0;i<9;i++)trace+=a[i]*b[i];
        return (trace-1)*.5f;
    }
    private static void solve(Scan s,int[] pixels,byte[] state,float[] pose){
        pose[12]=-1;
        Engine.registerCube(pixels,s.w,s.h,state,pose);
    }
    // A clear visible center plus six consistent stickers is enough for a
    // pose. With a masked center accept only a continuation of a strong fit.
    private static boolean valid(float[] a,boolean fromHistory){
        return a[12]>=(fromHistory?.60f:.70f)&&a[13]>=(fromHistory?5:6)
            &&a[14]<=a[13]*(fromHistory?.52f:.32f)&&a[16]>=3
            &&(a[15]>=1||fromHistory&&a[13]>=6&&a[14]<=1);
    }
    private int closest(float[] basis){
        float high=-2;int best=-1;
        for(int g=0;g<24;g++){
            faceBasis(g/4,g&3,0,false,scratch);
            float dot=similarity(scratch,basis);
            if(dot>high){high=dot;best=g;}
        }
        return best;
    }
    private int partialGrip(byte[] state,Scan s,int[] pixels){
        if(VisibleGrid.read(s,pixels,part)<5)return -1;
        int best=0,bits=0;
        for(int g=0;g<24;g++){
            if(part[4]>=0&&part[4]!=g/4)continue;
            int votes=0;
            for(int i=0;i<9;i++)if(part[i]>=0)
                votes+=state[Witness.index(g,i)]==part[i]?1:-2;
            if(votes>best){best=votes;bits=1<<g;}
            else if(votes==best)bits|=1<<g;
        }
        return best>=5?Grip.single(bits):-1;
    }
    private static float axis(float[] m,int off,int f){
        int[] a=Puzzle.AX[f];
        return m[off]*a[0]+m[off+1]*a[1]+m[off+2]*a[2];
    }
    private void seed(Scan s,int g,int edge,float tilt,float roll,float x,float y,float span){
        observedBasis(g,roll,edge,tilt,seed);
        if(edge<0&&s.optics!=null&&s.optics.edges){
            float[] m=s.optics.lines;
            LiveGeometry.tilt(seed,m[3]>0?Math.max(-.38f,Math.min(.38f,m[0])):0,
                                   m[4]>0?Math.max(-.38f,Math.min(.38f,-m[1])):0);
        }
        float zoom=1/(1+.5f*span*axis(seed,6,g/4)/(1.32f*Math.min(s.w,s.h)));
        seed[9]=s.w*.5f+(x-s.w*.5f-span*.5f*axis(seed,0,g/4))*zoom;
        seed[10]=s.h*.5f+(y-s.h*.5f+span*.5f*axis(seed,3,g/4))*zoom;
        seed[11]=span*zoom;
    }
    private void propagate(Optics o){
        System.arraycopy(prev,0,local,0,12);
        if(o==null||o.points<5||o.delta[6]<.38f)return;
        float[] d=o.delta;
        if(Math.abs(d[2])>.38f||Math.abs(d[3])>.18f)return;
        float c=(float)Math.cos(d[2]),s=(float)Math.sin(d[2]);
        local[9]+=d[0];local[10]+=d[1];local[11]*=1+d[3];
        for(int i=0;i<3;i++){
            float x=local[i],y=local[3+i];
            local[i]=x*c+y*s;local[3+i]=y*c-x*s;
        }
    }
    boolean update(Scan s,int[] pixels,byte[] state,Flank f,long now){
        confidence=points=0;
        if(state==null||state.length!=54||s.n!=3||pixels==null)return false;
        boolean continuous=now>=last&&now-last<290&&grip>=0;
        Optics o=s.optics;
        float[] pick=null;
        if(continuous){
            propagate(o);
            solve(s,pixels,state,local);
            if(valid(local,true))pick=local;
        }
        int edge=f!=null?f.edge:s.edge,g=-1;
        float x=s.x+s.side*.5f,y=s.y+s.side*.5f,span=s.side,angle=s.roll,tilt=s.tilt;
        if(edge>=0){
            byte[] a=f==null?s.cells:f.front,b=f==null?s.neighbor:f.cells;
            g=Witness.pose(a[4],b[4],edge);
            if(f!=null){
                x=f.cx;y=f.cy;span=f.span;angle=f.roll;tilt=f.tilt;
            }
        }else if(s.located)g=Grip.single(Grip.matches(3,state,s.cells));
        if(g<0&&o!=null&&o.ridge!=null){
            Ridge r=o.ridge;
            g=Witness.pose(r.front,r.side,r.edge);edge=r.edge;
            x=r.cx;y=r.cy;span=r.span;angle=r.roll;tilt=r.tilt;
        }else if(g<0&&s.located&&edge<0&&pick==null)g=partialGrip(state,s,pixels);
        if(g>=0&&(pick==null||pick[12]<1.14f||edge>=0)){
            seed(s,g,edge,tilt,angle,x,y,span);
            if(pick==null||similarity(seed,pick)<.996f||pick[12]<.96f){
                solve(s,pixels,state,seed);
                if(valid(seed,false)&&(pick==null||seed[12]>pick[12]+.043f))pick=seed;
            }
        }
        if(pick==null){proposed=-1;repeats=0;return false;}
        int next=closest(pick);
        // A jump to an unrelated orientation must survive multiple new
        // observations. Smooth nearby views can cross 45° immediately.
        if(continuous&&similarity(prev,pick)<.63f){
            repeats=proposed==next?repeats+1:1;proposed=next;
            if(repeats<3)return false;
        }
        repeats=0;proposed=-1;last=now;
        grip=next;points=(int)pick[13];
        confidence=Math.max(1,Math.min(100,Math.round(80*pick[12])));
        // Re-normalize the rotation to prevent accumulated floating-point drift.
        quaternion(pick,q);interpolate(q,q,0,pick);
        System.arraycopy(pick,0,prev,0,12);
        System.arraycopy(pick,0,fit,0,17);
        return true;
    }
}
