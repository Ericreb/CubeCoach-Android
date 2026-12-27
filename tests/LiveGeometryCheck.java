package dev.cubecoach.vision;
import static dev.cubecoach.vision.Puzzle.*;
import static dev.cubecoach.vision.LiveGeometry.*;

/** Camera orientation and 120-degree sticker movement, independently of Android. */
public final class LiveGeometryCheck {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static void near(float x,float y){
        if(Math.abs(x-y)<=1.e-4f)return;
        throw new AssertionError(x+" != "+y);
    }
    static void rotation(float[] m){
        for(int i=0;i<3;i++)for(int j=0;j<3;j++){
            float d=0;for(int k=0;k<3;k++)d+=m[3*i+k]*m[3*j+k];
            near(d,i==j?1:0);
        }
        float det=0;
        for(int i=0;i<3;i++){
            int j=(i+1)%3,k=(i+2)%3;
            det+=m[i]*(m[3+j]*m[6+k]-m[3+k]*m[6+j]);
        }
        near(det,1);
    }
    static float[] apply(float[] m,int[] unit){
        float[] v=new float[3];transform(m,unit[0],unit[1],unit[2],v);return v;
    }
    static void grid(int n,int face,int turns){
        float[] m=new float[9],p=new float[3];
        faceBasis(face,turns,0,false,m);
        rotation(m);
        for(int i=0;i<n*n;i++){
            int row=i/n,col=i%n,z=n-1;
            int[] cell=new int[3];
            for(int k=0;k<3;k++)cell[k]=z*AX[face][k]+(2*col-z)*X[face][k]+(2*row-z)*Y[face][k];
            transform(m,cell[0],cell[1],cell[2],p);
            for(int j=0;j<turns;j++){
                int old=col;col=z-row;row=old;
            }
            check(screenIndex(n,i,turns)==row*n+col);
            near(p[0],2*col-z);near(p[1],z-2*row);near(p[2],z);
        }
        faceBasis(face,turns,.23f,false,m);
        float[] right=new float[3];
        int[] basis=turns%2==0?X[face]:Y[face];
        int sign=(turns==1||turns==2)?-1:1;
        transform(m,sign*basis[0],sign*basis[1],sign*basis[2],right);
        near(right[0],(float)Math.cos(.23));near(right[1],-(float)Math.sin(.23));
    }
    static void corners(int n,int c){
        CornerMath report=new CornerMath(n,Puzzle.clean(n));
        int[] diagonal=new int[3],f=CornerMath.FACES[c];
        float[] view=new float[9],r=new float[9];
        cornerBasis(c,view,diagonal);rotation(view);
        int count=0;
        for(int face=0;face<6;face++)for(int i=0;i<n*n;i++){
            if(!selected(n,face,i,diagonal))continue;
            count++;
            int pos=face*n*n+i;
            int[] indices=report.cells[c];
            check(pos==indices[0]||pos==indices[1]||pos==indices[2]);
        }
        check(count==3);
        float[] a=apply(view,AX[f[0]]),b=apply(view,AX[f[1]]),d=apply(view,AX[f[2]]);
        near(a[0],0);near(a[2],b[2]);near(d[2],b[2]);near(d[0],-b[0]);
        check(a[1]>0&&b[1]<0&&d[1]<0&&b[0]>0&&a[2]>.55f);
        for(int dir:new int[]{1,-1})for(int j=0;j<=100;j++){
            float lift=twist(diagonal,n,dir,j*.01f,r);
            rotation(r);
            for(int k=0;k<3;k++){
                float[] rotated=apply(r,AX[f[k]]);
                if(j==0||j==100){
                    near(lift,0);
                    int destination=f[(k+(j==0?0:dir)+3)%3];
                    for(int i=0;i<3;i++)near(rotated[i],AX[destination][i]);
                }
                // All three animated stickers keep facing the viewer and the
                // block's inner bounds never intersect stationary neighbors.
                float[] p=new float[3];transform(view,rotated[0],rotated[1],rotated[2],p);
                near(p[2],a[2]);
                float extent=0;
                for(int i=0;i<3;i++)extent+=Math.abs(r[k*3+i])/n;
                check((1f/n)+lift>=extent-1.e-5f);
            }
        }
    }
    public static void main(String[] args){
        float[][] mats=new float[32][9];
        for(int i=0;i<24;i++)faceBasis(i/4,i%4,0,true,mats[i]);
        for(int i=24;i<32;i++)cornerBasis(i-24,mats[i],new int[3]);
        for(int n:new int[]{2,3}){
            for(int f=0;f<6;f++)for(int t=0;t<4;t++)grid(n,f,t);
            for(int i=0;i<8;i++)corners(n,i);
        }
        for(float[] a:mats)for(float[] b:mats){
            float[] from=new float[4],to=new float[4],out=new float[9];
            quaternion(a,from);quaternion(b,to);
            for(int step=0;step<=20;step++){
                interpolate(from,to,step*.05f,out);rotation(out);
                if(step==0||step==20)for(int i=0;i<9;i++)near(out[i],step==0?a[i]:b[i]);
            }
        }
        System.out.println("PASS 48 scan bases, 1024 camera transitions, 32 corner paths and physical clearances");
    }
}
