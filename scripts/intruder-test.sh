#!/usr/bin/env bash
# Privacy check: a separate app tries to read history, likes, queue and current track from the installed debug build. Usage: scripts/intruder-test.sh [serial]
source "$(dirname "$0")/env.sh"
S=${1:-emulator-5590}; [ -n "${SKIP_BUILD:-}" ] || ./gradlew :service:playback:assembleDebugAndroidTest -q || exit 1
APK=$(ls service/playback/build/outputs/apk/androidTest/debug/*.apk); T=com.sonivo.service.playback.test
adb -s "$S" shell am start -W -n com.sonivo.audio.debug/com.sonivo.audio.MainActivity >/dev/null; sleep 2; press() { adb -s "$S" shell input keyevent "$1"; }
playing() { adb -s "$S" shell dumpsys media_session | grep -A8 "package=com.sonivo.audio.debug" | grep -qE 'state=(PLAYING|3,)'; }
for i in 1 2 3 4 5 6; do playing && break; press 126; sleep 3; done
playing || { echo "Nothing is playing, so the test would prove nothing. Play a track once and repeat."; exit 1; }
adb -s "$S" install -r -t "$APK" >/dev/null || exit 1
out=$(timeout 90 adb -s "$S" shell am instrument -w "$T/androidx.test.runner.AndroidJUnitRunner"); echo "$out" | grep -vE '^\s+at (android|java|androidx|kotlin|org.junit|com.android)' | cut -c1-200 | head -40
press 127; adb -s "$S" uninstall "$T" >/dev/null; grep -q '^OK (' <<<"$out"
