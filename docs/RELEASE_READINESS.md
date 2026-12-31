# Release readiness, version 1.3.0

31 December 2026

## Decision: NO-GO
The app is built and tested on emulators. The release is **blocked** by steps only the owner can take.

| Blocker | What is needed |
|---|---|
| Signing | Create and back up the key ([SIGNING.md](SIGNING.md)) |
| Real phone | Test of 1.3.0; none has been done |
| Brand | Origin of the logo, trademark check of the name |
| Audio rights | Confirm podcasts as the only source of this release ([RIGHTS_REGISTER.md](RIGHTS_REGISTER.md)) |
| Google Play | Account, privacy policy online, declarations, video, feature graphic, perhaps a closed test ([PLAY_STORE_SUBMISSION.md](PLAY_STORE.md)) |

A GitHub release needs the first four, but no Play Console. **YouTube is no blocker:** releases leave it out until there is a key and `youtube=yes`.

## Acceptance criteria
| Criterion | State | Evidence |
|---|---|---|
| Redesign of all screens, dark and light | PASS, virtual | [Mapping](STITCH_DESIGN_MAPPING.md), `ScreenTourTest` |
| Existing functions kept | PASS, virtual | 47 device tests, review for lost functions |
| Android 10, 11, 12, 14, 15, 16 | PASS, virtual | [Test report](TEST_REPORT_1.3.0.md) |
| Android 13 | NOT TESTED | System image incomplete |
| Background playback, notification, lock screen | PASS, virtual | Test report |
| HLS, DASH, recovery after network loss | PASS, virtual | Test report |
| Unapproved sources are not in the release | PASS | `verify-release.sh` |
| No sample content, developer tools or test addresses | PASS | `verify-release.sh` |
| No secrets in the changes | PASS | Every commit searched for keys |
| Libraries without known vulnerabilities | PASS for 1.1.0 | OSV scan not repeated |
| Privacy policy matches the app | PASS | `docs/privacy.html`; not online yet |
| Target API 36 or higher | PASS | 37 |
| Real answers of the YouTube Data API | NOT TESTED | No key |
| Written permission for the released audio | NOT VERIFIED | Podcasts come from addresses the listener enters |
| Name, logo | NOT VERIFIED | Owner |
| Signed APK and AAB | FAIL | No key |
| Play declarations | FAIL | Prepared, not submitted |
| Real phone, headphones, calls, mobile data, car | NOT TESTED | |

## Costs
0 so far. Google Play asks a one-time fee for the account; legal advice may cost something.
