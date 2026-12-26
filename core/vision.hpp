#pragma once
#include <stdint.h>

namespace cube {
// Pixels are 0xAARRGGBB. Coordinates refer to the original, upright image.
// The tracker is owned by one worker. Put it on the heap or in static storage.
constexpr int MaxPixels = 160 * 120;
enum Color : uint8_t { Unknown=0, White, Yellow, Red, Orange, Green, Blue };
struct Vec {
    float x, y;
    Vec operator+(Vec b) const { return {x+b.x, y+b.y}; }
    Vec operator-(Vec b) const { return {x-b.x, y-b.y}; }
    Vec operator*(float k) const { return {x*k,y*k}; }
};
struct Face {
    Vec origin, col, row; // centers of grid samples, in image coordinates
    uint8_t cells[9];
    int score, matched;
};
enum State { Searching=0, Settling, Stable, Uncertain };
struct Result {
    Face face;
    State state;
    int streak;
    bool local;
};
struct Blob { Vec center; float size; uint8_t color; };
class Tracker {
    uint8_t mask[MaxPixels];
    uint16_t fifo[MaxPixels];
    Blob blobs[44];
    Face last{};
    int count=0, streak=0, mode=0, misses=0;
    void components(const uint32_t* pixels, int w, int h, bool local);
    Face fit(const uint32_t* pixels, int w, int h, int n) const;
public:
    void reset();
    // Supports 320x240, 240x320 and smaller even-sized frames.
    Result push(const uint32_t* argb, int w, int h, int n);
};
uint8_t classify(uint32_t pixel);
void rotateCW(const uint8_t* src, uint8_t* dst, int n);
enum Turn { Different=-1, Same=0, Clockwise=1, Half=2, CounterClockwise=3, Ambiguous=4 };
Turn compare(const uint8_t* before, const uint8_t* after, int n);
}
