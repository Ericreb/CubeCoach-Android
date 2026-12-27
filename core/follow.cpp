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
// A pose must have consistent contrast along actual edges, not merely peaks
// in the full-frame projections. Look on both sides of each predicted seam.
static float support(const Pose& a,const uint32_t* p,int w,int h,int n){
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
                for(int k=-r+2;k<=r;k+=2)if(diff(q,read(d+k))>=42){++hits;break;}
            }
            if(hits>=n*2){++strong;if(i>0&&i<n)++middle;}
            points+=hits;
        }
        if(strong<n||!middle)return 0;
    }
    return points/(10*n*(n+1));
}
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
    float high=0;
    for(int k=0;k<angles;k++){
        auto q=candidates[k];if(q.score<=0)continue;
        float ok=support(q,p,w,h,n);
        if(ok<.53f)continue;
        for(int j=0;j<96;j++)for(int i=0;i<96;i++){
            float u=(i-48)*(q.side/96.f),v=(j-48)*(q.side/96.f);
            int a=std::clamp(int(q.x+u*q.c-v*q.s+.5f),0,w-1);
            int b=std::clamp(int(q.y+u*q.s+v*q.c+.5f),0,h-1);
            square[j*96+i]=p[b*w+a];
        }
        auto g=guided(square,96,96,n,0,0,96);
        if(g.robust<n*n-1||g.vertical<n-1||g.horizontal<n-1)continue;
        float score=q.score*(.6f+.4f*ok)*(g.robust==n*n?1.f:.75f);
        if(score>high){
            high=score;out.side=q.side;
            out.x=int(q.x-.5f*q.side+.5f);out.y=int(q.y-.5f*q.side+.5f);
            out.angle=axes[k].rotation*deg;out.evidence=int(ok*100);
            out.grid=g;
        }
    }
    return out;
}
}
