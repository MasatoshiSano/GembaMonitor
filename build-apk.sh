#!/bin/sh
# Offline APK build for macOS/Linux using installed SDK 36, JDK 17 and pinned dependencies.
# Never download, generate a replacement key, install on a device, or wipe device data.
set -eu
cd "$(dirname "$0")"
: "${JAVA_HOME:?Set JAVA_HOME to an installed JDK 17}"
SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
: "${SDK:?Set ANDROID_HOME or ANDROID_SDK_ROOT to the installed Android SDK}"
TOOLS="$SDK/build-tools/36.0.0"
PLATFORM="$SDK/platforms/android-36/android.jar"
DEPS="$PWD/build/people-deps"
KEY=${GEMBA_KEYSTORE:-$PWD/build/debug.keystore}
for path in "$PLATFORM" "$TOOLS/aapt2" "$TOOLS/d8" "$TOOLS/zipalign" "$TOOLS/apksigner" "$JAVA_HOME/bin/javac" "$JAVA_HOME/bin/jar"; do
    [ -f "$path" ] || { printf 'Missing installed build tool: %s\n' "$path" >&2; exit 1; }
done
verify_dep(){
    [ -f "$1" ] || { printf 'Missing pinned dependency: %s\n' "$1" >&2; exit 1; }
    actual=$(shasum -a 256 "$1" | awk '{print toupper($1)}')
    [ "$actual" = "$2" ] || { printf 'Checksum mismatch: %s\n' "$1" >&2; exit 1; }
    printf 'Verified: %s\n' "$1"
}
verify_dep "$DEPS/litert-1.4.2.aar" 9B02CDF9DB0A698B341B59E75C54AB8221D6304577CC43830D01024CAF1FCA74
verify_dep "$DEPS/litert-api-1.4.2.aar" 66C2BA8086BD5CBF89BEC2BD81C3DE6C1A852312829CD55BC30C9DD26FFA357C
verify_dep "$DEPS/efficientdet_lite0_detection_metadata_1.tflite" 2E04C53BFEAC0AC2A30C057C7E2A777594CE39BAAAC35A92F74FB1E8C4FC4E0B
[ -f "$KEY" ] || { echo 'Existing debug keystore required: copy the original key privately; never uninstall to bypass signature mismatch.' >&2; exit 1; }
mkdir -p build
WORK=$(mktemp -d "$PWD/build/work.XXXXXX")
mkdir -p "$WORK/classes" "$WORK/generated" "$WORK/dex" "$WORK/assets" "$WORK/native/lib"
cp "$DEPS/efficientdet_lite0_detection_metadata_1.tflite" "$WORK/assets/"
if [ -d app/src/main/assets ]; then cp -R app/src/main/assets/. "$WORK/assets/"; fi
CP="$PLATFORM"
for name in litert-1.4.2 litert-api-1.4.2; do
    aar="$DEPS/$name.aar"
    unzip -p "$aar" classes.jar > "$WORK/$name.jar"
    CP="$CP:$WORK/$name.jar"
    # The archives are verified before extracting. Extract only the fixed native ABI folders.
    unzip -Z1 "$aar" | grep -E '^jni/(arm64-v8a|armeabi-v7a|x86|x86_64)/[^/]+\.so$' | while IFS= read -r entry; do
        destination="$WORK/native/lib/${entry#jni/}"
        mkdir -p "$(dirname "$destination")"
        unzip -p "$aar" "$entry" > "$destination"
    done
    if unzip -Z1 "$aar" | grep -qx LICENSE; then unzip -p "$aar" LICENSE > "$WORK/assets/$name-LICENSE.txt"; fi
done
"$TOOLS/aapt2" compile --dir app/src/main/res -o "$WORK/resources.zip"
"$TOOLS/aapt2" link -o "$WORK/unsigned.apk" -I "$PLATFORM" --manifest app/src/main/AndroidManifest.xml --java "$WORK/generated" -R "$WORK/resources.zip" --auto-add-overlay -A "$WORK/assets"
find app/src/main/java "$WORK/generated" -name '*.java' -print > "$WORK/sources.txt"
# javac argfiles require quoted paths if the project folder contains spaces.
sed 's/^/"/;s/$/"/' "$WORK/sources.txt" > "$WORK/quoted-sources.txt"
"$JAVA_HOME/bin/javac" -encoding UTF-8 --release 8 -classpath "$CP" -d "$WORK/classes" "@$WORK/quoted-sources.txt"
"$JAVA_HOME/bin/jar" cf "$WORK/classes.jar" -C "$WORK/classes" .
"$TOOLS/d8" --release --min-api 23 --lib "$PLATFORM" --output "$WORK/dex" "$WORK/classes.jar" "$WORK/litert-1.4.2.jar" "$WORK/litert-api-1.4.2.jar"
for dex in "$WORK"/dex/classes*.dex; do "$JAVA_HOME/bin/jar" uf "$WORK/unsigned.apk" -C "$WORK/dex" "$(basename "$dex")"; done
"$JAVA_HOME/bin/jar" uf "$WORK/unsigned.apk" -C "$WORK/native" lib
"$TOOLS/zipalign" -f 4 "$WORK/unsigned.apk" "$WORK/aligned.apk"
# Matches the existing Windows debug signing setup. Supply the original private key only.
"$TOOLS/apksigner" sign --ks "$KEY" --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --out "$WORK/SignalTowerMonitor-debug.apk" "$WORK/aligned.apk"
"$TOOLS/apksigner" verify --verbose "$WORK/SignalTowerMonitor-debug.apk"
"$TOOLS/zipalign" -c 4 "$WORK/SignalTowerMonitor-debug.apk"
cp "$WORK/SignalTowerMonitor-debug.apk" build/SignalTowerMonitor-debug.apk
shasum -a 256 build/SignalTowerMonitor-debug.apk
