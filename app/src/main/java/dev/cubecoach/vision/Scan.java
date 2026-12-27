package dev.cubecoach.vision;

import java.util.Arrays;

/** Temporal gate shared between live input and the frame-replay tests. */
final class Scan {
    static final byte[] COLOR={-1,0,3,1,4,2,5};
    static final int[] ORDER={2,1,5,4,0,3};
    final int n;
    final int[] measurements=new int[30],lastRGB=new int[9];
    final byte[] cells;
    int x,y,side,w,h,seen,streak,quality;
    boolean aligned,stable,ready,solid;
    private long since,previous;
    Scan(int order){n=order;cells=new byte[n*n];reset();}
    void reset(){
        Arrays.fill(cells,(byte)-1);streak=seen=quality=0;
        since=previous=0;aligned=stable=ready=solid=false;
    }
    int target(int requested){return n==3 && cells[4]>=0?cells[4]:requested;}
    void push(int[] pixels,int width,int height,float cx,float cy,float fraction,long time){
        w=width;h=height;
        side=Math.round(Math.min(w,h)*fraction);
        x=Math.max(0,Math.min(w-side,Math.round(cx*w-side*.5f)));
        y=Math.max(0,Math.min(h-side,Math.round(cy*h-side*.5f)));
        Engine.sample(pixels,w,h,n,x,y,side,measurements);
        int mask=0;
        boolean same=streak>0 && time-previous<550;
        seen=0;
        for(int i=0;i<cells.length;i++){
            byte c=COLOR[measurements[i]];
            if(c!=cells[i])same=false;
            cells[i]=c;
            if(c>=0){seen++;mask|=1<<c;}
            int rgb=measurements[18+i],old=lastRGB[i];
            for(int j=0;j<=16;j+=8)if(Math.abs(((rgb>>j)&255)-((old>>j)&255))>38)same=false;
            lastRGB[i]=rgb;
        }
        quality=measurements[27];
        solid=seen==cells.length&&Integer.bitCount(mask)==1;
        aligned=measurements[28]>=n-1&&measurements[29]>=n-1;
        if(quality!=cells.length){streak=0;since=time;}
        else if(!same){streak=1;since=time;}
        else if(streak<10000)streak++;
        stable=streak>=4&&time-since>=170;
        ready=stable&&streak>=8&&time-since>=950&&aligned&&!solid;
        previous=time;
    }
    boolean filled(byte[] state,int f){
        for(int j=0;j<cells.length;j++)if(state[f*cells.length+j]<0)return false;
        return true;
    }
    int next(byte[] state,int f){
        int j=0;while(ORDER[j]!=f)j++;
        for(int k=1;k<6;k++)if(!filled(state,ORDER[(j+k)%6]))return ORDER[(j+k)%6];
        return ORDER[(j+1)%6];
    }
    boolean fits(byte[] state,int f){
        int span=cells.length;
        for(int c=0;c<6;c++){
            int total=0;
            for(int i=0;i<state.length;i++)if(i/span!=f&&state[i]==c)total++;
            for(byte cell:cells)if(cell==c)total++;
            if(total>span)return false;
        }
        return true;
    }
    boolean untouched(byte[] state,int f){
        for(int i=0;i<cells.length;i++)
            if(!(n==3&&i==4)&&state[f*cells.length+i]>=0)return false;
        return true;
    }
    boolean mayAutoSave(byte[] state,int f,byte[] previousFace){
        return ready&&untouched(state,f)&&fits(state,f)&&!Arrays.equals(cells,previousFace);
    }
}
