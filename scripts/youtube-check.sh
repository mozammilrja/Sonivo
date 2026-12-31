#!/usr/bin/env bash
# Checks every channel, all shelves and one search with real answers of the YouTube Data API. Needs SONIVO_YOUTUBE_API_KEY in the
# environment or ~/.gradle/gradle.properties. The key is never printed. Uses one search and about 50 units of the day's budget.
source "$(dirname "$0")/env.sh"
set -o pipefail
KEY=${SONIVO_YOUTUBE_API_KEY:-$(sed -nE 's/^[[:space:]]*SONIVO_YOUTUBE_API_KEY[[:space:]]*=[[:space:]]*([^[:space:]]+).*/\1/p' ~/.gradle/gradle.properties 2>/dev/null | tail -1)}
[ -n "$KEY" ] || { echo "No API key. See docs/YOUTUBE_INTEGRATION.md"; exit 2; }
CERT=$(keytool -list -v -keystore ~/.android/debug.keystore -storepass android 2>/dev/null | sed -nE 's/^[[:space:]]*SHA1: //p' | head -1 | tr -d ':')
SONIVO_LIVE=youtube SONIVO_YOUTUBE_API_KEY="$KEY" SONIVO_YOUTUBE_CERT="$CERT" ./gradlew :provider:youtube:test --tests '*YouTubeLiveCheck' --rerun -i 2>&1 | grep -E 'LIVE |YouTubeLiveCheck > .*(FAILED|PASSED|SKIPPED)|VideoException|BUILD|^e:' | sed 's/^ *//' | cut -c1-260
