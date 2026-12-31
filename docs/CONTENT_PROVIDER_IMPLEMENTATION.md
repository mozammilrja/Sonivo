# How new content reaches Home

31 December 2026. Sources and their state: [PROVIDER_STATUS.md](PROVIDER_STATUS.md). Results: [CONTENT_DISCOVERY_TEST_REPORT.md](CONTENT_DISCOVERY_TEST_REPORT.md).

## Sections
A section appears only when a source delivered something for it.

| Section | Source | Rule |
|---|---|---|
| New releases | Internet Archive (labels) | Released in the last 180 days, newest first, at most two per artist. Dates in the future are ignored |
| New songs | From the new releases | First song of each album, up to 15 minutes |
| Popular new music | Internet Archive | Released in the last 180 days, most played first |
| New audiobooks | Internet Archive (LibriVox) | By the day they were added |
| Trending music | Audius, Jamendo | Only from sources with a chart of their own. Both are locked, so it doesn't appear today |
| Discover by language | Radio, YouTube, audiobooks | Languages with a page of their own |
| Recommended for you | This phone's history | Nothing is sent |
| Music videos | YouTube | After key and agreement |
| New episodes, podcasts | Feeds the listener added | There is no "popular podcasts": no chart may be used without a key |

## Flow
1. `AudioProvider.home()` returns titles with date, language, categories and, for charts, their order (`ProviderHome.order`).
2. `CatalogRepositoryImpl` merges all sources. New releases are sorted by date across sources; a chart keeps its places. Titles that are no longer new leave the list but stay in the catalogue.
3. Home reads the database only, so it also works offline.

## Refresh
| When | What happens |
|---|---|
| Home opens | Asks when the last answer is older than 6 hours; 10 minutes when a source had failed, doubled each time |
| Pulled down | Asks when older than 1 minute, or at once when a source had failed |
| A request gets no answer | Second try; a known address is used when the name lookup hangs |
| A shelf fails | Second try in the same run; the old titles stay |
| A source fails | The others are updated |

## Search
All sources at once, 12 seconds at most. Groups: songs, albums, artists, videos, podcasts, audiobooks, radio. Artists come from the titles that were found. Podcasts are found by name in Podcast Index; its results can be played without adding them. Each result names its source. YouTube has its own group and is asked only for submitted words. **Suggestions** come from what is stored on the phone: YouTube's API has none, and its unofficial address is forbidden.

## Diagnostics
Audio sources → Source diagnostics, in every build: state, configuration, last answer, success and error, number of results, permission. Stored in `source_report`. Errors are kinds such as "Timed out"; addresses, keys and search words are never stored there.

## Adding a source
Implement `AudioProvider`, list it in `OnlineProviders.kt` and `approved-sources.properties`, and give dates and `order` where the source has them. A source that needs a key returns `ProviderAccess.Blocked` without one.
