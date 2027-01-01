# Release readiness, version 1.3.0

31 December 2026

## Decision: NOT READY
The app has passed its tests on a real phone, also after the [interface audit](UI_CONSISTENCY_AUDIT.md). The unsigned release was built from commit `a4632fa`; only documents changed after it. The release is **blocked** by steps only the owner can take.

| Blocker | What is needed |
|---|---|
| **Name** | Another Android music player is called "Sonivo" ([rights review](RIGHTS_REVIEW.md)). Trademark check, or another name |
| **Signing** | Create and back up the key ([SIGNING.md](SIGNING.md)) |
| **Audio rights** | Confirm podcasts as the only source of this release |
| **Logo** | Confirm where it comes from |
| **Rest of the phone test** | Lock screen, network loss, a call, headphones ([device report](DEVICE_TEST_REPORT_1.3.0.md)) |
| **Emulators** | Repeat the full suite with the final code |
| **Release build** | Try the minified app on the phone again |
| **Google Play** | Account, public privacy policy, support e-mail, feature graphic, video, perhaps a closed test ([list](PLAY_STORE_SUBMISSION.md)) |

A GitHub release needs no Play Console. YouTube is no blocker: releases leave it out.

## Technical
| Item | Status | Evidence |
|---|---|---|
| Build | PASS, unsigned | `verify-release.sh` on commit `a4632fa` |
| Unit tests | PASS | 206 passed, 7 live checks skipped |
| New songs and videos | PASS for songs, BLOCKED for videos | [Report](CONTENT_DISCOVERY_TEST_REPORT.md). A release still starts empty: the owner decides on `archive` and `directory` |
| Emulator tests | BLOCKED for the final code | Android 10, 11, 12, 14, 15, 16 passed with `87cb331`; Android 13 has no complete image |
| Real device tests | PASS for 46 of 52, the rest BLOCKED | [Regression report](UI_REGRESSION_REPORT.md) |
| Interface | PASS | [Audit](UI_CONSISTENCY_AUDIT.md), [matrix](SCREEN_VERIFICATION_MATRIX.md) |
| Lint | PASS | 0 errors, no warning that must be fixed |
| Security | PASS | No known vulnerability, no secrets, findings fixed. No external penetration test |
| Performance | PASS before the interface audit | 236 ms start, no slow frames, 153 MB. Battery not measured |

## Distribution
| Item | Status | Evidence |
|---|---|---|
| APK signed | BLOCKED | No key |
| AAB signed | BLOCKED | No key |
| Backup of the key verified | BLOCKED | No key |
| Package and version | PASS | `com.sonivo.audio`, 1.3.0 (4). Code 4 has never been published |
| Update from an older version | PASS | 1.1.0 to 1.3.0 on the phone, minified build |
| Play Store requirements | BLOCKED | Target API, sizes and texts fit; account and material missing |

## Legal and operational
| Item | Status | Evidence |
|---|---|---|
| Content permissions | BLOCKED | No written permission; podcasts to be confirmed by the owner |
| YouTube integration | NOT APPLICABLE to this release | Left out; live check blocked without a key |
| Privacy policy | PASS in the app, BLOCKED online | `docs/privacy.html` isn't public in this version |
| Data Safety | BLOCKED | Draft ready, the owner answers |
| Branding and trademark | FAIL | Name already in use by a similar app |

## Costs
0 so far. Google Play asks a one-time fee for the account; legal advice may cost something.
