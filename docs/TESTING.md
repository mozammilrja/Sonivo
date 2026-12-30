# Testing

Last full run: 30 December 2026.

| Suite | Result |
|---|---|
| Unit and JVM UI tests (`scripts/run-unit-tests.sh`) | 52 passed |
| Device tests, Android 16 emulator (`scripts/run-ui-tests.sh`) | 15 passed |
| Device tests, Nothing Phone (2a), Android 17 | 12 passed (selection that doesn't lock the phone, cut Wi-Fi or add widgets) |
| Device tests, Android 10 emulator | 11 passed with the first 1.0.0 build; not repeated after the later changes |
| `scripts/device-conditions.sh`: calls, Doze, process death, permissions, rotation | 17 of 17 passed |
| `scripts/network-loss.sh`: stream cut and restored, minified staging build | Passed |
| Lint | 0 errors, 35 warnings |

Staging with the test feed: set `SONIVO_OSHOWORLD_FEED_URL=http://127.0.0.1:8787/feed`, `SONIVO_OSHOWORLD_MEDIA_URL=http://127.0.0.1:8787/` and `SONIVO_OSHOWORLD_DOWNLOADS_PERMITTED=true`, then `./gradlew :app:assembleStaging`. `network-loss.sh` also needs `UI`, a helper that taps by label; the one used here is not part of the project.

- `JourneyTest`: the critical journey with locked screen and notification, seeking, speed, media keys, queue, automatic advance, sleep timers, stream failure and recovery, download, search, playlists.
- `SystemTest`: Android Auto tree, search and voice request through a real `MediaBrowser`; offline mode with the network switched off; both widgets on the launcher.
- `ScreenTourTest`: opens the screens and saves pictures to `build/screenshots`.

**Not tested:** real Bluetooth or wired headphones, a car or head unit, live Osho World catalog, TalkBack by hand, battery use, long listening sessions, Android 8 and 9.

Never start a minified build while the emulator runs on a 16 GB computer.
