#!/usr/bin/env bash
# Builds the release APK and AAB and checks them: signing, permissions, debuggable flag, no sample content, size.
set -euo pipefail
source "$(dirname "$0")/env.sh"
[ -n "${SKIP_BUILD:-}" ] || ./gradlew :app:assembleRelease :app:bundleRelease --no-configuration-cache -q
APK=$(ls -t app/build/outputs/apk/release/*.apk | head -1); AAB=app/build/outputs/bundle/release/app-release.aab
BT=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1); fail=0
check() { if eval "$2"; then echo "ok    $1"; else echo "FAIL  $1"; fail=1; fi; }
badging=$("$BT/aapt2" dump badging "$APK"); files=$(unzip -l "$APK"); res=$("$BT/aapt2" dump resources "$APK")
check "package is com.sonivo.audio" 'grep -q "package: name=.com.sonivo.audio. " <<<"$badging"'
check "not debuggable" '! grep -q application-debuggable <<<"$badging"'
check "no sample audio" '! grep -q "raw/sample_" <<<"$res"'
check "no sample provider or developer tools" '! unzip -p "$APK" "*.dex" | grep -aqE "MockProvider|SampleProvider|DeveloperViewModel|sonivo\.invalid"'
check "no unconfirmed artwork" '! grep -q "drawable/art_" <<<"$res"'
V=$(grep -oE 'versionName = "[^"]+' app/build.gradle.kts | cut -d'"' -f2); C=$(grep -oE 'versionCode = [0-9]+' app/build.gradle.kts | grep -oE '[0-9]+')
check "version $V ($C)" 'grep -q "versionCode=.$C. versionName=.$V." <<<"$badging"'
check "no test server address" '! unzip -p "$APK" "*.dex" | grep -aqE "127\.0\.0\.1|localhost:|10\.0\.2\.2"'
check "cleartext traffic stays off" '! grep -q network_security <<<"$res"'
echo "permissions:"; grep uses-permission: <<<"$badging" | sed "s/.*name='\([^']*\)'.*/      \1/"
if "$BT/apksigner" verify "$APK" >/dev/null 2>&1; then echo "ok    signed: $("$BT/apksigner" verify --print-certs "$APK" | head -1)"; 
  "$BT/apksigner" verify --print-certs "$APK" 2>/dev/null | grep -E "SHA-256 digest" | sed "s/^/      /"
  ! "$BT/apksigner" verify --print-certs "$APK" | grep -q "CN=Android Debug" || { echo "FAIL  signed with the debug key"; fail=1; }
else echo "note  APK NOT SIGNED (docs/SIGNING.md)"; [ -z "${REQUIRE_SIGNED:-}" ] || fail=1; fi
if jarsigner -verify "$AAB" 2>/dev/null | grep -q "jar verified"; then echo "ok    AAB signed"; else echo "note  AAB NOT SIGNED"; [ -z "${REQUIRE_SIGNED:-}" ] || fail=1; fi
"$BT/zipalign" -c -P 16 4 "$APK" && echo "ok    aligned for 16 KB pages"
ls -lh "$APK" "$AAB" | awk '{print "      "$5, $9}'
exit $fail
