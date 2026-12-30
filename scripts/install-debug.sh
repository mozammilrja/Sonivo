#!/usr/bin/env bash
# Installs the debug APK over USB or Wi-Fi, starts it and proves that it runs. Data of an earlier version is kept, and no app is ever removed.
# Usage: scripts/install-debug.sh [--all | serial ...]     APK=path uses another file (default: dist/, then the build folder)
set -uo pipefail
source "$(dirname "$0")/env.sh"
PKG=com.sonivo.audio.debug
command -v adb >/dev/null || { echo "ADB is not installed. Get the Android platform-tools: https://developer.android.com/tools/releases/platform-tools"; exit 2; }
APK=${APK:-}; for f in $(ls -t dist/sonivo-*-debug.apk 2>/dev/null | head -1) app/build/outputs/apk/debug/app-debug.apk; do [ -z "$APK" ] && [ -f "$f" ] && APK=$f; done
[ -f "$APK" ] || { echo "No debug APK found. Run scripts/build-debug.sh first."; exit 2; }
adb start-server >/dev/null 2>&1
list() { adb devices | awk 'NR>1 && $2=="device"{print $1}'; }
if [ $# -eq 0 ] && ! list | grep -qv '^emulator-'; then
  # Only offers phones that are already paired: connecting to others is refused by the phone.
  while read -r name _ addr; do echo "Found $name on the network, connecting…"; timeout 12 adb connect "$addr"; done < <(timeout 5 adb mdns services 2>/dev/null | grep _adb-tls-connect)
fi
mapfile -t found < <(list)
echo "Connected devices:"; adb devices -l | awk 'NR>1 && NF{print "  " $0}'
adb devices | grep -q unauthorized && echo "One device waits for permission: unlock it and accept the USB debugging question."
[ ${#found[@]} -gt 0 ] || { echo "FAILED: no device is connected. USB: enable USB debugging and plug it in. Wi-Fi: enable Wireless debugging on the same network."; exit 1; }
if [ "${1:-}" = --all ]; then targets=("${found[@]}")
elif [ $# -gt 0 ]; then targets=("$@")
elif [ ${#found[@]} -eq 1 ]; then targets=("${found[0]}")
elif [ -t 0 ]; then PS3="Install on which device? "; select s in "${found[@]}" "all of them"; do [ "$s" = "all of them" ] && targets=("${found[@]}") || targets=("${s:-}"); break; done
else echo "FAILED: several devices are connected. Name one, or use --all."; exit 1; fi
for t in "${targets[@]}"; do [[ -n "$t" && " ${found[*]} " == *" $t "* ]] || { echo "FAILED: '$t' is not connected"; exit 1; }; done
mkdir -p build/device-logs
one() {
  local s=$1 out pid crash log=build/device-logs/$(tr -c 'A-Za-z0-9\n' _ <<<"$1").txt
  echo "device   $(adb -s "$s" shell 'echo "$(getprop ro.product.manufacturer) $(getprop ro.product.model), Android $(getprop ro.build.version.release) (API $(getprop ro.build.version.sdk)), $(getprop ro.product.cpu.abi)"' | tr -d '\r')"
  out=$(timeout 150 adb -s "$s" install -r "$APK" 2>&1) || true
  grep -q '^Success' <<<"$out" || { echo "FAILED to install: $(tail -1 <<<"$out")"; grep -q UPDATE_INCOMPATIBLE <<<"$out" && echo "A Sonivo debug build signed on another computer is installed. Removing it would delete its data, so that is your decision."; return 1; }
  echo "installed $(adb -s "$s" shell dumpsys package $PKG | grep -m1 -o 'versionName=[^ ]*' | tr -d '\r')"
  adb -s "$s" logcat -c 2>/dev/null
  timeout 40 adb -s "$s" shell am start -W -n $PKG/com.sonivo.audio.MainActivity | grep -E 'Status|TotalTime' | tr -d '\r' | paste -sd' '
  sleep 5; pid=$(adb -s "$s" shell pidof $PKG | tr -d '\r'); adb -s "$s" logcat -d -b crash > "$log" 2>/dev/null; crash=$(grep -c "$PKG" "$log")
  if [ -n "$pid" ] && [ "$crash" = 0 ]; then echo "SUCCESS: Sonivo runs (process $pid), no crash recorded"; else echo "FAILED: process '${pid:-gone}', $crash crash lines, see $log"; return 1; fi
}
pids=(); for t in "${targets[@]}"; do ( set -o pipefail; one "$t" 2>&1 | sed "s/^/[$t] /" ) & pids+=($!); done
rc=0; for p in "${pids[@]}"; do wait "$p" || rc=1; done; exit $rc
