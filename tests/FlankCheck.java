package dev.cubecoach.vision;
import java.util.*;

/** Inverse pinhole rendering of a whole 3x3. The two faces share a real
 * edge and use exactly the same camera, including their varying depths. */
public final class FlankCheck {
    private static final int[] COLORS={0xf0f0ee,0xe22037,0x19bf65,0xfcd122,0xe46415,0x214fcf};
    private static final int W=240,H=320;
    private static final int[][] NEAR={{5,1,2,4},{0,5,3,2},{0,1,3,4},{2,1,5,4},{0,2,3,5},{0,4,3,1}};
    static int neighbor(int grip,int edge){
        int main=grip/4;
        int other=NEAR[main][(edge-grip)&3];
        for(int r=0;r<4;r++)if(NEAR[other][(edge+2-r)&3]==main)return 4*other+r;
        throw new AssertionError("invalid neighbor");
    }
    private static int rotate(int j,int r){
        for(int i=0;i<(r&3);i++)j=(j%3)*3+2-j/3;
        return j;
    }
    static byte[] grid(byte[] s,int g){
        byte[] b=new byte[9];
        for(int i=0;i<9;i++)b[rotate(i,g)]=s[9*(g/4)+i];
        return b;
    }
    private static int sticker(byte[] cells,double a,double b,int edge,boolean dark){
        double x=Math.max(Math.abs((a-(int)a)-.5)-.37,0);
        double y=Math.max(Math.abs((b-(int)b)-.5)-.37,0);
        if(x*x+y*y>.013)return 0x13161c;
        int rgb=COLORS[cells[rotate(3*(int)b+(int)a,edge)]];
        return dark?((rgb&0xfcfcfc)>>>2)*3:rgb;
    }
    static int[] frame(byte[] cube,int grip,int edge,float tilt,float roll){
        return render(cube,grip,edge,tilt,roll,2.85,313,0,0,0);
    }
    static int[] render(byte[] cube,int grip,int edge,float tilt,float roll,
            double distance,double focal,int ox,int oy,int mode){
        int[] result=new int[W*H];
        byte[] a=grid(cube,grip),b=grid(cube,neighbor(grip,edge));
        double angle=Math.toRadians(roll+90*edge);
        double c=Math.cos(Math.toRadians(tilt)),s=Math.sin(Math.toRadians(tilt));
        double tx=Math.cos(angle),ty=Math.sin(angle);
        for(int j=0;j<H;j++)for(int i=0;i<W;i++){
            double x=(i-W*.5-ox),y=(j-H*.5-oy);
            double u=(tx*x+ty*y)/focal,v=(ty*x-tx*y)/focal;
            double p=(distance*c-.5)/(c+s*v),q=(distance*s-.5)/(s-c*v);
            double col=(u*p+.5)*3,row=(.5-(c*v*p+s*(distance-p)))*3;
            int ink=0x49352a;
            if(mode==1)ink=0x2054c4;
            if(mode==2)ink=0xd69570;
            if(mode==3)ink=(i%12<2||j%15<1)?0x232326:0xd4987a;
            if(mode==4)ink=(i/18+j/18)%2==0?0x1acc1d:0x205ada;
            if(mode==5)ink=(i%40<2||j%11<2)?0x111111:0xd32117;
            if(mode==6)ink=(i/36+j/11)%2==0?0x1acc1d:0x205ada;
            if(mode==7)ink=(i+j)%3==0?0x152209:0xeeeeee;
            if(mode==8)ink=0xffffff;
            if(col>=0&&col<3&&row>=0&&row<3)ink=sticker(a,col,row,edge,false);
            else if(mode==0&&q>0&&distance*s>.5){
                col=(u*q+.5)*3;row=(.5-s*v*q+c*(distance-q))*3;
                if(col>=0&&col<3&&row>=0&&row<3)ink=sticker(b,col,row,edge,true);
            }
            result[i+j*W]=ink|0xff000000;
        }
        return result;
    }
    static Scan scan(int[] pixels){
        Scan s=new Scan(3);s.follow=true;
        s.push(pixels,W,H,.5f,.5f,.68f,1000);
        return s;
    }
    private static void check(boolean ok,String label){
        if(!ok)throw new AssertionError(label);
    }
    private static boolean verify(Flank f,byte[] cube,int grip,int edge){
        if(f==null)return false;
        check(f.edge==edge,"wrong shared edge");
        byte[] main=grid(cube,grip),side=grid(cube,neighbor(grip,edge));
        int n=0,m=0;
        for(int i=0;i<9;i++){
            if(f.front[i]>=0){check(f.front[i]==main[i],"front cell "+i);n++;}
            if(f.cells[i]>=0){check(f.cells[i]==side[i],"side cell "+i);m++;}
        }
        check(f.front[4]>=0&&f.cells[4]>=0&&n>=8&&m>=7&&m==f.count,"sparse grids");
        return true;
    }
    // 3x3 Gaussian blur and a little independent noise, before classification.
    private static int[] blur(int[] pixels,Random rng){
        int[] out=pixels.clone();
        for(int y=1;y<H-1;y++)for(int x=1;x<W-1;x++){
            int rgb=0xff000000,k=x+y*W;
            for(int c=0;c<=16;c+=8){
                int v=0;
                for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++)
                    v+=((pixels[k+i+j*W]>>c)&255)*(i==0?2:1)*(j==0?2:1);
                rgb|=Math.max(0,Math.min(255,v/16+rng.nextInt(15)-7))<<c;
            }
            out[k]=rgb;
        }
        return out;
    }
    public static void main(String[] args){
        Random rng=new Random(60044);
        byte[] field=RedCaseCheck.initial(),solved=new byte[54];
        for(int i=0;i<54;i++)solved[i]=(byte)(i/9);

        // Exercise the actual JNI estimate including the cases in which
        // one square finder spans both planes or misses the whole cube.
        int read=0;
        for(int g=0;g<24;g++)for(int edge=0;edge<4;edge++){
            int[] pixels=frame(field,g,edge,27,3);
            Scan s=scan(pixels);
            Flank f=Flank.read(s,pixels);
            if(verify(f,field,g,edge))read++;
            check(Flank.read(s,pixels,edge^2)==null,"opposite edge");
        }
        check(read>=88,"two-plane reads "+read);

        // Test the pixel-only path. No roll and no usable square provided.
        Scan lost=new Scan(3);lost.w=W;lost.h=H;
        int random=0,soft=0;
        for(int i=0;i<128;i++){
            byte[] state=i%4==0?solved:Puzzle.mixed(3,rng);
            int grip=rng.nextInt(24),edge=i%4;
            int[] pixels=render(state,grip,edge,25+rng.nextInt(8),rng.nextInt(23)-11,
                    2.5+rng.nextDouble(),320,rng.nextInt(39)-19,rng.nextInt(47)-23,0);
            if(verify(Flank.read(lost,pixels),state,grip,edge))random++;
            if(verify(Flank.read(lost,blur(pixels,rng)),state,grip,edge))soft++;
        }
        check(random>=108&&soft>=70,"coverage "+random+"/"+soft);
        for(int mode=1;mode<=8;mode++)for(int edge=0;edge<4;edge++){
            for(int tilt:new int[]{0,27}){
                int[] p=render(field,20,edge,tilt,0,2.85,313,0,0,mode);
                check(Flank.read(lost,p)==null,"false neighbor on background "+mode);
            }
        }
        for(int edge=0;edge<4;edge++)for(int tilt:new int[]{0,10,14,41,44}){
            int[] p=frame(field,edge*4,edge,tilt,-6);
            check(Flank.read(lost,p)==null,"unreliable tilt "+tilt);
        }
        int[] p=new int[W*H];
        check(Flank.read(lost,p)==null,"empty");
        Arrays.fill(p,0xffe31b1b);
        check(Flank.read(lost,p)==null,"uniform");
        for(int i=0;i<p.length;i++)p[i]=rng.nextInt();
        check(Flank.read(lost,p)==null,"noise");
        System.out.println("Flank 27 deg "+read+"/96, varied "+random+
                "/128, blurred "+soft+"/128, 87 negative frames");
    }
}
