# Home

Home has sections, like a magazine. **A section only appears when it has content.** "For you" and "Podcasts" are always there; "Videos" whenever the build has a YouTube key.

| Section | Content, in this order | Source |
|---|---|---|
| **For you** | Cover story, recently played, recommended, popular in India (numbered), new releases, new songs, popular new music, albums, languages, videos in your languages, artists, new episodes, podcasts, audiobooks, radio, playlists of labels, latest videos | All |
| **Music** | New release, new releases, new songs, popular new music, albums, artists, all albums | Audio sources, without anything for meditation |
| **Videos** | Popular in India with a large number one, latest, a shelf per language, artists, playlists, popular in the USA, genres | YouTube |
| **Podcasts** | Continue, new episodes, your podcasts, talks in Hindi and English, add a podcast | Podcasts, talks |
| **Audiobooks** | Book of the day, continue, new audiobooks, Hindi, English, authors, all | Internet Archive |
| **Radio** | Station on the dial, all stations | Radio Browser |
| **Meditation** | Cover, meditations, tracks, calm albums | Audio sources |

## Where things come from
- **Cover story, album and book of the day:** picked by the date, first from the eight newest releases. Never invented, never a radio station.
- **Recommended:** counted from the history on this phone: same person, same kind, same language. Nothing is sent anywhere.
- **Numbers** only stand on lists that YouTube itself ranks.
- **New releases** are sorted by the date the source states. **Trending** appears only from a source with a chart of its own. How both work: [CONTENT_PROVIDER_IMPLEMENTATION.md](CONTENT_PROVIDER_IMPLEMENTATION.md).

## Languages
Eleven for videos: Hindi, Punjabi, English, Tamil, Telugu, Malayalam, Kannada, Bengali, Marathi, Bhojpuri, International. The first start asks which come first; "For you" shows up to four of them, or the first three without a choice. Audio sections offer the languages that exist there, from two on.

## Cost at YouTube
| Shelf | Calls |
|---|---|
| Popular in India, discover | 1 each |
| A language | 4 to 6: newest uploads of official channels, never a search |
| Artists | 1 |
| Playlists of labels | 4 |
| Latest videos | 0, from what is loaded |

"For you" costs about 25 units instead of 55 in 1.2.0. A shelf loads after 0.25 s in view, answers are kept for 12 hours, and a broken shelf leaves the others alone.

Channels are in `provider/youtube/.../Curated.kt`. 33 of 35 were compared with YouTube's public feeds on 31 December 2026. For the two Bhojpuri channels the feed didn't answer; id and name agree in YouTube's page title and at Social Blade. `scripts/youtube-check.sh` checks all of them with your key.

**To add a language:** one line each in `LanguageFilter` and `HomeSectionType`, and its channels and search in `Curated.kt`.
