#!/usr/bin/env bash
# Collects what scripts/verify-release.sh has checked in dist/release-candidate-<version>: unsigned APK and AAB, checksums, build data,
# library list and test reports. Never overwrites an existing folder. REPORTS=folder with test reports, INVENTORY=csv list of libraries.
set -euo pipefail
source "$(dirname "$0")/env.sh"
V=$(grep -oE 'versionName = "[^"]+' app/build.gradle.kts | cut -d'"' -f2); C=$(grep -oE 'versionCode = [0-9]+' app/build.gradle.kts | grep -oE '[0-9]+')
OUT="dist/release-candidate-$V"; [ ! -e "$OUT" ] || { echo "$OUT exists already; move it away first"; exit 1; }
[ -z "$(git status --porcelain)" ] || { echo "Commit first, so the build data can name the exact state"; exit 1; }
SKIP_BUILD=1 scripts/verify-release.sh > /tmp/verify-$$.txt || { cat /tmp/verify-$$.txt; exit 1; }
mkdir -p "$OUT/reports"; mv /tmp/verify-$$.txt "$OUT/reports/verify-release.txt"
cp app/build/outputs/apk/release/app-release-unsigned.apk "$OUT/sonivo-$V-release-unsigned.apk"
cp app/build/outputs/bundle/release/app-release.aab "$OUT/sonivo-$V-release-unsigned.aab"
cp app/build/outputs/mapping/release/mapping.txt "$OUT/mapping.txt"
cp "$(find app/build/intermediates/merged_manifests/release -name AndroidManifest.xml | head -1)" "$OUT/reports/AndroidManifest-merged.xml"
cp "fastlane/metadata/android/en-US/changelogs/$C.txt" "$OUT/RELEASE_NOTES.txt"
[ -z "${INVENTORY:-}" ] || cp "$INVENTORY" "$OUT/dependencies.csv"
[ -z "${REPORTS:-}" ] || cp "$REPORTS"/*.txt "$OUT/reports/"
cat > "$OUT/BUILD_INFO.txt" <<I
Sonivo $V ($C), com.sonivo.audio, UNSIGNED: can't be installed or published
Commit      $(git rev-parse HEAD) ($(git branch --show-current))
Sources     $(sed -nE 's/^([a-z]+)=yes$/\1/p' app/approved-sources.properties | paste -sd,)
minSdk 26, targetSdk 37, compileSdk 37.2
JDK         $("$JAVA_HOME/bin/java" -version 2>&1 | head -1)
Gradle      $(grep -oE 'gradle-[0-9.]+' gradle/wrapper/gradle-wrapper.properties | head -1)
Android plugin, Kotlin  $(grep -E '^(agp|kotlin) *=' gradle/libs.versions.toml | tr -d ' "' | paste -sd' ')
Collected   $(date -u +%FT%TZ)
I
(cd "$OUT" && find . -type f ! -name SHA256SUMS | sort | sed 's|^\./||' | xargs -d '\n' sha256sum > SHA256SUMS)
cat "$OUT/BUILD_INFO.txt"; grep -E 'apk|aab' "$OUT/SHA256SUMS"
