package dev.cubecoach.vision;

import java.util.Arrays;

/** Temporal gate shared between live input and the frame-replay tests. */
final class Scan {
    int requestedFps;
    long cameraNanos;
    Optics optics; // A borrowed camera-frame measurement, never capture evidence.
    static final byte[] COLOR={-1,0,3,1,4,2,5};
    static final int[] ORDER={2,1,5,4,0,3};
    final int n;
    final int[] measurements=new int[63],lastRGB=new int[9];
    final byte[] cells,neighbor=new byte[9];
    int edge=-1;
    int x,y,side,w,h,seen,streak,quality;
    boolean oblique,aligned,stable,ready,solid,follow,located,weakGrid,nearSolid,solidGrid;
    float roll,tilt;
    final float[] quad=new float[8],sideQuad=new float[8];
    private boolean searched;
    private Flank flank;
    Flank wide(int[] pixels){
        if(!searched){flank=Flank.readWide(this,pixels);searched=true;}
        return flank;
    }
    int evidence;
    long elapsed;
    private long since,previous,solidSince;
    private int solidFrames,anchorX,anchorY,anchorSide;
    private float anchorRoll;
    Scan(int order){n=order;cells=new byte[n*n];reset();}
    void reset(){
        searched=false;flank=null;tilt=0;edge=-1;Arrays.fill(cells,(byte)-1);streak=seen=quality=0;
        elapsed=since=previous=0;oblique=aligned=stable=ready=solid=located=weakGrid=nearSolid=solidGrid=false;solidFrames=0;roll=0;evidence=0;
    }
    int target(int requested){return n==3 && cells[4]>=0?cells[4]:requested;}
    void push(int[] pixels,int width,int height,float cx,float cy,float fraction,long time){
        push(pixels,width,height,cx,cy,fraction,time,null);
    }
    // Feed owns prepared until the UI callback returns. Copy the measurements,
    // not its history. Each consumer keeps its own stability window.
    void push(int[] pixels,int width,int height,float cx,float cy,float fraction,long time,Scan prepared){
        if(!follow||prepared==this||prepared!=null&&(prepared.w!=width||prepared.h!=height||n!=prepared.n||
                cx!=.5f||cy!=.5f||fraction!=.68f))prepared=null;
        cameraNanos=prepared==null?0:prepared.cameraNanos;
        requestedFps=prepared==null?0:prepared.requestedFps;
        optics=prepared==null?null:prepared.optics;
        searched=prepared!=null&&prepared.searched;
        flank=searched?prepared.flank:null;
        w=width;h=height;
        side=Math.round(Math.min(w,h)*fraction);
        x=Math.max(0,Math.min(w-side,Math.round(cx*w-side*.5f)));
        y=Math.max(0,Math.min(h-side,Math.round(cy*h-side*.5f)));
        if(follow){
            if(prepared==null)Engine.follow(pixels,w,h,n,x,y,side,measurements);
            else System.arraycopy(prepared.measurements,0,measurements,0,measurements.length);
            x=measurements[30];y=measurements[31];side=measurements[32];
            roll=measurements[33]/10000f;evidence=measurements[34];oblique=evidence==1;located=evidence>1;
        }else{
            roll=0;evidence=0;oblique=located=false;
            Engine.sample(pixels,w,h,n,x,y,side,measurements);
        }
        edge=-1;tilt=0;
        if(oblique&&n==3&&measurements[45]>=0&&measurements[45]<4){
            edge=measurements[45];
            tilt=measurements[46]/10000f;
            for(int i=0;i<8;i++){
                quad[i]=measurements[47+i]/16f;
                sideQuad[i]=measurements[55+i]/16f;
            }
            for(int i=0;i<9;i++){
                neighbor[i]=COLOR[measurements[36+i]];
                if(neighbor[i]<0)edge=-1;
            }
        }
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
        // Glare or the background may create one odd cell in a solid face.
        // For 3x3 keep these readings visible, but require confirmation.
        nearSolid=false;
        if(n==3&&!solid&&seen==9&&Integer.bitCount(mask)==2){
            int equal=0;
            for(byte color:cells)if(color==cells[0])equal++;
            nearSolid=equal==1||equal==8;
        }
        int seams=measurements[28]+measurements[29];
        // A thin seam can vanish when the detector resamples a larger face
        // to 96 px. Require all native line probes to agree before using
        // that evidence in place of a weak count on the resampled tile.
        boolean nativeGrid=located&&evidence==100&&side>96&&aligned;
        weakGrid=follow&&!nativeGrid&&seams<2*n*(n-1)-(located&&evidence>80?2:1);
        stable=streak>=4&&time-since>=170;
        elapsed=time-since;
        solidGrid=solid&&located&&measurements[35]!=0;
        if(!solidGrid)solidFrames=0;
        else{
            // Do not inherit time spent looking at an unstructured background
            // of the same color. Restart if the detected grid moves too far.
            int limit=Math.max(4,side/10);
            if(!same||solidFrames==0||Math.abs(x-anchorX)>limit||Math.abs(y-anchorY)>limit
                    ||Math.abs(side-anchorSide)>limit||Math.abs(roll-anchorRoll)>.23f){
                solidFrames=0;solidSince=time;
                anchorX=x;anchorY=y;anchorSide=side;anchorRoll=roll;
            }
            if(solidFrames<10000)solidFrames++;
        }
        ready=!oblique&&stable&&aligned&&(solid
                ?solidFrames>=6&&time-solidSince>=720
                :streak>=6&&elapsed>=(located?510:900)&&!weakGrid&&!nearSolid);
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
