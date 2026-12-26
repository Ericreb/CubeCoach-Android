#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
mkdir -p out
${CXX:-c++} -std=c++17 -Wall -Wextra -Werror -O2 -Icore core/vision.cpp core/scene.cpp tests/check.cpp -o out/check
out/check
${CXX:-c++} -std=c++17 -Wall -Wextra -Werror -O3 -Icore core/puzzle.cpp tests/puzzle.cpp -o out/puzzle
out/puzzle
