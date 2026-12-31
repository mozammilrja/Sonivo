# Test report, version 1.2.0

31 December 2026, final code of the hybrid version. Every number is from this version; none is added to older reports.

| Check | Command | Result |
|---|---|---|
| Unit, database and UI tests | `scripts/run-unit-tests.sh` | 171 passed, 0 failed, 4 skipped (live checks) |
| Lint | `./gradlew :app:lintDebug` | 0 errors, 38 warnings |
| Phone, Android 17 | `SERIAL=… ALLOW_PHONE=1 scripts/run-ui-tests.sh …` | 36 of 43 tests run, 36 passed |
| Release build | `scripts/verify-release.sh` | Passes, unsigned; contains neither key nor YouTube pages |
| Real YouTube answers | `scripts/youtube-check.sh` | **Not run: no API key** |

- The phone tests ran in portions. After the last small changes (three more channels, clearing the player cache, a lint fix) only the video, search and Archive tests were repeated.
- `archiveFromSearchToBackground` failed once: it counted the script of YouTube's player as stored audio. The test was corrected and passed.
- Not run on the phone: `criticalJourney`, `lockScreenButtons`, `offlineShowsDownloads`, `networkLossInTheMiddleOfAStream`, `widgetsShowAndControlPlayback`, `equalizerAndLevellingReachTheAudioServer`, `fullSizeCatalogStaysFast`. They lock the phone, cut its connection, change its home screen or fill its database.
- An independent review found 24 points in the new code; all were fixed and most have a test.
