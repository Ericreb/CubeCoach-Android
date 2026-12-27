#include "puzzle.hpp"
#include <algorithm>
#include <cassert>
#include <chrono>
#include <iostream>
#include <random>
#include <string>
#include <unordered_map>

using namespace puzzle;

// Independent facelet BFS, without either phase coordinates or search
// heuristics. Meet at radius four to certify distances through eight turns.
using Dist=std::unordered_map<std::string,int>;
static std::string key(const Facelets& f){return {f.begin(),f.end()};}
static Dist ball(int n){
    Dist seen;
    std::vector<Facelets> frontier;
    auto root=solved(n);
    if(n==3){
        frontier.push_back(root);
    }else{
        // A uniformly colored 2x2 in any of the 24 orientations is solved.
        int colors[]={0,1,2,3,4,5};
        do{
            auto trial=root;
            for(auto& x:trial)x=colors[x];
            if(check(2,trial)==OK)frontier.push_back(trial);
        }while(std::next_permutation(colors,colors+6));
        assert(frontier.size()==24);
    }
    for(auto& f:frontier)seen.emplace(key(f),0);
    for(int d=1;d<=4;d++){
        std::vector<Facelets> next;
        for(auto& f:frontier)for(int m=0;m<18;m++){
            auto child=f;
            turn(n,child,m);
            if(seen.emplace(key(child),d).second)next.push_back(std::move(child));
        }
        frontier.swap(next);
    }
    return seen;
}
static bool intersects(int n,const Facelets& start,int d,const Dist& seen){
    if(!d)return seen.count(key(start));
    for(int m=0;m<18;m++){
        auto child=start;
        turn(n,child,m);
        if(intersects(n,child,d-1,seen))return true;
    }
    return false;
}
static int distance(int n,const Facelets& start,const Dist& seen){
    auto hit=seen.find(key(start));
    if(hit!=seen.end())return hit->second;
    for(int d=1;d<=4;d++)if(intersects(n,start,d,seen))return 4+d;
    return -1;
}
// Optional benchmark. Build the same file against another puzzle.cpp
// and compare the first columns row-wise. No generation moves reach solve.
static int bench(){
    std::mt19937 generator(20261227);
    int total=0;
    for(int i=0;i<=500;i++){
        auto state=solved(3);
        for(int turnNo=0;turnNo<34;turnNo++)turn(3,state,int(generator()%18));
        Path result;
        auto start=std::chrono::steady_clock::now();
        auto status=solve(3,state,result);
        double ms=std::chrono::duration<double,std::milli>(std::chrono::steady_clock::now()-start).count();
        if(status!=OK)return 1;
        for(int m:result)turn(3,state,m);
        if(!complete(3,state))return 1;
        if(i==0)continue; // one cold start before collecting measurements
        std::cout<<result.size()<<' '<<ms<<'\n';
        total+=int(result.size());
    }
    std::cerr<<"Mean length over 500 samples: "<<total/500.0<<"\n";
    return 0;
}
int main(int argc,char** argv){
    if(argc==2&&std::string(argv[1])=="--bench")return bench();
    for(int n:{2,3}){
        auto seen=ball(n);
        std::mt19937 generator(1472);
        int total=0,deep=0;
        for(int depth=1;depth<=8;depth++)for(int trial=0;trial<12;trial++){
            auto s=solved(n);
            int prev=-1;
            for(int j=0;j<depth;j++){
                int m;
                do{m=int(generator()%18);}while(m/3%3==prev);
                if(n==3&&trial==0)m=m/3*3+1; // phase-one goal at the start
                prev=m/3%3;
                turn(n,s,m);
            }
            int exact=distance(n,s,seen);
            assert(exact>=0&&exact<=depth);
            if(exact==8)deep++;
            Path answer;
            assert(solve(n,s,answer)==OK&&int(answer.size())==exact);
            for(int m:answer)turn(n,s,m);
            assert(complete(n,s));
            total++;
        }
        assert(deep>0);
        std::cout<<"PASS "<<n<<"x"<<n<<" exact distances via independent facelet search, "
                 <<total<<" samples ("<<deep<<" at distance 8)\n";
    }
}
