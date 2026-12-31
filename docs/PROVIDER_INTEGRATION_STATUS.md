# Provider status, 31 December 2026

"Works" is technical. Only podcasts are in a release: [RIGHTS_REGISTER.md](RIGHTS_REGISTER.md).

| Source | State | Default | Verified with real answers |
|---|---|---|---|
| Internet Archive (LibriVox audiobooks, netlabel music) | **Works** | On | Home, search, categories, streams |
| Podcasts (RSS, Atom) | **Works** | On, empty | One feed: NPR Planet Money, 355 episodes |
| Internet radio (Radio Browser) | **Works** | Off, asks first | Hindi stations; 6 of 6 checked delivered sound |
| Jamendo | Built, **blocked** | Off | No: only against a test server |
| Osho World | Built, **blocked** | Off | No |
| YouTube (videos, official API and player) | Built, **waits for an API key** | Off, asks first | Player: yes. Search and shelves: only against a test server. [Details](YOUTUBE_INTEGRATION.md) |
| Spotify, YouTube Music, Apple Music | Not planned | | No permitted way for an app like this |

## Registration and limits
| Source | Needs | Limits |
|---|---|---|
| Internet Archive | Nothing | None published for these requests. Catalogue requests are limited to two a second; covers and audio load separately |
| Podcasts | Nothing | Feeds are re-read at most every ten minutes |
| Radio Browser | Nothing; asks for a clear app name and reported starts, both done | None published; volunteer servers, "without guarantee to work" |
| YouTube Data API | Google Cloud project and key in `SONIVO_YOUTUBE_API_KEY` | 100 searches and 10,000 other units a day, for all users together |
| Jamendo | Client id from devportal.jamendo.com in `SONIVO_JAMENDO_CLIENT_ID` | Not published in the terms |

**Jamendo, open questions to ask licensing@jamendo.com:** does a free app without ads count as non-commercial; may the client id be inside a public, open-source app (credentials must stay secret, and an id in an APK can be read)?

## Known gaps
- **No source for commercial songs as background audio.** Hits play as YouTube videos on screen; streaming them as audio needs licences from labels or a partner.
- LibriVox has only **two** Hindi audiobooks. Hindi listeners mostly depend on radio and podcasts.
- The Archive's pictures are sometimes scans or waveforms, or missing.
- Podcasts have no search directory: listeners paste an address.
- HLS was tested with real stations, DASH only with a local server. 90 of 368 secure Hindi stations use HLS.
- Many stations have no secure address and are therefore not listed.
