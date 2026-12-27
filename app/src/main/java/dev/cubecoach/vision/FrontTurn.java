package dev.cubecoach.vision;

/**
 * Additional evidence for a front quarter turn on a stickerless 3x3.
 * The nine front colors and angle alone also describe a whole-cube roll.
 * Near 45 degrees, the colored halves of the four stationary middle-slice
 * edges can protrude behind the moving square. Check those actual pixels
 * against the scanned cube at two or more distinct angles. A missing proof
 * leaves Follow's ordinary neighbor check in control.
 */
final class FrontTurn {
    private int grip=-1,sign,width,height,span,peak,votes;
    private float roll,x,y;
    private long start,last,seen,settling;
    private boolean split;
    // Two bits per corner, one for each colored half. Remember the first
    // angle at which each half appeared. Never keep borrowed camera images.
    private final int[] colors=new int[8],first=new int[24];
    private final byte[] initial=new byte[9],target=new byte[9];
    void reset(){grip=-1;}
    boolean pending(){return grip>=0&&peak>=12&&(peak<=68||split)&&last-start<1200;}

    // A passing two-plane fit can agree with the held grip at either end
    // of a measured quarter turn. It never supplies an angle, refreshes
    // the last-seen timestamp, proves a split, or counts toward settling.
    void bridge(Sight b,int pose,int edge,int result,long now){
        if(grip<0)return;
        votes=0;
        boolean consistent=result==Witness.BEFORE&&peak<=6||
                result==b.move&&split&&peak>=54;
        if(!consistent||pose<0||b.other>=0||now<=last||now-seen>145||
                pose!=grip&&Witness.neighbor(pose,edge)!=grip)reset();
    }

    private void arm(Sight b,Scan s,int g,long now){
        if(g<0||g/4!=b.move/3||Grip.single(Grip.matches(3,b.tracker.state,s.cells))!=g)
            return;
        int changed=0;
        for(int i=0;i<9;i++){
            initial[i]=s.cells[i];
            target[i]=b.tracker.after[b.move][Witness.index(g,i)];
            if(initial[i]!=target[i])changed++;
        }
        if(changed<4)return;
        // Screen order TL, TR, BL, BR. A corner exposes a middle-depth
        // edge with one sticker on L/R and one on U/D. An F turn never
        // alters these four pieces, unlike the four corners on F itself.
        for(int i=0;i<4;i++){
            boolean right=(i&1)!=0,bottom=(i&2)!=0;
            int side=Witness.neighbor(g,right?1:3),cap=Witness.neighbor(g,bottom?2:0);
            colors[2*i]=b.tracker.state[Witness.index(side,bottom?7:1)];
            colors[2*i+1]=b.tracker.state[Witness.index(cap,right?5:3)];
        }
        java.util.Arrays.fill(first,-1);
        grip=g;width=s.w;height=s.h;roll=s.roll;span=s.side;
        x=s.x+s.side*.5f;y=s.y+s.side*.5f;
        peak=votes=0;split=false;start=last=seen=now;sign=b.move%3==0?1:-1;
    }
    private int cancel(){reset();return -1;}
    // Observations are in screen order. The native grid angle wraps at
    // +/-45 degrees. Resolve the wrap from measured colors, never from a
    // predicted animation or accumulated angular velocity.
    int update(Sight b,Scan s,int[] pixels,PartialGuide visible,int issued,int held,int top,long now){
        if(b.n!=3||b.other>=0||!b.tracker.armed||issued!=6&&issued!=8||
                b.move%3==1||issued!=Grip.local(held,b.move)||s.oblique||pixels==null||
                pixels.length<s.w*s.h)return cancel();
        boolean full=visible.visible==9&&!visible.masked&&s.quality==9&&s.seen==9;
        if(grip<0){
            if(!full||s.side<84||b.cue!=issued||b.phase!=Sight.GUIDE)return -1;
            arm(b,s,held,now);
            return -1;
        }
        if(held!=grip||s.w!=width||s.h!=height||now<=last||now-seen>145||now-start>2200)
            return cancel();
        last=now;
        if(s.located&&s.quality>=8&&s.cells[4]>=0&&s.cells[4]!=grip/4)return cancel();
        if(visible.visible<7||visible.cells[4]<0){
            votes=0;return -1;
        }
        float cx=s.x+s.side*.5f,cy=s.y+s.side*.5f;
        if(Math.abs(cx-x)>.18f*span||Math.abs(cy-y)>.18f*span||
                Math.abs(s.side-span)>.16f*span||visible.cells[4]!=grip/4)return cancel();
        int before=0,after=0;
        for(int i=0;i<9;i++)if(visible.cells[i]>=0){
            if(visible.cells[i]!=initial[i])before++;
            if(visible.cells[i]!=target[i])after++;
        }
        if(before!=0&&after!=0){
            votes=0;return full?cancel():-1;
        }
        if(before+after<2){votes=0;return -1;}
        int angle=sign*Math.round((float)Math.toDegrees(s.roll-roll))+(after==0?90:0);
        if(angle<peak-14||angle>peak+36||angle>108)return cancel();
        seen=now;
        // Keep a fresh baseline while the user is still reading the cue.
        if(full&&peak<=6&&angle==0&&before==0&&b.cue==issued){
            arm(b,s,held,now);
            return -1;
        }
        peak=Math.max(peak,angle);
        // The native detector reports 6-degree bins. Permit one bin of
        // grip drift in either direction, keeping all three histories
        // independent so different orientations cannot vote together.
        for(int k=0;k<3&&angle>=22&&angle<=68&&!split;k++){
            float axis=roll+(k==0?0:k==1?.10472f:-.10472f);
            int bits=halves(s,pixels,cx,cy,axis),repeat=0;
            for(int i=0;i<8;i++)if((bits&(1<<i))!=0){
                int index=8*k+i;
                if(first[index]<0)first[index]=angle;
                else if(angle-first[index]>=11)repeat|=1<<i;
            }
            // Three recurring colored halves require two separate corners
            // with at least one complete, correctly oriented two-color edge.
            split=Integer.bitCount(repeat)>=3&&(repeat&(repeat>>1)&0x55)!=0;
        }
        if(!split||!full||after!=0||Math.abs(angle-90)>12){votes=0;return -1;}
        if(top>=0&&top!=Grip.world(grip,0))return cancel();
        if(votes++==0)settling=now;
        if(votes<5||now-settling<200)return -1;
        int result=grip;
        reset();
        return result;
    }

    // Look only outside the moving face, in small triangular regions
    // registered to the original body's roll and the live face center.
    // Sample in face widths. An exterior band vetoes a continuation of
    // the same color into the background (wall, desk, hand).
    private int halves(Scan s,int[] p,float cx,float cy,float axis){
        float c=(float)Math.cos(axis)*s.side,t=(float)Math.sin(axis)*s.side;
        float a=(float)Math.cos(s.roll-axis),b=(float)Math.sin(s.roll-axis);
        int bits=0;
        for(int i=0;i<8;i++){
            int sx=(i&2)==0?-1:1,sy=(i&4)==0?-1:1;
            int hits=0,outer=0,valid=0;
            for(int u=0;u<7;u++)for(int v=0;v<6;v++){
                float far=.405f+.013f*u,near=.32f+.023f*v;
                if(near>far-.014f)continue;
                float dx=sx*((i&1)==0?far:near),dy=sy*((i&1)==0?near:far);
                if(Math.max(Math.abs(dx*a+dy*b),Math.abs(dy*a-dx*b))<.53f)continue;
                int color=sample(p,cx+dx*c-dy*t,cy+dy*c+dx*t);
                if(color==colors[i])hits++;
            }
            if(hits<6)continue;
            for(int k=0;k<9;k++){
                float u=.55f+.025f*(k/3),v=.34f+.052f*(k%3);
                float dx=sx*((i&1)==0?u:v),dy=sy*((i&1)==0?v:u);
                int color=sample(p,cx+dx*c-dy*t,cy+dy*c+dx*t);
                if(color!=-2)valid++;
                if(color==colors[i])outer++;
            }
            if(valid>=6&&outer<=2)bits|=1<<i;
        }
        return bits;
    }
    // Very small, often shadowed plastic ridges. Discard ambiguous hues,
    // including warm low-saturation samples likely to be fingers.
    private int sample(int[] pixels,float u,float v){
        int x=Math.round(u),y=Math.round(v);
        if(x<0||y<0||x>=width||y>=height)return -2;
        int p=pixels[y*width+x],r=p>>16&255,g=p>>8&255,b=p&255;
        int max=Math.max(r,Math.max(g,b)),d=max-Math.min(r,Math.min(g,b));
        if(max<55)return -1;
        if(100*d<=18*max&&max>=100&&100*(r-b)<12*max)return 0;
        if(100*d<55*max)return -1;
        if(max==r){
            int hue=(g-b)*100;
            if(hue>=-40*d&&hue<=10*d&&g*100<=32*r)return 1;
            if(hue>=18*d&&hue<=62*d&&b*100<=24*r)return 4;
            return hue>=75*d?3:-1;
        }
        if(max==g){
            if((r-b)*100>=65*d)return 3;
            return (r-b)*100<=38*d&&(b-r)*100<=78*d?2:-1;
        }
        return (r-g)*100<=48*d?5:-1;
    }
}
