// Optional stress test. The raw run uses the entire previous 320x240 photo.
// The second run uses old coarse rectangles solely to approximate holding
// the cube at a plausible distance. No color or orientation hints are used.
#include "follow.hpp"
#include <algorithm>
#include <fstream>
#include <iostream>
#include <string>
static int test(bool resize){
    std::ifstream in("out/photos.raw",std::ios::binary), boxes("tests/guide-boxes.txt"), truth("out/scores");
    uint32_t frame[320*240],view[320*240];
    std::string name,expected,other;
    int solid=0,passSolid=0,goodSolid=0;
    int count=0,hit=0,pass=0,good=0,found=0,located=0,matching=0;
    float x,y,s;
    while(in.read(reinterpret_cast<char*>(frame),sizeof(frame))){
        if(!(boxes>>x>>y>>s)||!(truth>>name>>expected))return 2;
        std::getline(truth,other);
        for(int j=0;j<240;j++)for(int i=0;i<320;i++){
            int u=int((x+(i-174)*s/153)*8/3+.5f),v=int((y+(j-113)*s/153)*8/3+.5f);
            view[320*j+i]=resize?frame[std::clamp(v,0,239)*320+std::clamp(u,0,319)]:frame[320*j+i];
        }
        auto fit=cube::follow(view,320,240,3,79,39,163);
        auto g=fit.evidence?fit.grid:cube::guided(view,320,240,3,79,39,163);
        std::string text;
        for(int k=0;k<9;k++)text+="?WYROGB"[g.color[k]];
        bool aligned=g.robust==9&&g.horizontal>=2&&g.vertical>=2&&text.find_first_not_of(text[0])!=std::string::npos
              &&((fit.evidence==100&&fit.side>96)||g.horizontal+g.vertical>=(fit.evidence>80?10:11));
        for(char c:text)if(std::count(text.begin(),text.end(),c)>=8)aligned=false;
        if(expected.find_first_not_of(expected[0])==std::string::npos)++solid;
        if(fit.solidGrid){aligned=true;passSolid++;goodSolid+=text==expected;}
        hit+=text==expected;
        found+=fit.evidence>0;
        if(fit.evidence&&text==expected)++matching;
        if(aligned){++pass;good+=text==expected;located+=fit.evidence>0;}
        if(aligned&&text!=expected)std::cout<<"  check "<<name<<" "<<expected<<" "<<text<<" evidence="<<fit.evidence<<" h/v="<<g.horizontal<<"/"<<g.vertical<<"\n";
        ++count;
    }
    std::cout<<(resize?"resized":"original")<<" "<<count<<" frames; "<<matching<<" exact out of "<<found<<" located, "
             <<hit<<" exact with fallback. Static auto gate: "<<good<<"/"<<pass<<" exact ("<<located<<" located)\n";
    std::cout<<"Uniform targets: "<<solid<<" candidates: "<<passSolid<<" exact: "<<goodSolid<<"\n";
    return count==103?0:1;
}
int main(){return test(false)||test(true);}
