package dev.cubecoach.vision;

import java.util.Random;

/** Project a tilted, foreshortened side, including the edge-on seams.
 * This is a geometry regression, not a success rate on physical cameras. */
public final class SideHintCheck {
    private static final int[] COLOR={0xf0f0ee,0xe22037,0x19bf65,0xfcd122,0xe46415,0x214fcf};
    private static final int W=240,H=320,S=120;
    private static final int[] image=new int[W*H];
    private static void require(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static Scan make(int face,float roll){
        Scan s=new Scan(3);s.located=true;s.quality=9;
        s.side=S;s.w=W;s.h=H;s.roll=roll;s.x=(W-S)/2;s.y=(H-S)/2;
        s.cells[4]=(byte)face;
        return s;
    }
    private static int sticker(double u,double v,int color){
        double x=Math.max(Math.abs(u-Math.floor(u)-.5)-.37,0);
        double y=Math.max(Math.abs(v-Math.floor(v)-.5)-.37,0);
        return x*x+y*y>.012?0x11141c:COLOR[color];
    }
    private static void render(Scan scan,int edge,int center,int depth,double ratio,int mode){
        double angle=scan.roll+edge*Math.PI/2;
        double sin=Math.sin(angle),cos=Math.cos(angle);
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            double u=((x-W/2)*cos+(y-H/2)*sin)/S;
            double v=((x-W/2)*sin-(y-H/2)*cos)/S;
            double d=(v-.5)*S/depth;
            double width=1-(1-ratio)*d;
            int rgb=0x4f3228;
            if(mode==1)rgb=0xd69570;
            if(mode==2)rgb=0x2961de;
            if(mode==3)rgb=(x%15==0||y%15==0)?0x202020:0xd69570;
            if(mode==4)rgb=(int)(d*3)%2==0?0xd69570:0x24ce71;
            if(mode==5)rgb=((x+y)%3==0)?0x152209:0xeeeeee;
            if(mode==6)rgb=(x%40==20||y%10==0)?0x111111:0xd32117;
            if(mode==7)rgb=((x+20)/40+y/10)%2==0?0x1acc1d:0x205ada;
            if(Math.abs(u)<.5&&Math.abs(v)<.5){
                double a=(u+.5)*3,b=(.5-v)*3;
                int id=(int)b*3+(int)a;
                rgb=sticker(a,b,id==4?scan.cells[4]:(id+3)%6);
            }else if(mode==0&&d>=0&&d<1&&Math.abs(u)<width*.5){
                double a=(u/width+.5)*3,b=d*ratio/width*3;
                int id=(int)b*3+(int)a;
                rgb=sticker(a,b,id==4?center:id%6);
            }
            image[y*W+x]=rgb|0xff000000;
        }
    }
    private static int above(int front,int edge,int color){
        if(edge==0)return color;
        if(edge==2)return (color+3)%6;
        // Outward normal cross screen-right gives screen-up.
        for(int f=0;f<6;f++){
            int[] a=Puzzle.AX[front],b=Puzzle.AX[color],c=Puzzle.AX[f];
            int cross=c[0]*(a[1]*b[2]-a[2]*b[1])+c[1]*(a[2]*b[0]-a[0]*b[2])+c[2]*(a[0]*b[1]-a[1]*b[0]);
            if(cross==(edge==1?1:-1))return f;
        }
        return -1;
    }
    // Inverse pinhole projection. The same camera ray intersects the
    // pitched front and upper planes. A large pitch can lose the front
    // detector altogether, while a small one hides the side stickers.
    private static int pitched(){
        int count=0;
        for(int i=0;i<96;i++){
            int front=i%6,center=(front+1)%6;
            Scan scan=make(front,(float)Math.toRadians(i%31-15));
            double pitch=Math.toRadians(16+i%9);
            double c=Math.cos(pitch),s=Math.sin(pitch),ca=Math.cos(scan.roll),sa=Math.sin(scan.roll);
            double distance=2.5+(i%5)*.11;
            for(int j=0;j<image.length;j++){
                double px=j%W-W*.5,py=H*.5-j/W;
                double u=(ca*px-sa*py)/300,v=(sa*px+ca*py)/300;
                double plane=(distance*c-.5)/(c+s*v),top=(distance*s-.5)/(s-c*v);
                int rgb=0x4f3228;
                double a=u*plane+.5,b=c*v*plane+s*(distance-plane)+.5;
                if(a>=0&&a<1&&b>=0&&b<1){
                    a*=3;b*=3;
                    int id=(int)b*3+(int)a;
                    rgb=sticker(a,b,id==4?front:(id+3)%6);
                }else{
                    a=u*top+.5;b=.5-(-s*v*top+c*(distance-top));
                    if(top>0&&a>=0&&a<1&&b>=0&&b<1){
                        a*=3;b*=3;
                        int id=(int)b*3+(int)a;
                        rgb=sticker(a,b,id==4?center:id%6);
                    }
                }
                image[j]=rgb|0xff000000;
            }
            scan.follow=true;
            scan.push(image,W,H,.5f,.5f,.68f,3000);
            int result=SideHint.above(scan,image);
            require(result<0||result==center,"Wrong side in pitched projection");
            if(result>=0)count++;
        }
        return count;
    }
    public static void main(String[] args){
        int seen=0,total=0,exact=0,tracked=0,rejected=0;
        Random random=new Random(510);
        for(int front=0;front<6;front++)for(int center=0;center<6;center++)if(front%3!=center%3){
            for(int e=0;e<4;e++)for(int i=0;i<6;i++){
                float roll=(float)(Math.PI*(i==0?0:random.nextDouble()*.4-.2));
                Scan scan=make(front,roll);
                render(scan,e,center,23+random.nextInt(17),.70+random.nextDouble()*.27,0);
                int expected=above(front,e,center);
                int hint=SideHint.above(scan,image);
                require(hint<0||hint==expected,"Wrong edge "+e+" front "+front+" center "+center);
                if(hint>=0)seen++;
                total++;
                scan.follow=true;
                scan.push(image,W,H,.5f,.5f,.68f,3000);
                if(!scan.located||scan.cells[4]!=front||Math.abs(scan.roll-roll)>.11)continue;
                tracked++;
                int live=SideHint.above(scan,image);
                if(live>=0){
                    require(live==expected,"Incorrect after front detection");
                    exact++;
                }
            }
        }
        for(int mode=1;mode<=8;mode++)for(int i=0;i<50;i++){
            Scan s=make(i%6,i<6?0:(float)(random.nextDouble()-.5));
            render(s,i%4,1,30,.73,mode);
            require(SideHint.above(s,image)<0,"Background mistaken for side "+mode);
            rejected++;
        }
        for(int f=0;f<6;f++){
            Scan s=make(f,0);
            render(s,1,f,30,.75,0);
            require(SideHint.above(s,image)<0,"Same center as front");
            render(s,1,(f+3)%6,30,.75,0);
            require(SideHint.above(s,image)<0,"Opposite face cannot be adjacent");
        }
        require(SideHint.above(new Scan(2),image)<0,"2x2 has no center");
        require(SideHint.above(make(0,0),new int[20])<0,"Truncated frame");
        int tilted=pitched();
        require(tilted>0,"No matches in pitched projection");
        System.out.println("3x3 side hints: "+seen+"/"+total+" synthetic projected strips, "+
                           exact+"/"+tracked+" with native front grid, "+tilted+"/96 pitched views, "+rejected+" backgrounds rejected");
        require(seen>total/2&&exact>total/3,"Too few valid side hints");
    }
}
