package dev.cubecoach.vision;

import java.util.Arrays;
import java.util.Locale;
import java.util.Random;
import static dev.cubecoach.vision.LiveGeometry.*;
import static dev.cubecoach.vision.LiveGeometryCheck.*;
import static dev.cubecoach.vision.Puzzle.*;

/** Deterministic display tests. The clock is simulated, not a phone FPS benchmark. */
public final class Pose12Check {
    private static long tick(int frame,int hz){return Math.round(frame*1e9/hz);}
    private static double roll(float[] m){return Math.toDegrees(Math.atan2(m[1],m[0]));}

    // Rotate each sticker's center and normal as drawn. Compare the resulting
    // permutation to the independent native engine, including the four strips.
    private static void layers(){
        ModelPose.Layer layer=new ModelPose.Layer();
        float[] spin=new float[9],tmp=new float[3];
        for(int n:new int[]{2,3})for(int move=0;move<18;move++){
            layer.clear();
            float angle=(float)(Math.PI/2*(move%3==2?-1:move%3+1));
            layer.sample(move/3,angle,0);layer.frame(0,spin);rotation(spin);
            int m=n-1,count=0;
            byte[] ids=new byte[6*n*n];
            for(int i=0;i<ids.length;i++)ids[i]=(byte)i;
            turn(n,ids,move);
            for(int i=0;i<ids.length;i++){
                int f=i/(n*n),cell=i%(n*n);
                if(!layer.turns(n,f,cell)){check(ids[i]==i);continue;}
                count++;
                int[] a=AX[f];
                transform(spin,a[0],a[1],a[2],tmp);
                int side=0;
                while(side<6&&dotNormal(tmp,AX[side])<.99f)side++;
                check(side<6);
                for(int k=0;k<3;k++)tmp[k]=m*a[k]+(2*(cell%n)-m)*X[f][k]+(2*(cell/n)-m)*Y[f][k];
                transform(spin,tmp[0],tmp[1],tmp[2],tmp);
                int col=Math.round((dotNormal(tmp,X[side])+m)/2);
                int row=Math.round((dotNormal(tmp,Y[side])+m)/2);
                check(ids[side*n*n+row*n+col]==i);
            }
            check(count==n*n+4*n);
        }
        layer.clear();
        check(!layer.turns(3,2,0));
        // Measured front rotation pauses before 90 degrees, then reverses.
        // Rendering must never continue the operation for the user.
        double prev=0;
        for(int k=0;k<160;k++){
            if(k<=10&&k%2==0)layer.sample(2,(float)Math.toRadians(7*k),tick(k,120));
            if(k==80)layer.sample(2,0,tick(k,120));
            layer.frame(tick(k,120),spin);rotation(spin);
            double angle=roll(spin);
            check(angle>=-.01&&angle<=70.01);
            check(k<80?angle>=prev-.01:angle<=prev+.01);
            if(k==79)check(angle>69.95);
            prev=angle;
        }
        check(prev<.05);
    }
    private static float dotNormal(float[] v,int[] n){
        return v[0]*n[0]+v[1]*n[1]+v[2]*n[2];
    }

    private static void noiseAndLoss(){
        ModelPose display=new ModelPose();
        float[] input=new float[9],out=new float[9];
        Random noise=new Random(1201);
        double err=0;
        for(int frame=0;frame<1200;frame++){
            long now=tick(frame,120);
            if(frame%2==0){
                observedBasis(8,(float)Math.toRadians(.45*noise.nextGaussian()),-1,0,input);
                display.sample(input,now);
            }
            display.frame(now,out);
            err+=roll(out)*roll(out);
        }
        double rms=Math.sqrt(err/1200);
        System.out.printf(Locale.US,"Simulated stationary roll, input sigma 0.45 deg, displayed RMS %.3f deg%n",rms);
        check(rms<.32);
        // Flow-only updates should never get a second velocity prediction.
        display.reset();
        for(int k=0;k<120;k++){
            long now=tick(k,120);
            if(k<=20&&k%2==0){
                observedBasis(8,(float)Math.toRadians(2*k),-1,0,input);
                display.sample(input,now,k<20);
            }
            display.frame(now,out);
            check(roll(out)<=40.01);
        }
        check(!display.recent(tick(120,120))&&Math.abs(roll(out)-40)<.01);
    }

    // Four directions, each with one finger-sized mask during the crossover.
    // Use pixels all the way through the actual native + Java display path.
    private static void sweep(int speed){
        int n=0,observed=0;
        double err=0;
        byte[] state=Replay80.initial();
        float[] out=new float[9],wanted=new float[9];
        for(int edge=0;edge<4;edge++){
            Scan scan=new Scan(3);scan.follow=true;
            VisualPose pose=new VisualPose();
            Optics optics=new Optics();
            ModelPose display=new ModelPose();
            for(int i=0;i<=120*90/speed;i++){
                long now=tick(i,120),ms=1000+now/1000000;
                float angle=(float)(speed*now/1e9),roll=(float)(6*Math.sin(angle*.08));
                if(i%2==0){
                    int[] pixels=FlankCheck.frame(state,8,edge,angle,roll);
                    if(angle>25&&angle<68)
                        for(int y=183;y<237;y++)Arrays.fill(pixels,y*240+56,y*240+98,0xffbc8366);
                    scan.push(pixels,240,320,.5f,.5f,.68f,ms);
                    Flank side=scan.edge<0?scan.wide(pixels):null;
                    optics.read(pixels,scan,side,ms);scan.optics=optics;
                    if(pose.registered(scan,pixels,state,side,ms)||pose.coast(optics,-1,0,-1,0,ms)){
                        display.sample(pose.basis,now,pose.canPredict());observed++;
                    }
                }
                display.frame(now,out);rotation(out);
                observedBasis(8,(float)Math.toRadians(roll),edge,(float)Math.toRadians(angle),wanted);
                double diff=Registration80Check.error(out,wanted);
                err+=diff*diff;n++;
            }
        }
        double rms=Math.sqrt(err/n);
        System.out.printf(Locale.US,"Simulated turns %d deg/s, camera 60 Hz, display 120 Hz, %d frames, RMS %.2f deg%n",speed,n,rms);
        check(observed>=n*.43&&rms<(speed==180?4.85:6.8));
        check(Arrays.equals(state,Replay80.initial()));
    }
    public static void main(String[] args){
        layers();noiseAndLoss();sweep(180);sweep(270);
        System.out.println("PASS 36 layer permutations, pause/reversal, static noise, loss and masked camera sweeps");
    }
}
