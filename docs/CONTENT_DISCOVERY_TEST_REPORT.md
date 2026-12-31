# Test report: new songs and videos

31 December 2026, on the owner's phone (Android 17) and with real answers unless something else is stated.

**New songs work. Videos are not verified:** the YouTube key is missing.

## What was asked
| Question | Result | Evidence |
|---|---|---|
| Fresh songs appear | **PASS** | 24 new releases, 0 to 7 days old; the newest from the day of the test |
| Fresh videos appear | **NOT TESTED** | No key. Without one, the app says so |
| Search returns real results | **PASS** for audio | Audiobooks from the Internet Archive, podcasts by name, stations |
| Language filters | **PASS** | Stations for all ten languages, from 5 in Bhojpuri to 30 on the first page of others. Audio by language exists mainly as radio |
| Playback | **PASS** | A new song, an audiobook, a podcast found by name, a Tamil and other live stations. Videos only with Google's sample |
| Refresh brings new results | **PASS** | A second refresh loads again, within a minute it doesn't. That a title is new since the last refresh was checked with prepared answers |
| A failing source doesn't break Home | **PASS** | One source broken on purpose; the others stay |
| Empty pages say why | **PASS** | Missing key, missing registration and "couldn't be reached" are named |
| Release like debug | **No, on purpose** | Same code, but releases contain podcasts by address only until the owner approves more. The minified app wasn't run on the phone |

## Results
| Check | Result |
|---|---|
| Unit tests | 213, none failed, 7 live checks skipped |
| Lint | 0 errors, 42 warnings, as before |
| Every page in both themes, touch areas | 2 of 2 |
| Playback, queue, downloads, search, gestures, Android Auto, notification | 14 of 14 |
| Streaming errors, YouTube pages with prepared answers, welcome, privacy, large text | 23 of 23 |
| Real sources, one by one | 12 of 12; several needed more than one try, see below |
| Release build | Passes `verify-release.sh`, unsigned |

The groups with 2, 14 and 23 tests ran on commit `8bb6cf8`. After it, only the time limit for podcasts changed (15 to 30 seconds).

| Real source | Tries until it passed |
|---|---|
| New releases, new songs, playing one, no second download | 1 |
| Stations by language, a Tamil one plays | 1 |
| Diagnostics name the reason | 1 |
| Archive: search, play, seek, next chapter, background | 10. The failures came from the test: it took a large cover for stored audio |
| Archive: music with licence; further pages; Home with real content | 1 each |
| One broken source | 4. Three failures came from the test, which didn't switch the new default sources off |
| Live radio | 5. Three for the same reason, one at its time limit |
| Podcast found by name | 7. "Name not found" |
| Podcast by address | 3, later 3 again. "Couldn't be reached" |
| Nothing private in the log | 2 |

## The network that evening
Name lookups took up to 15 seconds or got lost, on the phone and on the computer. That explains most failed first tries. It also led to improvements: requests without an answer get a second try, known addresses are remembered, and lists load side by side.

## Not tested
- Everything that needs the YouTube key: search, music chart, languages, uploads.
- Audius and Jamendo with their real services in the app.
- Android 10 to 16 with this code, and tests that lock the phone or cut its network.
