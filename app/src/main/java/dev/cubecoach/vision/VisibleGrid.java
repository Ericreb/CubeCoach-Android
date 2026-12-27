package dev.cubecoach.vision;

import java.util.Arrays;

/**
 * Independent evidence from one located 3x3 image. No memory, solver colors
 * or guesses about a finger's position. Uncertain samples abstain. In
 * particular a negative answer does not mean a sticker is white.
 */
final class VisibleGrid {
    private VisibleGrid(){}
    private static final ThreadLocal<Probe> PROBE=new ThreadLocal<Probe>(){
        @Override protected Probe initialValue(){return new Probe();}
    };

    /** Write screen order, 0..5 or -1, to a separate nine-byte buffer. */
    static int read(Scan s,int[] pixels,byte[] out){
        if(out==null||out.length<9)return 0;
        Arrays.fill(out,0,9,(byte)-1);
        if(s==null||s.n!=3||!s.located||s.oblique||s.edge>=0||!s.aligned||
                s.evidence<60||s.side<45||s.side>Math.min(s.w,s.h)||
                s.w>320||s.h>320||pixels==null||pixels.length<s.w*s.h||
                !(Math.abs(s.roll)<=.8f))return 0;
        Probe q=PROBE.get();
        q.start(s);
        if(!q.rim(pixels))return 0;
        int count=0,rows=0,columns=0;
        for(int k=0;k<9;k++){
            int color=q.sticker(pixels,k);
            if(color<0)continue;
            out[k]=(byte)color;
            rows|=1<<(k/3);columns|=1<<(k%3);
            count++;
        }
        // A whole missing row is also exactly what a one-cell displacement
        // looks like. A frontal patch cannot establish the crop in that case.
        if(rows!=7||columns!=7||(s.evidence<84&&q.extraBand(pixels,out))){
            Arrays.fill(out,0,9,(byte)-1);
            return 0;
        }
        return count;
    }

    // A projected plane supplies only sampling locations. No predicted
    // colors are supplied to the pixel classifier. Used for cue display.
    static int readPlane(int[] pixels,int w,int h,float[] plane,byte[] out){
        Arrays.fill(out,(byte)-1);
        Probe q=PROBE.get();
        q.w=w;q.h=h;q.plane=plane;
        try{
            if(!q.rim(pixels))return 0;
            int count=0;
            for(int i=0;i<9;i++){
                out[i]=(byte)q.sticker(pixels,i);
                if(out[i]>=0)count++;
            }
            return count;
        }finally{q.plane=null;}
    }

    // Shared by the strict camera readers once green is the brightest
    // channel. Allow lime only with ample light and chroma. Leave a gap
    // before both the native yellow threshold (52) and stricter votes (61+).
    static boolean green(int r,int g,int b,int d,int cyanLimit){
        int limit=g>=96&&d*100>=g*72?46:38;
        return (r-b)*100<=d*limit&&(b-r)*100<=d*cyanLimit;
    }
    // Deliberate gaps between classes. Warm, weakly saturated patches
    // (commonly fingers) should not become orange, red or white votes.
    // Face order is U R F D L B, unlike Engine's raw palette.
    private static int ink(int p){
        int r=p>>>16&255,g=p>>>8&255,b=p&255;
        int m=Math.max(r,Math.max(g,b)),d=m-Math.min(r,Math.min(g,b));
        if(m<62)return -1;
        if(d*100<=m*22&&m>=104){
            if(r>g&&r>b&&((r-g)*100>m*10||(r-b)*100>m*16))return -1;
            return 0;
        }
        if(d*100<m*48)return -1;
        if(m==r){
            int h=(g-b)*100;
            if(h>=-d*48&&h<=d*10&&g*100<=r*31)return 1;
            if(h>=d*17&&h<=d*64&&b*100<=r*26)return 4;
            return h>=d*75?3:-1;
        }
        if(m==g){
            if((r-b)*100>=d*61)return 3;
            return green(r,g,b,d,79)?2:-1;
        }
        return (r-g)*100<=d*48?5:-1;
    }
    private static int diff(int a,int b){
        if(a==0||b==0)return 0;
        return Math.max(Math.abs((a&255)-(b&255)),Math.max(
            Math.abs((a>>8&255)-(b>>8&255)),Math.abs((a>>16&255)-(b>>16&255))));
    }
    private static final class Probe {
        int w,h;
        float cx,cy,dx,dy;
        float[] plane;
        final int[] votes=new int[6],regions=new int[24];
        void start(Scan s){
            w=s.w;h=s.h;cx=s.x+.5f*s.side;cy=s.y+.5f*s.side;
            dx=(float)Math.cos(s.roll)*s.side/3;dy=(float)Math.sin(s.roll)*s.side/3;
        }
        // Positions in sticker units. Zero is outside, even with RGB input.
        private int at(int[] p,float u,float v){
            int x,y;
            if(plane==null){
                x=Math.round(cx+u*dx-v*dy);y=Math.round(cy+v*dx+u*dy);
            }else{
                float d=plane[6]+plane[7]*u+plane[8]*v;
                if(d<=.15f)return 0;
                x=Math.round((plane[0]+plane[1]*u+plane[2]*v)/d);
                y=Math.round((plane[3]+plane[4]*u+plane[5]*v)/d);
            }
            return x<0||y<0||x>=w||y>=h?0:p[y*w+x]|0xff000000;
        }

        private int hits(int[] p,int side,float radius,float step){
            int hits=0;
            for(int i=-4;i<=4;i++){
                float t=i/3f;
                int prev=0;
                for(int j=-3;j<=3;j++){
                    float normal=(side<2?1:-1)*(radius+j*step);
                    int q=(side&1)==0?at(p,t,normal):at(p,normal,t);
                    if(diff(prev,q)>=32){hits++;break;}
                    prev=q;
                }
            }
            return hits;
        }
        // Require actual edge support on all four sides. The upstream square
        // detector can tolerate one missing line, including a missing rim.
        // A face shifted one row into the background can therefore still
        // look well aligned in the interior.
        boolean rim(int[] p){
            int total=0;
            for(int side=0;side<4;side++){
                int support=hits(p,side,1.5f,.06f);
                if(support<2)return false;
                total+=support;
            }
            return total>=17;
        }
        // A flat background can masquerade as a row of identical white
        // stickers. In a weak fit, look one row beyond the opposite edge
        // for another colored patch and an outer boundary at grid spacing.
        // Abstain on two plausible crops. Never move or invent stickers.
        boolean extraBand(int[] p,byte[] out){
            for(int side=0;side<4;side++){
                int sign=side<2?1:-1;
                int j=(side&1)==0?1:3,m=4+sign*(4-j);
                if(out[m]<0||out[m-j]!=out[m]||out[m+j]!=out[m])continue;
                if(hits(p,side^2,2.5f,.1f)<2)continue;
                for(int t=-1;t<=1;t++){
                    Arrays.fill(votes,0);
                    for(int i=-1;i<=1;i++)for(int k=-1;k<=1;k++){
                        float u=sign*(-2+.13f*i),v=t+.13f*k;
                        int c=ink((side&1)==0?at(p,v,u):at(p,u,v));
                        if(c>=0&&++votes[c]>=6)return true;
                    }
                }
            }
            return false;
        }
        int sticker(int[] p,int k){
            Arrays.fill(votes,0);Arrays.fill(regions,0);
            int known=0,lead=0;
            for(int y=-3;y<=3;y++)for(int x=-3;x<=3;x++){
                // Avoid rounded corners and possible branding at the center.
                if(Math.abs(x)+Math.abs(y)==6||k==4&&Math.abs(x)<=1&&Math.abs(y)<=1)continue;
                int c=ink(at(p,k%3-1+x*.108f,k/3-1+y*.108f));
                if(c<0)continue;
                known++;
                votes[c]++;
                if(votes[c]>votes[lead])lead=c;
                if(x!=0&&y!=0)regions[c*4+(x>0?1:0)+(y>0?2:0)]++;
            }
            int n=votes[lead];
            // Several exposed patches can agree even if the sticker's
            // midpoint is completely hidden. Never use a tiny bright sliver.
            if(n<(k==4?20:16))return -1;
            int patches=0;
            for(int i=0;i<4;i++)if(regions[lead*4+i]>=5)patches++;
            if(patches<(k==4?3:2))return -1;
            // White highlights on a saturated sticker can abstain. A split
            // between two real hues suggests a boundary through this cell.
            if(lead==0){
                if(known-n>2)return -1;
            }else if(known-votes[0]-n>2||votes[0]>n/2)return -1;
            return lead;
        }
    }
}
