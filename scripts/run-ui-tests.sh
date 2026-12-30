#!/usr/bin/env bash
# Runs the device tests of the debug build on an emulator. They reset the app's playlists, downloads and history,
# so a real phone is refused unless ALLOW_PHONE=1. Usage: scripts/run-ui-tests.sh [TestClass[#method]] ...   SERIAL=… picks a device.
set -euo pipefail
source "$(dirname "$0")/env.sh"
S="${SERIAL:-$(adb devices | awk '$2=="device" && $1~/^emulator/{print $1; exit}')}"
[ -n "$S" ] || { echo "No emulator running. Start one with scripts/emulator.sh start"; exit 1; }
[[ "$S" == emulator-* || "${ALLOW_PHONE:-}" == 1 ]] || { echo "Refusing to reset data on $S"; exit 1; }
[ -n "${SKIP_BUILD:-}" ] || ./gradlew :app:assembleDebug :app:assembleDebugAndroidTest -q
adb -s "$S" install -r app/build/outputs/apk/debug/app-debug.apk >/dev/null
adb -s "$S" install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk >/dev/null
# An earlier test may have left large text behind. Fresh virtual devices have no lock screen; a phone's own setting is never touched.
[[ "$S" == emulator-* ]] && adb -s "$S" shell "locksettings set-disabled false; settings put secure lock_screen_show_notifications 1; settings put secure lock_screen_allow_private_notifications 1; settings put system font_scale 1.0; settings put system user_rotation 0" >/dev/null 2>&1
classes=(); for c in "$@"; do classes+=("com.sonivo.audio.$c"); done
arg=(); [ ${#classes[@]} -gt 0 ] && arg=(-e class "$(IFS=,; echo "${classes[*]}")")
out="$(timeout "${LIMIT:-280}" adb -s "$S" shell am instrument -w "${arg[@]}" com.sonivo.audio.debug.test/androidx.test.runner.AndroidJUnitRunner)" || true
echo "$out" | grep -vE '^\s+at (android|java|androidx|kotlin|org.junit|com.android)' | head -80
rm -rf build/screenshots; mkdir -p build; adb -s "$S" pull -q /sdcard/Android/data/com.sonivo.audio.debug/files/shots build/screenshots >/dev/null 2>&1 || true
echo "$out" | grep -q '^OK ('
