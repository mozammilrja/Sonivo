# Handover, version 1.0.0

**Not ready for public release.** The app is complete and tested with sample audio; three things only the owner can settle are missing.

## Blockers
1. **Audio source:** written permission and a feed (AUDIO_PROVIDER_STATUS.md). The rights are disputed between two foundations.
2. **Release key** (SIGNING.md): one command, then a backup.
3. **Logo and name** confirmed by the owner; other artwork cleared or replaced (ASSET_LICENSE_AUDIT.md).

Then: Bluetooth, wired headset and car tests (REAL_DEVICE_QA.md), a public privacy policy page, and the Play Console forms.

## Files
| File | Purpose |
|---|---|
| `dist/sonivo-1.0.0-debug.apk` | For testing, sample catalog |
| `dist/unsigned/` | Release builds without signature. Cannot be installed or published |
| `dist/release/` | Appears after `scripts/build-release.sh` |

## Documents
IMPLEMENTATION_STATUS, SCREEN_CHECKLIST, REAL_DEVICE_QA, TESTING, SECURITY_AUDIT, ASSET_LICENSE_AUDIT, AUDIO_PROVIDER_STATUS, API_INTEGRATION, PERFORMANCE_REPORT, SIGNING, RELEASE_CHECKLIST, KNOWN_ISSUES, ARCHITECTURE, AUDIO_PLAYBACK, DATABASE, BUILD_AND_INSTALL.

**Before the first push:** the repository contains the unconfirmed pictures in `provider/mock` and `docs/screenshots`. Keep it private, or remove them first.
