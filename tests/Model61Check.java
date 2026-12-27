package dev.cubecoach.vision;

import static dev.cubecoach.vision.LiveGeometry.*;

/** Display-side math only. A deterministic clock is NOT a device FPS test. */
public final class Model61Check {
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }
    private static void equal(float[] a,float[] b,String message){
        for(int i=0;i<a.length;i++)check(Math.abs(a[i]-b[i])<1.e-5f,message+" @"+i);
    }
    private static long time(int frame,int hz){return Math.round(frame*1.e9/hz);}
    private static float roll(float[] m){
        return (float)Math.toDegrees(Math.atan2(m[1],m[0]));
    }
    private static void handoff(){
        float[] a=new float[9],b=new float[9];
        for(int g=0;g<24;g++){
            observedBasis(g,.13f,-1,0,a);
            faceBasis(g/4,g&3,.13f,false,b);
            equal(a,b,"head on");
            // Quarter-turn disambiguation may change simultaneously with a
            // continuous roll wrapping at +45°/-45°.
            previewBasis(g,.7853982f,-1,0,a);
            previewBasis(4*(g/4)+((g+1)&3),-.7853982f,-1,0,b);
            equal(a,b,"quarter wrap");
            for(int edge=0;edge<4;edge++){
                int h=Witness.neighbor(g,edge);
                for(float deg:new float[]{0,12,24,34,43,45,47,70,90}){
                    float angle=(float)Math.toRadians(deg);
                    observedBasis(g,.09f,edge,angle,a);
                    observedBasis(h,.09f,(edge+2)%4,1.5707964f-angle,b);
                    equal(a,b,"physical swap "+g+" "+edge+" "+deg);
                    previewBasis(g,-.21f,edge,angle,a);
                    previewBasis(h,-.21f,(edge+2)%4,1.5707964f-angle,b);
                    equal(a,b,"preview swap "+g+" "+edge+" "+deg);
                    LiveGeometryCheck.rotation(a);
                }
            }
        }
    }
    private static void stream(int cameraHz,int displayHz){
        float[] m=new float[9],render=new float[9];
        ModelPose p=new ModelPose();
        ModelPose.Meter meter=new ModelPose.Meter();
        float prev=0,worst=0,maxStep=0;
        int next=0,between=0;
        for(int frame=0;frame<=displayHz;frame++){
            long now=time(frame,displayHz);
            boolean sample=false;
            while(time(next,cameraHz)<=now){
                long stamp=time(next,cameraHz);
                observedBasis(8,(float)Math.toRadians(90.0*next/cameraHz),-1,0,m);
                p.sample(m,stamp);next++;sample=true;
            }
            p.frame(now,render);
            meter.draw(now);
            float actual=roll(render),ideal=90f*frame/displayHz;
            check(actual>=prev-.05,"backwards motion "+actual+" "+prev);
            check(actual<=ideal+1.2f,"unbounded prediction "+actual+" vs "+ideal);
            worst=Math.max(worst,Math.abs(ideal-actual));
            maxStep=Math.max(maxStep,actual-prev);
            if(!sample&&actual>prev+.04f)between++;
            if(frame<displayHz/2)check(meter.fps(now)==-1,"invented warmup FPS");
            prev=actual;
            LiveGeometryCheck.rotation(render);
        }
        check(meter.fps(1000000000L)==displayHz,"actual draw count");
        check(meter.fps(2100000000L)==0,"stale FPS");
        check(worst<=90f/cameraHz+2.5f,"excessive lag "+worst);
        check(maxStep<90f/cameraHz+1.5f,"excessive snap "+maxStep);
        check(between>=Math.max(0,displayHz-cameraHz-12),"missing in-between draws: "+between);
        boolean moving=false;
        float largest=0;
        for(int j=1;j<=displayHz;j++){
            moving=p.frame(1000000000L+time(j,displayHz),render);
            largest=Math.max(largest,roll(render)-90);
        }
        check(!moving&&!p.recent(2000000000L),"animation never stopped");
        check(largest<=6.1f,"overshoot "+largest);
        equal(render,m,"stale orientation");
    }
    private static void jumps(){
        float[] a=new float[9],b=new float[9],out=new float[9];
        ModelPose p=new ModelPose();
        observedBasis(8,0,-1,0,a);
        observedBasis(8,1.5707964f,-1,0,b);
        p.sample(a,0);p.frame(0,out);
        p.sample(b,1000000L);
        for(int j=1;j<=8;j++){
            p.frame(time(j,60),out);
            check(roll(out)>=0&&roll(out)<=90.01,"jump beyond target");
        }
        check(roll(out)>88,"slow 90-degree regrip");
        p.sample(a,135000000L);
        p.frame(152000000L,out);
        check(roll(out)<65,"slow reversal");
        p.reset();
        p.sample(b,0);
        p.frame(0,out);equal(b,out,"fresh tracking");
        // Rendering a new camera sample faster than display refresh should
        // not overstate the actual count when a draw or two is dropped.
        ModelPose.Meter meter=new ModelPose.Meter();
        for(int i=0;i<=60;i++)if(i%3!=2)meter.draw(time(i,60));
        check(meter.fps(time(60,60))==40,"reported refresh rather than draws");
    }
    public static void main(String[] args){
        handoff();jumps();
        for(int display:new int[]{60,90,120})
            for(int camera:new int[]{15,24,30,60})stream(camera,display);
        System.out.println("PASS model: 864 crease swaps, 24 roll wraps, 12 simulated input/display rates, reversals, idle and draw counts");
    }
}
