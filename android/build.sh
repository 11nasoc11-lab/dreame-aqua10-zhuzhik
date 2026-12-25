#!/bin/bash
set -eu
umask 077
source env.sh
test -f assets/approved.json || { echo 'Run prepare.py first'; exit 1; }
mkdir -p build "$OUT" private
chmod 700 private
B=$(mktemp -d "$PWD/build/apk.XXXXXX")
mkdir -p "$B/gen" "$B/classes" "$B/dex"
"$BT/aapt2" compile --dir res -o "$B/res.zip"
"$BT/aapt2" link -I "$AJ" --manifest AndroidManifest.xml --java "$B/gen" -A assets -0 ogg -0 gz -o "$B/raw.apk" "$B/res.zip"
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$AJ:$BT/core-lambda-stubs.jar" -cp "$GSON" -d "$B/classes" src/*.java "$B/gen/home/zhuzhik/community/R.java"
jar cf "$B/classes.jar" -C "$B/classes" .
"$BT/d8" --release --min-api 26 --lib "$AJ" --output "$B/dex" "$B/classes.jar" "$GSON"
(cd "$B/dex"; /usr/bin/zip -q -0 "$B/raw.apk" classes*.dex)
"$BT/zipalign" -f -p 4 "$B/raw.apk" "$B/aligned.apk"
if ! test -f private/zhuzhik.jks; then
openssl rand -hex 24 > private/pass
keytool -genkeypair -keystore private/zhuzhik.jks -alias zhuzhik -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Zhuzhik personal build" -storepass:file private/pass -keypass:file private/pass
fi
"$BT/apksigner" sign --ks private/zhuzhik.jks --ks-key-alias zhuzhik --ks-pass file:private/pass --v4-signing-enabled false --out "$B/Zhuzhik.apk" "$B/aligned.apk"
"$BT/apksigner" verify --verbose "$B/Zhuzhik.apk"
"$BT/aapt" dump badging "$B/Zhuzhik.apk" | head -23
"$BT/zipalign" -c 4 "$B/Zhuzhik.apk"
cp "$B/Zhuzhik.apk" "$OUT/Zhuzhik.apk"
(cd "$OUT" && shasum -a 256 Zhuzhik.apk > SHA256.txt)
python3 test/apk.py
