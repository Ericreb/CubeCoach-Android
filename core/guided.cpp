#include "guided.hpp"
#include <algorithm>
#include <cstdlib>
namespace cube {
namespace {
int channel(uint32_t v,int k){return int((v>>(8*k))&255);}
int diff(uint32_t a,uint32_t b){
    int d=0;
    for(int i=0;i<3;++i)d=std::max(d,std::abs(channel(a,i)-channel(b,i)));
    return d;
}
// A boundary can be a color change or a fine seam between two same-color
// stickers. Require coherent contrast near the expected cell boundary.
bool seam(const uint32_t* p,int w,int x,int y,int step,bool across){
    int hits=0;
    auto at=[&](int u,int v){return p[(y+(across?v:u))*w+x+(across?u:v)];};
    for(int j=-1;j<=1;++j){
        int v=j*step/6,a=step/3;
        uint32_t left=at(-a,v),right=at(a,v);
        if(diff(left,right)>=42){++hits;continue;}
        for(int k=-a+1;k<a;k++){
            auto q=at(k,v);
            if(std::min(diff(q,left),diff(q,right))>44){++hits;break;}
        }
    }
    return hits>=2;
}
}
Grid guided(const uint32_t* p,int w,int h,int n,int x,int y,int s){
    Grid out;
    if(!p||w<32||h<32||w>320||h>320||(n!=2&&n!=3)||
        s<30||s>w||s>h||x<0||y<0||x>w-s||y>h-s)return out;
    for(int k=0;k<n*n;k++){
        int col=k%n,row=k/n;
        int cx=x+(2*col+1)*s/(2*n),cy=y+(2*row+1)*s/(2*n);
        int votes[7]={},count=0;
        uint8_t channels[3][49];
        // Slightly wider center ring ignores many printed logos.
        int r=(k==4&&n==3)?28:22;
        for(int j=-3;j<=3;j++)for(int i=-3;i<=3;i++){
            if(n==3&&k==4&&std::abs(i)<=1&&std::abs(j)<=1)continue;
            int u=cx+i*r*s/(300*n),v=cy+j*r*s/(300*n);
            uint32_t q=p[v*w+u];
            ++votes[classify(q)];
            for(int c=0;c<3;c++)channels[c][count]=channel(q,c);
            ++count;
        }
        // A per-channel median resists glare, black logos and dark gaps.
        for(int c=0;c<3;c++){
            uint8_t* b=channels[c];
            std::nth_element(b,b+count/2,b+count);
            out.rgb[k]|=uint32_t(b[count/2])<<(8*c);
        }
        int color=classify(out.rgb[k]);
        for(int i=1;i<=6;i++)if(votes[i]*2>count)color=i;
        int agreement=color==0?0:votes[color]*100/count;
        out.color[k]=agreement>=45?color:0;
        out.agreement[k]=agreement;
        out.robust+=agreement>=72;
        if(col>0&&seam(p,w,x+col*s/n,cy,s/n,true))out.horizontal++;
        if(row>0&&seam(p,w,cx,y+row*s/n,s/n,false))out.vertical++;
    }
    return out;
}
}
