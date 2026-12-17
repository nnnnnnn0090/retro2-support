#!/bin/bash
# RETRO II 対応パックをビルドして dist/ に Magisk モジュールの zip を作る。
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
BT="$SDK/build-tools/36.0.0"
ANDROID_JAR="$SDK/platforms/android-36/android.jar"
NDK="$(ls -d "$SDK"/ndk/*/ | sort -V | tail -1)"
CC="$NDK/toolchains/llvm/prebuilt/darwin-x86_64/bin/aarch64-linux-android30-clang"
OUT=build
rm -rf "$OUT"; mkdir -p "$OUT"/{stub,classes,dex,overlay,app/classes,app/dex}

mkdir -p module/system/{lib64,bin,framework,product/overlay,app/Retro2Settings}

echo "== native"
"$CC" -O2 -Wall -shared -fPIC -o module/system/lib64/libretro2_suboled.so src/native/suboled_jni.c
"$CC" -O2 -Wall -o module/system/bin/suboled src/native/suboled_cli.c

echo "== java"
javac -nowarn --release 17 -cp "$ANDROID_JAR" -d "$OUT/stub" $(find src/stub -name '*.java')
javac -nowarn --release 17 -cp "$ANDROID_JAR:$OUT/stub" -d "$OUT/classes" $(find src/java src/common -name '*.java')
"$BT/d8" --release --min-api 34 --lib "$ANDROID_JAR" --classpath "$OUT/stub" --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
rm -f module/system/framework/retro2-keyhandler.jar
(cd "$OUT/dex" && zip -q -X -0 "../../module/system/framework/retro2-keyhandler.jar" classes.dex)

echo "== overlay"
KS="${RETRO2_KEYSTORE:-$HOME/.android/debug.keystore}"
"$BT/aapt2" compile --dir overlay/res -o "$OUT/overlay/res.zip"
"$BT/aapt2" link -o "$OUT/overlay/unsigned.apk" -I "$ANDROID_JAR" --manifest overlay/AndroidManifest.xml \
  --min-sdk-version 34 --target-sdk-version 36 "$OUT/overlay/res.zip"
"$BT/zipalign" -f 4 "$OUT/overlay/unsigned.apk" "$OUT/overlay/aligned.apk"
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
  --out module/system/product/overlay/Retro2LineageOverlay.apk "$OUT/overlay/aligned.apk"
rm -f module/system/product/overlay/*.idsig

echo "== settings app"
"$BT/aapt2" compile --dir settings/res -o "$OUT/app/res.zip"
"$BT/aapt2" link -o "$OUT/app/res.apk" -I "$ANDROID_JAR" --manifest settings/AndroidManifest.xml \
  --min-sdk-version 34 --target-sdk-version 36 "$OUT/app/res.zip"
javac -nowarn --release 17 -cp "$ANDROID_JAR" -d "$OUT/app/classes" $(find settings/src src/common -name '*.java')
"$BT/d8" --release --min-api 34 --lib "$ANDROID_JAR" --output "$OUT/app/dex" $(find "$OUT/app/classes" -name '*.class')
cp "$OUT/app/res.apk" "$OUT/app/unsigned.apk"
(cd "$OUT/app/dex" && zip -q -X "../unsigned.apk" classes.dex)
"$BT/zipalign" -f 4 "$OUT/app/unsigned.apk" "$OUT/app/aligned.apk"
mkdir -p module/system/app/Retro2Settings
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
  --out module/system/app/Retro2Settings/Retro2Settings.apk "$OUT/app/aligned.apk"
rm -f module/system/app/Retro2Settings/*.idsig

echo "== zip"
VER="$(grep '^version=' module/module.prop | cut -d= -f2)"
mkdir -p dist
rm -f "dist/retro2_support-$VER.zip"
(cd module && zip -q -r -X "../dist/retro2_support-$VER.zip" . -x '.*')
echo "dist/retro2_support-$VER.zip"
