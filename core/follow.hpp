#pragma once
#include "guided.hpp"
namespace cube {
struct Fit {
    int x=0, y=0, side=0;  // unrotated guide, rotated around its center
    float angle=0;
    int evidence=0;
    // True only for a uniform grid supported by both its outline and internal seams.
    bool solidGrid=false;
    Grid grid;
    // evidence == 1 means an oblique verification-only read, not a square
    // suitable for drawing a turn cue. A second fully read face, when
    // present, is in camera row order. Its position wrt grid is U/R/D/L.
    Grid adjacent;
    int direction=-1;
    // TL, TR, BR, BL in camera pixel coordinates for each grid.
    float corners[16]{},tilt=0;
};
// Search a pair of regularly spaced perpendicular line families. A failed
// fit leaves the user's guide in charge rather than extrapolating colors.
Fit follow(const uint32_t* p,int w,int h,int n,int x,int y,int side);
}
