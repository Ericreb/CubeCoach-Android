package dev.cubecoach.vision;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.Locale;
import static dev.cubecoach.vision.SightCheck.check;

/**
 * Optional offline follow regression from the 0.11 phone recording. Media
 * stays local. Each input is six seconds of 240x320 BGRA at 60 fps from a
 * 1080x2340 capture. For T = 36, 51, 62, 83, transcode with
 * ffmpeg -ss T -i clip.mp4 -t 6 -vf fps=60,crop=1080:1440:0:484,scale=240:320:flags=area
 *        -f rawvideo -pix_fmt bgra T.bgra
 * Pass the containing directory as the first argument, optionally --trace.
 * The AR overlays obscure the initial face. Only the starting lock is
 * synthetic. All motion, occlusion, tilt and final votes use the recorded
 * pixels, including any residual overlay. This is not raw camera footage.
 */
public final class Replay12 {
    // Reverse the 19 confirmed layer moves, preserving the current grip
    // separately. Move 18 was originally offered as F2, later executed as D2.
    private static final int[] PLAN={10,13,11,12,6,16,11,8,4,8,5,11,7,4,9,4,10,16,11};
    private static final int W=240,H=320;
    // -Dphase=0 or 1 selects alternating frames from the motion window.
    // Keep the same seeded initial grip. Report misses at this lower rate
    // but enforce the same rejection of early or duplicate acceptance.
    private static final int PHASE=Integer.getInteger("phase",-1);
    private final Guidance ui=new Guidance();
    private final Scan scan=new Scan(3);
    private final Optics optics=new Optics();
    private final Follow f;
    private final Sight b;
    private int top=-1,repeats,shown=-1,accepted=-1,switched=-1;
    private int restored=-1,previews,midpoints;
    private final boolean verbose;

    private static String grid(byte[] cells) {
        StringBuilder s=new StringBuilder();
        for(byte c:cells)s.append(c<0?'?':"WRGYOB".charAt(c));
        return s.toString();
    }

    private Replay12(int remaining,int grip,String initial,int cx,int cy,int span,
                     int start,boolean trace){
        verbose=trace;
        int index=PLAN.length-remaining;
        byte[] cube=Puzzle.clean(3);
        for(int i=PLAN.length-1;i>=index;i--)Puzzle.turn(3,cube,Puzzle.inverse(PLAN[i]));
        check(grid(SightCheck.view(cube,grip)).equals(initial),"incorrect reconstructed grip");
        b=Sight.start(3,cube,PLAN,index);
        f=new Follow(b);
        f.anchorGrip=grip;
        scan.follow=true;
        int[] seed=FlowCheck.frame(cube,grip/4,90*(grip&3),cx,cy,span);
        for(int i=30;i>0;i--)push(seed,start-Math.round(i*1000f/60),false);
        check(accepted<0&&switched<0&&shown==Grip.local(grip,b.move),"initial cue "+remaining+" got "+shown);
    }

    private void push(int[] pixels,int now,boolean real) {
        scan.push(pixels,W,H,.5f,.5f,.68f,now);
        Flank side=scan.edge<0?scan.wide(pixels):null;
        optics.read(pixels,scan,side,now);
        scan.optics=optics;
        int hint=scan.located&&scan.quality==9?SideHint.above(scan,pixels):-1;
        repeats=hint==top?repeats+1:1;top=hint;
        boolean hit=ui.frame(f,scan,pixels,repeats>=4?top:-1,now);
        if(real&&f.front.preview())previews++;
        if(real&&f.front.midpoint())midpoints++;
        if(hit){
            check(real&&accepted<0,"premature or repeated acceptance");
            accepted=now;
        }
        if(accepted<0) {
            shown=ui.present(f,scan,b.cue,b.pose,false,f.heldCue>=0&&f.heldCue<15,now);
            if(real&&now>=85000&&shown==7&&restored<0)restored=now;
            if(switched<0&&ui.phase==Guidance.SWITCH)switched=now;
        }
        if(verbose&&real)System.out.printf(Locale.ROOT,
            "%d %d %d %d %d %d %3.0f %s %s %d %d %d %d %b %d %d %b %d %.2f %.2f%n",
            now,scan.quality,scan.evidence,scan.x+scan.side/2,scan.y+scan.side/2,scan.side,
            Math.toDegrees(scan.roll),grid(scan.cells),grid(f.partial.cells),f.partial.visible,
            f.movement,b.phase,b.pose,f.frontPending(),shown,ui.phase,hit,
            optics.points,Math.toDegrees(optics.delta[2]),optics.delta[6]);
    }

    private static void clip(File root,boolean trace,int second,int first,int last,
                             int left,int grip,String initial,int x,int y,int size,int earliest)throws Exception {
        Replay12 run=new Replay12(left,grip,initial,x,y,size,second*1000+Math.round(first*1000f/60),trace);
        byte[] bytes=new byte[4*W*H];
        IntBuffer pixels=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
        int[] frame=new int[W*H];
        try(DataInputStream d=new DataInputStream(new FileInputStream(new File(root,second+".bgra")))){
            for(int i=0;i<=last;i++){
                d.readFully(bytes);
                if(i<first||PHASE>=0&&(i-first)%2!=PHASE)continue;
                pixels.rewind();
                pixels.get(frame);
                run.push(frame,second*1000+Math.round(i*1000f/60),true);
            }
        }
        check(run.accepted<0||earliest>0&&run.accepted>=earliest,"false advance at "+run.accepted);
        if(PHASE<0&&(second==36||second==51)){
            check(run.accepted>0&&run.switched<0,"expected direct confirmation at "+second);
            check(run.previews>0,"expected a layer preview at "+second);
        }
        if(PHASE<0&&second==83)check(run.restored>=85000&&run.switched<0&&run.accepted<0,
                "lost the original F2 cue on a tilt");
        System.out.printf("clip %d, left %d, accept_ms %d, pivot_ms %d, final cue %d, "+
            "restore_ms %d, preview_frames %d, midpoint_frames %d%n",
            second,left,run.accepted,run.switched,run.shown,run.restored,run.previews,run.midpoints);
    }

    public static void main(String[] args)throws Exception {
        check(PHASE>=-1&&PHASE<=1,"-Dphase must be 0 or 1");
        File root=new File(args[0]);
        boolean trace=args.length>1&&args[1].equals("--trace");
        if(trace)System.out.println("ms q evidence cx cy span roll grid partial visible motion phase pose pending cue ui hit flow_points flow_deg flow_conf");
        clip(root,trace,36,91,308,11,7,"OWWOROGOR",120,164,180,38750);
        clip(root,trace,51,48,235,8,14,"WYYWYYYWW",114,164,176,52700);
        clip(root,trace,62,96,301,6,7,"GOBORBORR",116,150,174,65000);
        clip(root,trace,83,49,230,2,23,"RBBRBBRBB",132,166,170,-1);
    }
}
