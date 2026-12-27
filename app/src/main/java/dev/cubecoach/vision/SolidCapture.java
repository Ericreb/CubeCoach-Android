package dev.cubecoach.vision;

import java.util.Arrays;

/** Evidence for solid faces in the intake and guided cameras. Rounded, stickerless 3x3
 * pieces can have four dark junctions and almost no visible straight seams. */
final class SolidCapture {
    private final int[] px=new int[4],py=new int[4];
    private int face=-1,frames,ax,ay,span;
    private long since,last;
    boolean finishing;

    void reset(){frames=0;face=-1;finishing=false;}
    boolean watching(){return frames>0;}

    /** No timing or cube assumptions. The guided camera has its own
     * move-specific state comparison and settling window. */
    boolean structured(Scan s,int[] pixels){
        return s.n==3&&s.solid&&s.quality==9&&!s.oblique&&
                (s.solidGrid||junctions(s,pixels,false));
    }

    boolean push(Scan s,int[] pixels,byte[] state,int f,byte[] previous,long now){
        if(s.n!=3||!s.follow||s.oblique||!s.solid||s.quality!=9||f!=s.cells[4]||
                !s.untouched(state,f)||Arrays.equals(previous,s.cells)||!s.fits(state,f)){
            reset();return false;
        }
        // Together with fits() and the nine independently observed cells,
        // five complete faces force the entire remaining face to this color.
        // Never synthesize unseen cells or skip the final alignment check.
        boolean forced=true;
        for(int k=0;k<6;k++)if(k!=f&&!s.filled(state,k))forced=false;
        if(!s.solidGrid&&!junctions(s,pixels,forced)){
            reset();return false;
        }
        int x=s.x+s.side/2,y=s.y+s.side/2,limit=Math.max(5,s.side/9);
        if(face!=f||forced!=finishing||now-last>500||Math.abs(x-ax)>limit||
                Math.abs(y-ay)>limit||Math.abs(s.side-span)>limit){
            frames=0;face=f;since=now;ax=x;ay=y;span=s.side;
        }
        finishing=forced;
        frames++;last=now;
        return s.stable&&frames>=(forced?4:6)&&now-since>=(forced?420:790);
    }

    private static int value(int c){
        return Math.max(c&255,Math.max((c>>8)&255,(c>>16)&255));
    }
    // Average over a cross so single noisy dark pixels do not qualify.
    private static int light(int[] p,int i,int w){
        return (value(p[i])+value(p[i-1])+value(p[i+1])+value(p[i-w])+value(p[i+w]))/5;
    }
    private boolean junctions(Scan s,int[] p,boolean forced){
        int w=s.w,h=s.h,d=s.side,search=d*13/100,r=Math.max(4,d/14);
        int cx=s.x+d/2,cy=s.y+d/2,count=0;
        double c=Math.cos(s.roll),sn=Math.sin(s.roll);
        for(int k=0;k<4;k++){
            int u=(k%2*2-1)*d/6,v=(k/2*2-1)*d/6;
            int mx=cx+(int)Math.round(u*c-v*sn),my=cy+(int)Math.round(v*c+u*sn);
            int best=0,hits=0,samples=0,core=0,xsum=0,ysum=0,sq=0;
            for(int y=Math.max(r+1,my-search);y<=Math.min(h-r-2,my+search);y+=2){
                for(int x=Math.max(r+1,mx-search);x<=Math.min(w-r-2,mx+search);x+=2){
                    int i=y*w+x;
                    int near=Math.min(Math.min(light(p,i-r-r*w,w),light(p,i+r-r*w,w)),
                            Math.min(light(p,i-r+r*w,w),light(p,i+r+r*w,w)));
                    int gap=near-light(p,i,w);
                    samples++;
                    if(gap<38)continue;
                    hits++;
                    // A junction has a dark core of its own, unlike a lone
                    // line, camera noise or a thin texture on a colored surface.
                    int edge=Math.max(Math.max(value(p[i-1]),value(p[i+1])),
                            Math.max(value(p[i-w]),value(p[i+w])));
                    edge=Math.max(edge,Math.max(Math.max(value(p[i-w-1]),value(p[i-w+1])),
                            Math.max(value(p[i+w-1]),value(p[i+w+1]))));
                    if(near-edge<32)continue;
                    int dx=x-mx,dy=y-my;
                    xsum+=dx;ysum+=dy;sq+=dx*dx+dy*dy;
                    core++;
                    int score=gap-(Math.abs(x-mx)+Math.abs(y-my))/2;
                    if(score>best){px[k]=x;py[k]=y;best=score;}
                }
            }
            // A dark line or repeated texture can dominate an entire patch.
            if(hits*4>samples)return false;
            // Broad texture across this search region produces several peaks.
            if(core>=3&&best>=(forced?32:45)&&
                    (long)sq*core-(long)xsum*xsum-(long)ysum*ysum<=(long)r*r*core*core)count++;
        }
        if(forced)return count>=2;
        if(count!=4)return false;
        // Before the colors force the answer, require the four points to
        // form a square, plus contrast across at least two outside edges.
        int ux=px[1]-px[0],uy=py[1]-py[0],vx=px[2]-px[0],vy=py[2]-py[0];
        int a=ux*ux+uy*uy,b=vx*vx+vy*vy;
        if(Math.min(a,b)<d*d/16||Math.max(a,b)>d*d/5||Math.max(a,b)*2>Math.min(a,b)*3||
                Math.abs(ux*vx+uy*vy)*4>Math.min(a,b)||
                Math.abs(px[3]-px[2]-ux)+Math.abs(py[3]-py[2]-uy)>d/10)return false;
        cx=(px[0]+px[1]+px[2]+px[3])/4;
        cy=(py[0]+py[1]+py[2]+py[3])/4;
        int edges=0;
        for(int k=0;k<4;k++){
            int sign=k<2?1:-1,hits=0;
            for(int j=-2;j<=2;j++){
                int u=k%2==0?sign*19:j*4,v=k%2==0?j*4:sign*19;
                int x=cx+(ux*u+vx*v)/10,y=cy+(uy*u+vy*v)/10;
                if(x<0||x>=w||y<0||y>=h)continue;
                int q=p[x+w*y],ref=s.measurements[18+4];
                for(int ch=0;ch<24;ch+=8){
                    if(Math.abs(((q>>ch)&255)-((ref>>ch)&255))>60){hits++;break;}
                }
            }
            if(hits>=3)edges++;
        }
        return edges>=2;
    }
}
