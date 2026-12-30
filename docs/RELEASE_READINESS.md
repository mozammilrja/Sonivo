# Release readiness, version 1.1.0

31 December 2026

## Decision: NO-GO
The engineering work is done. The release is **blocked** by decisions and steps only the owner can take.

| Blocker | What is needed |
|---|---|
| Signing | Create and back up the key ([SIGNING.md](SIGNING.md)) |
| Brand | Origin of the logo, trademark check of the name |
| Audio rights | Confirm podcasts as the only source of this release ([RIGHTS_REGISTER.md](RIGHTS_REGISTER.md)) |
| Google Play | Account, privacy policy online, declarations, video, feature graphic, perhaps a closed test ([PLAY_STORE.md](PLAY_STORE.md)) |
| Real phone | Test of the signed 1.1.0 |

A GitHub release needs the first three and the phone test, but no Play Console.

## Acceptance criteria
| Criterion | State | Evidence |
|---|---|---|
| Unapproved sources are not in the release | PASS | `verify-release.sh` |
| Written permission for the released audio | NOT VERIFIED | None exists; podcasts come from addresses the listener enters |
| No sample content, developer tools or test addresses | PASS | `verify-release.sh`, also proven to fail on a debug build |
| Target API 36 or higher | PASS | 37 |
| Background playback, notification, lock screen, audio focus | PASS, virtual | [Test report](TEST_REPORT_1.1.0.md) |
| HLS | PASS, virtual | Real stations and local server |
| DASH | PASS, virtual | Local server only |
| Recovery after network loss | PASS, virtual | Real stream, network switched off |
| Foreground service declared correctly | PASS | Merged manifest: `mediaPlayback` only |
| No secrets in history or artefacts | PASS | [Security audit](SECURITY_AUDIT.md) |
| No known vulnerability in libraries | PASS | OSV scan |
| No listening data in the log | PASS | Tests, also for connection errors |
| Licences of libraries and fonts | PASS | Register; full texts in the app |
| Name, logo | NOT VERIFIED | Owner |
| Privacy policy matches the app | PASS | `docs/privacy.html`; not online yet |
| Play declarations | FAIL | Prepared, not submitted; video and account missing |
| Signed APK and AAB | FAIL | No key |
| Mandatory tests | PASS, virtual | Test report |
| Real phone, headphones, mobile data | NOT VERIFIED | Phone not connected |
| Android Auto in a car | NOT VERIFIED | |

## Files
`dist/release-candidate-1.1.0/`: unsigned APK and AAB, `SHA256SUMS`, build data, library list, mapping, test reports. `dist/sonivo-1.1.0-preview.apk` is unchanged.

## Costs
0 so far. Google Play asks a one-time fee for the account; legal advice may cost something.
