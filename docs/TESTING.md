# Testing

Current results: [TEST_REPORT_1.3.0.md](TEST_REPORT_1.3.0.md).

**The table is the record of version 1.0.0** (commit bf17e68), 30 December 2026.

| Suite | Result |
|---|---|
| Unit and JVM UI tests (`scripts/run-unit-tests.sh`) | 52 passed |
| Device tests, Android 16 emulator (`scripts/run-ui-tests.sh`) | 18 passed |
| Separate intruder app (`scripts/intruder-test.sh`), Android 16 and 10 | 3 of 3 passed on each |
| Device tests, Nothing Phone (2a), Android 17 | 12 passed on an earlier build, not the release candidate (selection that doesn't lock the phone, cut Wi-Fi or add widgets) |
| Device tests, Android 10 emulator | 17 passed (without the widget test) |
| `scripts/device-conditions.sh`: calls, Doze, process death, permissions, rotation | 17 of 17 passed |
| `scripts/network-loss.sh`: stream cut and restored, minified staging build | Passed |
| Lint | 0 errors, 35 warnings |

Staging with the test feed: set `SONIVO_OSHOWORLD_FEED_URL=http://127.0.0.1:8787/feed`, `SONIVO_OSHOWORLD_MEDIA_URL=http://127.0.0.1:8787/` and `SONIVO_OSHOWORLD_DOWNLOADS_PERMITTED=true`, then `./gradlew :app:assembleStaging`. `network-loss.sh` also needs `UI`, a helper that taps by label; the one used here is not part of the project.

- `JourneyTest`: the critical journey with locked screen and notification, seeking, speed, media keys, queue, automatic advance, sleep timers, stream failure and recovery, download, search, playlists.
- `SystemTest`: Android Auto tree, search and voice request through a real `MediaBrowser`; offline mode with the network switched off; both widgets on the launcher.
- `StreamTest`: HLS, DASH, expired addresses, skipping, reconnecting and shuffle against a server inside the test. `OnlineTest`: the real sources.
- `VideoTest`: YouTube pages with prepared answers, and YouTube's real player. `EditorialTest`: welcome, privacy, sections with real content, largest text.
- `UiAuditTest`: 46 pages, sheets and dialogs in both themes; saves a picture of each and measures touch areas and names. Any test runs in the light theme with `-e theme light`.
- `scripts/check-texts.py`: words outside the resources, or against the vocabulary. Also in CI.
- `StorePictures`: no test; takes the store pictures, only when asked with `-e pictures <address>`.
- `ScreenTourTest`: opens the screens and saves pictures to `build/screenshots`.

**Not tested:** real Bluetooth or wired headphones, a car or head unit, live Osho World catalog, TalkBack by hand, battery use, long listening sessions, Android 8 and 9.

Never start a minified build while the emulator runs on a 16 GB computer.
