#!/usr/bin/env bash
# Builds the debug APK (sample catalog, developer tools).
set -euo pipefail
source "$(dirname "$0")/env.sh"
./gradlew :app:assembleDebug -q "$@"
ls -lh "$ROOT/app/build/outputs/apk/debug/app-debug.apk"
