# Device QA

30 December 2026. **Phone:** Nothing Phone (2a), Android 17, installed by USB and Wi-Fi ADB, debug build with the sample catalog. **Emulator:** Android 16. The phone ran an app version from the same day; the last two fixes (restored downloads, no-source text) and the final build's tests ran on the emulator, as the owner asked to use the virtual device from then on.

PASS needs evidence from that device. NOT TESTED means exactly that.

| Area | Phone | Emulator | Evidence |
|---|---|---|---|
| First launch, Home, navigation | PASS | PASS | `ScreenTourTest`, install script |
| Search, suggestions | PASS | PASS | `searchLikeAndPlaylist` |
| Search history | PASS | PASS | Tour (shown on the search page) |
| Categories, series, album, artist | PASS | PASS | Tour |
| Library, liked, history | PASS | PASS | Tour |
| Playlist creation and editing | PASS | PASS | `searchLikeAndPlaylist` |
| Downloads | PASS | PASS | `downloadsPlayWithoutTheProvider` |
| Offline mode | NOT TESTED | PASS | Would have cut the phone's Wi-Fi |
| Settings, light and dark theme | PASS | PASS | Tour |
| Switching catalog languages | NOT TESTED | NOT TESTED | JVM tests only |
| Play, pause, seek, previous, next, speed | PASS | PASS | `seekSpeedAndTransport` |
| Sleep timer, queue, automatic advance | PASS | PASS | `sleepTimers`, `queueAndAutomaticAdvance` |
| Overlapping crossfade | PASS | PASS | Both players active; **not judged by ear** |
| Background playback | PASS | PASS | Phone: 2.5 minutes |
| Playback with the screen locked | NOT TESTED | PASS | `criticalJourney` |
| Buttons on the lock screen | NOT TESTED | NOT TESTED | Media commands with the screen off work on the emulator |
| Notification controls | NOT TESTED | PASS | `criticalJourney` |
| Audio focus, incoming call | NOT TESTED | PASS | `device-conditions.sh`, simulated call |
| Bluetooth connect and disconnect | NOT TESTED | BLOCKED | Needs headphones |
| Wired headset connect and disconnect | NOT TESTED | BLOCKED | Needs a headset |
| Headset commands | PASS | PASS | Simulated media commands, no real headset |
| Stream cut and recovery | NOT TESTED | PASS | `network-loss.sh`: resumed at the same position |
| Stream error and retry | PASS | PASS | `brokenStreamShowsErrorAndRecovers` |
| Process death and restore | NOT TESTED | PASS | `device-conditions.sh` |
| Widgets and refresh | NOT TESTED | PASS | `widgetsShowAndControlPlayback` |
| Landscape player, rotation | PASS | PASS | Tour; ten rotations on the emulator |
| Android Auto | PASS (browser client) | PASS (browser client) | BLOCKED for a real car or head unit |
| Audio output selection | NOT TESTED | BLOCKED | Only the speaker was available |
| Equalizer, volume levelling | PASS | PASS | Active in Android's audio server; **not judged by ear** |
| Battery restrictions, Doze | NOT TESTED | PASS | `device-conditions.sh` |
| Notification permission refused | NOT TESTED | PASS | `device-conditions.sh` |
| Text at 200 % | NOT TESTED | PASS | Home only, by eye |

## Ten minutes with your phone and headphones
1. Play, connect Bluetooth headphones: sound moves over. Switch them off: playback pauses.
2. Same with a wired headset. Use its buttons.
3. Player → output row: choose speaker, then headphones.
4. Settings → Equalizer: switch presets while playing. Settings → Playback: 6 s crossfade with an album.
5. Lock the phone and use the lock-screen buttons. Take a call.
6. Long-press the home screen → Widgets → Sonivo Dev.
