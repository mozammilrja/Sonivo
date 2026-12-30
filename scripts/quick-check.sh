#!/usr/bin/env bash
# Fast check after every change: compile, unit tests, debug APK. Only changed modules are rebuilt. LINT=1 adds Android lint.
set -uo pipefail
source "$(dirname "$0")/env.sh"
start=$SECONDS
./gradlew testDebugUnitTest :app:assembleDebug ${LINT:+:app:lintDebug} --continue -q 2>&1 | grep -vE '^\s*$|^\s+at ' | head -60
[ "${PIPESTATUS[0]}" = 0 ]; build=$?
python3 -I scripts/test-summary.py; tests=$?
echo "$([ $build = 0 ] && [ $tests = 0 ] && echo PASSED || echo FAILED) in $((SECONDS - start)) s"
[ $build = 0 ] && [ $tests = 0 ]
