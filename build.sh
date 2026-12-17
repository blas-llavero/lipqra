#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Set ANDROID_HOME}"
B=${BUILD_TOOLS:-$ANDROID_HOME/build-tools/35.0.0}
A=${ANDROID_JAR:-$ANDROID_HOME/platforms/android-35/android.jar}
J=app/src/main
mkdir -p out
T=$(mktemp -d "$PWD/out/build.XXXXXX")
mkdir "$T/classes"
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$B/core-lambda-stubs.jar:$A" -d "$T/classes" "$J"/java/com/blasllavero/lipqra/*.java
"$B/d8" --min-api 31 --lib "$A" --output "$T" "$T"/classes/com/blasllavero/lipqra/*.class
"$B/aapt2" compile --dir "$J/res" -o "$T/media.zip"
"$B/aapt2" link -0 mp4 "$T/media.zip" -I "$A" --manifest "$J/AndroidManifest.xml" -A "$J/assets" --version-code 8 --version-name 0.1.7-alpha -o "$T/base.apk"
(cd "$T";zip -q base.apk classes.dex)
"$B/zipalign" -f 4 "$T/base.apk" "$T/aligned.apk"
if [ ! -f out/test.jks ];then keytool -genkeypair -keystore out/test.jks -storepass android -alias test -keypass android -keyalg RSA -keysize 3072 -validity 3650 -dname CN=LIPQRA;fi
apk=LIPQRA-0.1.7-alpha.apk
"$B/apksigner" sign --ks out/test.jks --ks-pass pass:android --v4-signing-enabled false --out "$apk" "$T/aligned.apk"
"$B/apksigner" verify --verbose "$apk"
