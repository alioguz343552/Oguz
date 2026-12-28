#!/bin/bash
# Kullanım: ANDROID_HOME=/yol/sdk ./derle.sh   ->  cikti/ok-cozucu.apk
set -euo pipefail
cd "$(dirname "$0")"
BT="$ANDROID_HOME/build-tools/35.0.0"; JAR="$ANDROID_HOME/platforms/android-34/android.jar"
KEY="${ANAHTAR:-$HOME/.ok-cozucu.keystore}"
rm -rf cikti; mkdir -p cikti/sinif cikti/dex
"$BT/aapt2" compile --dir res -o cikti/res.zip
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml -o cikti/ham.apk cikti/res.zip
javac -nowarn -encoding UTF-8 -source 11 -target 11 -classpath "$JAR" -d cikti/sinif src/com/okcozucu/*.java
"$BT/d8" --release --min-api 26 --lib "$JAR" --output cikti/dex $(find cikti/sinif -name '*.class')
(cd cikti/dex && zip -q ../ham.apk classes.dex)
"$BT/zipalign" -f 4 cikti/ham.apk cikti/hizali.apk
[ -f "$KEY" ] || keytool -genkeypair -keystore "$KEY" -storepass android -keypass android -alias ok -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Ok Cozucu"
"$BT/apksigner" sign --ks "$KEY" --ks-pass pass:android --out cikti/ok-cozucu.apk cikti/hizali.apk
"$BT/apksigner" verify cikti/ok-cozucu.apk && ls -l cikti/ok-cozucu.apk
