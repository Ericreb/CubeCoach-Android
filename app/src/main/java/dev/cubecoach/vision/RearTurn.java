package dev.cubecoach.vision;

import static dev.cubecoach.vision.Puzzle.*;
import static dev.cubecoach.vision.LiveGeometry.*;

/** Geometry of the little rear-layer demonstration. All mutations are
 * restricted to rendering buffers, never the observed pose or puzzle. */
final class RearTurn {
    private RearTurn(){}

    // Positive in screen coordinates is clockwise. The back is seen
    // through the cube, so its local clockwise direction is reversed.
    static int screenDegrees(int move){
        return move%3==2?90:move%3==1?-180:-90;
    }
    static boolean contains(int n,int f,int i,int move){
        int[] a=AX[move/3];
        int d=dot(AX[f],a)*(n-1)+dot(X[f],a)*(2*(i%n)+1-n)+dot(Y[f],a)*(2*(i/n)+1-n);
        return d==n-1;
    }
    static void rotation(int move,float amount,float[] m){
        int[] a=AX[move/3];
        double radians=Math.toRadians(screenDegrees(move)*amount);
        float c=(float)Math.cos(radians),s=(float)Math.sin(radians);
        for(int i=0;i<3;i++){
            int j=(i+1)%3,k=(i+2)%3;
            m[i*3+i]=a[i]==0?c:1;
            m[i*3+j]=-s*a[k];
            m[i*3+k]=s*a[j];
        }
    }
}
