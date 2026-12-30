#!/usr/bin/env bash
# Builds and verifies the signed release. The password is asked for and only lives in this process.
# Usage: scripts/build-release.sh [keystore]     or set SONIVO_KEYSTORE_FILE, SONIVO_KEYSTORE_PASSWORD, SONIVO_KEY_ALIAS, SONIVO_KEY_PASSWORD
set -euo pipefail
source "$(dirname "$0")/env.sh"
export SONIVO_KEYSTORE_FILE="${SONIVO_KEYSTORE_FILE:-${1:-$HOME/sonivo-signing/sonivo-release.jks}}" SONIVO_KEY_ALIAS="${SONIVO_KEY_ALIAS:-sonivo}"
[ -f "$SONIVO_KEYSTORE_FILE" ] || { echo "No key at $SONIVO_KEYSTORE_FILE. Create it with scripts/create-release-key.sh"; exit 1; }
if [ -z "${SONIVO_KEYSTORE_PASSWORD:-}" ]; then read -rsp "Keystore password: " SONIVO_KEYSTORE_PASSWORD; echo; fi
export SONIVO_KEYSTORE_PASSWORD SONIVO_KEY_PASSWORD="${SONIVO_KEY_PASSWORD:-$SONIVO_KEYSTORE_PASSWORD}"
# The configuration cache would write the passwords to .gradle on disk, and a daemon would keep them in memory.
./gradlew :app:assembleRelease :app:bundleRelease --no-configuration-cache --no-daemon -q
unset SONIVO_KEYSTORE_PASSWORD SONIVO_KEY_PASSWORD
REQUIRE_SIGNED=1 SKIP_BUILD=1 JUST_BUILT=1 ./scripts/verify-release.sh
V=$(grep -oE 'versionName = "[^"]+' app/build.gradle.kts | cut -d'"' -f2)
OUT="${OUT:-dist/release}"; mkdir -p "$OUT"; cp app/build/outputs/apk/release/app-release.apk "$OUT/sonivo-$V.apk"; cp app/build/outputs/bundle/release/app-release.aab "$OUT/sonivo-$V.aab"; (cd "$OUT" && sha256sum "sonivo-$V".*)
