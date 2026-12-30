#!/usr/bin/env bash
# Checks behaviour under real Android conditions on an EMULATOR (calls, process death, Doze, battery limits, permissions, rotation).
# Needs the debug build. Usage: scripts/device-conditions.sh [serial]
source "$(dirname "$0")/env.sh"
S=${1:-emulator-5590}; P=com.sonivo.audio.debug; [[ $S == emulator-* ]] || { echo "Emulator only: it changes system settings"; exit 1; }
a() { adb -s "$S" "$@"; }; sh_() { a shell "$@" | tr -d '\r'; }; rc=0
state() { sh_ dumpsys media_session | grep -A8 "package=$P" | grep -oE 'state=[A-Z]+\(' | head -1 | tr -d '('; }
pos() { sh_ dumpsys media_session | grep -A8 "package=$P" | grep -oE 'position=[0-9]+' | head -1 | cut -d= -f2; }
want() { for i in $(seq 1 "${3:-12}"); do [ "$(state)" = "state=$2" ] && { echo "PASS  $1"; return 0; }; sleep .5; done; echo "FAIL  $1 (is $(state))"; rc=1; }
yes_() { if [ "$2" = 1 ]; then echo "PASS  $1"; else echo "FAIL  $1 $3"; rc=1; fi; }
key() { sh_ input keyevent "$1"; }
start() { sh_ am start -W -n $P/com.sonivo.audio.MainActivity >/dev/null; sleep 2; }
# Android saves settings a few seconds later; an emulator switched off at once would keep the large text.
trap 'a emu gsm cancel 5551234 >/dev/null 2>&1; sh_ dumpsys deviceidle unforce >/dev/null; sh_ dumpsys battery reset; sh_ appops set '$P' RUN_ANY_IN_BACKGROUND allow; sh_ pm grant '$P' android.permission.POST_NOTIFICATIONS; sh_ settings put system font_scale 1.0; sh_ settings put system user_rotation 0; sleep 6' EXIT
sh_ input keyevent WAKEUP; sh_ wm dismiss-keyguard; a logcat -c; start; key 126; want "plays from a media key with the saved queue" PLAYING
a emu gsm call 5551234 >/dev/null; want "incoming call pauses" PAUSED; a emu gsm cancel 5551234 >/dev/null; want "continues after the call" PLAYING 20
key 3; sleep 1; want "goes on in the background" PLAYING; key 26; sleep 2; want "goes on with the screen off" PLAYING
sh_ dumpsys battery unplug; sh_ dumpsys deviceidle force-idle >/dev/null; x=$(pos); sleep 6; want "goes on in Doze" PLAYING; sh_ dumpsys deviceidle unforce >/dev/null; sh_ dumpsys battery reset
sh_ appops set $P RUN_ANY_IN_BACKGROUND deny; sleep 4; want "goes on with background use restricted" PLAYING; sh_ appops set $P RUN_ANY_IN_BACKGROUND allow
# With the screen off Android drops injected key events, so these go in where a headset's buttons arrive.
do_() { sh_ cmd media_session dispatch "$1"; }
do_ pause; want "headset pause, screen off" PAUSED; do_ play-pause; want "headset play/pause, screen off" PLAYING; do_ pause; sleep 1; key 224; sh_ wm dismiss-keyguard; key 3; sleep 2
old=$(sh_ pidof $P); sh_ am kill $P; sleep 1; [ "$(sh_ pidof $P)" = "$old" ] && sh_ su 0 kill -9 "$old"; sleep 1; start; new=$(sh_ pidof $P); yes_ "process death: starts again" "$([ -n "$new" ] && [ "$new" != "$old" ] && echo 1)" "$old/$new"
key 126; want "process death: queue and playback come back" PLAYING; yes_ "process death: position kept" "$([ "$(pos)" -gt 1000 ] && echo 1)" "at $(pos)"; key 127
sh_ pm revoke $P android.permission.POST_NOTIFICATIONS; sleep 1; start; key 126; want "plays without notification permission" PLAYING; key 3; sleep 2; want "background without notification permission" PLAYING; key 127; sh_ pm grant $P android.permission.POST_NOTIFICATIONS
start; auto=$(sh_ settings get system accelerometer_rotation); sh_ settings put system accelerometer_rotation 0; turned=0; for i in $(seq 1 10); do sh_ settings put system user_rotation $((i % 2)); sleep .9; sh_ dumpsys window displays | grep -q "mCurrentRotation=ROTATION_$((i % 2 * 90))\|rotation=$((i % 2)) " && turned=$((turned + 1)); done; sh_ settings put system accelerometer_rotation "$auto"; yes_ "the screen really turned" "$([ $turned -ge 9 ] && echo 1)" "($turned of 10)"; sh_ am send-trim-memory $P RUNNING_LOW >/dev/null 2>&1; sh_ kill -10 "$(sh_ pidof $P)" >/dev/null 2>&1; sh_ su 0 kill -10 "$(sh_ pidof $P)" >/dev/null 2>&1; sleep 2
n=$(sh_ dumpsys meminfo $P | grep -oE 'Activities: +[0-9]+' | grep -oE '[0-9]+'); yes_ "ten rotations leak no screen" "$([ "${n:-9}" -le 1 ] && echo 1)" "($n activities)"
sh_ settings put system font_scale 2.0; start; mkdir -p build/device-logs; a exec-out screencap -p > build/device-logs/font200.png; sh_ settings put system font_scale 1.0
yes_ "no crash" "$([ "$(a logcat -d -b crash | grep -c $P)" = 0 ] && echo 1)"; yes_ "no ANR" "$([ "$(a logcat -d | grep -c "ANR in $P")" = 0 ] && echo 1)"
exit $rc
