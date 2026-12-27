package dev.cubecoach.vision;

/**
 * Optional evidence from a foreshortened 3x3 face. Work in the coordinate
 * system of the front grid. Never infer "up" from the colour of a single
 * patch outside that grid (often the user's hand or the table).
 */
final class SideHint {
    private static final float[] SCALES={.67f,.77f,.88f,.98f};
    private final Scan scan;
    private final int[] pixels;
    private final int side;
    private final float cx,cy;
    private float tx,ty;
    private final int[] peaks=new int[12];
    private final int[] votes=new int[6];

    private SideHint(Scan s,int[] image){
        scan=s;pixels=image;side=s.side;
        cx=s.x+side*.5f;cy=s.y+side*.5f;
    }

    /** Center color above the observed face, in ScanPose.above convention.
     * -1 means no evidence. Caller should seek agreement over several frames. */
    static int above(Scan s,int[] argb){
        if(s==null||s.n!=3||!s.located||s.quality!=9||s.cells[4]<0||s.cells[4]>5
            ||s.side<78||s.side>Math.min(s.w,s.h)||s.w>320||s.h>320
            ||argb==null||argb.length<s.w*s.h)return -1;
        SideHint h=new SideHint(s,argb);
        int found=-1,front=s.cells[4];
        h.tx=(float)Math.cos(s.roll);h.ty=(float)Math.sin(s.roll);
        for(int edge=0;edge<4;edge++){
            int color=h.read();
            if(color>=0){
                if(color%3==front%3)return -1;
                int turn=0;
                while(turn<4&&ScanPose.above(front,(turn+4-edge)&3)!=color)turn++;
                if(turn==4)return -1;
                int up=ScanPose.above(front,turn);
                if(found>=0&&found!=up)return -1;
                found=up;
            }
            float x=h.tx;h.tx=-h.ty;h.ty=x;
        }
        return found;
    }

    // Tangential offset along an edge and outward distance from its midpoint.
    private int at(float u,float d){
        float y=side*.5f+d;
        int a=Math.round(cx+tx*u+ty*y),b=Math.round(cy+ty*u-tx*y);
        return a<0||b<0||a>=scan.w||b>=scan.h?0:(pixels[a+b*scan.w]|0xff000000);
    }
    private static int diff(int a,int b){
        if(a==0||b==0)return 0;
        return Math.max(Math.abs((a&255)-(b&255)),Math.max(Math.abs((a>>8&255)-(b>>8&255)),
                Math.abs((a>>16&255)-(b>>16&255))));
    }

    // Narrower than the full-face classifier, especially near orange vs red
    // and white vs skin. The side hint can always abstain.
    private static int color(int p){
        int r=p>>16&255,g=p>>8&255,b=p&255;
        int hi=Math.max(r,Math.max(g,b)),d=hi-Math.min(r,Math.min(g,b));
        if(hi<65)return -1;
        if(d*100<=hi*22&&hi>=110)return 0;
        if(d*100<hi*52)return -1;
        if(hi==r){
            int t=(g-b)*100;
            if(t>=-d*40&&t<=d*8&&g*100<r*35)return 1;
            if(t>=d*21&&t<=d*62)return 4;
            return t>=d*77?3:-1;
        }
        if(hi==g){
            if((r-b)*100>=d*65)return 3;
            if((r-b)*100<=d*38&&(b-r)*100<=d*78)return 2;
            return -1;
        }
        return (r-g)*100<=d*48?5:-1;
    }

    private int contrast(float u,int d){
        int a=at(u,d-1),b=at(u,d),c=at(u,d+1);
        return Math.max(diff(a,c),Math.max(diff(a,b),diff(b,c)));
    }
    private boolean flank(int d,int sign){
        float u=sign*side*.249f;
        int r=Math.max(2,side/48);
        for(int i=d-r;i<=d+r;i++)if(contrast(u,i)>=40)return true;
        return false;
    }
    // Search for four distinct cross-lines. The projected sticker rows
    // shrink with distance; reject highly textured surfaces with many peaks.
    private int read(){
        int count=0,last=-1000,best=0;
        for(int d=-side/11;d<=side*2/3;d++){
            int m=contrast(0,d);
            if(m<42)continue;
            int a=contrast(-side*.04f,d),b=contrast(side*.04f,d);
            if(Math.min(a,b)<35)continue;
            int score=m+a+b;
            if(d-last>2){
                if(count==peaks.length)return -1;
                peaks[count++]=d;best=score;
            }else if(score>best){
                peaks[count-1]=d;best=score;
            }
            last=d;
        }
        int found=-1;
        for(int j=0;j+3<count&&peaks[j]<=side/16;j++){
            int a=peaks[j],b=peaks[j+1],c=peaks[j+2],d=peaks[j+3];
            int i=b-a,k=c-b,l=d-c;
            if(d-a<Math.max(13,side/11)||d-a>.48f*side||Math.min(i,k)<4||l<3||
                i+2<k||k+2<l||i>k*1.7f+1||k>l*1.7f+1)continue;
            int hits=0;
            for(int p=j;p<=j+3;p++)for(int s=-1;s<=1;s+=2)if(flank(peaks[p],s))hits++;
            if(hits<6)continue;
            // An extra grid line just beyond the far rim is evidence for
            // repeating fabric, a keyboard or another nearby surface.
            if(j+4<count&&peaks[j+4]-d<=2*l+2)continue;
            if(at(0,d+l)==0||at(-side*.19f,d+l)==0||at(side*.19f,d+l)==0)continue;
            if(contrast(0,d+l)>=40&&flank(d+l,-1)&&flank(d+l,1))continue;
            // A receding edge has a shorter projected width. Try both a
            // perspective view and a more distant, almost orthographic view.
            for(float scale:SCALES){
                if(!row(a,b,scale,a,d)||!row(b,c,scale,a,d)||!row(c,d,scale,a,d))continue;
                int value=center(b,c);
                if(value<0)continue;
                if(found>=0&&value!=found)return -1;
                found=value;break;
            }
        }
        return found;
    }
    private boolean boundary(float signWidth,float depth,float start,float end){
        int base=at(signWidth*start,depth);
        for(float t=start+.01f;t<=end+.001f;t+=.01f){
            if(diff(base,at(signWidth*t,depth))>=40)return true;
        }
        return false;
    }
    private boolean row(int a,int b,float scale,int near,int far){
        float depth=(a+b)*.5f;
        float width=side*(1-(1-scale)*(depth-near)/(far-near));
        // Both longitudinal seams must be visible, with quiet interiors.
        for(int sign=-1;sign<=1;sign+=2){
            int p=at(sign*width*.31f,depth);
            if(p==0||diff(p,at(sign*width*.25f,depth))>48
                ||diff(p,at(sign*width*.36f,depth))>48)return false;
            if(!boundary(sign*width,depth,.11f,.23f)
                ||!boundary(sign*width,depth,.435f,.575f))return false;
        }
        return true;
    }
    private int center(int b,int c){
        java.util.Arrays.fill(votes,0);
        for(int j=-1;j<=1;j++)for(int i=-3;i<=3;i++){
            int col=color(at(i*side*.026f,(b+c)*.5f+j*(c-b)*.18f));
            if(col>=0&&++votes[col]>=18)return col;
        }
        return -1;
    }
}
