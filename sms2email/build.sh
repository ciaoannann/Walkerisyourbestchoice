#!/usr/bin/env bash
# Builds sms2email.apk without Gradle.
# Needs: JDK, aapt2, dalvik-exchange (dx), zipalign, apksigner
#   (Ubuntu: apt install aapt dalvik-exchange zipalign apksigner)
# and an Android 10 (API 29) android.jar, passed as ANDROID_JAR.
set -euo pipefail
cd "$(dirname "$0")"

ANDROID_JAR="${ANDROID_JAR:?set ANDROID_JAR to an API 29 android.jar}"
# Keep the keystore outside the repo and reuse it: an update only installs over
# the old app when it is signed with the same key.
KEYSTORE="${KEYSTORE:-$HOME/.sms2email.keystore}"
KS_PASS="${KS_PASS:-android}"

rm -rf build && mkdir -p build/gen build/classes

aapt2 compile --dir res -o build/res.zip
aapt2 link -o build/unaligned.apk -I "$ANDROID_JAR" --manifest AndroidManifest.xml \
    --java build/gen --min-sdk-version 24 --target-sdk-version 29 \
    --version-code 1 --version-name 1.0 build/res.zip

javac -nowarn -source 8 -target 8 -bootclasspath "$ANDROID_JAR" -d build/classes \
    $(find src build/gen -name '*.java')
dalvik-exchange --dex --output=build/classes.dex build/classes
(cd build && zip -q -j unaligned.apk classes.dex)

zipalign -f 4 build/unaligned.apk build/aligned.apk
if [ ! -f "$KEYSTORE" ]; then
    keytool -genkeypair -keystore "$KEYSTORE" -storepass "$KS_PASS" -keypass "$KS_PASS" \
        -alias key -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=sms2email"
fi
apksigner sign --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" --ks-key-alias key \
    --out build/sms2email.apk build/aligned.apk
apksigner verify build/sms2email.apk
echo "OK: build/sms2email.apk"
