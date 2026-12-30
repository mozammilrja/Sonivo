#!/usr/bin/env bash
# Sonivo's own emulator (AVD sonivo36, API 36), in a visible window. Usage: scripts/emulator.sh start|stop|status
# HEADLESS=1 starts it without a window. API=29 uses AVD sonivo29 (Android 10) instead.
source "$(dirname "$0")/env.sh"
API="${API:-36}"; AVD="sonivo$API"; PORT=$([ "$API" = 36 ] && echo 5590 || echo 5592); S="emulator-$PORT"
case "${1:-}" in
  start)
    if adb devices | grep -q "^$S"; then echo "already running ($S)"; exit 0; fi
    free=$(awk '/MemAvailable/{print int($2/1024)}' /proc/meminfo)
    [ "$free" -gt 3600 ] || { echo "only $free MB of memory available, needs 3600; not starting"; exit 1; }
    mkdir -p "$ROOT/build"
    setsid nohup "$ANDROID_HOME/emulator/emulator" -avd $AVD -port $PORT ${HEADLESS:+-no-window} -no-boot-anim -no-snapshot-save -gpu "${EMU_GPU:-swiftshader_indirect}" -memory 2560 \
      > "$ROOT/build/emulator.log" 2>&1 < /dev/null &
    for i in $(seq 1 100); do [ "$(adb -s $S shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && { echo "booted: $S"; exit 0; }; sleep 1; done
    echo "not booted in time"; tail -5 "$ROOT/build/emulator.log"; exit 1 ;;
  stop) adb -s $S emu kill ;;
  status) adb devices -l ;;
  *) sed -n 2,3p "$0"; exit 2 ;;
esac
