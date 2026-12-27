package dev.cubecoach.vision;

import java.util.Arrays;

/** Frame handoff is allowed to copy current measurements only. UI stability
 * must still restart after a cover, reset, ROI change or interrupted step. */
public final class Pipeline61Check {
    private static void check(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
    }
    private static void polygon(float[] q){
        for(int i=0;i<8;i+=2){
            int j=(i+2)%8,k=(i+4)%8;
            float cross=(q[j]-q[i])*(q[k+1]-q[i+1])-(q[j+1]-q[i+1])*(q[k]-q[i]);
            check(cross>100,"reversed projected sticker grid");
        }
    }
    public static void main(String[] args){
        byte[] cube=RedCaseCheck.initial();
        Scan worker=new Scan(3),ui=new Scan(3),direct=new Scan(3);
        worker.follow=ui.follow=direct.follow=true;
        int nativePairs=0,widePairs=0;
        for(int i=0;i<240;i++){
            int g=i%24,e=i/24%4;
            int[] p=i<192?FlankCheck.frame(cube,g,e,i<96?45:25,3):
                i<210?new int[240*320]:SightCheck.frame(cube,18);
            long t=1000+i*60L;
            worker.push(p,240,320,.5f,.5f,.68f,t);
            Flank cached=worker.edge<0?worker.wide(p):null;
            if(i==220){direct.reset();ui.reset();}
            float cx=i>230?.4f:.5f,frac=i>230?.54f:.68f;
            direct.push(p,240,320,cx,.5f,frac,t);
            ui.push(p,240,320,cx,.5f,frac,t,worker);
            check(Arrays.equals(ui.measurements,direct.measurements)&&Arrays.equals(ui.cells,direct.cells),
                "camera handoff drift");
            check(ui.streak==direct.streak&&ui.ready==direct.ready&&ui.stable==direct.stable,"stale history");
            if(i==220)check(!ui.stable&&worker.stable,"worker history leaked");
            if(ui.edge>=0){
                nativePairs++;
                polygon(ui.quad);polygon(ui.sideQuad);
                check(ui.tilt>.15f&&ui.tilt<1.42f,"native incline");
                int side=ui.edge;
                for(int k=0;k<2;k++){
                    int a=((side+k)&3)*2,b=((side+3-k)&3)*2;
                    check(Math.hypot(ui.quad[a]-ui.sideQuad[b],ui.quad[a+1]-ui.sideQuad[b+1])<6,"crease");
                }
            }else if(i<=230){
                check(ui.wide(p)==cached,"recomputed UI geometry");
                if(cached!=null)widePairs++;
            }
        }
        check(nativePairs>0&&widePairs>0,"both geometry paths");
        System.out.println("PASS 240 frame handoffs including "+nativePairs+" native pairs and "+widePairs+" cached pairs");
    }
}
