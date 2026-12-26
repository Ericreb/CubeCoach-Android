#include "vision.hpp"
#include <math.h>

namespace cube {
static inline float norm2(Vec a){return a.x*a.x+a.y*a.y;}
static inline float dot(Vec a,Vec b){return a.x*b.x+a.y*b.y;}
static inline int hi(int a,int b){return a>b?a:b;}
static inline int lo(int a,int b){return a<b?a:b;}
static inline int light(uint32_t c){return int(((c>>16)&255)+((c>>7)&510)+(c&255))>>2;}

// Hue sectors are explicit so this also works on targets without OpenCV.
uint8_t classify(uint32_t c) {
    int r=(c>>16)&255, g=(c>>8)&255, b=c&255;
    int top=hi(r,hi(g,b)), delta=top-lo(r,lo(g,b));
    if(top<40) return Unknown;
    if(delta*100<top*32 || (top==r && (g-b)*100>delta*36 && delta*100<top*47)) return top>=94?White:Unknown;
    if(delta<20) return Unknown;
    if(top==r) {
        if(g-b < -delta*57/100) return Unknown;
        // Bright fluorescent orange often clips the red channel. In that
        // case red and orange can share almost the same hue.
        if((g-b)*100<delta*14) {
            if(r>=180 && g*100>=r*37 && (g-b)*100>=-delta*4)return Orange;
            return Red;
        }
        if((g-b)*100<delta*70) return Orange;
        return Yellow;
    }
    if(top==g) {
        if((r-b)*100>delta*52) return Yellow;
        if((b-r)*100>delta*85) return Unknown;
        return Green;
    }
    return (r-g)*100>delta*60 ? Unknown : Blue;
}
void rotateCW(const uint8_t* src,uint8_t* dst,int n){
    for(int i=0;i<n*n;++i) dst[(i%n)*n+n-1-i/n]=src[i];
}
Turn compare(const uint8_t* a,const uint8_t* b,int n) {
    if(n!=2 && n!=3) return Different;
    uint8_t current[9], next[9];
    for(int i=0;i<n*n;++i) {
        if(!a[i] || !b[i]) return Different;
        current[i]=a[i];
    }
    Turn result=Different;
    for(int k=0;k<4;++k) {
        bool same=true;
        for(int i=0;i<n*n;++i) if(current[i]!=b[i]) same=false;
        if(same) {
            if(result!=Different) return Ambiguous;
            result=static_cast<Turn>(k);
        }
        rotateCW(current,next,n);
        for(int i=0;i<n*n;++i) current[i]=next[i];
    }
    return result;
}

void Tracker::reset(){last={};streak=misses=mode=count=0;}
void Tracker::components(const uint32_t* p,int w,int h,bool local) {
    const int W=w/2,H=h/2;
    int x0=0,y0=0,x1=W,y1=H;
    if(local) {
        Vec middle=last.origin+(last.col+last.row)*((mode-1)*.5f);
        float range=mode*.52f*sqrtf(norm2(last.col)+norm2(last.row));
        x0=hi(0,int(middle.x*.5f-range)); x1=lo(W,int(middle.x*.5f+range+1));
        y0=hi(0,int(middle.y*.5f-range)); y1=lo(H,int(middle.y*.5f+range+1));
    }
    count=0;
    for(int y=y0;y<y1;++y) for(int x=x0;x<x1;++x) {
        int k=2*y*w+2*x;
        uint8_t c=classify(p[k]);
        if(c==Orange)c=Red; // geometry should not break on warm-color boundaries

        // Suppress sharp dark seams even between adjoining stickers of the same hue.
        if(c && x>0 && y>0 && (light(p[k])-light(p[k-1])>38 ||
                                  light(p[k])-light(p[k-w])>38)) c=0;
        mask[y*W+x]=c;
    }
    for(int y=y0;y<y1;++y) for(int x=x0;x<x1;++x) {
        int off=y*W+x;
        uint8_t color=mask[off];
        if(!color) continue;
        int left=x,right=x,bottom=y,head=0,tail=0,sx=0,sy=0;
        auto put=[&](int j) { if(mask[j]==color) {mask[j]=0; fifo[tail++]=uint16_t(j);} };
        put(off);
        while(head<tail) {
            int k=fifo[head++], yy=k/W, xx=k-yy*W;
            left=lo(xx,left);right=hi(xx,right);bottom=hi(bottom,yy);
            sx+=xx;sy+=yy;
            if(xx>x0) put(k-1);
            if(xx+1<x1) put(k+1);
            if(yy>y0) put(k-W);
            if(yy+1<y1) put(k+W);
        }
        int a=right-left+1, b=bottom-y+1;
        if(tail<7 || tail>W*H/(mode*mode) || a*10>b*18 || b*10>a*18 ||
           100*tail<35*a*b || left==x0 || right==x1-1 || y==y0 || bottom==y1-1) continue;
        Blob item={{2.f*sx/tail,2.f*sy/tail},2.f*sqrtf(float(tail)),color};
        if(count<44) blobs[count++]=item;
        else {
            int smallest=0;
            for(int j=1;j<44;++j) if(blobs[j].size<blobs[smallest].size) smallest=j;
            if(item.size>blobs[smallest].size) blobs[smallest]=item;
        }
    }
}
// The interior, not the component label, determines the color. A local
// average prevents a specular spot or a single noisy pixel flipping the hue.
static int patch(const uint32_t* p,int w,int h,Vec v,Vec dx,Vec dy,uint8_t& color) {
    int channels[3]={}, votes[7]={};
    for(int i=-1;i<=1;++i) for(int j=-1;j<=1;++j) {
        Vec q=v+(dx*float(i)+dy*float(j))*.21f;
        int x=int(q.x+.5f),y=int(q.y+.5f);
        if(x<0 || y<0 || x>=w || y>=h) return 0;
        uint32_t rgb=p[y*w+x];
        for(int k=0;k<3;k++) channels[k]+=(rgb>>(8*k))&255;
        int c=classify(rgb);
        votes[c==Orange?Red:c]++;
    }
    color=classify((channels[0]+4)/9|(((channels[1]+4)/9)<<8)|(((channels[2]+4)/9)<<16));
    if(!color)return 0;
    return votes[color==Orange?int(Red):int(color)];
}
// A missing connected component is not enough to infer a sticker. Require
// dark dividers near its predicted edges, including both axes. This makes
// the relaxed fit specific to cubes with visible seams.
static bool rim(const uint32_t* p,int w,int h,Vec center,Vec dx,Vec dy) {
    int confirmed=0;
    auto peak=[&](Vec q) {
        int x=int(q.x+.5f),y=int(q.y+.5f);
        if(x<0||y<0||x>=w||y>=h)return 256;
        auto c=p[y*w+x];
        return hi((c>>16)&255,hi((c>>8)&255,c&255));
    };
    int base=peak(center);
    for(int k=0;k<4;k++){
        Vec u=(k<2?dx:dy)*(k%2?1.f:-1.f), v=k<2?dy:dx;
        int hits=0;
        for(int j=-1;j<=1;++j) {
            int darkest=256;
            for(int step=9;step<=16;++step)
                darkest=lo(darkest,peak(center+u*(step*.04f)+v*(j*.21f)));
            hits+=darkest*100<base*76 && darkest<130;
        }
        if(hits>=2)++confirmed;
    }
    return confirmed>=3;
}
Face Tracker::fit(const uint32_t* p,int w,int h,int n) const {
    Face best{};
    const int required=4;
    if(count<required) return best;
    // Enumerate two adjacent edges from any of the four corners. Reject geometry
    // before sampling. Basis points right/down on the user's unmirrored image.
    for(int i=0;i<count;++i) for(int a=0;a<count;++a) {
        Vec u=blobs[a].center-blobs[i].center;
        float uu=norm2(u), s=blobs[i].size;
        if(fabsf(u.y)>.86f*fabsf(u.x) || uu<.92f*s*s || uu>3.2f*s*s ||
           fabsf(blobs[a].size-s)>.43f*s) continue;
        for(int b=0;b<count;++b) {
            Vec v=blobs[b].center-blobs[i].center;
            float vv=norm2(v);
            if(fabsf(v.x)>.86f*fabsf(v.y) || vv<uu*.48f || vv>uu*2.08f ||
               fabsf(dot(u,v))>.34f*sqrtf(uu*vv) || fabsf(blobs[b].size-s)>.43f*s) continue;
            Vec start=blobs[i].center;
            Vec dx=u,dy=v;
            if(u.x<0) {start=start+u*(n-1); dx=u*-1.f;}
            if(v.y<0) {start=start+v*(n-1); dy=v*-1.f;}
            Face f{}; f.origin=start;f.col=dx;f.row=dy;
            float penalty=0;
            int indices[9];
            for(int k=0;k<n*n;++k) {
                Vec pred=start+dx*(k%n)+dy*(k/n);
                float near2=(uu+vv)*.055f;int id=-1;
                for(int t=0;t<count;++t){
                    float d=norm2(blobs[t].center-pred);
                    if(d<near2 && fabsf(blobs[t].size-s)<s*.51f){id=t;near2=d;}
                }
                indices[k]=id;
                if(id<0)continue;
                penalty+=near2/(uu+vv);
                f.matched++;
            }
            if(f.matched<required) continue;
            // Least squares affine refinement over only the observed centers.
            float meanX=0,meanY=0;
            Vec middle{};
            for(int k=0;k<n*n;k++) if(indices[k]>=0){
                meanX+=k%n;meanY+=k/n;middle=middle+blobs[indices[k]].center;
            }
            meanX/=f.matched;meanY/=f.matched;middle=middle*(1.f/f.matched);
            float xx=0,yy=0,xy=0;
            Vec sx{},sy{};
            for(int k=0;k<n*n;k++)if(indices[k]>=0){
                float x=k%n-meanX,y=k/n-meanY;
                Vec q=blobs[indices[k]].center-middle;
                xx+=x*x;yy+=y*y;xy+=x*y;sx=sx+q*x;sy=sy+q*y;
            }
            float det=xx*yy-xy*xy;
            if(det<.1f)continue;
            dx=(sx*yy-sy*xy)*(1.f/det);dy=(sy*xx-sx*xy)*(1.f/det);
            f.col=dx; f.row=dy;f.origin=middle-dx*meanX-dy*meanY;
            // Reject 2x2 subsets of a larger regular grid, when the extra row is visible.
            int extra=0;
            if(n==2) for(int k=0;k<2;++k) for(int sign=-1;sign<=2;sign+=3) {
                Vec side=f.origin+dx*sign+dy*k;
                Vec edge=f.origin+dx*k+dy*sign;
                for(int t=0;t<count;++t)
                    if(fabsf(blobs[t].size-s)<s*.38f &&
                       (norm2(blobs[t].center-side)<.046f*uu ||
                        norm2(blobs[t].center-edge)<.046f*vv)) ++extra;
            }
            if(extra>=2) continue;
            int samples=0,diversity=0;
            for(int k=0;k<n*n;++k) {
                Vec sample=f.origin+dx*(k%n)+dy*(k/n);
                int pts=patch(p,w,h,sample,dx,dy,f.cells[k]);
                if(indices[k]<0 && !rim(p,w,h,sample,dx,dy)){samples=0;break;}
                diversity|=1<<f.cells[k];
                if(pts<6){samples=0;break;}
                samples+=pts;
            }
            if(!samples || !(diversity&(diversity-1))) continue;
            // A lone differing sticker in a nearly uniform 3x3 face is often a
            // printed logo or glare. Ask for a richer pattern in this lesson.
            if(n==3){
                int counts[7]={}, maxCount=0;
                for(auto color:f.cells) maxCount=hi(maxCount,++counts[color]);
                if(maxCount>=8)continue;
            }
            float err=(n*n-f.matched)*1.6f+penalty*70.f/(n*n) + fabsf(dot(dx,dy))*20.f/sqrtf(uu*vv);
            f.score=lo(100,int(100.f*samples/(9*n*n)-err+.5f));
            if(f.score>=86 && (f.score>best.score || (f.score==best.score && norm2(dx)>norm2(best.col)))) best=f;
        }
    }
    return best;
}

Result Tracker::push(const uint32_t* p,int w,int h,int n){
    if(!p || w<32 || h<32 || w>320 || h>320 || w%2 || h%2 ||
       w*h>4*MaxPixels || (n!=2 && n!=3)){reset();return {};}
    if(mode!=n) {reset();mode=n;}
    bool local=last.score && !misses;
    components(p,w,h,local);
    Face f=fit(p,w,h,n);
    if(!f.score) {
        streak=0;
        if(++misses>=3){last={};misses=3;}
        return {{},last.score ? Uncertain:Searching,0,local};
    }
    bool consistent=last.score && misses==0 &&
        norm2(f.origin-last.origin)+norm2(f.col-last.col)+norm2(f.row-last.row)<.045f*norm2(f.col);
    for(int i=0;i<n*n;++i) if(f.cells[i]!=last.cells[i]) consistent=false;
    streak=consistent?lo(1000,streak+1):1;
    misses=0;last=f;
    return {f,streak>=4?Stable:Settling,streak,local};
}
}
