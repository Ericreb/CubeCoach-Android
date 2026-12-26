// Read packed BGRA (320x240) samples from stdin. Print the detected colors.
// This is an independent single-frame test, not a timing or tracking benchmark.
#include "vision.hpp"
#include <cstdio>
static cube::Tracker detector;
static uint32_t buf[320*240];
int main(){
    while(fread(buf,sizeof(buf),1,stdin)==1) {
        detector.reset();
        const auto r=detector.push(buf,320,240,3);
        for(int i=0;i<9;++i)putchar("?WYROGB"[r.face.cells[i]]);
        printf(" %d\n",r.face.score);
    }
}
