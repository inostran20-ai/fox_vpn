#!/bin/sh
# Сборка Trader.apk: Android build-tools + платформа + JDK, без Gradle.
# Пути поправьте под свою машину.
set -e

BT="${BT:-/tmp/android/android-14}"
PLATFORM="${PLATFORM:-/tmp/android/android-34/android.jar}"
HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="$HERE/build"

rm -rf "$OUT"
mkdir -p "$OUT/classes" "$OUT/dex"

"$BT/aapt2" link -I "$PLATFORM" --manifest "$HERE/AndroidManifest.xml" \
    -o "$OUT/base.apk"

javac --release 11 -classpath "$PLATFORM" -d "$OUT/classes" \
    "$HERE"/src/com/fox/trader/*.java

"$BT/d8" --release --min-api 24 --lib "$PLATFORM" \
    --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')

cd "$HERE"
cp "$OUT/dex/classes.dex" .
zip -q "$OUT/base.apk" classes.dex
zip -qr "$OUT/base.apk" assets

"$BT/zipalign" -f 4 "$OUT/base.apk" "$OUT/aligned.apk"

if [ ! -f "$HERE/debug.keystore" ]; then
  keytool -genkeypair -keystore "$HERE/debug.keystore" -alias trader \
    -storepass android -keypass android -keyalg RSA -keysize 2048 \
    -validity 10000 -dname "CN=Trader"
fi

"$BT/apksigner" sign --ks "$HERE/debug.keystore" --ks-pass pass:android \
    --out "$HERE/Trader.apk" "$OUT/aligned.apk"

"$BT/apksigner" verify "$HERE/Trader.apk"
ls -la "$HERE/Trader.apk"
echo "OK: Trader.apk"
