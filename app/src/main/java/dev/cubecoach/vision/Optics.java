package dev.cubecoach.vision;

/**
 * Owned by the camera thread. Reused with the matching Scan until the UI
 * callback returns. No cached image is ever submitted to the step matcher.
 */
final class Optics {
    private final int[] previous=new int[76800];
    final float[] delta=new float[7],lines=new float[5];
    int points;
    private int width,height;
    float cx,cy,span;
    boolean edges,weak;
    Ridge ridge;
    private long last=-1,anchor=-1;

    void read(int[] pixels,Scan s,Flank side,long time){
        int w=s.w,h=s.h;
        if(w!=width||h!=height||time<=last||time-last>150)anchor=-1;
        points=anchor>=0&&time-anchor<=850?
            Engine.flow(previous,pixels,w,h,cx,cy,span,delta):0;
        edges=s.located&&s.quality>=s.n*s.n-2&&Engine.lines(pixels,w,h,
                s.x+s.side*.5f,s.y+s.side*.5f,s.side,s.roll,s.n,lines);
        weak=s.evidence<81||!s.aligned||s.quality<s.n*s.n;
        ridge=null;
        if(s.n==3&&side==null&&s.edge<0&&(!s.located||s.quality<9||!s.aligned||s.evidence<80))
            ridge=Ridge.read(s,pixels,time);
        if(side!=null){
            cx=side.cx;cy=side.cy;span=side.span;anchor=time;
        }else if(ridge!=null){
            cx=ridge.cx;cy=ridge.cy;span=ridge.span;anchor=time;
        }else if(s.located||s.edge>=0){
            cx=s.x+s.side*.5f;cy=s.y+s.side*.5f;span=s.side;anchor=time;
        }else if(points>0){
            cx+=delta[0];cy+=delta[1];span*=1+delta[3];
        }
        last=time;width=w;height=h;
        if(anchor>=0)System.arraycopy(pixels,0,previous,0,w*h);
    }
}
