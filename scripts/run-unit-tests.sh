#!/usr/bin/env bash
# Runs all unit tests, modules in parallel, and lists every suite.
set -uo pipefail
source "$(dirname "$0")/env.sh"
./gradlew testDebugUnitTest --continue -q > build/unit-tests.log 2>&1; build=$?
grep -E '^e:|Execution failed' build/unit-tests.log
python3 -I scripts/test-summary.py; tests=$?
[ $build = 0 ] || echo "FAILED: the build did not succeed, so older results may be shown (build/unit-tests.log)"
[ $build = 0 ] && [ $tests = 0 ]
