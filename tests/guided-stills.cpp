// Evaluation only. One manually placed guide per photo, in 120x90 coordinates.
// Input order and BGRA format match tests/stills.py --cache.
#include "guided.hpp"
#include <algorithm>
#include <fstream>
#include <iostream>
#include <string>
int main(){
    std::ifstream in("out/photos.raw",std::ios::binary), boxes("tests/guide-boxes.txt"), truth("out/scores");
    uint32_t frame[320*240];
    std::string name,expected,other;
    int count=0,hit=0,correct=0,missing=0,pass=0,good=0;
    float x,y,s;
    while(in.read(reinterpret_cast<char*>(frame),sizeof(frame))){
        if(!(boxes>>x>>y>>s)||!(truth>>name>>expected))return 2;
        std::getline(truth,other);
        int side=std::max(30,int(s*8/3+.5f));
        auto g=cube::guided(frame,320,240,3,int(x*8/3-side*.5f+.5f),int(y*8/3-side*.5f+.5f),side);
        std::string text;
        for(int k=0;k<9;k++){
            char c="?WYROGB"[g.color[k]];
            correct+=c==expected[k];text+=c;
        }
        bool aligned=g.robust==9&&g.horizontal>=2&&g.vertical>=2&&text.find_first_not_of(text[0])!=std::string::npos;
        hit+=text==expected;
        missing+=text.find('?')!=std::string::npos;
        if(aligned){++pass;good+=text==expected;}
        if(text!=expected)std::cout<<name<<" "<<expected<<" "<<text<<" "<<g.robust<<" "<<aligned<<"\n";
        ++count;
    }
    std::cout<<count<<" frames; "<<hit<<" exact; "<<correct<<"/"<<9*count<<" individual cells; "<<missing<<" incomplete. Static auto gate: "<<good<<"/"<<pass<<" exact\n";
    return count==103?0:1;
}
