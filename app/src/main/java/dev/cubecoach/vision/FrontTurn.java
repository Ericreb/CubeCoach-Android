package dev.cubecoach.vision;

/**
 * Front turn evidence on a stickerless 3x3. A rotating face alone is
 * consistent with rolling the entire puzzle. Look behind the moving face
 * for actual colors on stationary middle-depth edges. A half turn must
 * expose the body in BOTH 90-degree arcs with a consistent body roll.
 * Never accept a drawing pose, integrated flow or time alone as a move.
 */
final class FrontTurn {
    private int grip=-1,sign,width,height,span,peak,votes,goal,angle;
    private float roll,x,y;
    private long start,last,seen,connected;
    private long lastVote;
    private int observedMillis;
    private boolean partialEnd;
    private float coast;
    private boolean split,lowContrast;
    private final int[] colors=new int[8];
    // Separate histories per arc and per candidate body roll. Two bits
    // per edge. A single bright frame or a single edge cannot prove F.
    private final int[] first=new int[48],repeat=new int[6],pairs=new int[6];
    private final byte[] target=new byte[9],original=new byte[9];
    private boolean preview;
    void reset(){grip=-1;preview=false;}
    boolean pending(){
        return grip>=0&&peak>=12&&(peak<=goal-22||split)&&last-start<(goal==90?1200:2100);
    }
    boolean preview(){
        return grip>=0&&preview&&(last-seen<=100||split&&peak>=goal-12&&last-connected<=85);
    }
    boolean fresh(){return grip>=0&&last==seen;}
    boolean midpoint(){
        return goal==180&&preview()&&fresh()&&Math.abs(angle-90)<=12;
    }
    float radians(){return (float)Math.toRadians(sign*angle);}
    float bodyRoll(){return roll;}

    // A short transition through a consistent two-face fit can bridge
    // observations, but cannot add evidence to the single-face history.
    void bridge(Sight b,int pose,int edge,int result,long now){
        if(grip<0)return;
        votes=0;preview=false;
        boolean consistent=result==Witness.BEFORE&&peak<=6||
                result==b.move&&split&&peak>=goal-36;
        if(!consistent||pose<0||b.other>=0||now<=last||now-seen>145||
                pose!=grip&&Witness.neighbor(pose,edge)!=grip)reset();
    }

    private void arm(Sight b,Scan s,int g,long now){
        if(g<0||g/4!=b.move/3||Grip.single(Grip.matches(3,b.tracker.state,s.cells))!=g)
            return;
        int changed=0;
        for(int i=0;i<9;i++){
            original[i]=s.cells[i];
            target[i]=b.tracker.after[b.move][Witness.index(g,i)];
            if(s.cells[i]!=target[i])changed++;
        }
        // A nearly symmetric half turn can exchange just two stickers.
        // A truly symmetric face never arms. For a two-sticker swap require
        // independent, strong evidence on each arc and a longer endpoint.
        lowContrast=changed<4;
        if(lowContrast&&(changed!=2||b.move%3!=1))return;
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
        java.util.Arrays.fill(repeat,0);
        java.util.Arrays.fill(pairs,0);
        grip=g;width=s.w;height=s.h;roll=s.roll;span=s.side;
        x=s.x+s.side*.5f;y=s.y+s.side*.5f;
        peak=votes=angle=0;split=preview=false;start=last=seen=connected=now;coast=0;
        goal=b.move%3==1?180:90;
        sign=goal==180?0:b.move%3==0?1:-1;
    }
    private int cancel(){reset();return -1;}

    // At +/-45 degrees Scan changes which grid it calls upright. Find
    // the unique rotation supported by the *currently visible* stickers.
    private int orientation(byte[] cells,byte[] state){
        int match=-1;
        for(int q=0;q<4;q++){
            int g=grip/4*4+((grip+q)&3);
            int k=0;
            while(k<9&&(cells[k]<0||cells[k]==state[Witness.index(g,k)]))k++;
            if(k==9){
                if(match>=0)return -1;
                match=q;
            }
        }
        return match;
    }

    private void sampleArc(Scan s,int[] pixels,float cx,float cy){
        int arc=angle/90,part=angle%90;
        if(part<22||part>68||angle>=goal)return;
        for(int k=0;k<3;k++){
            float axis=roll+(k==0?0:k==1?.10472f:-.10472f);
            int bits=halves(s,pixels,cx,cy,axis),index=3*arc+k;
            pairs[index]|=bits&(bits>>1)&0x55;
            for(int i=0;i<8;i++)if((bits&(1<<i))!=0){
                int j=8*index+i;
                if(first[j]<0)first[j]=part;
                else if(part-first[j]>=11)repeat[index]|=1<<i;
            }
            int a=repeat[k],b=repeat[3+k];
            boolean strong=Integer.bitCount(a)>=3&&(a&(a>>1)&0x55)!=0;
            // Display can follow the measured angle before confirmation.
            if(strong||pairs[k]!=0&&Integer.bitCount(a)>=2)preview=true;
            if(goal==90){
                // A finger can cover one half of a corner as the other
                // corner becomes visible. Require a real paired sample and
                // repeated, differently colored samples from separate edges.
                boolean distributed=false;
                for(int i=0;i<8&&!strong;i++)if((a&(1<<i))!=0)
                    for(int j=i+1;j<8;j++)if((i>>1)!=(j>>1)&&(a&(1<<j))!=0&&
                            colors[i]!=colors[j]&&((pairs[k]&(1<<(i&~1)))!=0||
                            (pairs[k]&(1<<(j&~1)))!=0))distributed=true;
                split|=strong||distributed;
            }
            else if(arc==1){
                // Different fingers can obscure different edges. Require
                // repeated halves on both arcs. The union must include
                // a complete oriented pair plus a different corner.
                int both=a|b;
                boolean strongBoth=strong&&Integer.bitCount(b)>=3&&(b&(b>>1)&0x55)!=0;
                boolean body=strongBoth||!lowContrast&&(pairs[k]&pairs[3+k])!=0;
                split|=body&&Integer.bitCount(a)>=2&&Integer.bitCount(b)>=2&&
                        Integer.bitCount(both)>=3&&(both&(both>>1)&0x55)!=0;
            }
        }
    }

    // The rotating grid alone also matches a whole-cube roll. This gate
    // is only used AFTER a stationary body was witnessed in the arc.
    // Never invent a covered sticker or merge colors across frames.
    private boolean partialTarget(Scan s,PartialGuide p){
        if(lowContrast||!s.located||!s.aligned||s.solid||s.evidence<75||
                p.visible<7||s.cells[4]!=target[4]||p.cells[4]!=target[4])return false;
        int agree=0,changed=0;
        for(int i=0;i<9;i++){
            int a=p.cells[i],b=s.cells[i];
            // A fingertip may be labelled orange by the center sampler.
            // If the multi-patch reader abstains, that cell has no vote.
            if(a<0)continue;
            if(a!=target[i]||(b>=0&&b!=target[i]))return false;
            if(b<0)continue;
            agree++;
            if(target[i]!=original[i])changed++;
        }
        return agree>=7&&changed>=3;
    }
    private boolean enoughSamples(long now,boolean partial){
        if(votes==0||now<=lastVote||now-lastVote>95){
            votes=observedMillis=0;
            partialEnd=false;
        }
        if(votes>0)observedMillis+=(int)Math.min(50,now-lastVote);
        lastVote=now;
        partialEnd|=partial;
        return ++votes>=(partialEnd?6:5)&&observedMillis>=(lowContrast?300:partialEnd?260:200);
    }

    int update(Sight b,Scan s,int[] pixels,PartialGuide visible,int issued,int held,int top,long now){
        if(b.n!=3||b.other>=0||!b.tracker.armed||issued<6||issued>8||
                issued!=Grip.local(held,b.move)||s.oblique||pixels==null||
                pixels.length<s.w*s.h)return cancel();
        boolean full=visible.visible==9&&!visible.masked&&s.quality==9&&s.seen==9;
        if(grip<0){
            if(full&&s.side>=84&&b.cue==issued&&b.phase==Sight.GUIDE)arm(b,s,held,now);
            return -1;
        }
        if(held!=grip||s.w!=width||s.h!=height||now<=last||now-last>145||
                now-start>(goal==180?3400:2200))return cancel();
        // A fingertip often covers the corner just as the turn ends.
        // Carry an already observed split across that short obstruction
        // only while tracked features remain nearly still. Flow never votes.
        if(split&&peak>=goal-12&&s.optics!=null&&now-connected<=85&&
                s.optics.points>=6&&s.optics.delta[6]>=.4f){
            coast+=Math.abs(s.optics.delta[2]);
            if(coast<.47f)connected=now;
        }
        if(now-seen>145&&(now-seen>600||now-connected>85))return cancel();
        last=now;
        if(s.located&&s.cells[4]>=0&&s.cells[4]!=grip/4){
            // A crop one row off in the middle of a turn is an abstention.
            votes=0;
            return s.quality==9&&s.evidence>=80?cancel():-1;
        }
        if(visible.visible<7||visible.cells[4]<0){
            votes=0;return -1;
        }
        float cx=s.x+s.side*.5f,cy=s.y+s.side*.5f;
        // Allow the hand to translate while turning, limiting both the
        // per-frame displacement and the scale against the original grid.
        if(Math.abs(cx-x)>.16f*span||Math.abs(cy-y)>.16f*span||
                Math.abs(s.side-span)>.18f*span||visible.cells[4]!=grip/4)return cancel();
        int q=orientation(visible.cells,b.tracker.state);
        if(q<0){votes=0;return full?cancel():-1;}
        int turn=90*q+Math.round((float)Math.toDegrees(s.roll-roll));
        if(turn>180)turn-=360;
        if(sign==0&&Math.abs(turn)>=12)sign=turn<0?-1:1;
        int step=turn*sign;
        if(step< -150&&goal==180)step+=360;
        if(step<peak-14||step>peak+36||step>goal+18)return cancel();
        x=cx;y=cy;seen=connected=now;coast=0;
        if(full&&peak<=6&&turn==0&&q==0&&b.cue==issued){
            arm(b,s,held,now);
            return -1;
        }
        angle=step;peak=Math.max(peak,angle);
        if(!split)sampleArc(s,pixels,cx,cy);
        // Keep the same motion and body proof for complete and partly
        // occluded endpoints. A midpoint never votes for a half turn.
        boolean exact=full&&java.util.Arrays.equals(target,s.cells);
        if(!split||Math.abs(angle-goal)>12||(!exact&&!partialTarget(s,visible))){
            votes=0;return -1;
        }
        if(top>=0&&top!=Grip.world(grip,0))return cancel();
        if(!enoughSamples(now,!exact))return -1;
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
            return VisibleGrid.green(r,g,b,d,78)?2:-1;
        }
        return (r-g)*100<=48*d?5:-1;
    }
}
