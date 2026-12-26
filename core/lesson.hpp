#pragma once
#include "vision.hpp"
namespace cube {
// One visible pattern, not a claim about the other five faces or the user's grip.
struct Lesson {
    uint8_t goal[9]{};
    bool ready=false, complete=false;
    int turns=1;
    void reset(int k=1){ ready=complete=false; turns=k; for(auto &v:goal)v=0; }
    int observe(const Result& r,int n) {
        if(complete) return Same;
        if(r.state!=Stable || (n!=2 && n!=3)) return -2;
        if(!ready){
            if(compare(r.face.cells,r.face.cells,n)==Ambiguous) return Ambiguous;
            uint8_t tmp[9];
            for(int j=0;j<n*n;++j) goal[j]=r.face.cells[j];
            for(int k=0;k<turns;++k){
                rotateCW(goal,tmp,n);
                for(int i=0;i<n*n;++i)goal[i]=tmp[i];
            }
            ready=true;
        }
        auto need=compare(r.face.cells,goal,n);
        if(need==Same) complete=true;
        return need;
    }
};
}
