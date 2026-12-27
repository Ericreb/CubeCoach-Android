#!/usr/bin/env bash
# Run after tests/jni.sh in a checkout with the v0.9.0 tag. Both sets of
# solved routes are charged for the same new mandatory regrip before B.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${JAVA_HOME:?Set JAVA_HOME to a Linux JDK}"
host=${ROUTES_HOST:-out/host}
test -f "$host/libcoach.so"
J=app/src/main/java/dev/cubecoach/vision
dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT
git show v0.9.0:"$J/Comfort.java" | sed 's/Comfort/LegacyComfort/g' > "$dir/LegacyComfort.java"
# Substitute only the route selection call. Keep all motion, geometry,
# counters and regrip costs identical. Old and new use the same 24 slots.
sed -e 's/Comfort.starts(/LegacyComfort.starts(/' \
    -e 's/Route90Check/LegacyRouteCheck/g' tests/Route90Check.java > "$dir/LegacyRouteCheck.java"
"$JAVA_HOME/bin/javac" -cp "$host" -d "$dir" "$dir/"*.java "$J/Comfort.java" tests/Route90Check.java
echo 'v0.9.0 route selection, evaluated with the v0.10.0 regrip rule'
"$JAVA_HOME/bin/java" -Djava.library.path="$host" -cp "$dir:$host" dev.cubecoach.vision.LegacyRouteCheck "${1:-120}" | tee "$dir/old.txt"
echo 'v0.10.0'
"$JAVA_HOME/bin/java" -Djava.library.path="$host" -cp "$dir:$host" dev.cubecoach.vision.Route90Check "${1:-120}" | tee "$dir/new.txt"
# Use the same seed and the same scoring rules, even if the rules change.
if [[ ${1:-120} == 120 ]]; then
    awk '/^PASS/ {
        for(i=1;i<=NF;i++) {
            if ($i=="moves,") moves[NR]=$(i-1)
            if ($i=="pivots") pivots[NR]=$(i-2)
            if ($i=="extra") extra[NR]=$(i-1)
        }
    }
    END {
        if (NR!=2 || length(moves)!=2 || length(pivots)!=2 || length(extra)!=2 ||
            pivots[2]+0>pivots[1]+0 || pivots[2]+extra[2]>pivots[1]+extra[1] ||
            moves[2]>moves[1]+720) exit 1
    }' "$dir/old.txt" "$dir/new.txt"
fi
