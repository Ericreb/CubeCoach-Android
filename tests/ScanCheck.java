package dev.cubecoach.vision;
import java.util.*;
import java.nio.*;
import java.nio.file.*;
/** Replay actual preview pixels if provided. Never distribute private shots. */
public final class ScanCheck {
    static void check(boolean x){if(!x)throw new AssertionError();}
    static void check(boolean x,String msg){if(!x)throw new AssertionError(msg);}
    static final int[] SWATCH={0xced1d8,0xd11a30,0x11b956,0xffda12,0xf36318,0x1956da};
    static byte[] empty(int n){
        byte[] b=new byte[6*n*n];Arrays.fill(b,(byte)-1);
        if(n==3)for(int i=0;i<6;i++)b[i*9+4]=(byte)i;
        return b;
    }
    static int tint(int v,float bright,int noise){
        return Math.max(0,Math.min(255,Math.round((v&255)*bright)+noise));
    }
    static int[] make(byte[] samples,int n,int w,int h,Random rnd){
        int[] pix=new int[w*h];Arrays.fill(pix,0xff4a2820);
        int s=Math.round(Math.min(w,h)*(.64f+rnd.nextFloat()*.08f));
        int jx=rnd.nextInt(9)-4,jy=rnd.nextInt(9)-4;
        float tilt=rnd.nextFloat()*.14f-.07f;
        float brightness=.67f+rnd.nextFloat()*.37f;
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int a=x-w/2-jx,b=y-h/2-jy;
            float v=(b+a*tilt)*n/s+.5f*n,u=(a-b*tilt)*n/s+.5f*n;
            if(u<0||u>=n||v<0||v>=n)continue;
            int k=(int)v*n+(int)u;
            int rgb=SWATCH[samples[k]];
            int r=tint(rgb>>16,brightness,rnd.nextInt(11)-5);
            int g=tint(rgb>>8,brightness,rnd.nextInt(11)-5);
            int blue=tint(rgb,brightness,rnd.nextInt(11)-5);
            pix[y*w+x]=((u%1<.022||v%1<.022)?0xff101010:
                (u%1>.44&&u%1<.54&&v%1>.4&&v%1<.5)?0xfff9f9f9:0xff000000|(r<<16)|(g<<8)|blue);
        }
        return pix;
    }
    static void feed(Scan t,int[] pixels,int w,int h){
        for(int i=0;i<12;i++){
            t.push(pixels,w,h,.5f,.5f,.68f,2000+i*110);
            if(i<=2)check(!t.stable);
            if(i<=8)check(!t.ready);
        }
    }
    public static void main(String[] args)throws Exception{
        Random rng=new Random(2126);
        for(int n:new int[]{2,3}){
            int area=n*n,fullyAutomatic=0;
            for(int test=0;test<60;test++){
                byte[] original=Puzzle.mixed(n,rng),typed=empty(n);
                int w=test%2==0?320:240,h=76800/w;
                for(int f:Scan.ORDER){
                    byte[] expected=Arrays.copyOfRange(original,f*area,(f+1)*area);
                    Scan scan=new Scan(n);
                    int[] im=make(expected,n,w,h,rng);
                    feed(scan,im,w,h);
                    check(Arrays.equals(expected,scan.cells),Arrays.toString(expected)+" vs "+Arrays.toString(scan.cells));
                    int target=scan.target(n==2?f:2);
                    check(target==f&&scan.fits(typed,target));
                    if(scan.mayAutoSave(typed,target,null))fullyAutomatic++;
                    System.arraycopy(scan.cells,0,typed,area*target,area);
                    check(!scan.mayAutoSave(typed,target,null));
                    check(!scan.mayAutoSave(empty(n),target,scan.cells.clone()));
                }
                check(Arrays.equals(original,typed));
                int[] answer=Puzzle.solve(n,typed);
                for(int m:answer){check(m>=0);Puzzle.turn(n,typed,m);}
                check(Puzzle.complete(n,typed));
            }
            if(n==3){
                Scan near=new Scan(3);
                int[] glare=make(new byte[]{1,1,1,1,1,1,0,1,1},n,240,320,new Random(10));
                feed(near,glare,240,320);
                check(near.nearSolid&&!near.ready);
            }
            int[] flat=new int[76800];Arrays.fill(flat,0xffd81712);
            Scan a=new Scan(n);feed(a,flat,240,320);
            check(a.solid&&!a.ready&&a.stable);
            Arrays.fill(flat,0xff0b0b0b);
            a.push(flat,240,320,.5f,.5f,.68f,4500);check(!a.ready&&!a.stable&&a.seen==0);
            System.out.println("PASS "+n+"x"+n+": 360 synthetic faces and 60 six-face solves, auto-gate allows "+fullyAutomatic+" of 360 individually");
        }
        if(args.length==0)return;
        byte[] raw=Files.readAllBytes(Paths.get(args[0]));check(raw.length==240*320*4);
        int[] frame=new int[76800];ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(frame);
        byte[] expected={4,2,1,0,1,1,2,4,0};
        int ok=0;
        for(int x=-8;x<=8;x+=4)for(int y=-8;y<=8;y+=4){
            Scan s=new Scan(3);
            for(int i=0;i<12;i++)s.push(frame,240,320,.5f+x/240f,.5f+y/320f,.68f,2000+i*110);
            if(Arrays.equals(expected,s.cells))ok++;
            if(x==0&&y==0){
                check(s.target(2)==1&&s.mayAutoSave(empty(3),1,null)&&Arrays.equals(expected,s.cells));
                System.out.println("PASS real frame, red center routes to R; URFDLB codes "+Arrays.toString(s.cells));
            }
        }
        System.out.println("Real frame with small grid offsets: "+ok+"/25 exact reads");
    }
}
