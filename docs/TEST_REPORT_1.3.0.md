# Test report, version 1.3.0

31 December 2026. Every number is from this version; none is added to older reports.

**The interface was changed after these tests.** Results for the present code: [UI_REGRESSION_REPORT.md](UI_REGRESSION_REPORT.md). The tables below belong to commits `d42e409` (phone, computer) and `87cb331` (emulators).

## Checks on commit `d42e409`
| Check | Command | Result |
|---|---|---|
| Unit, database and UI tests | `./gradlew testDebugUnitTest` | 187 passed, 0 failed, 4 skipped (live checks) |
| Lint | `./gradlew :app:lintDebug` | 0 errors, 43 warnings, none must be fixed |
| Real phone, Android 17 | `adb shell am instrument …` | **45 of 45 passed**, 6 not run ([device report](DEVICE_TEST_REPORT_1.3.0.md)) |
| Release build | `scripts/verify-release.sh` | Passes, **unsigned**; podcasts only, no key, no sample content |
| Known vulnerabilities | OSV, 230 libraries | None. The query was proven with old versions that have some |
| Real YouTube answers | `scripts/youtube-check.sh` | **Not run: no API key** |

## Emulators, commit `87cb331`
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
| Calls, mobile data, car, TalkBack by hand | **Not tested** | |

## Lint warnings
| Class | Count | What |
|---|---|---|
| Must be fixed | 0 | |
| Can wait | 37 | 10 unused icons (not in the release), 7 shorter spellings, 7 naming rules, 5 attributes older Android ignores, 3 window heights, 2 exported components that are guarded, 3 others |
| Tools | 6 | Newer versions of Kotlin, Compose, Activity and Guava. None is a security update |

No check is switched off.

## Found and fixed
- **On the real phone:** the choice of languages on the welcome page was lost.
- **By three rounds of independent review**, each finding checked a second time: 15 points in the redesign, 23 on lost actions, security and privacy, 18 in the fixes for them. All are fixed except one for the owner: a work e-mail address in old commits. Examples: "Undo" without effect after leaving the page; "Clear listening history" kept the queue and the place in it; a removed podcast stayed in the library; covers without a size limit; apps with notification access could learn lists by playing them.
- "Clear likes and playlists" kept saved videos in a build without a YouTube key.
- Some tests were wrong, not the app: old chapter format, leftovers of another test, the welcome page, the locking sound of Android 11 and 12.
