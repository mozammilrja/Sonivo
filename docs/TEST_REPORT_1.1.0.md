# Test report, version 1.1.0

31 December 2026, on the code of the release candidate. All results come from one complete run of the finished code; nothing is added from earlier reports. **Virtual devices only: 1.1.0 has not been on a real phone.**

| Check | Command | Result |
|---|---|---|
| Unit, database and JVM UI tests | `scripts/run-unit-tests.sh` | 105 passed, 0 failed, 3 skipped (the live checks below) |
| Lint | `./gradlew :app:lintDebug` | 0 errors, 37 warnings |
| Release APK and AAB | `scripts/verify-release.sh` | Passed, unsigned |
| Device tests, Android 16 | `scripts/run-ui-tests.sh` | 38 of 38 passed |
| Device tests, Android 10 | the same with `API=29` | 37 passed, 1 skipped (widgets: that launcher doesn't finish the placement) |
| Foreign app tries to read listening data | `scripts/intruder-test.sh` | 3 of 3, on both |
| Calls, Doze, process death, permissions, rotation | `scripts/device-conditions.sh` | 18 of 18, Android 16 |
| Real sources, with sound | `scripts/live-check.sh` | Internet Archive, one podcast, 6 of 6 Hindi stations |
| Crashes during all device tests | log | 0 |
| Known vulnerabilities in 230 libraries | OSV scanner 2.8.1 | 0 |

## What the device tests cover
- **Real online audio:** search, audiobook, album, podcast, live radio (two MP3 and two HLS stations), further pages, network off and on in the middle of a stream
- **Local server:** HLS, DASH, expired and refused addresses, web page instead of audio, next from a failed track, pause during a gap, station that hangs up, positions, shuffle, history, log
- **System:** background, lock screen, notification, audio focus, headset keys, Android Auto tree, widgets, equalizer, offline mode

## The minified release itself
Test-signed for the emulator, then removed. Real podcast added, played, continued in the background, next, restart, network off and on (sound back after 5 s). An earlier build of the same day: large widget placed, pause and play worked, layout stayed after a track change.

## Not everything went smoothly
- The first runs found real bugs, now fixed and tested: shuffle skipped tracks, wrong error text, podcast field hidden behind the keyboard, slow return after a network gap, passed tracks in the history, server names in the log.
- Some runs failed because of the tests, not the app: 200 % text size left over from a check pushed lists off the screen, and one Archive shelf took longer than the app waits. Both are corrected in the test scripts. The run above passed without a repeat.
- Two of six HLS stations tried by the test gave no sound. Whether the stations or the app are the reason was not examined.

## NOT VERIFIED
Version 1.1.0 on a real phone; Bluetooth and wired headphones; real calls; mobile data; a car; sound quality; battery use; sessions of several hours; TalkBack by hand; Android 8, 9, 11 to 15 and 17; DASH from a real source; installing from Google Play.

Earlier evidence: [streaming tests](STREAMING_TEST_REPORT.md), [1.0.0 tests](TESTING.md), [phone tests of 1.0.0](REAL_DEVICE_QA.md).
