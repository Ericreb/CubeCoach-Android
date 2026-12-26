#pragma once
#include <cstdint>
#include <vector>
namespace puzzle {
using Facelets=std::vector<uint8_t>;
using Path=std::vector<int>;
// U R F D L B in outside view; a move is face*3 + (cw=0, half=1, ccw=2).
enum Error { OK, Format, Count, Centers, Corners, Twist, Edges, Flip, Parity, Search };
Facelets solved(int n);
bool complete(int n,const Facelets& state);
void turn(int n,Facelets& state,int move);
Error check(int n,const Facelets& state);
Error solve(int n,const Facelets& state,Path& answer);
constexpr int undo(int m) {return 3*(m/3)+2-m%3;}
}
