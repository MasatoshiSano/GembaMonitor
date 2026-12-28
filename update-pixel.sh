#!/bin/sh
# Explicitly invoked from the user's normal terminal to update an existing Pixel 10a only.
# Fail closed on a missing existing app, device mismatch or signing-certificate mismatch.
# Never uninstall, clear data, generate a key, or install a different version/package.
set -eu
cd "$(dirname "$0")"
JAVA_HOME=${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}
ANDROID_HOME=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/opt/homebrew/share/android-commandlinetools}}
export JAVA_HOME ANDROID_HOME
ADB="$ANDROID_HOME/platform-tools/adb"
SIGNER="$ANDROID_HOME/build-tools/36.0.0/apksigner"
AAPT="$ANDROID_HOME/build-tools/36.0.0/aapt"
APK="$PWD/build/SignalTowerMonitor-debug.apk"
PKG=jp.skydive.signaltower
for f in "$ADB" "$SIGNER" "$AAPT" "$APK"; do
  [ -f "$f" ] || { echo "Required file missing: $f" >&2; exit 1; }
done
# Select exactly one authorized connected device. Never print its serial number.
DEVICES=$("$ADB" devices)
COUNT=$(printf '%s\n' "$DEVICES" | awk '$2=="device"{n++} END{print n+0}')
[ "$COUNT" -eq 1 ] || { echo 'STOP: connect exactly one authorized Android device.' >&2; exit 1; }
SERIAL=$(printf '%s\n' "$DEVICES" | awk '$2=="device"{print $1}')
adb(){ "$ADB" -s "$SERIAL" "$@"; }
MODEL=$(adb shell getprop ro.product.model | tr -d '\r')
[ "$MODEL" = 'Pixel 10a' ] || { echo 'STOP: connected authorized device is not Pixel 10a.' >&2; exit 1; }
echo 'PASS: authorized Pixel 10a connected'
BADGING=$("$AAPT" dump badging "$APK")
printf '%s\n' "$BADGING" | grep -q "package: name='$PKG' versionCode='10' versionName='0.5.2'" || { echo 'STOP: new APK package or version mismatch.' >&2; exit 1; }
"$SIGNER" verify "$APK" >/dev/null
TMP=$(mktemp -d "${TMPDIR:-/tmp}/gemba-pixel-update.XXXXXX")
trap 'rm -rf "$TMP"' EXIT HUP INT TERM
OLD_PATH=$(adb shell pm path "$PKG" | tr -d '\r' | sed -n 's/^package:\(.*\/base\.apk\)$/\1/p' | head -n 1)
[ -n "$OLD_PATH" ] || { echo 'STOP: existing base APK not found. No new installation performed.' >&2; exit 1; }
adb pull "$OLD_PATH" "$TMP/old.apk" >/dev/null
old_info=$(adb shell dumpsys package "$PKG" | tr -d '\r')
old_version=$(printf '%s\n' "$old_info" | sed -n 's/^[[:space:]]*versionName=//p' | head -n 1)
old_code=$(printf '%s\n' "$old_info" | sed -n 's/^[[:space:]]*versionCode=\([0-9][0-9]*\).*/\1/p' | head -n 1)
old_time=$(printf '%s\n' "$old_info" | sed -n 's/^[[:space:]]*firstInstallTime=//p' | head -n 1)
[ -n "$old_code" ] && [ "$old_code" -le 10 ] || { echo 'STOP: installed version is newer or unknown.' >&2; exit 1; }
# Compare all certificate digests, sorted, only after apksigner verifies both APKs.
"$SIGNER" verify --print-certs "$TMP/old.apk" > "$TMP/old-signature.txt"
"$SIGNER" verify --print-certs "$APK" > "$TMP/new-signature.txt"
awk '/certificate SHA-256 digest:/{print tolower($NF)}' "$TMP/old-signature.txt" | sort > "$TMP/old-certs"
awk '/certificate SHA-256 digest:/{print tolower($NF)}' "$TMP/new-signature.txt" | sort > "$TMP/new-certs"
[ -s "$TMP/old-certs" ] && [ -s "$TMP/new-certs" ] && cmp -s "$TMP/old-certs" "$TMP/new-certs" || { echo 'STOP: installed APK and new APK signing certificates differ. No install or data deletion performed.' >&2; exit 1; }
echo 'PASS: installed APK and v0.5.2 signing certificates match'
printf 'Installed version before update: %s\n' "$old_version"
if [ "$old_code" -lt 10 ]; then
  # -r retains the app's existing data; no uninstall or pm clear is ever used.
  adb install -r "$APK"
else
  echo 'Installed versionCode is already 10; skipping reinstallation.'
fi
new_info=$(adb shell dumpsys package "$PKG" | tr -d '\r')
new_version=$(printf '%s\n' "$new_info" | sed -n 's/^[[:space:]]*versionName=//p' | head -n 1)
new_code=$(printf '%s\n' "$new_info" | sed -n 's/^[[:space:]]*versionCode=\([0-9][0-9]*\).*/\1/p' | head -n 1)
new_time=$(printf '%s\n' "$new_info" | sed -n 's/^[[:space:]]*firstInstallTime=//p' | head -n 1)
[ "$new_version" = '0.5.2' ] && [ "$new_code" = 10 ] || { echo 'STOP: post-update version check failed.' >&2; exit 1; }
echo 'PASS: installed version 0.5.2 (versionCode 10)'
if [ -n "$old_time" ] && [ "$old_time" = "$new_time" ]; then
  echo 'PASS: Android firstInstallTime unchanged (existing installation retained)'
else
  echo 'CHECK: firstInstallTime could not be confirmed unchanged; verify existing equipment and history on device.'
fi
echo 'No uninstall, data clear, email, or GitHub push performed.'
echo 'Next: open the app and verify existing equipment, calibration and history, then portrait and landscape layouts.'
