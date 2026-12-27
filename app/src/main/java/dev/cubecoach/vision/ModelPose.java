package dev.cubecoach.vision;

import static dev.cubecoach.vision.LiveGeometry.*;

/**
 * Display-only resampling between asynchronous camera observations. Time is
 * monotonic nanoseconds. All scratch space is local to one model; an interpolated
 * pose is never used as a measured grip or as evidence of a puzzle move.
 */
final class ModelPose {
    private final float[] prior=new float[4],latest=new float[4],next=new float[4];
    private final float[] current=new float[4],goal=new float[4],matrix=new float[9];
    private long sampled=-1,drawn=-1;
    private float lead,spacing,previousStep;
    private boolean running;

    void reset(){
        sampled=drawn=-1;
        running=false;
        lead=spacing=previousStep=0;
    }
    private static float millis(long dt){return dt*.000001f;}
    /** Squared chord distance on the shorter quaternion arc. */
    private static float distance(float[] a,float[] b){
        float d=0;
        for(int i=0;i<4;i++){float u=a[i]-b[i];d+=u*u;}
        return Math.min(d,Math.max(0,4-d));
    }
    void sample(float[] rotation,long now){
        quaternion(rotation,next);
        if(sampled<0||now<sampled){
            reset();
            System.arraycopy(next,0,current,0,4);
            System.arraycopy(next,0,latest,0,4);
            System.arraycopy(next,0,prior,0,4);
            sampled=drawn=now;
            return;
        }
        // Select the continuous quaternion sign, including 180-degree wraps.
        float dot=0;
        for(int k=0;k<4;k++)dot+=latest[k]*next[k];
        if(dot<0)for(int k=0;k<4;k++)next[k]=-next[k];
        spacing=millis(now-sampled);
        float step=distance(next,latest);
        float aligned=0;
        for(int k=0;k<4;k++)aligned+=(latest[k]-prior[k])*(next[k]-latest[k]);
        // Only borrow velocity from consistent small changes, never a grip
        // jump, a reversal, duplicated frames or a camera gap. Limit angular
        // extrapolation to 6 degrees and time extrapolation to 32 ms.
        lead=0;
        if(spacing>=8&&spacing<=90&&step>.00004f&&step<.042f&&previousStep>0
                &&aligned>.72f*Math.sqrt(step*previousStep)){
            lead=Math.min(.90f,Math.min(32/spacing,.052f/(float)Math.sqrt(step)));
        }
        previousStep=spacing>=8&&spacing<=90&&step<.042f?step:0;
        System.arraycopy(latest,0,prior,0,4);
        System.arraycopy(next,0,latest,0,4);
        sampled=now;
        running=lead>0||distance(current,latest)>1.e-7f;
    }
    boolean frame(long now,float[] camera){
        if(sampled<0)return false;
        float dt=Math.max(0,millis(now-drawn));
        float age=Math.max(0,millis(now-sampled));
        drawn=now;
        if(!running){
            interpolate(latest,latest,0,camera);
            return false;
        }
        // Velocity compensation is brief and fades to the last observation
        // if tracking stops. No continued spinning through an occlusion.
        float amount=0;
        if(lead>0){
            float fade=Math.max(0,Math.min(1,2.2f-age/spacing));
            amount=Math.min(lead,.85f*(age+11)/spacing)*fade;
        }
        if(amount>0){
            interpolate(prior,latest,1+amount,matrix);
            quaternion(matrix,goal);
        }else System.arraycopy(latest,0,goal,0,4);
        float gap=distance(current,goal);
        if(gap<1.e-7f&&amount==0){
            System.arraycopy(latest,0,current,0,4);
            running=false;
            interpolate(latest,latest,0,camera);
            return false;
        }
        // A continuous-time response gives similar latency at 60 and 120 Hz.
        // Damp sub-degree noise more than sustained motion. Large changes
        // animate briefly and are interruptible by the very next observation.
        float tau=gap>.08f?25:gap<.0004f&&amount==0?28:14;
        if(dt>90)dt=16;
        float weight=1-(float)Math.exp(-dt/tau);
        interpolate(current,goal,weight,camera);
        quaternion(camera,current);
        return true;
    }
    boolean recent(long now){
        return sampled>=0&&now>=sampled&&now-sampled<300000000L;
    }

    /** One-second rolling count of actual model draws, never display refresh
     * rate, camera delivery rate or the number of invalidation requests. */
    static final class Meter {
        private static final long WINDOW=1000000000L;
        private final long[] times=new long[300];
        private int offset,count;
        private long start=-1,last=-1;
        void reset(){offset=count=0;start=last=-1;}
        private void trim(long now){
            while(count>0&&times[offset]<=now-WINDOW){
                offset=(offset+1)%times.length;count--;
            }
        }
        void draw(long now){
            if(last==now)return;
            if(now<last||last<0||now-last>WINDOW){reset();start=now;}
            last=now;
            trim(now);
            if(count==times.length){offset=(offset+1)%times.length;count--;}
            times[(offset+count)%times.length]=now;
            count++;
        }
        int fps(long now){
            if(start<0||now-start<WINDOW/2)return -1;
            trim(now);
            if(now-start>=WINDOW)return count;
            return (int)Math.round((count-1)*1.e9/(now-start));
        }
    }
}
