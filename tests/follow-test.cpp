// Host-only regression test. Pass optional 240x320 BGRA frames as
// filename or filename=EXPECTED, where EXPECTED is nine WYROGB letters.
#include "follow.hpp"
#include <algorithm>
#include <cassert>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <fstream>
#include <stdexcept>
#include <string>
#include <vector>
#include <random>

namespace {
constexpr int W=240,H=320;
constexpr float radians=3.14159265359f/180.f;
using Frame=std::vector<uint32_t>;
const std::string letters="?WYROGB";
const uint32_t palette[]={0x111215,0xf0f2e9,0xfcd331,0xd11a30,0xeb6114,0x16bf58,0x155ee2};

std::string gridString(const cube::Grid& g,int n){
    std::string s;
    for(int k=0;k<n*n;k++) s+=letters.at(g.color[k]);
    return s;
}

// The in-plane basis reported by follow is the grid direction nearest
// horizontal. A physical quarter turn rotates the returned cells too.
std::string remap(std::string face,int n,int quarters){
    for(int k=0;k<(quarters%4+4)%4;k++){
        std::string copy=face;
        for(int r=0;r<n;r++)for(int c=0;c<n;c++)face[c*n+n-1-r]=copy[r*n+c];
    }
    return face;
}

struct Pose{float cx,cy,side,angle;};

// Independent inverse rasterization of rounded colored plastic tiles.
// Partial spacing, a slight lighting gradient and 2x2 supersampling keep
// the seams from being trivially aligned with integer pixel centers.
void render(Frame& frame,int n,const std::string& face,const Pose& a,bool thin){
    float cosine=std::cos(a.angle*radians),sine=std::sin(a.angle*radians);
    float unit=a.side/n;
    float edge=thin?.494f:.462f;
    for(int y=0;y<H;y++)for(int x=0;x<W;x++){
        int r=0,g=0,b=0;
        for(float dy:{-.25f,.25f})for(float dx:{-.25f,.25f}){
            float u=(cosine*(x+dx-a.cx)+sine*(y+dy-a.cy))/unit+.5f*n;
            float v=(cosine*(y+dy-a.cy)-sine*(x+dx-a.cx))/unit+.5f*n;
            uint32_t rgb=0x573124;
            if(u>=0&&u<n&&v>=0&&v<n){
                float d=std::max(0.f,std::abs(u-int(u)-.5f)-edge+.12f);
                float e=std::max(0.f,std::abs(v-int(v)-.5f)-edge+.12f);
                rgb=d*d+e*e<.0144f?palette[letters.find(face[int(v)*n+int(u)])]:palette[0];
            }
            r+=rgb>>16&255;g+=rgb>>8&255;b+=rgb&255;
        }
        int light=213+25*x/W+15*y/H;
        frame[y*W+x]=0xff000000u|((r*light/1024)<<16)|((g*light/1024)<<8)|(b*light/1024);
    }
}

cube::Fit find(const Frame& frame,int n){
    return cube::follow(frame.data(),W,H,n,38,78,163);
}

struct Score {
    int count=0,found=0,correct=0,pose=0,stable=0;
    void add(const cube::Fit& f,const std::string& face,int n,const Pose& a){
        ++count;
        if(!f.side)return;
        ++found;
        int quarter=int(std::round(a.angle/90.f));
        if(gridString(f.grid,n)==remap(face,n,quarter))++correct;
        if(std::hypot(f.x+.5f*f.side-a.cx,f.y+.5f*f.side-a.cy)<=8.f &&
            std::abs(f.side-a.side)<=10.f &&
            std::abs(f.angle/radians-(a.angle-90*quarter))<=7.f)++pose;
        if(f.grid.robust==n*n)++stable;
    }
    void print(int n,const char* kind)const{
        std::printf("%dx%d %s: %d trials, %d poses found, %d exact grids, %d fully robust, %d within geometry tolerance\n",
                    n,n,kind,count,found,correct,stable,pose);
    }
};

void fixture(const std::string& argument){
    auto pos=argument.find('=');
    std::string path=argument.substr(0,pos);
    std::string expected=pos==std::string::npos?"":argument.substr(pos+1);
    std::ifstream file(path,std::ios::binary);
    Frame frame(W*H);
    for(auto& rgb:frame){
        unsigned char bgra[4];
        if(!file.read(reinterpret_cast<char*>(bgra),4))throw std::runtime_error("Expected 240x320 BGRA");
        rgb=uint32_t(bgra[0])|uint32_t(bgra[1])<<8|uint32_t(bgra[2])<<16|uint32_t(bgra[3])<<24;
    }
    if(file.peek()!=std::char_traits<char>::eof())throw std::runtime_error("Extra bytes in input");
    auto fit=find(frame,3);
    auto guided=cube::guided(frame.data(),W,H,3,38,78,163);
    std::string detected=gridString(fit.grid,3);
    std::printf("Fixture: x=%d y=%d side=%d rotation=%.1f evidence=%d robust=%d follow=%s fixed=%s\n",
                fit.x,fit.y,fit.side,fit.angle/radians,fit.evidence,fit.grid.robust,
                detected.c_str(),gridString(guided,3).c_str());
    if(!expected.empty() && detected!=expected)throw std::runtime_error("Wrong fixture color grid");
}

// Exercise solid faces in six colors as well as single-color objects without
// internal grid lines. Keep a separate recall measurement for hairline gaps.
void solids(Frame& frame,int n){
    int regular=0,thin=0,rejected=0;
    for(int pattern=0;pattern<6;pattern++)for(char color:std::string("WYROGB")){
        std::string face(n*n,color);
        for(float angle:{0.f,3.f,17.f,35.f,40.f,90.f})for(float side:{104.f,144.f,163.f,191.f}){
            Pose a{120,160,side,angle};
            if(pattern<2)render(frame,n,face,a,pattern==1);
            else{
                float c=std::cos(angle*radians),s=std::sin(angle*radians);
                for(int y=0;y<H;y++)for(int x=0;x<W;x++){
                    float u=std::abs((x-a.cx)*c+(y-a.cy)*s);
                    float v=std::abs((y-a.cy)*c-(x-a.cx)*s);
                    bool inside=std::max(u,v)<side*.5f;
                    if(pattern==3)inside=u+v<side*.5f;
                    if(pattern==4)inside=std::hypot(u,v)<side*.5f;
                    if(pattern==5)inside=inside&&std::max(u,v)>1;
                    frame[y*W+x]=inside?(0xff000000u|palette[letters.find(color)]):0xff1a2231u;
                }
            }
            auto fit=find(frame,n);
            if(pattern>=2){
                assert(!fit.solidGrid);
                rejected++;
            }else if(fit.solidGrid){
                assert(fit.evidence&&gridString(fit.grid,n)==face);
                (pattern==0?regular:thin)++;
            }
        }
    }
    std::printf("%dx%d uniform faces: regular %d/144, narrow %d/144, rejected %d flat objects\n",
                n,n,regular,thin,rejected);
    assert(regular==144&&thin>=90&&rejected==576);
}

void textures(){
    std::mt19937 r(2026);
    Frame frame(W*H);
    for(int n:{2,3})for(int pattern=0;pattern<7;pattern++)for(int a=0;a<70;a++){
        int gap=6+r()%14,cx=r()%gap,cy=r()%gap,amplitude=16+r()%28;
        for(int j=0;j<240;j++)for(int i=0;i<320;i++){
            int grad=0;
            bool h=(i+cx)%gap==0,v=(j+cy)%gap==0;
            switch(pattern){
                case 0: grad=int(r()%(2*amplitude))-amplitude;break;
                case 1: grad=h?-90:0;break;
                case 2: grad=h||v?-90:0;break;
                case 3: grad=h||v?-90:0;if(std::abs(i-160)>79||std::abs(j-120)>79)grad=-100;break;
                case 4: grad=r()%10==0?-90:0;break;
                case 5: grad=((i+cx)/gap+(j+cy)/gap)%2?-70:0;break;
                case 6: grad=std::abs(.5*(std::cos((i+cx)*3.14/gap)+std::cos((j+cy)*3.14/gap)))>.7?-66:0;break;
            }
            frame[j*320+i]=0xff00100fu|((200+grad)<<16);
        }
        assert(!cube::follow(frame.data(),320,240,n,79,39,163).solidGrid);
    }
    std::puts("PASS rejected 980 textured backgrounds");
}
}
int main(int argc,char** argv){
    std::setbuf(stdout,nullptr);
    Frame frame(W*H);
    for(int i=1;i<argc;i++)fixture(argv[i]);
    textures();
    for(int n:{2,3}){
        solids(frame,n);
        Score thin,lined,quarter;
        std::vector<double> timed;
        for(auto rgb:palette){
            std::fill(frame.begin(),frame.end(),0xff000000u|rgb);
            auto empty=find(frame,n);
            assert(!empty.side&&!empty.evidence);
        }
        assert(!cube::follow(nullptr,W,H,n,38,78,163).side);
        assert(!cube::follow(frame.data(),W,H,n,-1,78,163).side);
        assert(!cube::follow(frame.data(),W,H,n,38,78,255).side);
        std::string patterns[2]={n==2?"YGRB":"YRBBGOWRY",n==2?"WWOG":"BBROORYWG"};
        for(bool smallGap:{false,true})for(const auto& face:patterns){
            for(float angle:{-90.f,-62.f,-40.f,-32.f,-23.f,-12.f,-4.f,0.f,4.f,12.f,23.f,32.f,40.f,62.f,90.f}){
                for(const Pose& a : {Pose{120,160,163,angle},Pose{92,193,112,angle},
                                     Pose{139,141,132,angle},Pose{115,126,149,angle}}){
                    render(frame,n,face,a,smallGap);
                    auto start=std::chrono::steady_clock::now();
                    auto found=find(frame,n);
                    timed.push_back(std::chrono::duration<double,std::milli>(
                                       std::chrono::steady_clock::now()-start).count());
                    auto& result=std::abs(angle)>45?quarter:smallGap?thin:lined;
                    result.add(found,face,n,a);
                }
            }
        }
        lined.print(n,"seams +/-40deg");
        thin.print(n,"thin seams +/-40deg");
        quarter.print(n,"rotated +/-62 and +/-90deg");
        for(const auto& test:{lined,thin,quarter}){
            assert(test.found==test.count && test.correct==test.count);
            assert(test.pose==test.count && test.stable==test.count);
        }
        std::sort(timed.begin(),timed.end());
        std::printf("%dx%d solid backgrounds rejected 7/7, host p50 %.3f ms, p95 %.3f ms\n",
                    n,n,timed[timed.size()/2],timed[timed.size()*95/100]);
    }
}
