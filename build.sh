#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/.local/share/noshorts-sdk}}"
BUILD_TOOLS="$SDK/build-tools/35.0.0"
ANDROID_JAR="$SDK/platforms/android-35/android.jar"
if [[ ! -f "$ANDROID_JAR" || ! -x "$BUILD_TOOLS/aapt" ]]; then
    echo "Instale Android SDK platform 35 e build-tools 35.0.0; configure ANDROID_SDK_ROOT." >&2
    exit 1
fi

rm -rf build
mkdir -p build/gen build/classes build/dex build/out

"$BUILD_TOOLS/aapt" package -f -m -J build/gen -M app/src/main/AndroidManifest.xml -S app/src/main/res -I "$ANDROID_JAR" -F build/out/resources.ap_
find app/src/main/java build/gen -name '*.java' > build/sources.txt
javac -source 8 -target 8 -encoding UTF-8 -classpath "$ANDROID_JAR" -d build/classes @build/sources.txt
"$BUILD_TOOLS/d8" --min-api 26 --lib "$ANDROID_JAR" --output build/dex $(find build/classes -name '*.class')

cp build/out/resources.ap_ build/out/unsigned.apk
jar uf build/out/unsigned.apk -C build/dex classes.dex
"$BUILD_TOOLS/zipalign" -f 4 build/out/unsigned.apk build/out/aligned.apk

KEYSTORE="${DAILYUSAGE_KEYSTORE:-$HOME/.local/share/dailyusage/dailyusage-debug.keystore}"
if [[ ! -f "$KEYSTORE" ]]; then
    mkdir -p "$(dirname "$KEYSTORE")"
    keytool -genkeypair -keystore "$KEYSTORE" -storepass android -keypass android -alias dailyusage \
        -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Daily Usage Local Build' >/dev/null 2>&1
fi
"$BUILD_TOOLS/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android --out DailyUsage.apk build/out/aligned.apk
"$BUILD_TOOLS/apksigner" verify DailyUsage.apk
echo "APK criado: $(pwd)/DailyUsage.apk"
