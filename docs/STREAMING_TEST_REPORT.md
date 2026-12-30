# Earlier evidence: streaming tests of commit 278d633

Kept unchanged as a record, apart from the corrections below. Current results: [TEST_REPORT_1.1.0.md](TEST_REPORT_1.1.0.md).

**Corrections:** of the "87 automated tests" 84 ran, 3 live checks were skipped. The radio test only required one station. "One source among several" ran without a failing source. "Renewed addresses" was a unit test, not a player test.

Real servers, no test doubles, unless noted. Virtual devices only.

| Check | Android 16 | Android 10 |
|---|---|---|
| Search "sherlock holmes" → audiobook → plays, seeks, next chapter, background | Passed | Passed |
| Music album with licence, no local file | Passed | Passed |
| Podcast added by address → plays | Passed | Passed |
| Live Hindi radio, two stations | Passed | Passed |
| Categories load further pages | Passed | Passed |
| One source among several | Passed | Passed |
| Network cut mid-stream, resumes at the same place | Passed | Not run (a flaw in the test, fixed afterwards) |
| Earlier device tests (sample catalog) | 18 of 18 | 14 of 14 selected |
| Separate intruder app | 3 of 3 | Not repeated |

- **Production build** (minified, signed with a test key) on Android 16: real catalog, search "gita", playback, background and restart worked; no crash; its log contained no addresses or search words. With the network off it played on from memory for more than 90 seconds.
- **87 automated tests:** contract, broken and slow sources, licences, hostile feeds, unsafe addresses and redirects, web pages instead of audio, renewed addresses, database upgrade. `scripts/live-check.sh` repeats the checks of the real sources.
- **Found and fixed:** none of the old screens could tell sources apart, and full streams were kept in a 256 MB disk cache, which this version no longer does.

**Not tested:** the Nothing Phone with this version, real headphones, real calls, mobile data, HLS and DASH with real streams, long sessions.
