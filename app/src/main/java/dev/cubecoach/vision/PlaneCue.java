package dev.cubecoach.vision;

/**
 * Display-only continuation of an already armed step during a regrip.
 * Search geometry can depend on the model. The pixels are re-read blind,
 * and must independently rule out the rotated state at all 24 grips.
 * This helper has no pathway to arm, confirm, or change the puzzle.
 */
final class PlaneCue {
    private final float[] screen=new float[9],plane=new float[9];
    final float[] quad=new float[8];
    private final byte[] observed=new byte[9];
    private final PartialGuide witness=new PartialGuide();
    int visible,grip=-1;
    private long start,last;
    private int votes;
    void reset(){votes=0;grip=-1;}
    private static float dot(float[] a,int row,float[] b,int col){
        return a[row]*b[col]+a[row+1]*b[col+1]+a[row+2]*b[col+2];
    }
    private boolean project(int w,int h,CubeRegistration m){
        float[] p=m.fit;
        int g=m.grip;
        LiveGeometry.faceBasis(g/4,g&3,0,false,screen);
        float focal=1.32f*Math.min(w,h);
        for(int i=0;i<3;i++){
            int axis=i==0?6:i==1?0:3;
            float scale=(i==0?.5f:i==1?1f/3:-1f/3)*p[11];
            float dz=dot(p,6,screen,axis)*scale/focal;
            plane[i]=(i==0?p[9]:0)+dot(p,0,screen,axis)*scale-dz*w*.5f;
            plane[i+3]=(i==0?p[10]:0)-dot(p,3,screen,axis)*scale-dz*h*.5f;
            plane[i+6]=(i==0?1:0)-dz;
        }
        for(int i=0;i<4;i++){
            float u=i==0||i==3?-1.5f:1.5f,v=i<2?-1.5f:1.5f;
            float d=plane[6]+u*plane[7]+v*plane[8];
            if(d<.25f)return false;
            float x=(plane[0]+u*plane[1]+v*plane[2])/d;
            float y=(plane[3]+u*plane[4]+v*plane[5])/d;
            if(x<0||x>w||y<0||y>h)return false;
            quad[2*i]=x;quad[2*i+1]=y;
        }
        return true;
    }
    int read(Sight step,VisualPose pose,int[] pixels,Scan s,long now){
        CubeRegistration m=pose.model;
        if(step==null||step.n!=3||!step.tracker.armed||step.phase==Sight.ACCEPT||
           step.other>=0||pose.source!=VisualPose.MODEL||m.grip<0||m.fit[12]<1.01f||
           m.fit[14]>1||m.fit[15]<1||pose.moved||!project(s.w,s.h,m)){
            reset();return -1;
        }
        visible=VisibleGrid.readPlane(pixels,s.w,s.h,plane,observed);
        if(visible<6||witness.classify(step,observed)!=PartialGuide.BEFORE||witness.grip!=m.grip){
            reset();return -1;
        }
        if(grip!=m.grip||votes==0||now-last>145||now<=last){
            grip=m.grip;start=now;votes=0;
        }
        last=now;
        if(++votes<5||now-start<180)return -1;
        return Grip.local(grip,step.move);
    }
}
