#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_JAR:?set ANDROID_JAR to API 35 android.jar}"
: "${BUILD_TOOLS:?set BUILD_TOOLS to Android build-tools directory}"
: "${MARKER_KEYSTORE:?set MARKER_KEYSTORE to private signing keystore}"
: "${MARKER_KEYSTORE_PASSWORD:?set MARKER_KEYSTORE_PASSWORD}"
out="${APK_OUT:-build/Marker-Tracking-Lab-Android-v0.1.2.apk}"
mkdir -p build/classes build/dex "$(dirname "$out")"
if command -v javac >/dev/null; then
  find src -name '*.java' -print0 | xargs -0 javac --release 8 -classpath "$ANDROID_JAR" -d build/classes
else
  : "${ECJ_JAR:?set ECJ_JAR to Eclipse compiler jar if javac is absent}"
  java -jar "$ECJ_JAR" -1.8 -proc:none -classpath "$ANDROID_JAR" -d build/classes $(find src -name '*.java')
fi
"$BUILD_TOOLS/d8" --lib "$ANDROID_JAR" --min-api 26 --output build/dex $(find build/classes -name '*.class')
"$BUILD_TOOLS/aapt" package -f -M AndroidManifest.xml -I "$ANDROID_JAR" -A assets -F build/unsigned.apk
(cd build/dex && zip -q ../unsigned.apk classes.dex)
"$BUILD_TOOLS/zipalign" -f 4 build/unsigned.apk build/aligned.apk
"$BUILD_TOOLS/apksigner" sign --ks "$MARKER_KEYSTORE" --ks-pass env:MARKER_KEYSTORE_PASSWORD --key-pass env:MARKER_KEYSTORE_PASSWORD --out "$out" build/aligned.apk
"$BUILD_TOOLS/apksigner" verify --verbose "$out"
