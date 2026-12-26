#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
mkdir -p out/host
: "${JAVA_HOME:?Set JAVA_HOME to a Linux JDK}"
${CXX:-c++} -std=c++17 -Wall -Wextra -Werror -O2 -Icore -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" -fPIC -shared core/vision.cpp core/scene.cpp core/puzzle.cpp app/src/main/cpp/puzzle_jni.cpp app/src/main/cpp/bridge.cpp -o out/host/libcoach.so
"$JAVA_HOME/bin/javac" -d out/host app/src/main/java/dev/cubecoach/vision/Engine.java tests/NativeCheck.java app/src/main/java/dev/cubecoach/vision/Puzzle.java tests/PuzzleBridgeCheck.java
"$JAVA_HOME/bin/java" -Djava.library.path=out/host -cp out/host dev.cubecoach.vision.NativeCheck
"$JAVA_HOME/bin/java" -Djava.library.path=out/host -cp out/host dev.cubecoach.vision.PuzzleBridgeCheck
