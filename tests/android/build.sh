#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
# Set ANDROID_HOME, BUILD_TOOLS and JAVA_HOME before starting.
sdk="$ANDROID_HOME/platforms/android-35/android.jar"
bt="$BUILD_TOOLS"
mkdir -p classes dex
"$bt/aapt2" link -I "$sdk" --manifest AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 35 -o base.apk
javac -source 8 -target 8 -encoding UTF-8 -bootclasspath "$bt/core-lambda-stubs.jar:$sdk" -d classes FrameTest.java
jar cf code.jar -C classes .
"$bt/d8" --lib "$sdk" --min-api 26 --output dex code.jar
zip -q -j base.apk dex/classes.dex
"$bt/zipalign" -f 4 base.apk aligned.apk
"$bt/apksigner" sign --ks "${COACH_DEBUG_KEY:-../../out/coach-debug.keystore}" --ks-pass pass:android --key-pass pass:android --out FrameTest.apk aligned.apk
"$bt/apksigner" verify --print-certs FrameTest.apk
"$bt/aapt" dump xmltree FrameTest.apk AndroidManifest.xml |grep -E 'instrumentation|targetPackage|FrameTest'
