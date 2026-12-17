#!/usr/bin/env bash
# Builds OluHat.apk without Gradle: aapt2 + javac + d8 + zipalign + apksigner.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_HOME:-/opt/android-sdk}"
BT="$SDK/build-tools/34.0.0"
JAR="$SDK/platforms/android-34/android.jar"
OUT="$ROOT/build"
rm -rf "$OUT" && mkdir -p "$OUT"/{res,gen,classes,dex}

"$BT/aapt2" compile --dir "$ROOT/android/res" -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/base.apk" -I "$JAR" --manifest "$ROOT/android/AndroidManifest.xml" \
  -A "$ROOT/game" --java "$OUT/gen" "$OUT/res.zip" --auto-add-overlay \
  -0 js -0 html -0 css
javac --release 11 -nowarn -cp "$JAR" -d "$OUT/classes" \
  $(find "$ROOT/android/src" "$OUT/gen" -name '*.java')
"$BT/d8" --release --min-api 29 --lib "$JAR" --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
cp "$OUT/base.apk" "$OUT/unsigned.apk"
(cd "$OUT/dex" && zip -q -j "$OUT/unsigned.apk" classes.dex)
"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

KS="$ROOT/android/oluhat.keystore"
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -storepass oluhat123 -keypass oluhat123 -alias oluhat \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Olu Hat, O=Indie, C=TR" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:oluhat123 --key-pass pass:oluhat123 \
  --ks-key-alias oluhat --out "$ROOT/OluHat.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify --print-certs "$ROOT/OluHat.apk" | head -2
ls -lh "$ROOT/OluHat.apk"
