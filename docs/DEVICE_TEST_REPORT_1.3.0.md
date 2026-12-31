# Test on a real phone, version 1.3.0

31 December 2026, over wireless debugging.

| Device | |
|---|---|
| Phone | Nothing A142 |
| Android | 17 (API 37), build C5.0-261203-1127, security patch 1 November 2026 |
| Screen | 1084 × 2412, display size set to 375 dpi |
| Storage | 55 GB free of 108 GB |
| Network | Wi-Fi |
| Sound | Bluetooth headphones (A2DP) |
| Builds | Debug build of the final app code (SHA-256 `0010983a…`); minified staging build of the same code |

## Tests
**45 of 45 passed**, out of 51. Six were not run, because they lock the phone, cut its Wi-Fi, change its home screen or fill its database.

| Group | Passed | Not run |
|---|---|---|
| Every screen | 1 of 1 | |
| Playback, queue, crossfade, timer, downloads, search, playlists | 9 of 10 | Main journey with locked screen |
| Streaming errors, HLS, DASH, reconnecting | 12 of 12 | |
| Welcome, privacy, deletions, undo, large text, sections | 7 of 7 | |
| YouTube pages and real player, full screen, turning, leaving | 5 of 5 | |
| Archive, radio, podcast, broken source, log | 7 of 8 | Network loss |
| Android Auto browsing, notification, equalizer, log | 4 of 7 | Lock screen, offline, widgets |
| Large catalogue | 0 of 1 | Fills the database |

## Checked with commands
| Scenario | Result |
|---|---|
| Sound goes to Bluetooth headphones | PASS |
| Headset buttons: play, pause, toggle, next, previous | PASS. Sent as media commands, not pressed |
| Playback in the background | PASS |
| App process killed, then reopened | PASS. Queue and position kept |
| Six rotations while playing | PASS. One activity left, no leak |
| Update of the minified app from 1.1.0 to 1.3.0 | PASS. History, last station and position kept; no welcome page |
| Real audiobook in the minified app, also in the background | PASS |
| Crashes, "app isn't responding" | None |

## Performance
| | Debug build | Minified build |
|---|---|---|
| Cold start, median | 531 ms | **236 ms** |
| Slow frames while scrolling | 1.0 % | **0 %** |
| Memory (PSS) | 189 MB | **153 MB** |

The debug figures are from the build before the last fixes.

## Found here, and fixed
1. **The answer on the welcome page was lost.** The page closed before the languages were stored. It failed every time on the phone and never on an emulator. A search for the same pattern found more: "Undo" did nothing after leaving a page, and adding a podcast stopped silently.
2. One test expected a list within five seconds and failed once; it passed in every later run.

## Not tested
| Scenario | Why |
|---|---|
| Locked screen, its buttons, screen off for longer | The phone has a PIN; only the owner can unlock it |
| Offline, network loss | Would end the wireless connection; needs the USB cable |
| Incoming call, unplugging or switching off headphones | Needs the owner |
| Battery use, hours of listening, sound quality, TalkBack, car, mobile data | Not done |
| The signed release | There is no key |

Afterwards the app's data and the phone's settings were restored; the checksum of the database is the same as before.

![Welcome, privacy, policy, settings](screenshots/phone-1.3.0/overview.webp)
