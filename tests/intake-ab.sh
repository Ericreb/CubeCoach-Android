#!/usr/bin/env bash
# Run after tests/jni.sh on the current snapshot. Supply a clean v0.7.0
# checkout whose tests/jni.sh has also run, e.g. from the shipped bundle.
set -euo pipefail
: "${JAVA_HOME:?Set JAVA_HOME to a Linux JDK}"
old=$(cd "${1:?Provide the v0.7.0 checkout}" && pwd)
cd "$(dirname "$0")/.."
for version in old new; do
    folder="out/ab/$version"
    mkdir -p "$folder"
    echo "$version"
    if [[ "$version" == old ]]; then
        host="$old/out/host"
        sed '/\/\/ BEGIN FUSION/,/\/\/ END FUSION/d' tests/IntakeAB.java >"$folder/IntakeAB.java"
    else
        host=out/host
        cp tests/IntakeAB.java "$folder/"
    fi
    test -f "$host/libcoach.so"
    "$JAVA_HOME/bin/javac" -cp "$host" -d "$folder" "$folder/IntakeAB.java"
    "$JAVA_HOME/bin/java" -Djava.library.path="$host" -cp "$folder:$host" dev.cubecoach.vision.IntakeAB
done
