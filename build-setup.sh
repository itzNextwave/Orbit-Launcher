#!/bin/sh
# Baut build-setup/setup.apk (eigene App de.kachelhome.setup), mit denselben Werkzeugen und dem Testschluessel von Orbit.
set -eu
cd "$(dirname "$0")"

export JAVA_HOME="$(echo "$PWD"/tools/jdk/*/Contents/Home)"
export PATH="$JAVA_HOME/bin:$PATH"
BT="$(echo "$PWD"/tools/bt/*)"
JAR="$PWD/tools/platform/android-34/android.jar"
OUT=build-setup

rm -rf "$OUT"
mkdir -p "$OUT/classes" "$OUT/dex"

"$BT/aapt2" compile --dir setup-app/res -o "$OUT/res.zip"
"$BT/aapt2" link -I "$JAR" --manifest setup-app/AndroidManifest.xml --java "$OUT/gen" -o "$OUT/unsigned.apk" "$OUT/res.zip"

javac -Xlint:-options -source 11 -target 11 -classpath "$JAR" -d "$OUT/classes" setup-app/src/de/kachelhome/setup/*.java "$OUT"/gen/de/kachelhome/setup/R.java
jar --create --file "$OUT/classes.jar" -C "$OUT/classes" .
"$BT/d8" --release --min-api 30 --lib "$JAR" --output "$OUT/dex" "$OUT/classes.jar"

(cd "$OUT/dex" && zip -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
"$BT/apksigner" sign --v4-signing-enabled false --ks tools/test.keystore --ks-pass pass:android --out "$OUT/setup.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify "$OUT/setup.apk"
ls -l "$OUT/setup.apk"
