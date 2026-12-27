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
    private float lead,spacing,previousStep,rate;
    private boolean running,wasMeasured;

    void reset(){
        sampled=drawn=-1;
        running=wasMeasured=false;
        lead=spacing=previousStep=rate=0;
    }
    private static float millis(long dt){return dt*.000001f;}
    /** Squared chord distance on the shorter quaternion arc. */
    private static float distance(float[] a,float[] b){
        float d=0;
        for(int i=0;i<4;i++){float u=a[i]-b[i];d+=u*u;}
        return Math.min(d,Math.max(0,4-d));
    }
    void sample(float[] rotation,long now){
        sample(rotation,now,true);
    }
    // Some observations have already been propagated by optical flow.
    // A second prediction on top of those would accelerate a false turn.
    void sample(float[] rotation,long now,boolean predict){
        quaternion(rotation,next);
        if(sampled<0||now<sampled){
            reset();
            System.arraycopy(next,0,current,0,4);
            System.arraycopy(next,0,latest,0,4);
            System.arraycopy(next,0,prior,0,4);
            sampled=drawn=now;
            wasMeasured=predict;
            return;
        }
        // Select the continuous quaternion sign, including 180-degree wraps.
        float dot=0;
        for(int k=0;k<4;k++)dot+=latest[k]*next[k];
        if(dot<0)for(int k=0;k<4;k++)next[k]=-next[k];
        float previousSpacing=spacing;
        spacing=millis(now-sampled);
        float step=distance(next,latest);
        float aligned=0;
        for(int k=0;k<4;k++)aligned+=(latest[k]-prior[k])*(next[k]-latest[k]);
        // Estimate speed over *two* independent camera intervals. Reject
        // inconsistent axes, reversals, regrips and gaps. Zooming and losing
        // the anchor must not trigger a new prediction on re-acquisition.
        lead=rate=0;
        boolean good=predict&&wasMeasured&&spacing>=8&&spacing<=90&&step<.042f;
        wasMeasured=predict;
        if(good&&step>.000034f&&previousStep>.000034f&&
                aligned>.68f*Math.sqrt(step*previousStep)){
            float pace=(float)Math.sqrt(previousStep/step)*spacing/previousSpacing;
            if(pace>=.40f&&pace<=2.5f){
                // Never predict farther than six degrees or 32 ms. Always
                // fall back to the measured endpoint when the feed stalls.
                rate=Math.min(1.12f,.5f+.5f*pace);
                lead=Math.min(1.06f,Math.min(32/spacing,.052f/(float)Math.sqrt(step)));
            }
        }
        previousStep=good?step:0;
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
            float fade=Math.max(0,Math.min(1,2.0f-age/spacing));
            // Compensate for the response of the display-side filter. dt
            // is the actual draw interval, independent of sensor cadence.
            float delay=Math.min(11,Math.max(1,(spacing>41?14:11)-dt*.45f));
            amount=Math.min(lead,rate*(age+delay)/spacing)*fade;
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
        float tau=gap>.08f?25:amount>0?(spacing>41?14:11):
                gap<.0004f?40:gap<.001f?19:9;
        if(dt>90)dt=16;
        float weight=1-(float)Math.exp(-dt/tau);
        interpolate(current,goal,weight,camera);
        quaternion(camera,current);
        return true;
    }
    boolean recent(long now){
        return sampled>=0&&now>=sampled&&now-sampled<300000000L;
    }

    /** Display-only layer motion in world coordinates. The input angle is
     * clockwise as seen looking at the face, not around a screen axis.
     * No anticipation here: a measured half-turn may pause or reverse. */
    static final class Layer {
        private final ModelPose rotation=new ModelPose();
        private final float[] target=new float[9];
        int face=-1;
        void clear(){face=-1;rotation.reset();}
        void sample(int f,float angle,long now){
            if(f!=face){rotation.reset();face=f;}
            int[] axis=Puzzle.AX[f];
            float c=(float)Math.cos(angle),s=-(float)Math.sin(angle);
            for(int i=0;i<3;i++){
                int j=(i+1)%3,k=(i+2)%3;
                target[3*i+i]=axis[i]==0?c:1;
                target[3*i+j]=-s*axis[k];target[3*i+k]=s*axis[j];
            }
            rotation.sample(target,now,false);
        }
        boolean frame(long now,float[] out){return rotation.frame(now,out);}
        boolean turns(int n,int f,int index){
            if(face<0)return false;
            int[] axis=Puzzle.AX[face];
            int m=n-1;
            return m*dot(axis,Puzzle.AX[f])+(2*(index%n)-m)*dot(axis,Puzzle.X[f])
                +(2*(index/n)-m)*dot(axis,Puzzle.Y[f])==m;
        }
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
