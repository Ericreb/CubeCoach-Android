#pragma once
#include "vision.hpp"

namespace cube {
// Each square is measured independently. Even a partial result can be
// inspected; no connected components or complete silhouette are required.
struct Grid {
    uint8_t color[9]{}, agreement[9]{};
    uint32_t rgb[9]{};
    int robust=0, horizontal=0, vertical=0;
};
Grid guided(const uint32_t* pixels,int w,int h,int n,int x,int y,int side);
}
