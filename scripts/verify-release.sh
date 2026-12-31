#!/usr/bin/env bash
# Builds the release APK and AAB and checks them: signing, permissions, debuggable flag, no sample content, size.
set -euo pipefail
source "$(dirname "$0")/env.sh"
[ -n "${SKIP_BUILD:-}" ] || ./gradlew :app:assembleRelease :app:bundleRelease --no-configuration-cache -q
APK=$(ls -t app/build/outputs/apk/release/*.apk | head -1); AAB=app/build/outputs/bundle/release/app-release.aab
BT=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1); fail=0
check() { if eval "$2"; then echo "ok    $1"; else echo "FAIL  $1"; fail=1; fi; }
# grep has to read to the end: with -q it stops early, unzip then fails, and "!" would turn that into a success.
badging=$("$BT/aapt2" dump badging "$APK"); files=$(unzip -l "$APK"); res=$("$BT/aapt2" dump resources "$APK")
# Only with SKIP_BUILD: Gradle doesn't touch files that are up to date, so their age says nothing after a real build.
newer=$(find */src */*/src app/build.gradle.kts gradle/libs.versions.toml app/proguard-rules.pro app/approved-sources.properties -type f -newer "$APK" -not -path '*/test/*' -not -path '*/androidTest/*' -not -path '*/debug/*' 2>/dev/null | head -3)
[ -z "${SKIP_BUILD:-}" ] || [ -n "${JUST_BUILT:-}" ] || check "not older than the code${newer:+: $(echo $newer)}" '[ -z "$newer" ]'
check "package is com.sonivo.audio" 'grep -q "package: name=.com.sonivo.audio. " <<<"$badging"'
check "not debuggable" '! grep -q application-debuggable <<<"$badging"'
check "no sample audio" '! grep -q "raw/sample_" <<<"$res"'
check "no sample provider or developer tools" '! unzip -p "$APK" "*.dex" | grep -aE "MockProvider|SampleProvider|DeveloperViewModel|sonivo\.invalid" >/dev/null'
check "no unconfirmed artwork" '! grep -q "drawable/art_" <<<"$res"'
V=$(grep -oE 'versionName = "[^"]+' app/build.gradle.kts | cut -d'"' -f2); C=$(grep -oE 'versionCode = [0-9]+' app/build.gradle.kts | grep -oE '[0-9]+')
check "version $V ($C)" 'grep -q "versionCode=.$C. versionName=.$V." <<<"$badging"'
check "no test server address" '! unzip -p "$APK" "*.dex" | grep -aE "127\.0\.0\.1|localhost:|10\.0\.2\.2" >/dev/null'
check "names its version to the sources" 'unzip -p "$APK" "*.dex" | grep -aF "Sonivo/$V " >/dev/null'
MAP=app/build/outputs/mapping/release
check "widgets survive shrinking" 'grep -q "^com.sonivo.service.widget.LargeWidget -> com.sonivo.service.widget.LargeWidget:" $MAP/mapping.txt && ! grep -A3 "^com.sonivo.service.widget.ControlAction" $MAP/usage.txt | grep "<init>" >/dev/null'
check "font licences included" 'grep -q "raw/licence_newsreader" <<<"$res"'
check "cleartext traffic stays off" '! grep -q network_security <<<"$res"'
# What was really compiled in, not what the list says now.
CONFIG=$(find app/build/generated -path '*release*' -name BuildConfig.java | head -1); value() { sed -nE "s/.* $1 = \"(.*)\";/\1/p" "$CONFIG"; }
WANTED=$(sed -nE 's/^[[:space:]]*([a-z]+)[[:space:]]*[=:][[:space:]]*yes[[:space:]]*$/\1/p' app/approved-sources.properties | sort | paste -sd,)
check "contains exactly the approved sources: $(value APPROVED_SOURCES)" '[ "$(value APPROVED_SOURCES)" = "$WANTED" ] && [ ! "$CONFIG" -nt "$APK" ]'
case ",$WANTED," in *,oshoworld,*) ;; *) check "no address or token of Osho World" '[ -z "$(value OSHOWORLD_FEED_URL)$(value OSHOWORLD_TOKEN)" ]' ;; esac
case ",$WANTED," in *,youtube,*) check "YouTube key present" '[ -n "$(value YOUTUBE_API_KEY)" ]' ;; *) check "no YouTube key" '[ -z "$(value YOUTUBE_API_KEY)" ]' ;; esac
case ",$WANTED," in *,audius,*) ;; *) check "no Audius key" '[ -z "$(value AUDIUS_API_KEY)" ]' ;; esac
case ",$WANTED," in *,jamendo,*) ;; *) check "no Jamendo id" '[ -z "$(value JAMENDO_CLIENT_ID)" ]' ;; esac
echo "permissions:"; grep uses-permission: <<<"$badging" | sed "s/.*name='\([^']*\)'.*/      \1/"
if "$BT/apksigner" verify "$APK" >/dev/null 2>&1; then echo "ok    signed: $("$BT/apksigner" verify --print-certs "$APK" | head -1)"; 
  "$BT/apksigner" verify --print-certs "$APK" 2>/dev/null | grep -E "SHA-256 digest" | sed "s/^/      /"
  ! "$BT/apksigner" verify --print-certs "$APK" | grep -q "CN=Android Debug" || { echo "FAIL  signed with the debug key"; fail=1; }
else echo "note  APK NOT SIGNED (docs/SIGNING.md)"; [ -z "${REQUIRE_SIGNED:-}" ] || fail=1; fi
if jarsigner -verify "$AAB" 2>/dev/null | grep -q "jar verified"; then echo "ok    AAB signed"; else echo "note  AAB NOT SIGNED"; [ -z "${REQUIRE_SIGNED:-}" ] || fail=1; fi
check "aligned for 16 KB pages" '"$BT/zipalign" -c -P 16 4 "$APK" >/dev/null'
ls -lh "$APK" "$AAB" | awk '{print "      "$5, $9}'
exit $fail
