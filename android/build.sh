#!/usr/bin/env bash
# Kullanım: BUILD_TOOLS=<build-tools/35> PLATFORM=<platforms/android-35> KEYSTORE=<anahtar.jks> KEY_PASS=<şifre> ./build.sh
# Güncellemelerin eskisinin üstüne kurulması için hep aynı KEYSTORE kullanılmalı.
set -euo pipefail
cd "$(dirname "$0")"
rm -rf build && mkdir -p build/gen build/classes
"$BUILD_TOOLS/aapt2" compile --dir res -o build/res.zip
"$BUILD_TOOLS/aapt2" link -I "$PLATFORM/android.jar" --manifest AndroidManifest.xml --java build/gen -o build/app.apk build/res.zip
javac --release 11 -encoding UTF-8 -cp "$PLATFORM/android.jar" -d build/classes $(find src build/gen -name '*.java')
"$BUILD_TOOLS/d8" --min-api 26 --lib "$PLATFORM/android.jar" --output build $(find build/classes -name '*.class')
(cd build && zip -qj app.apk classes.dex)
"$BUILD_TOOLS/zipalign" -f 4 build/app.apk build/aligned.apk
"$BUILD_TOOLS/apksigner" sign --ks "$KEYSTORE" --ks-pass env:KEY_PASS --out build/akil-hocam.apk build/aligned.apk
