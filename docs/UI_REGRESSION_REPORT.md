# Regression report after the interface audit, version 1.3.0

31 December 2026. What was tested after the changes of the [interface audit](UI_CONSISTENCY_AUDIT.md), and on which state of the code.

## On the computer, final code
| Check | Result |
|---|---|
| Unit, database and interface tests | 195 passed, 0 failed, 4 skipped (live checks) |
| Tabs and languages at 320, 360, 480 and 740 dp, text at 100, 130 and 200 % | 7 of 7, part of the line above |
| Lint | 0 errors, 42 warnings, none must be fixed |
| Words only in resources, one vocabulary | Passed, 34 files |

## Real phone, Android 17
**46 of 46 passed**, out of 52. Some of the tests with real services needed more than one try, see below.

| Group | Passed | App code |
|---|---|---|
| Every page in both themes, touch areas, names | 2 of 2 | Final |
| Welcome, privacy, deletions, undo, large text, real content | 7 of 7 | Final |
| Archive, radio, podcast, broken source, log | 7 of 7 | Final |
| Playback, queue, crossfade, timer, downloads, search, playlists | 9 of 9 | Two on the final code, seven just before the last fix of the language tiles |
| Android Auto browsing, notification, equaliser, log | 4 of 4 | Just before that fix |
| Streaming errors, HLS, DASH, reconnecting | 12 of 12 | Just before that fix |
| YouTube pages and real player | 5 of 5 | Just before that fix |

**Real services were hard to reach that evening.** Names took up to 15 seconds to resolve and archive.org timed out on the computer too. These tests failed first and passed later without a change to the app:

| Test | Failed | Then |
|---|---|---|
| Sections with real content | 2 times, "Couldn't reach the audio sources" | Passed |
| Archive audiobook from search to background | 2 times | Passed |
| All seven online tests in one run | First run: 3 of 7 failed, two of the names were not kept. Second run: stopped at its time limit | Each passed alone |
| Live radio, alone | 1 time, time limit | Passed |
| Podcast by address, alone | 3 times | Passed. The test could wait forever and hid the reason; it now has a limit and a clean start |

What the app said in these cases was right: it named the sources as unreachable and offered to try again.

Not run, because they lock the phone, cut its Wi-Fi, change its home screen or fill its database: main journey with locked screen, lock screen buttons, offline, widgets, network loss, large catalogue.

Seen by chance: Bluetooth headphones switched off during a test. Playback paused, and the output changed to "This phone".

## Emulator inside T3 Code, Android 16
These runs are **from before** the last changes: new tabs and language tiles, and the fixes of the review. They were not repeated, because the emulator was closed.

| Group | Passed |
|---|---|
| Every page in both themes, at four sizes | 4 of 4 runs |
| Screens, main journey with locked screen, playback, downloads, search | 11 of 11 |
| Android Auto, lock screen, notification, offline, widgets | 7 of 7 |
| Streaming | 12 of 12 |
| YouTube pages and player | 5 of 5, dark and light |
| Welcome, privacy, deletions, sections | 7 of 7, dark and light |
| Archive, radio, podcast, network loss | 8 of 8, dark and light |
| Large catalogue | 1 of 1 |

## Caused by the redesign, found and fixed
| Found by | Fault |
|---|---|
| Review | The play button had no name for TalkBack while loading |
| Review | The transcript ran under the navigation bar when the phone was turned |
| Review | On small screens, the error in the player cut off its own button |
| Review | A queue started from Liked before the update was not recognised |
| Review | "Downloaded" was read aloud as "Downloads" |
| Review | "Catalogue up to date" also after a failed update |
| Test at 130 and 200 % | The letters on the language tiles turned into dots |
| Lint | Four new warnings, among them a text that replaced one of Compose's own |

The review read the changes in four parts: behaviour, texts, layout, accessibility. A second reader checked each finding in the code. All of them are fixed.

## Not tested
- Android 10 to 15 with this code. The [test report](TEST_REPORT_1.3.0.md) has the results of an earlier state. Android 13 has no complete system image here.
- The minified release build with this code.
- TalkBack by hand, a car, a call, mobile data.
