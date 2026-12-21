#!/bin/bash
# Bahis Simülatörü APK derleme betiği (Gradle gerektirmez)
set -eo pipefail
SDK=${ANDROID_HOME:-/opt/android-sdk}
BT=$SDK/build-tools/35.0.0
JAR=$SDK/platforms/android-34/android.jar
cd "$(dirname "$0")"
rm -rf build && mkdir -p build/gen build/obj build/dex
$BT/aapt2 compile --dir res -o build/res.zip
$BT/aapt2 link -o build/base.apk -I $JAR --manifest AndroidManifest.xml -A assets \
  --java build/gen --min-sdk-version 24 --target-sdk-version 34 \
  --version-code 3 --version-name 2.0 build/res.zip
javac -nowarn -source 8 -target 8 -classpath $JAR -d build/obj \
  $(find src build/gen -name '*.java') 2>&1 | grep -v 'bootstrap\|warning' || true
$BT/d8 --lib $JAR --min-api 24 --output build/dex $(find build/obj -name '*.class')
cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q -u ../unsigned.apk classes.dex)
$BT/zipalign -f 4 build/unsigned.apk build/aligned.apk
[ -f imza.keystore ] || keytool -genkeypair -keystore imza.keystore -storepass bahissim -keypass bahissim \
  -alias bahissim -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Bahis Simulatoru" >/dev/null 2>&1
$BT/apksigner sign --ks imza.keystore --ks-pass pass:bahissim --key-pass pass:bahissim \
  --out BahisSimulatoru.apk build/aligned.apk
$BT/apksigner verify BahisSimulatoru.apk && echo "Hazir: $(pwd)/BahisSimulatoru.apk"
