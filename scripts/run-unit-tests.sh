#!/usr/bin/env bash
# Runs all unit tests, modules in parallel, and lists every suite.
source "$(dirname "$0")/env.sh"
./gradlew testDebugUnitTest --continue -q 2>&1 | grep -E '^e:|Execution failed' ; python3 -I scripts/test-summary.py
