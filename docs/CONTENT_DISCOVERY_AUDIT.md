# Why no new songs and videos appeared

31 December 2026, version 1.3.0, commit `a9fbe6f`. Causes first, then every point that was checked.

## Causes
| # | Cause | Evidence | Now |
|---|---|---|---|
| 1 | **The debug app showed only its built-in sample.** Real sources started switched off there | On the owner's phone, all 16 titles on Home came from the sample, none from a source | Debug builds start with the real sources; the sample is for tests |
| 2 | **There was no YouTube key**, and the app hid that | No `SONIVO_YOUTUBE_API_KEY` on this computer; the video section was simply missing | A clear message on Home, under Videos and under Audio sources. **Videos still need the owner's key** |
| 3 | **The Internet Archive was asked for the most downloaded titles of all time.** The same old ones came every day | `sort[]=downloads desc` was the only order in the code. The Archive received new music the same day | Its own lists of new releases |
| 4 | **Dates were thrown away.** No album had one, so nothing could be sorted by "new" | No date in the `series` table | Stored since database version 5 |
| 5 | **A document said that the Archive has no new releases.** That was wrong | `HOME_CATALOGUE.md` | Corrected |
| 6 | **Releases contain podcasts only**, so a new installation is empty | `approved-sources.properties` | Unchanged: the owner decides ([status](PROVIDER_STATUS.md)) |

## Checked
| Question | Finding |
|---|---|
| Providers disabled? | Yes: causes 1 and 6 |
| API keys missing? | Yes: YouTube, Jamendo |
| Requests fail? | Sometimes. A lost name lookup cost a whole shelf until the next day. Failed shelves now get a second try, and known addresses are remembered |
| Results discarded? | Languages other than Hindi and English were stored as "none". All ten are known now |
| Stored data too old? | Refreshed once a day, and only when the app started. Now also when Home opens after six hours, or after ten minutes when a source had failed |
| Home hardcoded? | No, but the sample looked like it |
| Language filters hide results? | Not for these sources. Tamil, Punjabi and others had no page at all; now they have one |
| Do releases differ? | Yes, on purpose: cause 6 |
| Different data for Search and Home? | No, the same sources |

## What no code can fix
- **Current commercial hits as audio** need licences from labels. No free source has them.
- **New music in Indian languages** hardly exists in licensed sources: the Archive's label collection states none of these languages for any title. YouTube videos and radio are the way.
- **Trending:** the Archive's weekly counts seem to have stopped around 18 November 2026 and show 13-year-old albums on top. Sonivo doesn't call that "trending".
