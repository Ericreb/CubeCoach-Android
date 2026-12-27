#!/usr/bin/env bash
# Local debug build. All tools come from the standard Android SDK, NDK and JDK.
set -eu -o pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_HOME:?Set ANDROID_HOME to your SDK directory}"
ndk=${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/27.3.13750724}
bt=${BUILD_TOOLS:-$ANDROID_HOME/build-tools/35.0.1}
sdk=$ANDROID_HOME/platforms/android-35/android.jar
cc=$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/clang++
dir=out/package
rm -rf "$dir"
mkdir -p "$dir"/{lib,java,dex}
src=app/src/main
sed 's/<manifest /<manifest package="dev.cubecoach.vision.auto" android:versionCode="17" android:versionName="0.14.0" /;s/<application /<application android:extractNativeLibs="true" /' "$src/AndroidManifest.xml" > "$dir/AndroidManifest.xml"
"$bt/aapt2" compile --dir "$src/res" -o "$dir/res.zip"
"$bt/aapt2" link --custom-package dev.cubecoach.vision -I "$sdk" --min-sdk-version 26 --target-sdk-version 35 --manifest "$dir/AndroidManifest.xml" --java "$dir/java" -o "$dir/base.apk" "$dir/res.zip"
mkdir -p "$dir/classes"
javac -source 8 -target 8 -encoding UTF-8 -bootclasspath "$bt/core-lambda-stubs.jar:$sdk" -d "$dir/classes" $(find "$src/java" "$dir/java" -name '*.java')
jar cf "$dir/code.jar" -C "$dir/classes" .
"$bt/d8" --lib "$sdk" --min-api 26 --output "$dir/dex" "$dir/code.jar"
for pair in arm64-v8a:aarch64-linux-android armeabi-v7a:armv7a-linux-androideabi x86_64:x86_64-linux-android x86:i686-linux-android; do
  abi=${pair%:*}
  mkdir -p "$dir/lib/$abi"
  "$cc" --target="${pair#*:}26" -std=c++17 -fPIC -shared -O2 -s -Wall -Wextra -fvisibility=hidden -static-libstdc++ -fno-exceptions -fno-rtti -Icore "$src"/cpp/{bridge,puzzle_jni}.cpp core/{vision,guided,follow,scene,puzzle}.cpp -lm -Wl,-soname,libcoach.so -Wl,-z,max-page-size=16384 -Wl,--no-undefined -o "$dir/lib/$abi/libcoach.so"
done
(cd "$dir" && zip -q -j base.apk dex/classes.dex && zip -q -r base.apk lib)
"$bt/zipalign" -f -P 16 4 "$dir/base.apk" "$dir/aligned.apk"
key=${COACH_DEBUG_KEY:-out/coach-debug.keystore}
if [[ ! -f "$key" ]]; then
    keytool -genkeypair -keystore "$key" -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 3650 -dname "CN=CubeCoach Local Debug" >/dev/null
fi
"$bt/apksigner" sign --ks "$key" --ks-pass pass:android --key-pass pass:android --out out/CubeCoach-0.14.0.apk "$dir/aligned.apk"
"$bt/apksigner" verify --verbose out/CubeCoach-0.14.0.apk
"$bt/zipalign" -c -P 16 4 out/CubeCoach-0.14.0.apk
"$bt/aapt" dump badging out/CubeCoach-0.14.0.apk |grep -E '^(package|sdkVersion|targetSdkVersion|native-code|uses-permission|launchable-activity)'
