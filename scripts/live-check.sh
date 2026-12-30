#!/usr/bin/env bash
# Checks the real audio sources with a few requests: catalog, licences, search and whether sound arrives. SONIVO_LIVE_FEED=url tests another podcast.
source "$(dirname "$0")/env.sh"
SONIVO_LIVE=1 ./gradlew :provider:online:test --tests '*LiveCheck' --rerun -i 2>&1 | grep -E 'LIVE |LiveCheck > .*(FAILED|PASSED|SKIPPED)|AssertionError|Exception:|BUILD|^e:' | sed 's/^ *//' | cut -c1-260
exit "${PIPESTATUS[0]}"
