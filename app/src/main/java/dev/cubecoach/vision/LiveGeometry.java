package dev.cubecoach.vision;

import static dev.cubecoach.vision.Puzzle.*;

/** All bases use right-handed world coordinates. The last step of projection
 * in LiveCube negates y so the Canvas y axis points down the screen. */
final class LiveGeometry {
    private LiveGeometry() {}

    static int screenIndex(int n,int index,int turns) {
        int r=index/n,c=index%n;
        switch(turns&3) {
            case 1:return c*n+n-1-r;
            case 2:return n*n-1-index;
            case 3:return (n-1-c)*n+r;
            default:return index;
        }
    }
    // Rotate the face's own X,Y basis into the observed roll first. A small
    // fixed camera tilt then reveals neighboring faces in the live preview.
    static void faceBasis(int f,int turns,float roll,boolean tilt,float[] m) {
        double angle=(turns&3)*Math.PI/2+roll;
        float c=(float)Math.cos(angle),s=(float)Math.sin(angle);
        for(int k=0;k<3;k++){
            m[k]=c*X[f][k]-s*Y[f][k];
            m[3+k]=-s*X[f][k]-c*Y[f][k];
            m[6+k]=AX[f][k];
        }
        if(tilt)tilt(m,.449f,.34f);
    }
    // Start in face coordinates, tilt about the shared crease, then apply
    // image roll. Composing in this order means either of two observed faces
    // gives the same physical orientation, even across a 45-degree handoff.
    static void observedBasis(int grip,float radians,int edge,float amount,float[] m){
        faceBasis(grip/4,grip&3,0,false,m);
        if(edge>=0)tilt(m,edge==1?amount:edge==3?-amount:0,
            edge==0?amount:edge==2?-amount:0);
        float c=(float)Math.cos(radians),s=(float)Math.sin(radians);
        for(int k=0;k<3;k++){
            float x=m[k],y=m[k+3];
            m[k]=c*x+s*y;
            m[k+3]=c*y-s*x;
        }
    }
    // Keep a little depth in the thumbnail when a single face is head-on.
    // The bias affects drawing only. It vanishes when two faces are clear.
    static void previewBasis(int grip,float radians,int edge,float amount,float[] m){
        amount=edge<0?0:Math.max(0,Math.min(1.5707964f,amount));
        observedBasis(grip,radians,edge,amount,m);
        float bias=Math.max(0,1-Math.min(amount,1.5707964f-amount)/.66f);
        if(bias>0)tilt(m,.32f*bias,.26f*bias);
    }
    // Ordered corner faces lie above, lower right and lower left respectively.
    static void cornerBasis(int corner,float[] m,int[] diagonal){
        int[] f=CornerMath.FACES[corner];
        for(int k=0;k<3;k++){
            m[k]=AX[f[1]][k];m[k+3]=AX[f[0]][k];m[k+6]=AX[f[2]][k];
            diagonal[k]=(int)(m[k]+m[k+3]+m[k+6]);
        }
        tilt(m,(float)(Math.PI/4),(float)Math.asin(1/Math.sqrt(3)));
    }
    static void tilt(float[] m,float yaw,float pitch){
        float c=(float)Math.cos(yaw),s=(float)Math.sin(yaw);
        float cb=(float)Math.cos(pitch),sb=(float)Math.sin(pitch);
        for(int k=0;k<3;k++){
            float x=m[k],y=m[k+3],z=m[k+6],d=s*x+c*z;
            m[k]=c*x-s*z;
            m[k+3]=cb*y-sb*d;
            m[k+6]=sb*y+cb*d;
        }
    }
    // Rodrigues rotation about a body diagonal. Return the minimum outward
    // translation, per coordinate, for the corner's bounding box to clear its
    // neighbors as the entire cubie turns.
    static float twist(int[] diagonal,int n,int dir,float progress,float[] m) {
        double angle=-dir*progress*(2*Math.PI/3);
        float c=(float)Math.cos(angle),s=(float)(Math.sin(angle)/Math.sqrt(3)),d=(1-c)/3;
        for(int i=0;i<3;i++){
            int j=(i+1)%3,k=(i+2)%3;
            m[3*i+i]=c+d;
            m[3*i+j]=d*diagonal[i]*diagonal[j]-s*diagonal[k];
            m[3*i+k]=d*diagonal[i]*diagonal[k]+s*diagonal[j];
        }
        return Math.max(0,2*(Math.abs(s)-d)/n);
    }
    static int dot(int[] a,int[] b){return a[0]*b[0]+a[1]*b[1]+a[2]*b[2];}
    static boolean selected(int n,int f,int cell,int[] diagonal){
        return dot(diagonal,AX[f])==1
            && cell%n==(dot(diagonal,X[f])>0?n-1:0)
            && cell/n==(dot(diagonal,Y[f])>0?n-1:0);
    }
    static void transform(float[] m,float x,float y,float z,float[] result) {
        result[0]=x*m[0]+y*m[1]+z*m[2];
        result[1]=x*m[3]+y*m[4]+z*m[5];
        result[2]=x*m[6]+y*m[7]+z*m[8];
    }
    static void quaternion(float[] m,float[] q) {
        // Compute the largest component first to avoid a zero denominator on
        // half turns. Quaternion layout is x,y,z,w.
        float tr=m[0]+m[4]+m[8];
        if(tr>0){
            float v=2*(float)Math.sqrt(1+tr);
            q[0]=(m[7]-m[5])/v;q[1]=(m[2]-m[6])/v;q[2]=(m[3]-m[1])/v;q[3]=v*.25f;
        }else{
            int i=(m[0]>m[4]?0:1);if(m[8]>m[i*4])i=2;
            int j=(i+1)%3,k=(i+2)%3;
            float v=2*(float)Math.sqrt(1+m[i*4]-m[j*4]-m[k*4]);
            q[i]=v*.25f;q[j]=(m[i*3+j]+m[j*3+i])/v;q[k]=(m[i*3+k]+m[k*3+i])/v;
            q[3]=(m[k*3+j]-m[j*3+k])/v;
        }
    }
    // Spherical interpolation never flattens a face when orbiting 180°.
    static void interpolate(float[] a,float[] b,float t,float[] out) {
        float dot=0;
        for(int i=0;i<4;i++)dot+=a[i]*b[i];
        float abs=Math.abs(dot),l=1-t,r=t;
        if(abs<.9999f){
            double theta=Math.acos(abs),den=Math.sin(theta);
            l=(float)(Math.sin((1-t)*theta)/den);
            r=(float)(Math.sin(t*theta)/den);
        }
        if(dot<0)r=-r;
        float x=a[0]*l+b[0]*r,y=a[1]*l+b[1]*r,z=a[2]*l+b[2]*r,w=a[3]*l+b[3]*r;
        float k=2/(x*x+y*y+z*z+w*w);
        out[0]=1-k*(y*y+z*z);out[1]=k*(x*y-z*w);out[2]=k*(x*z+y*w);
        out[3]=k*(x*y+z*w);out[4]=1-k*(x*x+z*z);out[5]=k*(y*z-x*w);
        out[6]=k*(x*z-y*w);out[7]=k*(y*z+x*w);out[8]=1-k*(x*x+y*y);
    }
}
