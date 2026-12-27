package dev.cubecoach.vision;

import static dev.cubecoach.vision.Puzzle.*;
import static dev.cubecoach.vision.LiveGeometry.*;

/** Check rear preview geometry against the native turn, sticker by sticker.
 * The preview uses world coordinates while the overlay uses screen axes. */
public final class Rear90Check {
    private static void require(boolean ok){
        if(!ok)throw new AssertionError("rear layer projection");
    }
    private static float[] center(int n,int index){
        int f=index/(n*n),r=index/n%n,c=index%n;
        float[] p=new float[3];
        for(int k=0;k<3;k++)
            p[k]=n*AX[f][k]+(2*c+1-n)*X[f][k]+(2*r+1-n)*Y[f][k];
        return p;
    }
    private static void exercise(int n,int g,int power){
        int m=3*((g/4+3)%6)+power;
        require(Grip.local(g,m)==15+power);
        float[] spin=new float[9],camera=new float[9],point=new float[3];
        faceBasis(g/4,g%4,0,false,camera);
        // At the top of the screen B moves left, B' moves right. A half
        // turn is illustrated in the same direction as B.
        RearTurn.rotation(m,.2f,spin);
        transform(spin,camera[3],camera[4],camera[5],point);
        transform(camera,point[0],point[1],point[2],point);
        require(power==2?point[0]>.2f:point[0]<-.2f);
        require(Math.abs(RearTurn.screenDegrees(m))==(power==1?180:90));
        byte[] positions=new byte[6*n*n];
        for(int i=0;i<positions.length;i++)positions[i]=(byte)i;
        Puzzle.turn(n,positions,m);
        RearTurn.rotation(m,1,spin);
        int moving=0;
        for(int i=0;i<positions.length;i++){
            int src=positions[i];
            float[] start=center(n,src),end=center(n,i);
            if(RearTurn.contains(n,src/(n*n),src%(n*n),m)){
                moving++;
                transform(spin,start[0],start[1],start[2],start);
            }
            for(int k=0;k<3;k++)require(Math.abs(start[k]-end[k])<1e-4f);
        }
        require(moving==n*n+4*n);
    }
    public static void main(String[] args){
        for(int n=2;n<=3;n++)for(int g=0;g<24;g++)for(int p=0;p<3;p++)exercise(n,g,p);
        System.out.println("PASS rear B/B'/B2 arc direction and native sticker endpoints across 144 size/grip/move cases");
    }
}
