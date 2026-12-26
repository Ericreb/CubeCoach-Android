#include "scene.hpp"
#include <math.h>
namespace cube {
static uint32_t shade(uint32_t col,int amount) {
    return 0xff000000u|((((col&0xff00ffu)*amount)>>8)&0xff00ffu)|
           ((((col&0xff00u)*amount)>>8)&0xff00u);
}
void scene(uint32_t* out,int w,int h,int n,float cx,float cy,float side,
           float angle,bool blocked,int pattern,float shear,float tilt) {
    static const uint32_t colors[]={0,0xfffbef,0xffde38,0xf6384c,0xff8524,0x19c77e,0x287af5};
    static const unsigned char sets[4][9]={
        {1,6,4,5,3,1,2,5,6},{3,4,2,2,5,1,1,6,2},
        {4,5,5,1,1,6,6,3,4},{2,1,3,5,4,5,4,2,6}};
    float cs=cosf(angle),sn=sinf(angle),unit=side/n;
    for(int y=0;y<h;++y) for(int x=0;x<w;++x) {
        uint32_t c=shade(0x415264,151+(x*29/w)+(y*46/h));
        int a=x*320/w,b=y*240/h;
        if(a+b*2<102) c=0xff264960;
        if(a>268 && b>33 && b<170) c=0xff242e40;
        if(a>278 && b>60 && b<96) c=0xffc37838;
        if(a>278 && b>101 && b<139) c=0xff465eb9;
        if(a<46 && b>85 && b<122) c=0xff248774;
        if(a<80 && b>176 && b<204) c=0xffb7bfcc;
        if(a<64 && b>187 && b<192) c=0xff505264;
        if((a-272)*(a-272)+(b-230)*(b-230)<860) c=0xffaa5047;
        float yy=(-(x-cx)*sn+(y-cy)*cs)/(unit*tilt);
        float xx=((x-cx)*cs+(y-cy)*sn)/unit-yy*shear;
        float fx=xx+.5f*n,fy=yy+.5f*n;
        if(fx>0 && fx<n+.09f && fy>0 && fy<n+.14f) c=0xff131920;
        if(fx>=0 && fy>=0 && fx<n && fy<n){
            int ix=int(fx),iy=int(fy);
            float rx=fabsf(fx-ix-.5f),ry=fabsf(fy-iy-.5f);
            float u=fmaxf(0.f,rx-.33f),v=fmaxf(0.f,ry-.33f);
            if(u*u+v*v<.013f){
                int light=245-int(ry*12+fx*3+fy*4);
                if(ry>.39f && fy-iy>.5f) light-=26;
                c=shade(colors[sets[pattern&3][iy*n+ix]],light);
            }else c=0xff09101a;
        }
        if(blocked && x>=cx-side*.23f && x<=cx+side*.16f && y>cy-side*.59f)
            c=0xffbc8975;
        out[y*w+x]=c;
    }
}
}
