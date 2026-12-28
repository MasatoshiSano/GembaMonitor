#!/bin/sh
# Assisted real-device verification, run in the user's normal Mac terminal.
# This script only reads the device and captures explicitly confirmed app screens.
# The user performs rotation and app actions. No install, setting change, mail, data clear or deletion.
set -eu
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/opt/homebrew/share/android-commandlinetools}}
ADB="$SDK/platform-tools/adb"
PKG=jp.skydive.signaltower
[ -x "$ADB" ] || { echo 'ADB not found'; exit 1; }
command -v sips >/dev/null || { echo 'macOS sips is required for screenshot dimensions'; exit 1; }
DEVICES=$("$ADB" devices)
[ "$(printf '%s\n' "$DEVICES" | awk '$2=="device"{n++} END{print n+0}')" -eq 1 ] || { echo 'STOP: connect exactly one authorized device.'; exit 1; }
SERIAL=$(printf '%s\n' "$DEVICES" | awk '$2=="device"{print $1}')
adb(){ "$ADB" -s "$SERIAL" "$@"; }
[ "$(adb shell getprop ro.product.model | tr -d '\r')" = 'Pixel 10a' ] || { echo 'STOP: Pixel 10a not connected.'; exit 1; }
INFO=$(adb shell dumpsys package "$PKG" | tr -d '\r')
printf '%s\n' "$INFO" | grep -q 'versionName=0\.5\.2$' || { echo 'STOP: expected version 0.5.2 not found.'; exit 1; }
umask 077
OUT="local-private/pixel-v052-$(date +%Y%m%d-%H%M%S)"
mkdir -p "$OUT"
REPORT="$OUT/results.txt"
printf 'Pixel 10a / v0.5.2\nScreenshots are private, Git-ignored local evidence.\n' > "$REPORT"
printf '\n実機で現場モニターを開き、端末の画面自動回転を有効にしてください。\n'
printf '監視テストは自動メール送信OFF、安全な試験環境の場合のみ行ってください。\n'
printf '各手順で操作し、Enterで撮影、sでスキップ、qで中断できます。\n'
capture(){
  NAME=$1; EXPECT=$2; INSTRUCTION=$3
  printf '\n%s\n%s\n操作後 [Enter=画面取得 / s=スキップ / q=終了]: ' "$NAME" "$INSTRUCTION"
  IFS= read -r ANSWER || exit 0
  case "$ANSWER" in q|Q) echo '中断しました。'; exit 0;; s|S) printf '%s: SKIP\n' "$NAME" >> "$REPORT"; return;; esac
  # Capture only the expected app, never other apps or Settings screens.
  if ! adb shell dumpsys window | grep -q "mCurrentFocus=.*$PKG"; then
    echo '対象アプリが前面にあることを確認できません。撮影せず未確認とします。'
    printf '%s: SKIP (app focus not verified)\n' "$NAME" >> "$REPORT"; return
  fi
  FILE="$OUT/$NAME.png"
  if ! adb exec-out screencap -p > "$FILE"; then printf '%s: CAPTURE FAILED\n' "$NAME" >> "$REPORT"; return; fi
  SIZE=$(sips -g pixelWidth -g pixelHeight "$FILE" 2>/dev/null) || { printf '%s: INVALID PNG\n' "$NAME" >> "$REPORT"; return; }
  W=$(printf '%s\n' "$SIZE" | awk '/pixelWidth:/{print $2}')
  H=$(printf '%s\n' "$SIZE" | awk '/pixelHeight:/{print $2}')
  ACTUAL=unknown
  if [ "$W" -lt "$H" ]; then ACTUAL=portrait; elif [ "$W" -gt "$H" ]; then ACTUAL=landscape; fi
  if [ "$ACTUAL" = "$EXPECT" ]; then ORIENTATION=PASS; else ORIENTATION=FAIL; fi
  printf '%s: %sx%s %s / expected %s: %s\n' "$NAME" "$W" "$H" "$ACTUAL" "$EXPECT" "$ORIENTATION" | tee -a "$REPORT"
  printf '画面・操作・表示されたデータは期待通りですか？ [y=正常 / n=不具合 / s=未確認]: '
  IFS= read -r CHECK || exit 0
  case "$CHECK" in y|Y) RESULT=PASS;; n|N) RESULT=FAIL;; *) RESULT=UNVERIFIED;; esac
  printf '%s 利用者確認: %s\n' "$NAME" "$RESULT" >> "$REPORT"
}
capture 01-portrait-monitor portrait '縦向きの監視画面を表示。既存設備・人数エリア・カメラ映像とボタンが見えることを確認。'
capture 02-portrait-history portrait '縦向きで履歴を開く。期間を変更し、更新し、以前の履歴が表示されることを確認。'
capture 03-landscape-history landscape '履歴を開いたまま端末を横向きにする。期間・更新・閉じるボタン、履歴・タイムラインが見えることを確認。'
capture 04-landscape-monitor landscape '履歴を閉じ、横向きの監視画面を表示。カメラ・登録枠・操作パネルを確認。'
capture 05-landscape-monitor-active landscape '安全な試験環境で自動メール送信OFFを確認してから監視を開始。開始状態と判定を確認。条件が揃わなければスキップ。'
capture 06-portrait-after-rotation portrait '監視開始できた場合は監視中のまま縦向きに回し、一時停止・枠確認案内を確認。開始できなかった場合はスキップ。'
capture 07-portrait-restarted portrait '枠が実物と一致する場合だけ監視を手動再開。表示を確認。枠不一致の場合は設定を消さずスキップ。'
capture 08-portrait-stopped portrait '監視を停止し、縦向きで既存設備・人数エリアが保持されていることを確認。'
printf '\n検証記録（非公開・Git管理外）: %s\n' "$OUT"
cat "$REPORT"
