#!/bin/sh
# Baut build/orbit.apk ohne Gradle, nur mit den Werkzeugen in tools/.
set -eu
cd "$(dirname "$0")"

export JAVA_HOME="$(echo "$PWD"/tools/jdk/*/Contents/Home)"
export PATH="$JAVA_HOME/bin:$PATH"
BT="$(echo "$PWD"/tools/bt/*)"
JAR="$PWD/tools/platform/android-34/android.jar"

rm -rf build
mkdir -p build/classes build/dex

"$BT/aapt2" compile --dir app/res -o build/res.zip
"$BT/aapt2" link -I "$JAR" --manifest app/AndroidManifest.xml --java build/gen -o build/unsigned.apk build/res.zip

javac -Xlint:-options -source 11 -target 11 -classpath "$JAR" -d build/classes app/src/de/kachelhome/launcher/*.java build/gen/de/kachelhome/launcher/R.java
jar --create --file build/classes.jar -C build/classes .
"$BT/d8" --release --min-api 30 --lib "$JAR" --output build/dex build/classes.jar

(cd build/dex && zip -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk

# Lokaler Testschluessel; muss fuer spaetere Updates erhalten bleiben.
[ -f tools/test.keystore ] || keytool -genkeypair -keystore tools/test.keystore -storepass android \
    -keypass android -alias test -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Kacheln Test"
"$BT/apksigner" sign --v4-signing-enabled false --ks tools/test.keystore --ks-pass pass:android --out build/orbit.apk build/aligned.apk
"$BT/apksigner" verify build/orbit.apk
ls -l build/orbit.apk
