#pragma once
#include "vision.hpp"
#include <algorithm>
#include <cmath>

// Local 6-DOF registration of a *known* 3x3. Only the model and a display
// cue use this fit. No projected label, pose or residual is a move observation.
// Camera rotation rows: image right, image up, towards the user; then the
// image position of the cube's center and its size at the center depth.
namespace cube::reproject {
struct Pose { float r[9],x,y,size; };
struct Score {
    float value=-20;
    int match=0, conflict=0, centers=0, support=0;
};
struct Point { float x,y,z; };
inline Point operator+(Point a,Point b){return {a.x+b.x,a.y+b.y,a.z+b.z};}
inline Point operator*(Point a,float k){return {a.x*k,a.y*k,a.z*k};}
struct Fit {
    const uint32_t* image;
    int w,h;
    const int8_t* state;
    float focal;
    static Point axis(const Pose& p,int i){
        int k=std::abs(i)-1;
        return Point{p.r[k],-p.r[k+3],p.r[k+6]}*(i<0?-1.f:1.f);
    }
    static int color(uint32_t c){
        int r=c>>16&255,g=c>>8&255,b=c&255;
        int hi=std::max({r,g,b}),d=hi-std::min({r,g,b});
        if(hi<53)return -1;
        if(d*100<hi*26)return hi>=103?0:-1;
        // Low chroma skin, joints, specular highlights and ambiguous warm
        // reds supply no directional evidence.
        if(d*100<hi*48)return -1;
        if(hi==r&&b*100>r*39&&g<r*.8f)return -1;
        constexpr int order[]={-1,0,3,1,4,2,5};
        return order[classify(c)];
    }
    int contrast(int x,int y)const{
        if(x<2||y<2||x>=w-2||y>=h-2)return 0;
        auto a=image+y*w+x;
        int m=0;
        for(int k=0;k<=16;k+=8){
            int i=a[2]>>k&255,j=a[-2]>>k&255,u=a[2*w]>>k&255,v=a[-2*w]>>k&255;
            m=std::max({m,std::abs(i-j),std::abs(u-v)});
        }
        return std::min(m,100);
    }
    Score score(const Pose& p)const{
        if(!(p.size>32&&p.size<.97f*std::min(w,h)&&p.x>=0&&p.x<w&&p.y>=0&&p.y<h))return {};
        constexpr int face[6]={2,1,3,-2,-1,-3},right[6]={1,-3,1,1,3,-1},down[6]={3,-2,-2,-3,-2,-2};
        Score s;
        float total=0,weight=0;
        const float inv=p.size/focal;
        for(int f=0;f<6;f++){
            Point n=axis(p,face[f]);
            float view=n.z-(inv*.5f+(n.x*(p.x-w*.5f)+n.y*(p.y-h*.5f))/focal);
            if(view<.07f)continue;
            Point a=axis(p,right[f])*(1.f/3),b=axis(p,down[f])*(1.f/3);
            float fw=std::min(1.f,view*2.6f);
            for(int k=0;k<9;k++){
                int desired=state[9*f+k];
                if(desired<0)continue;
                Point c=n*.5f+a*float(k%3-1)+b*float(k/3-1);
                int hits=0,bad=0,edges=0;
                // Five interior rays per sticker, four boundary probes.
                // Thick borders naturally vote less than clean interiors.
                for(int j=0;j<9;++j){
                    Point d=c;
                    if(j>=5){
                        float side=j&1?.5f:-.5f;
                        d=c+(j<7?a:b)*side;
                    }else if(j)d=c+a*((j&1)?.30f:-.30f)+b*(j<3?.30f:-.30f);
                    float scale=1.f/(1.f-d.z*inv);
                    int x=int(w*.5f+.5f+(p.x-w*.5f+p.size*d.x)*scale);
                    int y=int(h*.5f+.5f+(p.y-h*.5f+p.size*d.y)*scale);
                    if(j>=5){edges+=contrast(x,y);continue;}
                    if(x<0||y<0||x>=w||y>=h)continue;
                    int actual=color(image[x+y*w]);
                    hits+=actual==desired;bad+=actual>=0&&actual!=desired;
                }
                if(hits>=3){++s.match;if(k==4)++s.centers;}
                else if(bad>=3)++s.conflict;
                s.support+=edges>100;
                total+=fw*(hits*.2f-bad*.095f+edges*.00125f);
                weight+=fw;
            }
        }
        if(weight>4)s.value=total/weight+.005f*std::min(16,s.match);
        return s;
    }
    static void rotate(Pose& p,int axis,float angle){
        int a=axis*3,b=(a+3)%9;
        float c=std::cos(angle),s=std::sin(angle);
        for(int i=0;i<3;++i){
            float u=p.r[a+i],v=p.r[b+i];
            p.r[a+i]=c*u+s*v;p.r[b+i]=c*v-s*u;
        }
    }
    Score refine(Pose& p)const{
        Score best=score(p);
        if(best.value<.18f)return best;
        for(float step:{.085f,.045f,.022f,.011f}){
            for(int k=0;k<8;k++){
                Pose center=p;
                for(float sign:{-1.f,1.f}){
                    Pose test=center;
                    float r=step*sign,dx=r*center.size;
                    if(k==0)test.x+=dx*.57f;
                    else if(k==1)test.y+=dx*.57f;
                    else if(k==2)test.size+=dx*.75f;
                    else if(k==3)rotate(test,0,r);
                    else{
                        int axis=k&1?1:2;
                        rotate(test,axis,r);
                        // When nearly square, rotating around the visible
                        // face center is better conditioned than about the core.
                        if(k>5){
                            if(axis==1)test.y+=dx*.45f;
                            else test.x+=dx*.45f;
                        }
                    }
                    Score next=score(test);
                    if(next.value>best.value+.001f){best=next;p=test;}
                }
            }
        }
        return best;
    }
};
}
