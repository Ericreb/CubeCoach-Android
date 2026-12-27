package dev.cubecoach.vision;
import java.io.*;
import java.nio.*;
import java.util.Locale;

/** Read 240x320 BGRA screen crops at 30 Hz. Treat the recorded overlays
 * as occlusions too. Not a measurement of camera FPS or phone latency. */
public final class Replay70 {
    public static void main(String[] args)throws Exception{
        byte[] bytes=new byte[240*320*4];int[] pixels=new int[240*320];
        IntBuffer raw=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
        Scan s=new Scan(3);s.follow=true;
        VisualPose v=new VisualPose();Optics o=new Optics();
        ScanPose sp=new ScanPose(3);byte[] blank=new byte[54];java.util.Arrays.fill(blank,(byte)-1);
        int from=(int)Math.round(Double.parseDouble(args[1])*30),to=(int)Math.round(Double.parseDouble(args[2])*30);
        int[] counts=new int[5];int base=0,loss=0,maxLoss=0,oldLost=0,oldMax=0;
        long start=System.nanoTime();
        try(RandomAccessFile video=new RandomAccessFile(args[0],"r")){
            video.seek((long)from*bytes.length);
            for(int i=from;i<to;i++){
                long t=i*1000L/30;
                video.readFully(bytes);raw.rewind();raw.get(pixels);
                s.push(pixels,240,320,.5f,.5f,.68f,t);
                Flank f=s.edge<0?s.wide(pixels):null;
                o.read(pixels,s,f,t);
                byte[] a=f==null?s.cells:f.front,b=f==null?s.neighbor:f.cells;
                int e=f==null?s.edge:f.edge,g=-1;
                float roll=f==null?s.roll:f.roll,tilt=f==null?s.tilt:f.tilt;
                if(e>=0&&Witness.seen(a)>=6&&Witness.seen(b)>=3)g=Witness.pose(a[4],b[4],e);
                else if(s.located&&s.quality>=8&&s.cells[4]>=0){
                    g=4*s.cells[4]+ScanPose.predict(sp.face,sp.turns,s.cells[4]);
                    sp.update(s,blank,s.cells[4]);
                }
                if(g>=0){base++;oldLost=0;}else oldMax=Math.max(oldMax,++oldLost);
                boolean measured=v.update(o,g,roll,e,tilt,false,t);
                if(measured)loss=0;else maxLoss=Math.max(maxLoss,++loss);
                counts[v.source]++;
                if(args.length>3&&i%Integer.parseInt(args[3])==0)System.out.printf(Locale.US,
                    "%.2f grid=%d q=%d g=%d src=%s pts=%d face=%d tilt=%.1f line=%.2f,%.2f %s%n",
                    i/30.,s.evidence,s.quality,g,v.name(),o.points,v.grip<0?-1:v.grip/4,v.degrees,o.lines[0],o.lines[1],
                    o.ridge==null?"":"ridge "+o.ridge.front+"+"+o.ridge.side);
            }
        }
        System.out.printf(Locale.US,"%.1f–%.1f s / %d frames. Grid or pair input=%d, fused=%d, longest gap %d -> %d. lost/grid/pair/fold/flow %s, runtime %.1f s%n",from/30.,to/30.,to-from,base,to-from-counts[0],oldMax,maxLoss,java.util.Arrays.toString(counts),(System.nanoTime()-start)/1e9);
    }
}
