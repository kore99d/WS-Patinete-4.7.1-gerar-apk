#!/usr/bin/env bash
# Rebuild without Gradle. Requires JDK 17+, Android platform 34, build-tools 34.0.0 and zip.
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
A="${ANDROID_JAR:-$SDK/platforms/android-34/android.jar}"
B="${BUILD_TOOLS_DIR:-$SDK/build-tools/34.0.0}"
if [[ ! -f "$A" || ! -x "$B/aapt2" || ! -x "$B/apksigner" || ! -x "$B/zipalign" ]]; then
  echo "Instale Android SDK platform 34 e build-tools 34.0.0 pelo SDK Manager do Android Studio." >&2
  exit 1
fi
# D8 matched to AGP 8.5.2. Build-tools 34's older D8 fails on some JDK 21 outputs.
R8="${R8_JAR:-$HOME/.cache/ws-voltbench/r8-8.5.35.jar}"
if [[ ! -f "$R8" ]]; then
  mkdir -p "$(dirname "$R8")"
  curl --fail --location --retry 2 https://dl.google.com/dl/android/maven2/com/android/tools/r8/8.5.35/r8-8.5.35.jar -o "$R8.tmp"
  mv "$R8.tmp" "$R8"
fi
R8_SHA="4733945987ee0a840fafc34080b135259e01678412e07212b23f706334290294"
echo "$R8_SHA  $R8" | sha256sum -c -
./tests/run.sh
OUT="$PWD/build/manual"; mkdir -p "$OUT"; rm -rf "$OUT/classes" "$OUT/dex"
mkdir -p "$OUT/classes" "$OUT/dex"
rm -f "$OUT/classes.jar" "$OUT/res.zip" "$OUT/base.apk" "$OUT/aligned.apk" "$OUT/WS-VoltBench-4.7.1-debug.apk"
"$B/aapt2" compile --dir app/src/main/res -o "$OUT/res.zip"
sed 's/<manifest /<manifest package="com.ws.eletronica.voltbench" /' app/src/main/AndroidManifest.xml > "$OUT/AndroidManifest.xml"
"$B/aapt2" link --debug-mode -A app/src/main/assets -o "$OUT/base.apk" -I "$A" --manifest "$OUT/AndroidManifest.xml" --min-sdk-version 26 --target-sdk-version 34 --version-code 27 --version-name 4.7.1 "$OUT/res.zip"
LIB="$PWD/app/libs/usb-serial-for-android-3.8.1.jar"
mapfile -t FILES < <(find app/src/main/java -name '*.java' -print)
java com.sun.tools.javac.Main -encoding UTF-8 -source 8 -target 8 -cp "$A:$LIB" -d "$OUT/classes" "${FILES[@]}"
(cd "$OUT/classes" && zip -qr "$OUT/classes.jar" .)
java -cp "$R8" com.android.tools.r8.D8 --lib "$A" --min-api 26 --output "$OUT/dex" "$OUT/classes.jar" "$LIB"
(cd "$OUT/dex" && zip -q -j "$OUT/base.apk" classes*.dex)
"$B/zipalign" -f 4 "$OUT/base.apk" "$OUT/aligned.apk"
# Local debug key, NEVER included in the delivered source archive.
KEY="${DEBUG_KEYSTORE:-$OUT/debug.keystore}"
if [[ ! -f "$KEY" ]]; then
  keytool -genkeypair -keystore "$KEY" -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Android Debug,O=WS VoltBench,C=BR'
fi
APK="$OUT/WS-VoltBench-4.7.1-debug.apk"
"$B/apksigner" sign --ks "$KEY" --ks-pass pass:android --key-pass pass:android --out "$APK" "$OUT/aligned.apk"
"$B/apksigner" verify --verbose "$APK"
"$B/zipalign" -c 4 "$APK"
"$B/aapt2" dump badging "$APK" | head -18
echo "APK: $APK"
