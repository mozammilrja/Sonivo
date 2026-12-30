# Audio source integration

## Osho World: inspected 30 December 2026
| Question | Finding |
|---|---|
| Public API | None documented. The site embeds JSON in its pages (series lists, track lists) |
| Catalog size shown by the site | 160 Hindi and 175 English series |
| Streams | One MP3 checked: HTTP 200/206, range requests work, 64 kbps, decodes with ffprobe |
| robots.txt | Allows crawling except account, cart, address and orders |
| Terms | **No licence for apps, streaming or redistribution. Even linking to the site needs prior written consent.** The audio page speaks of "listening and free download" for visitors |

**Consequence:** the app does not scrape the site, and no build contains a feed address. `OshoWorldProvider` is complete and tested against a local server, and is switched on by configuration once the Osho World Foundation (or another rights holder) agrees.

## Switching it on
Set in `~/.gradle/gradle.properties` or the environment, never in the repository:

| Key | Meaning |
|---|---|
| `SONIVO_OSHOWORLD_FEED_URL` | Base address of the authorised feed |
| `SONIVO_OSHOWORLD_MEDIA_URL` | Host of audio and pictures (default `https://oshoworld.com/`); other hosts are refused |
| `SONIVO_OSHOWORLD_TOKEN` | Optional bearer token. It ends up inside the APK, so use a revocable, low-privilege one |
| `SONIVO_OSHOWORLD_DOWNLOADS_PERMITTED` | `true` only if offline use is agreed. Then also delete `app/src/release/AndroidManifest.xml` and declare the data sync service in Play Console |

A release ignores all of these until `oshoworld=yes` is set in `app/approved-sources.properties`.

Expected requests: `audio/series-home/{hindi|english}?page=n`, `audio/series/{slug}?page=n`, `audio/item/{slug}`. The shapes are those of the site's own JSON; `scripts/fixture-feed.py` is a runnable example. The feed has discourses only: music, meditation and transcripts need another source.

## Adding a provider
See [UNIVERSAL_STREAMING_ARCHITECTURE.md](UNIVERSAL_STREAMING_ARCHITECTURE.md).
