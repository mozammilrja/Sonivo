#!/usr/bin/env bash
# Cuts the connection in the middle of a stream and brings it back. Needs the staging build with the fixture feed (docs/TESTING.md).
source "$(dirname "$0")/env.sh"
S=${1:-emulator-5590}; P=com.sonivo.audio.staging; feed() { RATE=8000 python3 scripts/fixture-feed.py > build/feed.log 2>&1 & F=$!; }
info() { adb -s "$S" shell dumpsys media_session | grep -A8 "package=$P" | grep -oE 'state=[A-Z]+\(|position=[0-9]+' | head -2 | paste -sd' '; }
trap 'kill $F 2>/dev/null' EXIT; feed; adb -s "$S" reverse tcp:8787 tcp:8787 >/dev/null; adb -s "$S" shell pm clear $P >/dev/null; adb -s "$S" shell pm grant $P android.permission.POST_NOTIFICATIONS
adb -s "$S" shell am start -W -n $P/com.sonivo.audio.MainActivity >/dev/null; sleep 5; python3 -I "${UI:?path of the tap helper}" "$S" "tap:Test Series 01" wait:1200 "desc:Play"; sleep 6; echo "streaming      $(info)"
kill $F; for i in $(seq 1 40); do info | grep -q PLAYING || break; sleep 1; done; echo "line cut, ${i}s  $(info)"
sleep 3; feed; for i in $(seq 1 40); do info | grep -q PLAYING && break; sleep 1; done; a=$(info); sleep 4; b=$(info); echo "line back, ${i}s $a -> $b"
[[ $b == *PLAYING* && $a != "$b" ]] && echo "PASS  continues by itself" || { echo "FAIL"; exit 1; }
