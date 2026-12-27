#pragma once
#include <algorithm>
#include <cmath>
#include <cstdint>

namespace cube::flow {
// Sparse RGB block flow. One corner per cell limits the leverage of fingers
// and print. A rigid consensus excludes moving strips and the background.
// Pure display evidence. No access to the scramble, instructions or solver.
struct Point {float x,y,u,v;};
inline int diff(int a,int b) {
    return std::abs((a&255)-(b&255))+std::abs(((a>>8)&255)-((b>>8)&255))
           +std::abs(((a>>16)&255)-((b>>16)&255));
}
inline int patch(const int* a,const int* b,int w,int limit) {
    int cost=0;
    for(int j=-4;j<=4;j+=2){
        for(int i=-4;i<=4;i+=2)cost+=diff(a[w*j+i],b[w*j+i]);
        if(cost>limit)break;
    }
    return cost;
}
inline float sub(int a,int b,int c) {
    int d=a+c-2*b;
    return d>0?std::clamp(.5f*(a-c)/d,-.5f,.5f):0;
}
inline int measure(const int* a,const int* b,int w,int h,float cx,float cy,float span,float* out){
    if(!std::isfinite(cx)||!std::isfinite(cy)||!std::isfinite(span)||
       cx<0||cx>w||cy<0||cy>h||span<36||span>350)return 0;
    Point p[49];int n=0;
    for(int gy=-3;gy<=3;gy++)for(int gx=-3;gx<=3;gx++){
        const int x0=int(cx+gx*.148f*span),y0=int(cy+gy*.148f*span);
        int d=std::clamp(int(.073f*span),4,16),x=0,y=0,score=40;
        // Select corners with contrast along both axes, reject plain walls.
        for(int j=std::max(y0-d,6);j<=std::min(y0+d,h-7);j+=2)
            for(int i=std::max(x0-d,6);i<=std::min(x0+d,w-7);i+=2){
                const int* r=a+j*w+i;
                int k=std::min(diff(r[-3],r[3]),diff(r[-3*w],r[3*w]));
                k+=std::min(diff(r[-2*w-2],r[2*w+2]),diff(r[-2*w+2],r[2*w-2]))/2;
                if(k>score){score=k;x=i;y=j;}
            }
        if(!x)continue;
        const int* r=a+y*w+x;
        int best=patch(r,b+y*w+x,w,20000),u=x,v=y;
        if(best>160)for(int step=4;step;step/=2){
            int s=u,t=v,range=step==4?16:step*2;
            for(int j=t-range;j<=t+range;j+=step)if(j>=5&&j<h-5)
                for(int i=s-range;i<=s+range;i+=step)if(i>=5&&i<w-5){
                    int cost=patch(r,b+j*w+i,w,best)+std::abs(i-x)+std::abs(j-y);
                    if(cost<best){best=cost;u=i;v=j;}
                }
        }
        if(best>2100)continue;
        float dx=u-x,dy=v-y;
        if(best>60){
            const int* m=b+v*w+u;
            int mid=patch(r,m,w,20000);
            dx+=sub(patch(r,m-1,w,20000),mid,patch(r,m+1,w,20000));
            dy+=sub(patch(r,m-w,w,20000),mid,patch(r,m+w,w,20000));
        }
        p[n++]={x-cx,y-cy,dx,dy};
    }
    if(n<5)return 0;
    float threshold=std::clamp(span*.025f,2.2f,5.f),tt=threshold*threshold;
    float best=0,tx=0,ty=0,scale=0,spin=0;
    // Exhaustive pair hypotheses on a bounded sample, no random flakiness.
    for(int i=0;i<n;i++)for(int j=0;j<i;j++){
        float x=p[i].x-p[j].x,y=p[i].y-p[j].y,D=x*x+y*y;
        if(D<.064f*span*span)continue;
        float u=p[i].u-p[j].u,v=p[i].v-p[j].v;
        float l=(u*x+v*y)/D,k=(v*x-u*y)/D;
        if(std::abs(l)>.2f||std::abs(k)>.38f)continue;
        float a0=p[i].u-l*p[i].x+k*p[i].y,b0=p[i].v-k*p[i].x-l*p[i].y;
        float votes=0;
        for(int r=0;r<n;r++){
            float du=p[r].u-a0-l*p[r].x+k*p[r].y,dv=p[r].v-b0-k*p[r].x-l*p[r].y;
            votes+=std::max(0.f,tt-du*du-dv*dv);
        }
        if(votes>best){best=votes;tx=a0;ty=b0;scale=l;spin=k;}
    }
    if(best<tt*4)return 0;
    float X=0,Y=0,U=0,V=0,xx=0,yy=0,xy=0,xu=0,yu=0,xv=0,yv=0;
    int m=0;
    for(int r=0;r<n;r++){
        auto [x,y,u,v]=p[r];
        float a0=u-tx-scale*x+spin*y,b0=v-ty-spin*x-scale*y;
        if(a0*a0+b0*b0>tt)continue;
        m++;X+=x;Y+=y;U+=u;V+=v;
        xx+=x*x;yy+=y*y;xy+=x*y;xu+=x*u;yu+=y*u;xv+=x*v;yv+=y*v;
    }
    if(m<5||m*3<n)return 0;
    X/=m;Y/=m;U/=m;V/=m;
    xx-=X*X*m;yy-=Y*Y*m;xy-=X*Y*m;
    xu-=X*U*m;yu-=Y*U*m;xv-=X*V*m;yv-=Y*V*m;
    float det=xx*yy-xy*xy;
    if(det<.0003f*m*m*span*span*span*span)return 0;
    float A=(xu*yy-yu*xy)/det,B=(yu*xx-xu*xy)/det;
    float C=(xv*yy-yv*xy)/det,D=(yv*xx-xv*xy)/det;
    out[0]=U-A*X-B*Y;out[1]=V-C*X-D*Y;
    out[2]=std::atan2(C-B,2+A+D);out[3]=.5f*(A+D);
    out[4]=A-D;out[5]=B+C;out[6]=float(m)/n;
    return m;
}
}

namespace cube::flow {
// Near head-on, the relative slope of opposite boundaries indicates camera
// tilt even when the second center is invisible. Fit lines in the detector's
// rolled coordinates. Interior grid lines constrain the common roll.
inline bool lines(const int* pix,int w,int h,float cx,float cy,float span,float angle,int order,float* out){
    if(span<60 || span>320 || !std::isfinite(angle)||!(cx>=0&&cx<w&&cy>=0&&cy<h))return false;
    float c=std::cos(angle),s=std::sin(angle);
    float rot=0,weight=0;
    for(int axis=0;axis<2;axis++){
        float sx=0,sy=0,sxx=0,sxy=0,sw=0;
        int mask=0;
        for(int i=0;i<=order;i++){
            float t=float(i)/order-.5f;
            float vs[24],us[24],strength[24];
            int n=0;
            for(int k=0;k<24;k++){
                float u=(k-11.5f)*span*.035f, v=span*t;
                float ax=cx+c*u-s*v, ay=cy+s*u+c*v;
                int rad=std::clamp(int(.092f*span),5,23);
                int best=0,offset=0;
                int ring[4]={},pos=0;
                for(int d=-rad-2;d<=rad+2;d++){
                    int x=int(ax-s*d+.5f),y=int(ay+c*d+.5f);
                    int val=(x>=0&&x<w&&y>=0&&y<h)?pix[y*w+x]:0;
                    int old=ring[pos];ring[pos]=val;pos=(pos+1)&3;
                    if(!val||!old||d<2-rad)continue;
                    int score=diff(val,old)-std::abs(d-2)*3;
                    if(score>best){best=score;offset=d-2;}
                }
                if(best>55){vs[n]=offset;us[n]=u;strength[n]=std::min(1.f,best/175.f);n++;}
            }
            if(n<10)continue;
            float best=0,intercept=0,slope=0;
            float err=std::max(2.4f,span*.017f);
            for(int j=0;j<n;j+=2)for(int r=0;r<j;r+=2){
                if(us[j]-us[r]<span*.28f)continue;
                float m=(vs[j]-vs[r])/(us[j]-us[r]),d=vs[j]-m*us[j];
                if(std::abs(m)>.24f)continue;
                float sum=0;
                for(int z=0;z<n;z++)
                    sum+=strength[z]*std::max(0.f,1-std::abs(vs[z]-m*us[z]-d)/(err*1.8f));
                if(sum>best){best=sum;slope=m;intercept=d;}
            }
            if(best<6)continue;
            float x=0,y=0,xx=0,xy=0,q=0;
            for(int z=0;z<n;z++){
                float u=us[z],v=vs[z];
                if(std::abs(v-slope*u-intercept)>err)continue;
                x+=u;y+=v;xx+=u*u;xy+=u*v;q++;
            }
            if(q<9||xx-x*x/q<span*span*q*.019f)continue;
            slope=(xy-x*y/q)/(xx-x*x/q);
            float wt=std::min(best,16.f);
            sw+=wt;sx+=wt*t;sy+=wt*slope;sxx+=wt*t*t;sxy+=wt*slope*t;
            mask|=1<<i;
        }
        float variance=sw*sxx-sx*sx;
        bool ok=(mask&1)&&(mask&(1<<order))&&variance>0;
        float divergence=ok?(sw*sxy-sx*sy)/variance:0;
        if(sw>0){rot+=sy-sx*divergence;weight+=sw;}
        out[axis]=std::clamp(divergence*std::max(w,h)*.95f/span,-.53f,.53f);
        out[axis+3]=ok?sw:0;
        float tmp=c;c=-s;s=tmp;
    }
    if(weight<21)return false;
    out[2]=std::clamp(rot/weight,-.09f,.09f);
    return true;
}
}
