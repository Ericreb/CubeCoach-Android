package dev.cubecoach.vision;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Random;

/** Thin joints visible only at the rounded corners of a 3x3.
 * Optional files are private BGRA 240x320 red face replays. */
public final class SolidCaptureCheck {
    private static final int W=240,H=320;
    private static final int[] COLORS={0xeff1f2,0xc21631,0x12bf58,0xffd81a,0xf36513,0x0d56c6};
    private static void require(boolean ok,String reason){
        if(!ok)throw new AssertionError(reason);
    }
    private static byte[] state(int f,boolean last){
        byte[] data=Puzzle.clean(3);
        for(int i=0;i<54;i++)if(i%9!=4&&(!last||i/9==f))data[i]=-1;
        return data;
    }
    private static int[] image(int f,int angle,int joints){
        int[] p=new int[W*H];
        double c=Math.cos(Math.toRadians(angle)),s=Math.sin(Math.toRadians(angle));
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            double u=(x-125)*c+(y-156)*s,v=(y-156)*c-(x-125)*s;
            double a=Math.abs(u)-30,b=Math.abs(v)-30;
            boolean visible=(joints&(1<<((u>0?1:0)+(v>0?2:0))))!=0;
            boolean gap=visible&&a*a+b*b<38;
            int color=gap?0x161214:Math.max(Math.abs(u),Math.abs(v))<90?COLORS[f]:0x392b26;
            p[y*W+x]=0xff000000|color;
        }
        return p;
    }
    private static Scan read(int[] pixels){
        Scan scan=new Scan(3);scan.follow=true;
        for(int t=0;t<4;t++)scan.push(pixels,W,H,.5f,.5f,.68f,2000+t*100);
        return scan;
    }
    private static void test(int[] pixels,int f,boolean all,boolean finalOnly){
        Scan scan=read(pixels);
        require(scan.stable&&scan.solid&&scan.cells[4]==f,"expected a stable solid observation");
        SolidCapture gate=new SolidCapture();
        require(gate.structured(scan,pixels)==all,"strict shape "+f);
        for(boolean last:new boolean[]{false,true}){
            gate.reset();
            byte[] data=state(f,last);
            for(int t=0;t<=10;t++){
                boolean ok=gate.push(scan,pixels,data,f,null,3000+t*100);
                boolean wanted=(all||last&&finalOnly)&&t>=(last?5:8);
                require(ok==wanted,"color "+f+" last "+last+" time "+t);
            }
            require(!gate.push(scan,pixels,data,f,scan.cells.clone(),4200),"accepted duplicate");
            data[f*9]=(byte)f;
            require(!gate.push(scan,pixels,data,f,null,4300)&&!gate.watching(),"overwrote manual input");
        }
    }

    private static void transitions(){
        int[] red=image(1,0,15);
        Scan s=read(red);
        SolidCapture gate=new SolidCapture();
        byte[] data=state(1,true);
        for(int t=0;t<=4;t++)require(!gate.push(s,red,data,1,null,2000+t*100),"early");
        data[0]=1;
        require(!gate.push(s,red,data,1,null,2500)&&!gate.watching(),"count conflict");
        data[0]=0;
        for(int t=0;t<=4;t++)require(!gate.push(s,red,data,1,null,2600+t*100),"stale evidence");
        require(!gate.push(s,red,data,1,null,4000),"long pause");
        s.follow=false;
        require(!gate.push(s,red,data,1,null,4100)&&!gate.watching(),"manual guide");
        s.follow=true;s.oblique=true;
        require(!gate.structured(s,red)&&!gate.push(s,red,data,1,null,4200),"oblique view");
    }

    private static void textures(){
        Random r=new Random(2341);
        int[] px=new int[W*H];
        byte[] data=state(1,true);
        SolidCapture gate=new SolidCapture();
        for(int pattern=0;pattern<7;pattern++)for(int t=0;t<70;t++){
            int gap=6+r.nextInt(14),cx=r.nextInt(gap),cy=r.nextInt(gap),amp=16+r.nextInt(28);
            for(int y=0;y<H;y++)for(int x=0;x<W;x++){
                int a=x+cx,b=y+cy;
                boolean line=a%gap==0||b%gap==0;
                int delta=0;
                switch(pattern){
                    case 0:delta=r.nextInt(2*amp)-amp;break;
                    case 1:delta=a%gap==0?-90:0;break;
                    case 2:delta=line?-90:0;break;
                    case 3:delta=Math.max(Math.abs(x-120),Math.abs(y-160))>79?-100:line?-90:0;break;
                    case 4:delta=r.nextInt(10)==0?-90:0;break;
                    case 5:delta=(a/gap+b/gap)%2>0?-70:0;break;
                    case 6:delta=Math.abs(Math.cos(a*3.14/gap)+Math.cos(b*3.14/gap))>1.4?-66:0;break;
                }
                px[y*W+x]=0xff00100f|((200+delta)<<16);
            }
            Scan s=new Scan(3);s.follow=true;s.push(px,W,H,.5f,.5f,.68f,5000);
            gate.push(s,px,data,1,null,5000);
            require(!gate.watching()&&!gate.structured(s,px),"texture "+pattern+"-"+t);
        }
    }

    public static void main(String[] args)throws Exception{
        for(int f=0;f<6;f++){
            for(int a:new int[]{-5,0,5})test(image(f,a,15),f,true,false);
            test(image(f,0,5),f,false,true);
            test(image(f,0,0),f,false,false);
            int[] field=new int[W*H];Arrays.fill(field,0xff000000|COLORS[f]);
            test(field,f,false,false);
        }
        transitions();textures();
        System.out.println("PASS 18 rounded faces, 6 two-junction last faces, 12 flat objects, 490 textures, stale/duplicate/conflict/manual/oblique guards");
        for(String path:args){
            int[] frame=new int[W*H];
            ByteBuffer.wrap(Files.readAllBytes(Paths.get(path))).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(frame);
            test(frame,1,true,false);
            System.out.println("PASS first and last solid red "+path);
        }
    }
}
