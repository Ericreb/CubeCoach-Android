#include "puzzle.hpp"
#include <cassert>
#include <iostream>
#include <random>
#include <algorithm>
#include <string>
using namespace puzzle;
static void verify(int n,const Facelets& input,const Path& path){
    auto a=input;
    for(auto m:path) {assert(m>=0&&m<18);turn(n,a,m);}
    assert(complete(n,a));
    for(auto it=path.rbegin();it!=path.rend();++it)turn(n,a,undo(*it));
    assert(a==input);
}
int main(int argc,char**){
    // Optional external check. Input consists of URFDLB facelet strings, with
    // no generation moves. Output is an independently replayable solution.
    if(argc>1){
        std::string row,letters="URFDLB";
        while(std::cin>>row){
            int n=row.size()==24?2:3;
            Facelets input;for(auto c:row)input.push_back(letters.find(c));
            Path path;auto error=solve(n,input,path);
            assert(!error);verify(n,input,path);
            for(auto m:path)std::cout<<m<<" ";
            std::cout<<"\n";
        }
        return 0;
    }
    std::mt19937 random(20261227);
    for(int n:{2,3}){
        auto s=solved(n);
        Path answer;
        assert(solve(n,s,answer)==OK&&answer.empty());
        int low=100,high=0,sum=0;
        for(int m=0;m<18;++m){
            auto one=s;turn(n,one,m);
            int diff=0;
            for(int i=0;i<6*n*n;i++)if(one[i]!=s[i])++diff;
            assert(diff==4*n);
            assert(solve(n,one,answer)==OK&&answer.size()==1);
            verify(n,one,answer);
            turn(n,one,undo(m));assert(one==s);
            for(int j=0;j<4;j++)turn(n,one,m);
            assert(one==s);
            auto labels=s;for(int k=0;k<int(labels.size());k++)labels[k]=k;
            auto old=labels;turn(n,labels,m);turn(n,labels,undo(m));
            assert(labels==old);
        }
        for(int t=0;t<500;t++){
            auto input=s;
            for(int k=0;k<34;++k)turn(n,input,int(random()%18));
            assert(solve(n,input,answer)==OK);
            verify(n,input,answer);
            high=std::max(high,int(answer.size()));low=std::min(low,int(answer.size()));
            sum+=int(answer.size());
        }
        auto wrong=s;
        wrong[0]=1;assert(check(n,wrong)==Count);
        wrong=s;int a=n*n-1,b=n*n,c=2*n*n+n-1;
        std::swap(wrong[a],wrong[b]);std::swap(wrong[b],wrong[c]);
        assert(solve(n,wrong,answer)==Twist&&answer.empty());
        wrong=s;std::swap(wrong[a],wrong[b]);assert(check(n,wrong)==Corners);
        if(n==3){
            wrong=s;std::swap(wrong[5],wrong[10]);assert(check(n,wrong)==Flip);
            wrong=s;std::swap(wrong[10],wrong[19]);assert(check(n,wrong)==Parity);
            wrong=s;std::swap(wrong[4],wrong[13]);assert(check(n,wrong)==Centers);
        }
        std::cout<<n<<"x"<<n<<" PASS 18 moves + 500 states (34 turns each); solution length "<<low<<".."<<high<<", mean "<<sum/500.0<<std::endl;
    }
    assert(check(2,{})==Format && check(4,{})==Format);
}
