#pragma once
#include <stdint.h>
namespace cube {
// A deterministic fixture. Only the rasterized pixels reach the detector.
void scene(uint32_t* out, int w, int h, int n, float cx, float cy, float side,
           float angle, bool blocked=false, int pattern=0, float shear=.04f, float tilt=.95f);
}
