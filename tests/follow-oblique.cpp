// Build as a standalone host test with vision.cpp, guided.cpp and follow.cpp.
// Optional arguments: two 240x320 BGRA images from the side-view bug report.
#include "follow.hpp"
#include <algorithm>
#include <array>
#include <cassert>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <string>

namespace {
constexpr int W=240,H=320;
constexpr float rad=3.14159265f/180;
using Image=std::array<uint32_t,W*H>;
const std::string colors="?WYROGB",left="BOWBBWGGG",right="YRRYRRWOB";
const uint32_t palette[]={0xff131210,0xffe9e4dc,0xffe7c712,0xffd20c1c,0xffef5a03,0xff20ab49,0xff127bde};

std::string read(const cube::Grid& grid) {
    std::string s;
    for(int i=0;i<9;i++)s+=colors.at(grid.color[i]);
    return s;
}

// Perspective projection from the shared cube edge. Render the two planes
// independently by intersecting each pixel ray with its candidate plane.
void render(Image& frame, float width,float focal,float yaw,float roll,float offset){
    float a=std::cos(roll*rad),b=std::sin(roll*rad);
    float s=std::sin(yaw*rad),c=std::cos(yaw*rad);
    for(int j=0;j<H;j++)for(int i=0;i<W;i++){
        float x=(i-W*.5f-offset)*a+(j-H*.5f)*b;
        float y=(j-H*.5f)*a-(i-W*.5f-offset)*b;
        float z=(x<0?s:c)*width/focal;
        float div=(x<0?c:s)*width-std::abs(x)*z;
        float u=div>0?std::abs(x)/div:1.f,v=.5f+(1+z*u)*y/width;
        uint32_t rgb=0xff3b332c;
        if(div>0&&u<1&&v>=0&&v<1){
            u*=3;v*=3;
            float dx=std::max(0.f,std::abs(u-int(u)-.5f)-.39f);
            float dy=std::max(0.f,std::abs(v-int(v)-.5f)-.39f);
            char face=x<0?left[3*int(v)+2-int(u)]:right[3*int(v)+int(u)];
            rgb=dx*dx+dy*dy<.007f?palette[colors.find(face)]:palette[0];
        }
        frame[j*W+i]=rgb;
    }
}

void geometry() {
    Image frame;
    int total=0,detected=0,wrong=0,paired=0,badPair=0,ordinary=0,wrongOrdinary=0;
    for(float yaw:{29.f,34.f,39.f,44.f,48.f,52.f,57.f,61.f})
    for(float roll:{-9.f,-6.f,-3.f,0.f,3.f,6.f,9.f})
    for(float length:{156.f,180.f,204.f})for(float focal:{300.f,390.f}){
        render(frame,length,focal,yaw,roll,yaw>45?-26:26);
        auto fit=cube::follow(frame.data(),W,H,3,38,78,163);
        total++;
        if(fit.evidence==1){
            detected++;
            if(fit.direction>=0){
                paired++;
                if((read(fit.grid)==left&&(fit.direction!=1||read(fit.adjacent)!=right))||
                   (read(fit.grid)==right&&(fit.direction!=3||read(fit.adjacent)!=left)))badPair++;
            }
            bool ok=read(fit.grid)==left||read(fit.grid)==right;
            if(!ok){
                std::printf("wrong %.0f %.0f %.0f %.0f %s\n",yaw,roll,length,focal,read(fit.grid).c_str());
                wrong++;
            }
        }else if(fit.evidence&&fit.grid.robust==9){
            ordinary++;
            if(read(fit.grid)!=left&&read(fit.grid)!=right)wrongOrdinary++;
        }
    }
    std::printf("paired %d wrong=%d ",paired,badPair);
    assert(total==336&&detected>=250&&paired>=245&&!wrong&&!badPair&&!wrongOrdinary);
    std::printf("recessed grid %d/%d, wrong=%d, square=%d wrong=%d\n",detected,total,wrong,ordinary,wrongOrdinary);
}

std::string rotate(std::string s){
    std::string a=s;
    for(int i=0;i<9;i++)a[(i%3)*3+2-i/3]=s[i];
    return a;
}

// Rotate an entire two-face image, independent of the sampler. Verify the
// neighbor edge and both faces' row orders for vertical and horizontal folds.
void turns(){
    Image frame,next;
    int confirmed=0;
    for(float yaw:{32.f,38.f,48.f,56.f}){
        render(frame,184.f,340.f,yaw,0,yaw>45?-22:22);
        std::string a=left,z=right;
        int w=W,h=H;
        for(int turn=0;turn<4;turn++){
            auto f=cube::follow(frame.data(),w,h,3,(w-163)/2,(h-163)/2,163);
            if(f.direction>=0){
                assert(f.evidence==1);
                bool first=read(f.grid)==a;
                assert(first||read(f.grid)==z);
                assert(read(f.adjacent)==(first?z:a));
                assert(f.direction==((turn+(first?1:3))%4));
                confirmed++;
            }
            for(int y=0;y<h;y++)for(int x=0;x<w;x++)next[x*h+h-1-y]=frame[y*w+x];
            frame=next;
            std::swap(w,h);
            a=rotate(a);z=rotate(z);
        }
    }
    std::printf("quarter-turn orientation: %d/16 paired\n",confirmed);
    assert(confirmed>=10);
}

void flatScenes(){
    Image frame;
    int total=0;
    for(int width:{14,19,25,32,38,50})for(int height:{15,22,36,50,61}){
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            int i=(x+5)%width,j=(y+9)%height;
            int cell=((x+5)/width+2*((y+9)/height))%6;
            frame[y*W+x]=palette[(i<2||j<2)?0:cell+1];
        }
        auto f=cube::follow(frame.data(),W,H,3,38,78,163);
        assert(f.evidence!=1&&f.direction<0);
        total++;
    }
    std::printf("flat grids excluded from paired check: %d\n",total);
}

void fixture(const char* path,const std::string& expected){
    Image frame,view;
    FILE* f=std::fopen(path,"rb");
    if(!f||std::fread(frame.data(),sizeof(frame),1,f)!=1){
        std::perror(path);
        std::exit(2);
    }
    std::fclose(f);
    int total=0,detected=0,wrong=0,paired=0,badPair=0,square=0,wrongSquare=0;
    for(int dy:{-9,0,9})for(int dx:{-5,0,5})for(float roll:{-10.f,-6.f,-3.f,0.f,3.f,6.f,10.f}){
        float a=std::cos(roll*rad),b=std::sin(roll*rad);
        for(int j=0;j<H;j++)for(int i=0;i<W;i++){
            int x=std::lround((i-W*.5f-dx)*a+(j-H*.5f-dy)*b+W*.5f);
            int y=std::lround((j-H*.5f-dy)*a-(i-W*.5f-dx)*b+H*.5f);
            view[j*W+i]=frame[std::clamp(y,0,H-1)*W+std::clamp(x,0,W-1)];
        }
        auto fit=cube::follow(view.data(),W,H,3,38,78,163);
        total++;
        if(fit.evidence==1){
            detected++;
            if(fit.direction>=0){
                paired++;
                if((expected==left&&(fit.direction!=1||read(fit.adjacent)!="BRRORRWRR"))||
                   (expected==right&&(fit.direction!=3||read(fit.adjacent)!="GGGWBBYGB")))badPair++;
            }
            if(read(fit.grid)!=expected)wrong++;
        }else if(fit.evidence&&fit.grid.robust==9){
            square++;
            if(read(fit.grid)!=expected)wrongSquare++;
        }
        if(dx==0&&dy==0&&roll==0)assert(read(fit.grid)==expected&&fit.evidence==1);
    }
    std::printf("paired %d wrong=%d ",paired,badPair);
    assert(detected>=55&&!wrong&&!badPair&&!wrongSquare&&(expected!=left||paired>=55));
    std::printf("fixture %s %d/%d detected, wrong=%d, square=%d wrong=%d\n",expected.c_str(),detected,total,wrong,square,wrongSquare);
}
}
int main(int argc,char** argv){
    geometry();turns();flatScenes();
    if(argc==3){fixture(argv[1],left);fixture(argv[2],right);}
    return 0;
}
