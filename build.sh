#!/bin/sh
# Compila l'APK con i soli pacchetti Ubuntu/Debian:
# apt install android-sdk-platform-23 aapt apksigner zipalign dalvik-exchange android-framework-res default-jdk
set -eu
cd "$(dirname "$0")"
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
RES=/usr/share/android-framework-res/framework-res.apk
rm -rf build && mkdir -p build/gen build/classes
aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I "$RES"
javac -nowarn -encoding utf-8 -source 8 -target 8 -bootclasspath "$JAR" -d build/classes \
  $(find src build/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=26 --output=build/classes.dex build/classes
aapt package -f -M AndroidManifest.xml -S res -I "$RES" -F build/unsigned.apk
(cd build && aapt add unsigned.apk classes.dex >/dev/null)
zipalign -f 4 build/unsigned.apk build/aligned.apk
[ -f debug.keystore ] || keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
  -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Verbale Debug"
apksigner sign --ks debug.keystore --ks-pass pass:android --out build/verbale.apk build/aligned.apk
apksigner verify build/verbale.apk
echo "APK: build/verbale.apk"
