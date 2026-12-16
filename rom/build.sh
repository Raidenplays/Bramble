#!/bin/bash
# Makes the two recovery zips. Run from anywhere, after ./gradlew assembleRelease.
set -e
cd "$(dirname "$0")"
: "${ANDROID_HOME:?set ANDROID_HOME to your Android SDK}"
BT="$ANDROID_HOME/build-tools/35.0.0"; O=../build/rom; V=$(grep -oP 'versionName = "\K[^"]+' ../app/build.gradle.kts)
KEY=../keys/bramble.jks; PASS=bramble; ALIAS=bramble
[ -f "$KEY" ] || { KEY=~/.android/debug.keystore; PASS=android; ALIAS=androiddebugkey; }
rm -rf "$O"; mkdir -p "$O/z/META-INF/com/google/android" "$O/res"
"$BT/aapt2" compile --dir overlay/res -o "$O/res/r.zip"
"$BT/aapt2" link -o "$O/o.apk" -I "$ANDROID_HOME/platforms/android-35/android.jar" --manifest overlay/AndroidManifest.xml "$O/res/r.zip"
"$BT/zipalign" -f 4 "$O/o.apk" "$O/z/BrambleSwitcher.apk"
"$BT/apksigner" sign --ks "$KEY" --ks-pass pass:$PASS --ks-key-alias $ALIAS --v1-signing-enabled false "$O/z/BrambleSwitcher.apk"; rm -f "$O"/z/*.idsig
cp ../app/build/outputs/apk/release/app-release.apk "$O/z/Bramble.apk"
cp -r files 60-bramble.sh "$O/z/"; cp update-binary "$O/z/META-INF/com/google/android/update-binary"
echo '# see update-binary' > "$O/z/META-INF/com/google/android/updater-script"
printf %s "$V" > "$O/z/version"; printf install > "$O/z/mode"
(cd "$O/z" && zip -qr "../Bramble-$V-titan_pocket.zip" .)
(cd "$O/z" && rm -rf Bramble.apk BrambleSwitcher.apk files 60-bramble.sh && printf remove > mode && zip -qr "../Bramble-remove-titan_pocket.zip" .)
rm -rf "$O/z" "$O/res" "$O/o.apk"; ls -l "$O"
