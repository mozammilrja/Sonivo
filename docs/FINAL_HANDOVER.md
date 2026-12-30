# Handover, version 1.0.0 release candidate

**Record of version 1.0.0.** Current state: [RELEASE_READINESS.md](RELEASE_READINESS.md).

**Not ready for public release.** The app is technically verified on virtual devices with sample audio.

| State | What |
|---|---|
| Verified | All features on Android 16 and 10 virtual devices; privacy against other apps; release build without sample content, artwork or test addresses |
| Unverified | Release candidate on the phone, real headphones, sound quality, car, Android 8 and 9 |
| Blocked | Audio permission and feed, legal confirmation of rights, name and logo, artwork, permanent signing key |

## Blockers
1. **Audio source:** written permission and a feed (AUDIO_PROVIDER_STATUS.md).
2. **Legal confirmation** of who may grant it: two foundations are involved and the claims conflict.
3. **Release key** (SIGNING.md): one command, then a backup.
4. **Logo and name** confirmed by the owner for commercial use.
5. **Artwork** cleared or replaced (ASSET_LICENSE_AUDIT.md).

Then: Bluetooth, wired headset and car tests (REAL_DEVICE_QA.md), a public privacy policy page, and the Play Console forms.

## Files
| File | Purpose |
|---|---|
| `dist/sonivo-1.0.0-debug.apk` | For testing, sample catalog |
| `dist/unsigned/` | Release builds without signature. Cannot be installed or published |
| `dist/release/` | Appears after `scripts/build-release.sh` |

## Documents
IMPLEMENTATION_STATUS, SCREEN_CHECKLIST, REAL_DEVICE_QA, TESTING, SECURITY_AUDIT, ASSET_LICENSE_AUDIT, AUDIO_PROVIDER_STATUS, API_INTEGRATION, PERFORMANCE_REPORT, SIGNING, RELEASE_CHECKLIST, KNOWN_ISSUES, ARCHITECTURE, AUDIO_PLAYBACK, DATABASE, BUILD_AND_INSTALL.

**Pictures in the repository:** `provider/mock` and `docs/screenshots` contain pictures whose rights are not confirmed. The owner chose to push them to the public repository on 30 December 2026. They are not part of release builds.
