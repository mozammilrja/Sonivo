# Test report, version 1.3.0

31 December 2026. Every number is from this version; none is added to older reports.

**No real phone has run the tests of 1.3.0.** The phone was locked, later out of the network. All device results below are from emulators.

## Checks on the computer
| Check | Command | Result |
|---|---|---|
| Unit, database and UI tests | `scripts/run-unit-tests.sh` | 180 passed, 0 failed, 4 skipped (live checks) |
| Lint | `./gradlew :app:lintDebug` | 0 errors, 43 warnings |
| Release build | `scripts/verify-release.sh` | Passes, **unsigned**; podcasts only, no key, no sample content |
| Real YouTube answers | `scripts/youtube-check.sh` | **Not run: no API key** |

## Emulators
| Android | Tests | Passed | Skipped | What |
|---|---|---|---|---|
| 16 (API 36) | 47 | 47 | 0 | All |
| 15 (API 35) | 10 | 10 | 0 | Core |
| 14 (API 34) | 10 | 10 | 0 | Core |
| 13 (API 33) | | | | **Not tested:** the system image on this computer is incomplete |
| 12 (API 31) | 10 | 10 | 0 | Core |
| 11 (API 30) | 10 | 10 | 0 | Core |
| 10 (API 29) | 34 | 32 | 2 | All but widgets, large catalogue, four playback and seven online tests |

**Core:** every screen, the main journey with locked screen and notification, search and playlists, downloads, lock screen buttons, Android Auto browsing, HLS, reconnecting radio, welcome, privacy.

**Skipped on Android 10:** YouTube's player doesn't run in the old WebView of that emulator.

| Area | Result | Limitation |
|---|---|---|
| Home sections, search filters, detail pages, library | Pass | |
| Playback, queue, crossfade, speed, sleep timer | Pass | Nobody has judged the sound |
| Background, lock screen, notification, widgets | Pass | Widgets on Android 16 only |
| Network loss during a stream | Pass | Real station, network switched off |
| Internet Archive, radio, podcast | Pass | Real services; the first two are not in releases |
| YouTube pages | Pass | Prepared answers instead of the Data API |
| YouTube's player | Pass | Real player with Google's documentation video |
| Largest text (200 %) and landscape | Pass | Looked at by eye too |
| Other apps can't read listening data | Pass, 3 of 3 | `scripts/intruder-test.sh`, Android 16 |
| Headphones, calls, mobile data, car, TalkBack by hand | **Not tested** | |

## How the runs were made
- The tests ran in portions. After the last change of the app (deleting saved videos), these were repeated: all unit tests, lint, the release build, 10 tests on Android 16, 6 on Android 10, and all of Android 11, 12, 14 and 15.
- Later corrections were in the tests only.

## Found and fixed
- An independent review found 15 points, all confirmed and fixed. Examples: a language filter that couldn't be undone after an empty search, a cover too tall on tablets, track numbers over 99 cut off, player values missing for TalkBack.
- "Clear likes and playlists" kept saved videos in a build without a YouTube key. The old test missed it because it looked at the filtered list.
- Four tests were wrong, not the app: one expected the old chapter format, one ran into leftovers, two didn't expect the welcome page or the locking sound of Android 11 and 12.
