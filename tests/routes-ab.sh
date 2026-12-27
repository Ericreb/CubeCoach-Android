#!/usr/bin/env bash
# Run in a v0.9.0 checkout after tests/jni.sh. Use the release history
# for the old planner and the same native engine for both. No video needed.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${JAVA_HOME:?Set JAVA_HOME to a Linux JDK}"
test -f out/host/libcoach.so
J=app/src/main/java/dev/cubecoach/vision
dir=out/route-ab
mkdir -p "$dir"
# Add observation counters only. Keep the 0.8 weights and transitions.
git show v0.8.0:"$J/Comfort.java" | sed \
    -e '/final int\[\] pivots/a\        final int[] rear=new int[6],rearHalf=new int[6];' \
    -e '/if(price>0)tilts/a\                    if(price==FAR||price==FAR_HALF)rear[f]++;if(price==FAR_HALF)rearHalf[f]++;' \
    -e '/pivots\[f\]=pivots/a\                    rear[f]=rear[q];rearHalf[f]=rearHalf[q];' > "$dir/Comfort.java"
git show v0.8.0:"$J/Grip.java" > "$dir/Grip.java"
# Retain solution replay, length and counter checks in both runs.
sed -e 's/new int\[24\]\[\]/new int[6][]/' -e '/if(count>=4)check(reused/d' \
    -e '/if(count==120){/,/^        }/d' tests/Route90Check.java > "$dir/Route90Check.java"
"$JAVA_HOME/bin/javac" -cp out/host -d "$dir" "$dir/"*.java
echo 'v0.8.0'
"$JAVA_HOME/bin/java" -Djava.library.path=out/host -cp "$dir:out/host" dev.cubecoach.vision.Route90Check "${1:-120}"
echo 'v0.9.0'
"$JAVA_HOME/bin/java" -Djava.library.path=out/host -cp out/host dev.cubecoach.vision.Route90Check "${1:-120}"
