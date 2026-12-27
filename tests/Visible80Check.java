package dev.cubecoach.vision;

import java.util.Arrays;
import java.util.Random;

/** Front camera evidence checks. Never give the expected face to the reader. */
public final class Visible80Check{
    private static final byte[] FACE={2,1,4,0,4,4,4,3,0};
    private static final int W=240,H=320;
    private static void check(boolean condition,String msg){
        if(!condition)throw new AssertionError(msg);
    }
    private static Scan square(){
        Scan s=new Scan(3);
        s.follow=s.aligned=s.located=true;
        s.evidence=90;s.w=W;s.h=H;s.x=45;s.y=85;s.side=150;
        return s;
    }
    private static int[] sample(){
        return FlowCheck.frame(FACE,0,0,120,160,150);
    }
    private static void cover(int[] p,int x,int y,int w,int h,int color){
        for(int i=y;i<y+h;i++)Arrays.fill(p,i*W+x,i*W+x+w,color|0xff000000);
    }
    private static void none(Scan s,int[] p){
        byte[] out=new byte[9];
        check(VisibleGrid.read(s,p,out)==0,"accepted invalid square");
        for(byte cell:out)check(cell==-1,"invalid sample left output");
    }
    private static void partial(){
        Scan s=square();
        byte[] out=new byte[9];
        int[] p=sample();
        check(VisibleGrid.read(s,p,out)==9&&Arrays.equals(out,FACE),"clean");
        // The bottom-left and bottom-right stickers are covered past their
        // centers. Independent votes on the remaining sides recover both.
        cover(p,42,183,29,55,0xd59572);
        cover(p,169,183,30,55,0xc18a78);
        check(VisibleGrid.read(s,p,out)==9&&Arrays.equals(out,FACE),
            "occluded midpoints "+Arrays.toString(out));
        cover(p,43,183,50,55,0xd59572);
        cover(p,146,183,60,55,0xc18a78);
        check(VisibleGrid.read(s,p,out)==7&&out[6]<0&&out[8]<0,"two fingers "+Arrays.toString(out));
        for(int i=0;i<9;i++)if(i!=6&&i!=8)check(out[i]==FACE[i],"neighbor "+i);
        for(int skin:new int[]{0xe6c5a8,0xbe826c,0xa06a57,0xf2b59e,0x8d5641,0xd69570,0xbc8975}){
            p=sample();cover(p,94,135,51,49,skin);
            check(VisibleGrid.read(s,p,out)==8&&out[4]==-1,"unknown center "+Integer.toHexString(skin));
        }
        p=sample();cover(p,115,100,11,16,0xf9f9f9);
        check(VisibleGrid.read(s,p,out)==9&&out[1]==1,"glare");
        cover(p,95,85,25,50,0x1956da);
        check(VisibleGrid.read(s,p,out)==8&&out[1]<0,"mixed hues");
        p=sample();cover(p,115,155,10,10,0x141414);
        check(VisibleGrid.read(s,p,out)==9&&out[4]==4,"logo");
        // A plausible square shifted one sticker upward would see red at
        // its center. It must supply no pose or turn evidence.
        s.y-=50;none(s,p);
        // The background may have its own edge exactly one third above
        // the face. Reject it when an additional band fits below instead.
        cover(p,45,35,150,50,0xe4e6e8);
        s.evidence=75;none(s,p);
        p=sample();s.y+=50;s.evidence=90;
        s.x+=50;none(s,p);s.x-=50;
        s.aligned=false;none(s,p);s.aligned=true;
        s.located=false;none(s,p);s.located=true;
        s.oblique=true;none(s,p);s.oblique=false;
        none(s,null);none(s,new int[5]);none(new Scan(2),p);
        Arrays.fill(p,0xffe03a42);none(s,p);
    }
    private static void lime(){
        Scan s=square();
        byte[] out=new byte[9];
        // Fluorescent green can fall outside the strict reader's old
        // interval while the native grid has already classified it green.
        for(int color:new int[]{0x419803,0x58ca13,0x65dc0e}){
            int[] p=sample();
            cover(p,48,88,44,44,color);
            cover(p,98,88,44,44,0xa5b600);
            check(VisibleGrid.read(s,p,out)==9&&out[0]==2&&out[1]==3,"lime next to yellow");
            cover(p,45,85,20,50,0xd59572);
            check(VisibleGrid.read(s,p,out)==9&&out[0]==2,"partially exposed lime");
            cover(p,45,85,25,50,0xa5b600);
            check(VisibleGrid.read(s,p,out)==8&&out[0]<0,"split lime/yellow");
        }
        for(int reject:new int[]{0x66cc00,0x75cc00,0x225000,0x8ac85a}){
            int[] p=sample();
            cover(p,48,88,44,44,reject);
            check(VisibleGrid.read(s,p,out)==8&&out[0]<0,"borderline, dark or muted "+Integer.toHexString(reject));
        }
        byte[] face={0,2,1,4,3,1,1,4,5};
        int[] image=FlowCheck.frame(face,0,0,120,160,150);
        for(int i=0;i<image.length;i++){
            if((image[i]&0xffffff)==FlowCheck.COLOR[2])image[i]=0xff419803;
            if((image[i]&0xffffff)==FlowCheck.COLOR[3])image[i]=0xffa5b600;
        }
        CaptureFusion fusion=new CaptureFusion();
        Scan live=new Scan(3);live.follow=true;
        byte[] state=ScanCheck.empty(3);
        boolean saved=false;
        for(int i=0;i<10;i++){
            long now=1000+50*i;
            live.push(image,W,H,.5f,.5f,.68f,now);
            saved|=fusion.push(live,image,state,null,now,true);
        }
        check(saved&&fusion.rawSafe&&Arrays.equals(fusion.preview,face),"native / fusion green and yellow agreement");
    }
    private static void replay(){
        byte[] out=new byte[9];
        int located=0,read=0,covered=0;
        Random random=new Random(80);
        for(int i=0;i<90;i++){
            byte[] face=new byte[9];
            for(int j=0;j<9;j++)face[j]=(byte)random.nextInt(6);
            int[] p=FlowCheck.frame(face,0,6*(i%11-5),120,160,144);
            Scan s=new Scan(3);s.follow=true;s.push(p,W,H,.5f,.5f,.68f,1000);
            if(!s.located)continue;
            located++;
            if(VisibleGrid.read(s,p,out)==9){
                check(Arrays.equals(face,out),"rotated grid "+Arrays.toString(out));read++;
            }
        }
        for(int i=0;i<24;i++){
            int[] p=sample();
            cover(p,30,185+i%12,60,55,0xd69570);
            Scan s=new Scan(3);s.follow=true;s.push(p,W,H,.5f,.5f,.68f,1000);
            if(VisibleGrid.read(s,p,out)==8){
                check(out[6]<0,"skin counted");
                for(int k=0;k<9;k++)if(k!=6)check(out[k]==FACE[k],"masked JNI "+k);
                covered++;
            }
        }
        check(read>=75&&covered>=18,"JNI partial "+read+"/"+located+", "+covered+"/24");
        System.out.println("PASS VisibleGrid sub-patches, masks, skin-like colors, glare, wrong crops. JNI rotated "+
            read+"/90 complete, covered "+covered+"/24 partial.");
    }
    public static void main(String[] args){
        partial();lime();replay();
    }
}
