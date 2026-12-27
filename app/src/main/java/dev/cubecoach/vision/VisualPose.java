package dev.cubecoach.vision;

import static dev.cubecoach.vision.LiveGeometry.*;

/**
 * Relock independent observations against short-term motion. Separate
 * instance for capture and practice. Outputs go only to the thumbnail.
 * Matrix rows are screen right, up and towards viewer in cube coordinates.
 */
final class VisualPose {
    static final int LOST=0,GRID=1,PAIR=2,FOLD=3,FLOW=4,MODEL=5;
    final CubeRegistration model=new CubeRegistration();
    final float[] basis=new float[9];
    private final float[] scratch=new float[9];
    private final float[] candidate=new float[9],q0=new float[4],q1=new float[4];
    private long input=-1,last=-1,anchor=-1,foldTime=-1000;
    private int proposed=-1,count;
    int grip=-1,source=LOST,points;
    float degrees;
    boolean moved;
    boolean canPredict(){
        return source==PAIR||source==MODEL&&model.confidence>=78&&model.points>=6;
    }

    void reset(){model.reset();input=last=anchor=-1;foldTime=-1000;proposed=grip=-1;count=source=points=0;moved=false;}
    private static float limit(float v,float n){return Math.max(-n,Math.min(n,v));}
    private static void spin(float[] m,float angle){
        float c=(float)Math.cos(angle),s=(float)Math.sin(angle);
        for(int i=0;i<3;i++){
            float x=m[i],y=m[3+i];
            m[i]=c*x+s*y;m[3+i]=c*y-s*x;
        }
    }
    private static float separation(float[] a,float[] b){
        float d=0;
        for(int i=0;i<9;i++)d+=a[i]*b[i];
        return (float)Math.acos(limit((d-1)*.5f,1));
    }
    private boolean predict(Optics o){
        if(o==null||o.points<5||grip<0||o.delta[6]<.36f)return false;
        float[] d=o.delta;
        if(Math.abs(d[2])>.36f||Math.abs(d[3])>.16f)return false;
        spin(basis,d[2]);
        // Differential shortening along a tilted grid. Isotropic changes
        // (moving nearer, zoom) and common translation have no tilt vote.
        int[] normal=Puzzle.AX[grip/4];
        float x=0,y=0,z=0;
        for(int i=0;i<3;i++){x+=basis[i]*normal[i];y+=basis[3+i]*normal[i];z+=basis[6+i]*normal[i];}
        float r=x*x+y*y;
        if(r>.018f&&z>.32f&&o.points>=8&&d[6]>.44f){
            float strain=(d[4]*(x*x-y*y)-2*d[5]*x*y)/r;
            float k=limit(strain*z/(r+.07f),.26f);
            tilt(basis,limit(k*x,.08f),limit(k*y,.08f));
        }
        moved=Math.abs(d[2])>.08f||Math.hypot(d[0],d[1])>o.span*.07f;
        return true;
    }

    // Close to head-on, the sticker centers alone constrain tilt poorly.
    // Use divergence of the opposite grid lines as a second measurement,
    // only on a consistent, nearly frontal grid. Never modify model.fit,
    // which is also used to project a cue back onto camera pixels.
    private float[] refineDisplay(Scan s){
        Optics o=s.optics;
        if(s.oblique||s.edge>=0||!s.located||s.quality<8||o==null||!o.edges||
                model.grip/4!=s.cells[4]||model.fit[15]<1)return model.fit;
        float[] l=o.lines;
        if(l[3]<=0||l[4]<=0||Math.abs(l[2])>=.089f)return model.fit;
        int g=model.grip;
        float front=0;
        for(int i=0;i<3;i++)front+=Puzzle.AX[g/4][i]*model.fit[6+i];
        if(front<.91f)return model.fit;
        faceBasis(g/4,g&3,0,false,candidate);
        tilt(candidate,l[0],-l[1]);
        spin(candidate,s.roll+l[2]);
        if(separation(candidate,model.fit)>.37f)return model.fit;
        float weight=Math.min(.52f,(front-.91f)*8);
        quaternion(model.fit,q0);quaternion(candidate,q1);
        interpolate(q0,q1,weight,candidate);
        return candidate;
    }

    boolean registered(Scan s,int[] pixels,byte[] state,Flank f,long now){
        long start=System.nanoTime();
        boolean ok=model.update(s,pixels,state,f,now);
        model.nanos=System.nanoTime()-start;
        if(!ok)return false;
        float[] pose=refineDisplay(s);
        float gap=grip<0?0:separation(pose,basis);
        moved=gap>.32f;
        if(grip<0||now-last>260)System.arraycopy(pose,0,basis,0,9);
        else{
            quaternion(basis,q0);quaternion(pose,q1);
            interpolate(q0,q1,gap<.025f?.36f:gap<.10f?.81f:.94f,basis);
        }
        points=model.points;grip=model.grip;last=input=anchor=now;
        source=MODEL;count=0;proposed=-1;measure();return true;
    }
    // No absolute model fit: accept only verified grid evidence, or use
    // short motion propagation. Never promote an isolated center or ridge
    // to an absolute orientation when all 54 stickers are already known.
    boolean coast(Optics o,int g,float angle,int edge,float tilt,long now){
        return fuse(o,g,angle,edge,tilt,g>=0,now,false);
    }
    boolean update(Optics o,int g,float roll,int edge,float amount,boolean exact,long now){
        return fuse(o,g,roll,edge,amount,exact,now,true);
    }
    private boolean fuse(Optics o,int g,float roll,int edge,float amount,boolean exact,long now,boolean ridge){
        if(input>=0&&(now<input||now-input>270)||last>=0&&now-last>270)reset();
        input=now;
        moved=false;points=o==null?0:o.points;
        boolean predicted=now-anchor<=680&&predict(o);
        int kind=edge<0?GRID:PAIR;
        if(ridge&&edge<0&&!exact&&o!=null&&o.ridge!=null){
            Ridge r=o.ridge;
            g=Witness.pose(r.front,r.side,r.edge);edge=r.edge;roll=r.roll;amount=r.tilt;
            kind=FOLD;
        }
        if(g>=0&&g<24){
            if(edge<0){
                // An uncertain single center does not determine up. Honor
                // the nearest continuous orientation at quarter-turn wraps.
                if(!exact&&grip>=0){
                    float best=Float.MAX_VALUE;
                    int first=g/4*4;
                    for(int i=first;i<first+4;i++){
                        faceBasis(i/4,i&3,roll,false,scratch);
                        float loss=separation(scratch,basis);
                        if(loss<best){best=loss;g=i;}
                    }
                }
                faceBasis(g/4,g&3,0,false,candidate);
                if(o!=null&&o.edges){
                    // In the second line fit the positive screen axis
                    // points left. Convert signed divergence to pitch.
                    float[] l=o.lines;
                    tilt(candidate,l[3]>0?limit(l[0],.37f):0,l[4]>0?limit(-l[1],.37f):0);
                    roll+=l[2];
                }
                spin(candidate,roll);
            }else observedBasis(g,roll,edge,amount,candidate);
            float gap=grip<0?0:separation(candidate,basis);
            // A transient center flash, or one grid crossing the fold,
            // must not spin the entire cube. Accept stable reacquisition.
            int key=edge<0?g:24+Witness.pairKey(g,edge);
            count=proposed==key?count+1:1;proposed=key;
            int need=grip<0?(kind==FOLD?2:1):
                gap>1.93f?(exact?2:4):gap>.78f?(exact?1:2):1;
            if(kind==FOLD && (grip<0||gap>.5f))need=Math.max(2,need);
            if(kind==GRID && !exact && o!=null&&o.weak){
                if(gap>.60f||grip<0)need=Math.max(need,4);
                if(now-foldTime<260)need=12;
            }
            if(count>=need){
                if(kind==FOLD||kind==PAIR)foldTime=now;
                if(grip<0)System.arraycopy(candidate,0,basis,0,9);
                else{
                    float w=gap>1.25f?.93f:gap>.45f?.78f:kind!=GRID?.64f:
                        predicted?(gap<.1f?.18f:.38f):.56f;
                    quaternion(basis,q0);quaternion(candidate,q1);interpolate(q0,q1,w,basis);
                }
                moved|=gap>.38f;
                grip=g;source=kind;last=anchor=now;measure();
                return true;
            }
        }else{count=0;proposed=-1;}
        if(predicted){
            source=FLOW;last=now;measure();
            return true;
        }
        source=LOST;
        return false;
    }
    private void measure(){
        float largest=Math.max(Math.abs(basis[6]),Math.max(Math.abs(basis[7]),Math.abs(basis[8])));
        degrees=(float)Math.toDegrees(Math.acos(Math.min(1,largest)));
    }
    String name(){
        return source==MODEL?"拟合":source==FLOW?"光流":source==FOLD?"双面估计":source==PAIR?"双面":source==GRID?"单面":"重定位";
    }
}
