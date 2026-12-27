package dev.cubecoach.vision;

import java.io.*;
import java.nio.*;
import java.util.Locale;

/** Optional offline regression for a known static scramble. Input: screen
 * preview crop, 240x320 BGRA at 30 Hz, with t=0 of file at 33.5s in the
 * field recording. Camera UI (including arrow) remains an occlusion.
 * No recording or camera access is required for the other tests. */
public final class Replay80 {
    static byte[] initial(){
        String colors="BGBBWRWRG"+"RWRYRGGGR"+"RYYBGOBYO"+"WGYWYRGOB"+"OWGYORWOO"+"YOYWBBWBO";
        byte[] state=new byte[54];
        for(int i=0;i<54;i++)state[i]=(byte)"WRGYOB".indexOf(colors.charAt(i));
        if(Puzzle.check(3,state)!=0)throw new AssertionError("scramble");
        return state;
    }
    static int face(float[] b){
        int pick=-1;float high=0;
        for(int f=0;f<6;f++){
            int[] n=Puzzle.AX[f];float a=n[0]*b[6]+n[1]*b[7]+n[2]*b[8];
            if(a>high){high=a;pick=f;}
        }
        return pick;
    }
    public static void main(String[] args)throws Exception{
        byte[] bytes=new byte[240*320*4];int[] pixels=new int[240*320];
        IntBuffer raw=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
        Scan s=new Scan(3);s.follow=true;
        VisualPose v=new VisualPose();Optics o=new Optics();byte[] state=initial();
        int[] counts=new int[6],correct=new int[3],total=new int[3];
        int issued=0,accepted=0,masked=0;
        Sight sight=new Sight(3,state,3);
        Follow follow=new Follow(sight);PlaneCue cue=new PlaneCue();int supplement=0;
        long elapsed=0;
        try(RandomAccessFile video=new RandomAccessFile(args[0],"r")){
            int frames=(int)(video.length()/bytes.length);
            for(int i=0;i<frames;i++){
                long t=33500+i*1000L/30;
                video.readFully(bytes);raw.rewind();raw.get(pixels);
                s.push(pixels,240,320,.5f,.5f,.68f,t);
                Flank f=s.edge<0?s.wide(pixels):null;
                o.read(pixels,s,f,t);s.optics=o;
                if(follow.frame(s,pixels,-1,t))accepted++;
                if(sight.cue>=0)issued++;
                if(follow.partial.active)masked++;
                long start=System.nanoTime();
                boolean seen=v.registered(s,pixels,state,f,t);
                elapsed+=System.nanoTime()-start;
                if(!seen){
                    int g=s.located?Grip.single(Grip.matches(3,state,s.cells)):-1;
                    seen=v.coast(o,g,s.roll,-1,0,t);
                }
                int arrow=cue.read(sight,v,pixels,s,t);
                if(arrow>=0&&sight.cue<0)supplement++;
                int actual=seen?face(v.basis):-1;
                counts[v.source]++;
                // These are coarse visibility constraints, not 6-DOF ground truth.
                // At the crossover either face can be dominant. Require blue on
                // the left and yellow on the right with both facing the camera.
                int window=t>=54500&&t<56600?0:t>=72700&&t<74100?1:t>=38900&&t<40300?2:-1;
                if(window>=0){
                    total[window]++;
                    float[] m=v.basis;
                    boolean right=window==0?actual==4:window==1?actual==3:
                        seen&&-m[8]>.34f&&-m[7]>.34f&&-m[2]<-.25f&&-m[1]>.25f;
                    if(right)correct[window]++;
                }
                if(args.length>1&&i%Integer.parseInt(args[1])==0)
                    System.out.printf(Locale.US,"%.3f %d %d %d %d %.1f %.2f %.0f %.0f %.0f %.0f %.0f %.0f %.0f%n",t*.001,s.located?s.cells[4]:-1,s.quality,actual,v.source,v.degrees,v.model.fit[12],v.model.fit[13],v.model.fit[14],v.model.fit[15],v.model.fit[16],v.model.fit[9],v.model.fit[10],v.model.fit[11]);
            }
            System.out.printf(Locale.US,"frames %d lost/grid/pair/ridge/flow/model %s local native+registration %.3f ms; orange/yellow/blue+yellow %s of %s. Guide frames %d partial frames %d extra display %d commits %d%n",frames,java.util.Arrays.toString(counts),elapsed/1e6/frames,java.util.Arrays.toString(correct),java.util.Arrays.toString(total),issued,masked,supplement,accepted);
            if(accepted!=0)throw new AssertionError("whole-cube motion advanced a step");
        }
    }
}
