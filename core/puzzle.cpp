#include "puzzle.hpp"
#include <algorithm>
#include <array>
#include <numeric>
#include <utility>
namespace puzzle {
namespace {
struct V {
    int x,y,z;
    V operator+(V b)const{return {x+b.x,y+b.y,z+b.z};}
    V operator*(int a)const{return {a*x,a*y,a*z};}
    int dot(V b)const{return x*b.x+y*b.y+z*b.z;}
    V cross(V b)const{return {y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x};}
    V cw(V axis)const{return axis*dot(axis)+cross(axis);}
};
constexpr V normal[]={{0,1,0},{1,0,0},{0,0,1},{0,-1,0},{-1,0,0},{0,0,-1}};
constexpr V across[]={{1,0,0},{0,0,-1},{1,0,0},{1,0,0},{0,0,1},{-1,0,0}};
constexpr V down[]={{0,0,1},{0,-1,0},{0,-1,0},{0,0,-1},{0,-1,0},{0,-1,0}};
int index(int n,int face,V pos) {
    return face*n*n+((pos.dot(down[face])+n-1)/2)*n+(pos.dot(across[face])+n-1)/2;
}
struct Map {
    uint8_t perm[18][54]{};
    explicit Map(int n) {
        for(int face=0;face<6;face++)for(int i=0;i<n*n*6;i++){
            int f=i/(n*n),m=n-1;
            V pos=normal[f]*m+across[f]*(2*(i%n)-m)+down[f]*(2*(i/n%n)-m);
            V side=normal[f],axis=normal[face];
            for(int k=0;k<3;k++){
                if(pos.dot(axis)==m){pos=pos.cw(axis);side=side.cw(axis);}
                int j=0;while(normal[j].dot(side)!=1)++j;
                perm[face*3+k][i]=uint8_t(index(n,j,pos));
            }
        }
    }
};
const int C[8][3]={{0,1,2},{0,2,4},{0,4,5},{0,5,1},{3,2,1},{3,4,2},{3,5,4},{3,1,5}};
const int E[12][2]={{0,1},{0,2},{0,4},{0,5},{3,1},{3,2},{3,4},{3,5},{2,1},{2,4},{5,4},{5,1}};
struct Pieces {
    uint8_t cp[8]{0,1,2,3,4,5,6,7},co[8]{};
    uint8_t ep[12]{0,1,2,3,4,5,6,7,8,9,10,11},eo[12]{};
    Pieces move(const Pieces& m) const {
        Pieces r;
        for(int i=0;i<8;i++){
            r.cp[i]=cp[m.cp[i]];
            r.co[i]=(co[m.cp[i]]+m.co[i])%3;
        }
        for(int i=0;i<12;i++){
            r.ep[i]=ep[m.ep[i]];
            r.eo[i]=eo[m.ep[i]]^m.eo[i];
        }
        return r;
    }
};
int parity(const uint8_t* a,int n){
    int v=0;
    for(int i=0;i<n;i++)for(int j=0;j<i;j++)v^=a[j]>a[i];
    return v;
}
Error parse(int n,const Facelets& input,Pieces& p){
    if((n!=2&&n!=3)||int(input.size())!=6*n*n)return Format;
    int freq[6]{};
    for(auto c:input){if(c>=6)return Format; ++freq[c];}
    for(int i:freq)if(i!=n*n)return Count;
    auto s=input;
    if(n==3) {
        // Color scheme used by the editor. Centers are fixed by construction.
        for(int f=0;f<6;f++)if(s[9*f+4]!=f)return Centers;
    }else{
        // A 2x2 has no fixed centers. Choose its DBL corner as reference by
        // relabeling paired colors, after verifying a proper (non-reflected) frame.
        V v{-1,-1,-1};int c[3];
        for(int j=0;j<3;j++)c[j]=s[index(2,C[6][j],v)];
        bool legal=false;
        for(auto &corn:C)for(int k=0;k<3;k++)
            if(c[0]==corn[k]&&c[1]==corn[(k+1)%3]&&c[2]==corn[(k+2)%3])legal=true;
        if(!legal)return Corners;
        uint8_t map[6]{};
        for(int j=0;j<3;j++){
            map[c[j]]=C[6][j];
            map[(c[j]+3)%6]=(C[6][j]+3)%6;
        }
        for(auto& val:s)val=map[val];
    }
    int seen=0,sum=0;
    for(int i=0;i<8;i++){
        auto& sides=C[i];
        V v=(normal[sides[0]]+normal[sides[1]]+normal[sides[2]])*(n-1);
        int c[3];
        for(int j=0;j<3;j++) c[j]=s[index(n,sides[j],v)];
        int id=-1,orientation=0;
        for(int j=0;j<8;j++)for(int k=0;k<3;k++)
            if(c[k]==C[j][0]&&c[(k+1)%3]==C[j][1]&&c[(k+2)%3]==C[j][2]){id=j;orientation=k;}
        if(id<0||(seen&(1<<id)))return Corners;
        seen|=1<<id;p.cp[i]=id;p.co[i]=orientation;sum+=orientation;
    }
    if(sum%3)return Twist;
    if(n==2)return OK;
    seen=sum=0;
    for(int i=0;i<12;i++) {
        V v=(normal[E[i][0]]+normal[E[i][1]])*2;
        int a=s[index(3,E[i][0],v)],b=s[index(3,E[i][1],v)];
        int id=-1,orientation=0;
        for(int j=0;j<12;j++)for(int k=0;k<2;k++)if(E[j][k]==a&&E[j][1-k]==b){id=j;orientation=k;}
        if(id<0||(seen&(1<<id)))return Edges;
        seen|=1<<id;p.ep[i]=id;p.eo[i]=orientation;sum+=orientation;
    }
    if(sum%2)return Flip;
    return parity(p.cp,8)==parity(p.ep,12)?OK:Parity;
}
}
Facelets solved(int n){
    if(n!=2&&n!=3)return {};
    Facelets a(6*n*n);
    for(int i=0;i<int(a.size());i++)a[i]=i/(n*n);
    return a;
}
bool complete(int n,const Facelets& a){
    if((n!=2&&n!=3)||int(a.size())!=6*n*n)return false;
    int distinct=0;
    for(int i=0;i<6*n*n;i++){
        if(a[i]>=6||a[i]!=a[(i/(n*n))*n*n])return false;
        distinct|=1<<a[i];
    }
    return distinct==63;
}
void turn(int n,Facelets& a,int m){
    if(m<0||m>=18||(n!=2&&n!=3)||int(a.size())!=6*n*n)return;
    static const Map small(2),big(3);
    const auto& map=n==2?small:big;
    Facelets b=a;
    for(int i=0;i<int(b.size());i++)a[map.perm[m][i]]=b[i];
}
Error check(int n,const Facelets& s){Pieces p;return parse(n,s,p);}
namespace {
constexpr int factorial[]={1,1,2,6,24,120,720,5040,40320};
int rankPerm(const uint8_t* a,int n){
    int r=0;
    for(int i=0;i<n;i++){
        int smaller=0;
        for(int j=i+1;j<n;j++)smaller+=(a[i]>a[j]);
        r=r*(n-i)+smaller;
    }
    return r;
}
void perm(int r,uint8_t* a,int n,int offset=0){
    uint8_t pool[8];for(int i=0;i<n;i++)pool[i]=i+offset;
    for(int i=0;i<n;i++){
        int f=factorial[n-1-i],j=r/f;r%=f;a[i]=pool[j];
        for(;j<n-1-i;j++)pool[j]=pool[j+1];
    }
}
int orient(const uint8_t* a,int count,int base){
    int i=0;
    for(int j=0;j<count-1;j++)i=i*base+a[j];
    return i;
}
void unorient(int i,uint8_t* a,int count,int base){
    int sum=0;
    for(int j=count-2;j>=0;j--){a[j]=i%base;i/=base;sum+=a[j];}
    a[count-1]=(base-sum%base)%base;
}
constexpr int subgroup[]={0,1,2,9,10,11,4,7,13,16};
using Trans=std::vector<uint16_t>;
using Depth=std::vector<uint8_t>;
template<class Populate,class Rank>
Trans transitions(int count,int k,const Pieces* mv,Populate populate,Rank rank){
    Trans t(count*k);
    for(int i=0;i<count;i++){
        Pieces p;populate(p,i);
        for(int j=0;j<k;j++)t[i*k+j]=uint16_t(rank(p.move(mv[k==10?subgroup[j]:j])));
    }
    return t;
}
// Exact lower bounds in projected state spaces. Disconnected coordinates
// outside the fixed-corner subset remain marked 255.
Depth distances(const Trans& a,const Trans& b,int width,int k){
    unsigned nb=b.empty()?1u:unsigned(b.size()/width);
    Depth d(a.size()/width*nb,255);d[0]=0;
    std::vector<unsigned> q;q.reserve(d.size());q.push_back(0);
    for(size_t head=0;head<q.size();++head){
        unsigned i=q[head],x=(i/nb)*width,y=(i%nb)*width;
        for(int m=0;m<k;m++){
            auto j=a[x+m]*nb+(b.empty()?0:b[y+m]);
            if(d[j]==255){d[j]=d[i]+1;q.push_back(j);}
        }
    }
    return d;
}
struct Common {
    Pieces mv[18];Trans cp,tw;
    Depth c2,t2;
    Common(){
        for(int m=0;m<18;m++){
            auto s=solved(3);turn(3,s,m);
            parse(3,s,mv[m]);
        }
        tw=transitions(2187,18,mv,[](Pieces& p,int i){unorient(i,p.co,8,3);},
                       [](const Pieces& p){return orient(p.co,8,3);});
        cp=transitions(40320,18,mv,[](Pieces& p,int i){perm(i,p.cp,8);},
                       [](const Pieces& p){return rankPerm(p.cp,8);});
        c2=distances(cp,{},18,9);t2=distances(tw,{},18,9);
    }
};
struct Tables {
    int group[4096]{},masks[495]{};
    Trans flip,slice,ep,sp;
    Depth twistSet,flipSet,cornerSet,edgeSet,cornerAny;
    int middle(const Pieces& p) const{
        int mask=0;for(int i=0;i<12;i++)if(p.ep[i]>=8)mask|=1<<i;
        return group[mask];
    }
    explicit Tables(const Common& com){
        int at=0;
        for(int i=4095;i>0;i--)if(__builtin_popcount(unsigned(i))==4){group[i]=at;masks[at++]=i;}
        flip=transitions(2048,18,com.mv,[](Pieces& p,int i){unorient(i,p.eo,12,2);},
                         [](const Pieces& p){return orient(p.eo,12,2);});
        slice=transitions(495,18,com.mv,[&](Pieces& p,int i){
            int ordinary=0,special=8;
            for(int j=0;j<12;j++)p.ep[j]=masks[i]&(1<<j)?special++:ordinary++;
        },[&](const Pieces& p){return middle(p);});
        ep=transitions(40320,10,com.mv,[](Pieces& p,int i){perm(i,p.ep,8);},
                       [](const Pieces& p){return rankPerm(p.ep,8);});
        sp=transitions(24,10,com.mv,[](Pieces& p,int i){perm(i,p.ep+8,4,8);},
                       [](const Pieces& p){return rankPerm(p.ep+8,4);});
        cornerAny=distances(com.cp,{},18,18);
        Trans cp2(40320*10);
        for(int i=0;i<40320;i++)for(int j=0;j<10;j++)cp2[i*10+j]=com.cp[i*18+subgroup[j]];
        twistSet=distances(com.tw,slice,18,18);flipSet=distances(flip,slice,18,18);
        cornerSet=distances(cp2,sp,10,10);edgeSet=distances(ep,sp,10,10);
    }
};
bool skip(int prev,int face){return face==prev || (prev>=3&&face==prev-3);}
struct Solver {
    const Common& c;const Tables* t;
    int moves[34]{};
    bool small(int cp,int tw,int depth,int level,int prev) {
        if(c.c2[cp]>depth||c.t2[tw]>depth)return false;
        if(depth==0)return !cp&&!tw;
        for(int m=0;m<9;m++)if(prev!=m/3){
            moves[level]=m;
            if(small(c.cp[cp*18+m],c.tw[tw*18+m],depth-1,level+1,m/3))return true;
        }
        return false;
    }
    // Exact short searches are unrestricted by the two-phase boundary.
    // Lower bounds use all 18 moves. If the projections match the goal,
    // replay the candidate to check the remaining edge permutation, too.
    bool direct(const Pieces& start,int cp,int tw,int fl,int sl,int depth,int level,int prev){
        if(t->cornerAny[cp]>depth||t->twistSet[tw*495+sl]>depth||t->flipSet[fl*495+sl]>depth)return false;
        if(!depth){
            Pieces end=start;
            for(int i=0;i<level;i++)end=end.move(c.mv[moves[i]]);
            for(int i=0;i<12;i++)if(end.ep[i]!=i)return false;
            return true;
        }
        for(int m=0;m<18;m++)if(!skip(prev,m/3)){
            moves[level]=m;
            if(direct(start,c.cp[cp*18+m],c.tw[tw*18+m],t->flip[fl*18+m],t->slice[sl*18+m],depth-1,level+1,m/3))return true;
        }
        return false;
    }
    // The optional search tries many entries to the second phase. Limit
    // its work by expanded nodes, not by the phone's speed or frame rate.
    static constexpr int exactDepth=8,trialDepth=11;
    int remaining=60000;
    bool fallback=false;
    int firstLimit=-1;
    Path best{};

    void finish(const Pieces& start,int level){
        Pieces p=start;
        for(int i=0;i<level;i++)p=p.move(c.mv[moves[i]]);
        int cp=rankPerm(p.cp,8),ep=rankPerm(p.ep,8),sp=rankPerm(p.ep+8,4);
        int last=fallback?18:trialDepth;
        // Equal raw lengths can improve by a move at the phase boundary.
        if(!best.empty())last=std::min(last,int(best.size())-level);
        for(int d=std::max(t->cornerSet[cp*24+sp],t->edgeSet[ep*24+sp]);d<=last;d++){
            if(second(cp,ep,sp,d,level,-1)){
                Path candidate(moves,moves+level+d);
                // Entry is a lateral quarter-turn. The only same-face
                // continuation in phase two is a half-turn.
                if(level && d && candidate[level-1]/3==candidate[level]/3){
                    candidate[level-1]=undo(candidate[level-1]);
                    candidate.erase(candidate.begin()+level);
                }
                if(best.empty()||candidate.size()<best.size())best=std::move(candidate);
                break;
            }
            if(!fallback&&!remaining)return;
        }
        // Record only a fully explored first entry. If the budget expires
        // here no other entry can be visited before the fallback.
        if(firstLimit<0)firstLimit=level+last;
    }
    // True means stop the outer search (budget, exact result or fallback).
    bool first(const Pieces& start,int tw,int fl,int sl,int depth,int level,int prev){
        if(t->twistSet[tw*495+sl]>depth||t->flipSet[fl*495+sl]>depth)return false;
        if(!depth){
            finish(start,level);
            return fallback||!remaining||best.size()==exactDepth+1;
        }
        if(!fallback){
            if(!remaining)return true;
            --remaining;
        }
        for(int m=0;m<18;m++)if(!skip(prev,m/3)){
            // The other last moves preserve phase-two membership, so the
            // same boundary would already have been reached one ply earlier.
            if(depth==1&&(m/3%3==0||m%3==1))continue;
            moves[level]=m;
            if(first(start,c.tw[tw*18+m],t->flip[fl*18+m],t->slice[sl*18+m],depth-1,level+1,m/3))return true;
        }
        return false;
    }
    bool second(int cp,int ep,int sp,int depth,int level,int prev){
        if(t->cornerSet[cp*24+sp]>depth||t->edgeSet[ep*24+sp]>depth)return false;
        if(!depth)return !cp&&!ep&&!sp;
        if(!fallback){
            if(!remaining)return false;
            --remaining;
        }
        for(int j=0;j<10;j++){
            int m=subgroup[j];
            if(skip(prev,m/3))continue;
            moves[level]=m;
            if(second(c.cp[cp*18+m],t->ep[ep*10+j],t->sp[sp*10+j],depth-1,level+1,m/3))return true;
        }
        return false;
    }
    int run(int n,Pieces p){
        int tw=orient(p.co,8,3);
        if(n==2){
            for(int d=0;d<=11;d++)if(small(rankPerm(p.cp,8),tw,d,0,-1))return d;
            return -1;
        }
        int cp=rankPerm(p.cp,8),fl=orient(p.eo,12,2),sl=t->middle(p);
        for(int d=1;d<=exactDepth;d++)
            if(direct(p,cp,tw,fl,sl,d,0,-1))return d;
        for(int d=0;d<=12;d++)if(first(p,tw,fl,sl,d,0,-1))break;

        // Preserve the original solver as a safety net. No unsearched
        // continuation at that first entry can beat a result <= firstLimit
        // because at most one turn can merge at the phase boundary.
        if(best.empty()||int(best.size())>firstLimit){
            fallback=true;
            for(int d=0;d<=12;d++)if(first(p,tw,fl,sl,d,0,-1))break;
        }
        if(best.empty())return -1;
        std::copy(best.begin(),best.end(),moves);
        return int(best.size());
    }
};
}
Error solve(int n,const Facelets& state,Path& result){
    result.clear();
    Pieces p;
    if(auto err=parse(n,state,p);err!=OK)return err;
    if(complete(n,state))return OK;
    static const Common common;
    const Tables* tables=nullptr;
    if(n==3){static const Tables three(common); tables=&three;}
    Solver task{common,tables};
    int len=task.run(n,p);
    if(len<0)return Search;
    Path path(task.moves,task.moves+len);
    auto replay=state;
    for(auto m:path)turn(n,replay,m);
    if(!complete(n,replay))return Search;
    result=std::move(path);
    return OK;
}
}
