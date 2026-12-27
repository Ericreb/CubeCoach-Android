#include "follow.hpp"
#include <algorithm>
#include <cmath>

namespace cube {
namespace {
constexpr int R=256, D=2*R+1;
struct Basis {
    float c,s;
    int rotation;
};
struct Axis {int center=0;float value=0;};
constexpr int angles=15;
constexpr float deg=3.14159265f/180;
struct Vote { int hist[2][D]{}; };
static int diff(uint32_t a,uint32_t b){
    int best=0;
    for(int i=0;i<24;i+=8)
        best=std::max(best,std::abs(int(a>>i&255)-int(b>>i&255)));
    return best;
}
static Axis search(const int *h,int n,int size,int center,int range){
    Axis best;
    for(int j=center-range;j<=center+range;j+=2){
        if(j-size/2<1 || j+(size+1)/2>=D)continue;
        float score=0;
        int good=0;
        for(int k=0;k<=n;k++){
            int value=h[j-size/2+(size*k+n/2)/n];
            // Limit any lone edge so a book or tabletop cannot dominate a grid.
            score+=std::min(value,size*3)*(k==0||k==n?.86f:1.f);
            good+=value>size*.35f;
        }
        if(good<n)continue;
        score-=std::abs(j-center)*.5f;
        if(score>best.value)best={j,score};
    }
    return best;
}
struct Pose{float x,y,c,s,score;int side;};
// Sample the sticker interiors without the seams and the central logo.
// A patterned surface can produce many edge votes despite having just one hue.
static bool smoothStickers(const uint32_t* tile,int n,const Pose& pose,
                           const uint32_t* pixels,int w,int h,uint8_t color){
    int strong=0,total=0,cornerEdges=0,corners=0;
    const int cell=96/n,pad=cell/5;
    for(int y=pad;y<96-pad;y++)for(int x=pad;x<96-pad;x++){
        int a=std::min(x%cell,cell-1-x%cell),b=std::min(y%cell,cell-1-y%cell);
        if(std::min(a,b)<pad||std::min(a,b)>cell*3/10)continue;
        int i=x+96*y,dx=x%cell<cell/2?2:-2,dy=y%cell<cell/2?192:-192;
        bool edge=std::max(diff(tile[i],tile[i+dx]),diff(tile[i],tile[i+dy]))>=40;
        strong+=edge;
        ++total;
        if(std::max(a,b)<=cell/4){cornerEdges+=edge;++corners;}
    }
    if(strong*100<6*total)return true;
    // Printed centers can cover most of a tile. In that case require clean
    // corners AND a change of color beyond at least two sides of the square.
    if(cornerEdges*100>=6*corners)return false;
    int distinct=0;
    for(int side=0;side<4;side++){
        int different=0;
        for(int j=0;j<7;j++){
            float d=(side<2?1:-1)*(.5f+.22f/n)*pose.side,t=(j-3)*pose.side/8.f;
            float u=side%2?d:t,v=side%2?t:d;
            int x=int(pose.x+u*pose.c-v*pose.s+.5f),y=int(pose.y+u*pose.s+v*pose.c+.5f);
            if(x>=0&&x<w&&y>=0&&y<h&&classify(pixels[y*w+x])!=color)++different;
        }
        if(different>=5)++distinct;
    }
    return distinct>=2;
}
// Track the weakest support as well as the average over all grid lines.
struct Lines {
    int rim=100,cut=100; // weakest line in each family, percent of its samples with an edge
};
static float support(const Pose& a,const uint32_t* p,int w,int h,int n,Lines& lines){
    float points=0;
    auto at=[&](float u,float v){
        int x=int(a.x+u*a.c-v*a.s+.5f),y=int(a.y+u*a.s+v*a.c+.5f);
        return p[std::clamp(y,0,h-1)*w+std::clamp(x,0,w-1)];
    };
    int r=std::max(4,a.side/(n*8));
    for(int axis=0;axis<2;axis++){
        int strong=0,middle=0;
        for(int i=0;i<=n;i++){
            float d=a.side*(float(i)/n-.5f);
            int hits=0;
            for(int j=0;j<n*5;j++){
                float t=a.side*((j+.5f)/(5*n)-.5f);
                auto read=[&](float f){return axis?at(t,f):at(f,t);};
                auto q=read(d-r);
                for(int k=-r+1;k<=r;k++)if(diff(q,read(d+k))>=42){++hits;break;}
            }
            if(hits>=n*2){++strong;if(i>0&&i<n)++middle;}
            int& weakest=(i==0||i==n)?lines.rim:lines.cut;
            weakest=std::min(weakest,100*hits/(n*5));
            points+=hits;
        }
        if(strong<n||!middle)return 0;
    }
    return points/(10*n*(n+1));
}
// The square detector can miss the dominant face in a two-face view. Look
// for four longitudinal edges whose spacing shrinks with depth and recover
// the two converging rims independently. Correct the perspective *before*
// reading the nine cells. Keep these readings for state checks only: a
// square guide or a turn arrow on this oblique face would be misleading.
struct Receding {
    const uint32_t* p;
    int w,h;
    Basis b;
    bool transposed;
    // Coordinates in the longitudinal Hough basis, relative to image center.
    uint32_t at(float u,float v) const {
        if(transposed)std::swap(u,v);
        int x=int(w*.5f+u*b.c-v*b.s+.5f), y=int(h*.5f+v*b.c+u*b.s+.5f);
        return x>=0&&x<w&&y>=0&&y<h?p[y*w+x]:0;
    }
    struct Border {int v,value;};
    static constexpr int maxPeaks=14;
    // Find cross-line peaks inside a column. Use only local maxima supported
    // by adjacent scan lines, not a single noisy pixel.
    int peaks(float u,Border* out) const {
        int count=0;
        int limit=std::min(R-4,(transposed?w:h)/2);
        for(int v=-limit;v<limit;v+=2){
            int value=0;
            for(int du=-3;du<=3;du+=3){
                auto a=at(u+du,v-2),z=at(u+du,v+2);
                if(a&&z)value+=std::min(75,diff(a,z));
            }
            if(value<105)continue;
            if(count&&v-out[count-1].v<=6){
                if(value>out[count-1].value)out[count-1]={v,value};
            }else{
                if(count==maxPeaks)return 0; // usually fabric, text or a keyboard
                out[count++]={v,value};
            }
        }
        return count;
    }
    struct Quad {
        float start,width,top,bottom,taper,drop;
        // The height ratio of the far and near edges fixes the perspective
        // division along a receding line. Thus all cuts must agree, even
        // in runs of multiple identical colors.
        float fraction(float t) const {return t/(taper+(1-taper)*t);}
        float y(float a,float t) const {return top+a*drop+(bottom-top)*(1-(1-taper)*a)*t;}
    };
    int support(const Quad& q) const {
        int total=0;
        for(int i:{0,3,1,2})for(int cross=1;cross>=0;--cross){
            int hits=0;
            for(int j=0;j<12;j++){
                float a=q.fraction(cross?(j+.5f)/12:i/3.f);
                float x=q.start+a*q.width, y=q.y(a,cross?i/3.f:(j+.5f)/12);
                float du=cross?0:4,dv=cross?5:0;
                auto a0=at(x-du,y-dv),b0=at(x+du,y+dv);
                if(!a0||!b0)continue;
                if(diff(a0,b0)>=35||diff(a0,at(x,y))>=35)++hits;
            }
            if(hits<(i%3==0?7:3))return 0;
            total+=hits;
        }
        return total;
    }
    // Project the very same geometry used to rectify stickers. The mapping
    // reverses both transposition and scanning from the common ridge.
    void project(const Quad& pose,float* p) const {
        for(int j=0;j<4;j++){
            float u=(j==1||j==2)?1.f:0.f,v=j>=2?1.f:0.f;
            if(transposed)std::swap(u,v);
            float t=pose.width<0?1-u:u;
            float x=pose.start+pose.width*t,y=pose.y(t,v);
            if(transposed)std::swap(x,y);
            p[2*j]=.5f*w+x*b.c-y*b.s;
            p[2*j+1]=.5f*h+y*b.c+x*b.s;
        }
    }
    bool sample(const Quad& pose,Grid& g) const {
        thread_local uint32_t tile[96*96];
        for(int j=0;j<96;j++)for(int i=0;i<96;i++){
            float u=(i+.5f)/96,v=(j+.5f)/96;
            if(transposed)std::swap(u,v);
            float t=pose.fraction(pose.width<0?1-u:u);
            tile[96*j+i]=at(pose.start+pose.width*t,pose.y(t,v));
        }
        g=guided(tile,96,96,3,0,0,96);
        if(g.robust!=9||g.horizontal<2||g.vertical<2||g.horizontal+g.vertical<7)return false;
        int mask=0,colors=0;
        for(int i=0;i<9;i++){
            if(g.agreement[i]<85)return false;
            int bit=1<<g.color[i];
            if(!(mask&bit))++colors;
            mask|=bit;
        }
        return colors>=3;
    }
    // A false candidate can straddle the crease, merging columns of
    // different faces into one grid. Require a second receding plane on
    // the opposite side of the very same edge with compatible dimensions.
    int neighbor(const Quad& q,const int* lines,int count,Quad& other) const {
        float height=q.bottom-q.top;
        float u=q.width/(height*q.taper);
        int best=0;
        for(int i=0;i<count;i++){
            float width=lines[i]-q.start;
            if(q.width*width>=0||std::abs(width)<std::max(38.f,.20f*height)
                    ||std::abs(width)>std::abs(q.width)*1.08f)continue;
            // The two projected widths divided by their far heights
            // approximate sin and cos of the yaw. Allow a generous margin
            // for off-axis perspective and small deviations from level.
            for(int scale=55;scale<=90;scale+=5){
                float taper=scale*.01f,v=width/(height*taper);
                float length=u*u+v*v;
                if(length<.72f||length>1.36f)continue;
                for(int bias=-1;bias<=1;bias++){
                    float drop=(1-taper)*height*.5f+width*.08f*bias;
                    Quad candidate{q.start,width,q.top,q.bottom,taper,drop};
                    int score=support(candidate);
                    if(score>best){other=candidate;best=score;}
                }
            }
        }
        return best;
    }
    int match(float start,float width,const int* lines,int count,Fit& result,int best) const {
        Border near[maxPeaks],far[maxPeaks];
        int a=peaks(start+.18f*width,near),z=peaks(start+.87f*width,far);
        if(a<2||z<2)return best;
        float side=std::abs(width);
        Quad pose{};
        int score=63;
        for(int i=0;i<a;i++)for(int j=a-1;j>i;j--){
            float hi=near[j].v-near[i].v;
            if(hi<1.08f*side||hi>1.77f*side)continue;
            for(int k=0;k<z;k++)for(int m=z-1;m>k;m--){
                float low=far[m].v-far[k].v;
                float drop=(far[k].v-near[i].v)/.69f;
                float rise=(near[j].v-far[m].v)/.69f;
                if(std::min(drop,rise)<side*.04f||std::max(drop,rise)>side*.4f)continue;
                float top=near[i].v-.18f*drop,bottom=near[j].v+.18f*rise;
                float ratio=(low-.13f*(drop+rise))/(bottom-top);
                if(ratio<.59f||ratio>.85f)continue;
                Quad q{start,width,top,bottom,ratio,drop};
                int s=support(q);
                if(s>=score){score=s;pose=q;}
            }
        }
        if(score<=63)return best;
        Quad other{};
        int paired=neighbor(pose,lines,count,other);
        if(paired<56||score+paired<=best)return best;
        Grid g,second;
        if(!sample(pose,g))return best;
        bool valid=sample(other,second);
        if(valid&&((second.color[4]-1)/2==(g.color[4]-1)/2))return best;
        if(valid){
            project(pose,result.corners);project(other,result.corners+8);
            float a=std::abs(pose.width)/((pose.bottom-pose.top)*pose.taper);
            float b2=std::abs(other.width)/((other.bottom-other.top)*other.taper);
            float ray=std::atan((width<0?start:-start)/(std::min(w,h)*1.3f));
            result.tilt=std::clamp(std::atan2(b2,a)+ray,.07f,1.5f);
        }
        result.adjacent=valid?second:Grid{};
        result.direction=valid?(transposed?(width>0?0:2):(width>0?3:1)):-1;
        float t=pose.fraction(.5f),x=start+width*t,y=pose.y(t,.5f);
        if(transposed)std::swap(x,y);
        result.side=int(side);
        result.x=int(w*.5f+x*b.c-y*b.s-side*.5f+.5f);
        result.y=int(h*.5f+y*b.c+x*b.s-side*.5f+.5f);
        result.angle=b.rotation*deg;
        result.grid=g;
        result.evidence=1;
        return score+paired;
    }
    int fit(const int* hist,Fit& result,int best)const {
        int sum=0,bins[D]{};
        for(int i=0;i<D;i++){
            sum+=hist[i];if(i>=9)sum-=hist[i-9];
            if(i>=4)bins[i-4]=sum;
        }
        int minSide=std::min(w,h),lines[9],count=0;
        // Cap the number of hypotheses on cluttered scenes.
        for(;count<9;count++){
            int pos=int(std::max_element(bins,bins+D)-bins);
            if(bins[pos]<minSide*.19f)break;
            lines[count]=pos-R;
            std::fill(bins+std::max(0,pos-10),bins+std::min(D,pos+11),0);
        }
        for(int i=0;i<std::min(3,count);i++)for(int j=0;j<count;j++){
            float start=lines[i],width=lines[j]-start;
            if(std::abs(width)<.32f*minSide||std::abs(width)>.72f*minSide)continue;
            int mask=0;
            for(int k=0;k<count;k++){
                float a=(lines[k]-start)/width;
                if(a>=.34f&&a<=.49f)mask|=1;
                if(a>=.66f&&a<=.81f)mask|=2;
            }
            if(mask==3)best=match(start,width,lines,count,result,best);
        }
        return best;
    }
};
}
Fit follow(const uint32_t* p,int w,int h,int n,int x,int y,int side){
    Fit out;
    if(!p||w<48||h<48||w>320||h>320||(n!=2&&n!=3)||side<30||side>std::min(w,h)
            ||x<0||y<0||x>w-side||y>h-side)return out;
    // Each pixel votes in a narrow angular band in the normal direction.
    // Projection bins cover even the diagonal of a 320 x 320 input.
    thread_local Vote votes[angles];
    Basis axes[angles];
    for(int i=0;i<angles;i++){
        int a=6*(i-7);axes[i]={std::cos(a*deg),std::sin(a*deg),a};
        votes[i]=Vote{};
    }
    int strong=0;
    for(int j=2;j<h-2;j+=2)for(int i=2;i<w-2;i+=2){
        const uint32_t* b=p+j*w+i;
        int dx=0,dy=0,maxg=0;
        for(int k=0;k<24;k+=8){
            int u=int(b[2]>>k&255)-int(b[-2]>>k&255);
            int v=int(b[2*w]>>k&255)-int(b[-2*w]>>k&255);
            int g=u*u+v*v;
            if(g>maxg){dx=u;dy=v;maxg=g;}
        }
        // A narrow joint can land exactly between the stride-two taps.
        // Use odd offsets for a second gradient before discarding a pixel.
        if(maxg<45*45)for(int k=0;k<24;k+=8){
            int u=int(b[1]>>k&255)-int(b[-1]>>k&255);
            int v=int(b[w]>>k&255)-int(b[-w]>>k&255);
            int g=u*u+v*v;
            if(g>maxg){dx=u;dy=v;maxg=g;}
        }
        if(maxg<45*45)continue;
        ++strong;
        float u=i-.5f*w,v=j-.5f*h;
        for(int k=0;k<angles;k++){
            auto a=axes[k];
            float gx=std::abs(dx*a.c+dy*a.s),gy=std::abs(dy*a.c-dx*a.s);
            if(std::min(gx,gy)>.55f*std::max(gx,gy))continue;
            bool vert=gy>gx;
            float f=vert?v*a.c-u*a.s:u*a.c+v*a.s;
            votes[k].hist[vert][int(R+f+.5f)]++;
        }
    }
    if(strong<90)return out;
    int shortSide=std::min(w,h);
    float dx=x+side*.5f-w*.5f,dy=y+side*.5f-h*.5f;
    int span=std::min(54,int(.24f*shortSide));
    Pose candidates[angles]{};
    for(int k=0;k<angles;k++){
        auto a=axes[k];
        int pass[2][D]{};
        for(int d=0;d<2;d++){
            int sum=0;
            for(int i=0;i<D;i++){
                sum+=votes[k].hist[d][i];
                if(i>=9)sum-=votes[k].hist[d][i-9];
                if(i>=4)pass[d][i-4]=sum;
            }
        }
        int u0=R+int(dx*a.c+dy*a.s),v0=R+int(dy*a.c-dx*a.s);
        for(int s=std::max(48,int(shortSide*.37f));s<=shortSide*.96f;s+=3){
            auto u=search(pass[0],n,s,u0,span),v=search(pass[1],n,s,v0,span);
            if(u.value<=0||v.value<=0)continue;
            float xx=w*.5f+(u.center-R)*a.c-(v.center-R)*a.s;
            float yy=h*.5f+(u.center-R)*a.s+(v.center-R)*a.c;
            float r=s*.46f*(a.c+std::abs(a.s));
            if(xx<r||xx>w-r||yy<r||yy>h-r)continue;
            float score=(u.value+v.value)*(.85f+.15f*side/s)-std::abs(s-side)*.35f;
            if(score>candidates[k].score)candidates[k]={xx,yy,a.c,a.s,score,s};
        }
    }
    // Resample a small tile only for plausible poses. The original preview
    // and its color overlay stay in camera coordinates.
    thread_local uint32_t square[96*96];
    float high=0,maskedScore=0;
    Fit masked;
    for(int k=0;k<angles;k++){
        auto q=candidates[k];if(q.score<=0)continue;
        Lines lines;
        float ok=support(q,p,w,h,n,lines);
        // Three equally spaced lines may have been indexed one row off
        // when thumbs hide the fourth. Check the other four origins using
        // independent edges. Never shift because a color is expected.
        if(n==3&&ok>=.48f&&lines.rim<27){
            const Pose base=q;
            float bestRim=ok+.002f*lines.rim+.08f;
            for(int offset=0;offset<4;offset++){
                Pose alt=base;
                float step=alt.side*(offset>=2?-.33333f:.33333f);
                alt.x+=step*(offset&1?-alt.s:alt.c);
                alt.y+=step*(offset&1?alt.c:alt.s);
                float pad=.45f*alt.side*(alt.c+std::abs(alt.s));
                if(alt.x<pad||alt.x>w-pad||alt.y<pad||alt.y>h-pad)continue;
                Lines borders;
                float score=support(alt,p,w,h,n,borders);
                float merit=score+.002f*borders.rim;
                if(score>=.63f&&borders.cut>=20&&borders.rim>=33&&merit>bestRim){
                    bestRim=merit;ok=score;lines=borders;q=alt;
                }
            }
        }
        if(ok<.53f)continue;
        for(int j=0;j<96;j++)for(int i=0;i<96;i++){
            float u=(i-48)*(q.side/96.f),v=(j-48)*(q.side/96.f);
            int a=std::clamp(int(q.x+u*q.c-v*q.s+.5f),0,w-1);
            int b=std::clamp(int(q.y+u*q.s+v*q.c+.5f),0,h-1);
            square[j*96+i]=p[b*w+a];
        }
        auto g=guided(square,96,96,n,0,0,96);
        if(g.vertical<n-1||g.horizontal<n-1)continue;
        if(g.robust<n*n-1){
            // A finger can cover more than one sticker. Retain the measured
            // geometry only if its outer rim AND both seam families survive.
            // This is never a full scan or a fallback for a pair.
            if(n==3&&g.robust>=6&&ok>=.60f&&lines.rim>=25&&lines.cut>=20){
                float strength=q.score*ok*g.robust;
                if(strength>maskedScore){
                    maskedScore=strength;
                    masked.x=int(q.x-.5f*q.side+.5f);masked.y=int(q.y-.5f*q.side+.5f);
                    masked.side=q.side;masked.angle=axes[k].rotation*deg;
                    masked.evidence=int(ok*100);masked.grid=g;
                }
            }
            continue;
        }
        float score=q.score*(.6f+.4f*ok)*(g.robust==n*n?1.f:.75f);
        if(score>high){
            high=score;out.side=q.side;
            out.x=int(q.x-.5f*q.side+.5f);out.y=int(q.y-.5f*q.side+.5f);
            out.angle=axes[k].rotation*deg;out.evidence=int(ok*100);
            out.grid=g;
            // A solid piece of paper can give n*n identical color votes. Require
            // all four sides and every inner boundary, plus independent seam
            // evidence from the resampled tile. Rounded, nearly gapless pieces
            // still have visible joints near the corners of each sticker.
            bool uniform=g.robust==n*n;
            for(int i=0;i<n*n;i++)if(g.color[i]!=g.color[0]||g.agreement[i]<80)uniform=false;
            const int seams=g.horizontal+g.vertical;
            bool clear=seams>=(n==2?3:10);
            bool narrow=lines.cut>=40 && seams>=(n==2?2:6);
            out.solidGrid=uniform && out.evidence>=65 && lines.rim>=40 && lines.cut>=20
                    && (clear||narrow) && smoothStickers(square,n,q,p,w,h,g.color[0]);
        }
    }
    if(n==3&&out.evidence<78){
        Fit sideView;
        // At least 132 of 192 probes across the two perspective grids.
        // Test both axes in the already computed near-upright Hough bins.
        int best=131;
        for(int offset:{0,-1,1,-2,2})for(int d:{0,1}){
            int i=angles/2+offset;
            Receding r{p,w,h,axes[i],bool(d)};
            best=r.fit(votes[i].hist[d],sideView,best);
        }
        if(sideView.evidence)return sideView;
    }
    return out.evidence?out:masked;
}
}
