package dev.cubecoach.vision;

import java.nio.ByteBuffer;
import java.util.Arrays;

public final class NativeCheck {
    static void check(boolean x){if(!x)throw new AssertionError();}
    static void planes(){
        // 4:2:0, padding in each row, chroma interleaved, direct buffers.
        int w=320,h=240;
        int[] desc={336,336,336,1,2,2,w,h};
        ByteBuffer[] b={ByteBuffer.allocateDirect(336*h),ByteBuffer.allocateDirect(336*h/2),ByteBuffer.allocateDirect(336*h/2)};
        for(int j=0;j<h;j++)for(int i=0;i<w;i++)b[0].put(j*336+i,(byte)(20+60*((i>=160?1:0)+(j>=120?2:0))));
        for(int k=1;k<3;k++)for(int j=0;j<h/2;j++)for(int i=0;i<w/2;i++)b[k].put(j*336+2*i,(byte)128);
        int[] argb=new int[w*h];
        for(int i=0;i<4;i++){
            int dw=i%2==0?w:h,dh=i%2==0?h:w;
            check(Engine.convert(b,desc,i*90,argb,dw,dh));
            int[] corners={argb[0],argb[dw-1],argb[dw*dh-1],argb[dw*(dh-1)]};
            for(int j=0;j<4;j++){
                int expected=new int[]{5,75,214,144}[(j+4-i)%4];
                int px=corners[j];
                check((px&255)==((px>>8)&255) && Math.abs((px&255)-expected)<=1);
            }
        }
        b[2]=ByteBuffer.allocateDirect(1);
        check(!Engine.convert(b,desc,0,argb,w,h));
    }
    public static void main(String[] args){
        planes();
        long ptr=Engine.create();
        int[] argb=new int[320*240],r=new int[35];
        for(int n=2;n<=3;n++) for(int k=1;k<=3;k++) {
            Engine.reset(ptr,k);
            for(int frame=0;frame<10;frame++){
                Engine.demo(argb,n,145+frame,110,-.13f,false,0);
                Engine.analyze(ptr,argb,320,240,n,r);
            }
            check(r[0]==2 && r[31]==1 && r[30]==k && r[32]==0);
            int[] goal=Arrays.copyOfRange(r,21,30);
            for(int frame=0;frame<8;frame++){
                Engine.demo(argb,n,150,122,0,true,0);
                Engine.analyze(ptr,argb,320,240,n,r);
            }
            check(r[0]==0 && r[30]==-2 && r[32]==0 && Arrays.equals(goal,Arrays.copyOfRange(r,21,30)));
            for(int turn:new int[]{k+1,k}){
                for(int frame=0;frame<8;frame++){
                    Engine.demo(argb,n,196,128,(float)(turn*Math.PI/2-.1),false,0);
                    Engine.analyze(ptr,argb,320,240,n,r);
                }
                check(r[0]==2 && (turn==k?r[32]==1:r[32]==0));
            }
        }
        Engine.destroy(ptr);
        System.out.println("PASS native bridge, YUV strides and rotations, lesson feedback, reacquisition");
    }
}
