#include "vision.hpp"
#include "scene.hpp"
#include <algorithm>
#include <cstdio>
#include <cassert>
#include <vector>
#include <chrono>
#include <random>
using namespace cube;
static uint32_t buf[320*240],blur[320*240];
static Tracker detector;
static Result push(int n){return detector.push(buf,320,240,n);}
static Result stable(int n){Result r{};for(int i=0;i<5;i++)r=push(n);return r;}
int main(){
    printf("Tracker workspace: %zu bytes\n",sizeof(Tracker));
    for(int n: {2,3}) {
        detector.reset();
        scene(buf,320,240,n,151,120,125,.07f);
        for(int j=0;j<3;j++)assert(push(n).state==Settling);
        auto base=push(n);assert(base.state==Stable && base.local);
        const uint8_t truth[]={1,6,4,5,3,1,2,5,6};
        assert(compare(truth,base.face.cells,n)==Same);
        for(int turn=1;turn<=4;++turn) {
            scene(buf,320,240,n,175,117,124,.09f+turn*1.570796327f);
            auto r=stable(n);assert(r.state==Stable);
            assert(compare(truth,r.face.cells,n)==turn%4);
        }
        uint8_t all[9]={1,1,1,1,1,1,1,1,1};
        assert(compare(all,all,n)==Ambiguous);
        assert(compare(all,truth,n)==Different);
        int correct=0,accepted=0,wrong=0,blocked=0,background=0,moving=0;
        for(int i=0;i<120;++i){
            int x=80+(23*i)%155,y=76+(41*i)%85;
            float angle=(i%17-8)*.049f, side=78+(i*11)%52;
            scene(buf,320,240,n,x,y,side,angle,false,i,.1f,.9f);
            auto r=stable(n);
            if(r.state==Stable) {
                ++accepted;
                scene(buf,320,240,n,160,120,126,0,false,i);
                auto reference=stable(n);assert(reference.state==Stable);
                if(compare(reference.face.cells,r.face.cells,n)==Same) ++correct;
                else ++wrong;
            }
            scene(buf,320,240,n,x,y,side,angle,true,i);
            if(stable(n).state==Stable) ++blocked;
            scene(buf,320,240,n,-300,-300,110,.1f);
            if(stable(n).state==Stable) ++background;
        }
        detector.reset();
        for(int k=0;k<12;k++){
            scene(buf,320,240,n,79+k*14,116,100,.07f);
            moving+=push(n).state==Stable;
        }
        printf("%dx%d: %d/120 correct, %d accepted, %d wrong, %d blocked accepted, %d background accepted, %d moving accepted\n",n,n,correct,accepted,wrong,blocked,background,moving);
        assert(correct>=103 && wrong==0 && blocked==0 && background==0 && moving==0);
        detector.reset();
        scene(buf,320,240,n,160,120,100,.01f);
        assert(stable(n).state==Stable);
        for(int y=0;y<240;y++) for(int x=0;x<320;x++) {
            int a=0,b=0,c=0;
            for(int j=-35;j<=35;j++) {
                auto z=buf[y*320+std::clamp(x+j,0,319)];a+=z&255;b+=(z>>8)&255;c+=(z>>16)&255;
            }
            blur[y*320+x]=0xff000000|a/71|(b/71<<8)|(c/71<<16);
        }
        for(int j=0;j<6;j++) assert(detector.push(blur,320,240,n).state!=Stable);
        assert(stable(n).state==Stable);
        scene(buf,320,240,n,135,100,112,.03f);
        assert(stable(5-n).state!=Stable);
        assert(detector.push(nullptr,320,240,n).state==Searching);
    }
    std::mt19937 gen(44);
    for(int i=0;i<55;i++) {
        for(auto& p:buf) p=gen();
        assert(detector.push(buf,i%2?320:240,i%2?240:320,2+i%2).state!=Stable);
    }
    printf("PASS\n");
}
