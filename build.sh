#!/bin/bash
# Bouwt out/mewgenics-ds.apk zonder Gradle.
set -e; cd "$(dirname "$0")"
S="$LOCALAPPDATA/Android/Sdk"; B="$S/build-tools/36.0.0"; P="$S/platforms/android-36/android.jar"
rm -rf out; mkdir -p out/c out/d
"$B/aapt2" compile --dir res -o out/res.zip
"$B/aapt2" link -I "$P" --manifest AndroidManifest.xml --java out/gen -o out/u.apk out/res.zip
javac -encoding UTF-8 -Xlint:deprecation --release 17 -cp "$P" -d out/c $(find src out/gen -name '*.java')
"$B/d8.bat" --release --min-api 34 --lib "$P" --output out/d $(find out/c -name '*.class')
(cd out/d && jar uf ../u.apk classes.dex)
"$B/zipalign" -f 4 out/u.apk out/a.apk
"$B/apksigner.bat" sign --ks "$USERPROFILE/.android/debug.keystore" --ks-pass pass:android --out out/mewgenics-ds.apk out/a.apk
ls -la out/mewgenics-ds.apk
