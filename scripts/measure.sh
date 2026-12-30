#!/usr/bin/env bash
# Performance figures of an installed build: cold starts, memory, frames. Usage: scripts/measure.sh <serial> [package]
source "$(dirname "$0")/env.sh"
S=${1:?serial}; P=${2:-com.sonivo.audio.debug}; t=()
adb -s "$S" shell "cmd package compile -m speed-profile -f $P" >/dev/null 2>&1
for i in $(seq 1 "${RUNS:-8}"); do adb -s "$S" shell am force-stop "$P"; sleep .7; t+=("$(adb -s "$S" shell am start -W -n "$P/com.sonivo.audio.MainActivity" | awk '/TotalTime/{print $2}' | tr -d '\r')"); done
sorted=($(printf '%s\n' "${t[@]}" | sort -n)); echo "cold start ms: ${t[*]} | median ${sorted[$((${#sorted[@]} / 2))]}"
sleep 4; adb -s "$S" shell dumpsys gfxinfo "$P" reset >/dev/null
for i in 1 2 3 4; do adb -s "$S" shell input swipe 540 1700 540 600 200; sleep .35; done; for i in 1 2 3 4; do adb -s "$S" shell input swipe 540 600 540 1700 200; sleep .35; done
adb -s "$S" shell dumpsys gfxinfo "$P" | grep -E 'Total frames|Janky frames:|50th|90th|95th' | tr -s ' ' | paste -sd'|'
adb -s "$S" shell dumpsys meminfo "$P" | grep -E 'TOTAL PSS|Graphics:|Java Heap:|Native Heap:' | tr -s ' ' | paste -sd'|'
