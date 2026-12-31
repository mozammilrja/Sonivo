# Provider status, 31 December 2026

"Works" is technical. Only podcasts are in a release: [RIGHTS_REGISTER.md](RIGHTS_REGISTER.md). The app shows the live state under Audio sources → Source diagnostics.

| Source | State | Default | New content | Verified with real answers |
|---|---|---|---|---|
| Internet Archive (labels, LibriVox) | **Works** | On | New releases and audiobooks every day | Home, search, streams |
| Podcasts (RSS, Atom) | **Works** | On, empty | New episodes | One feed: NPR Planet Money |
| Podcast directory (Podcast Index) | **Works** | On | Podcasts by name | Search and playback |
| Internet radio (Radio Browser) | **Works** | Off, asks first | Live | Stations in all ten languages |
| YouTube (videos) | Built, **waits for an API key** | Off, asks first | Newest uploads, music chart | Player only. [Details](YOUTUBE_INTEGRATION.md) |
| Audius | Built, **locked** | Off | New and trending songs | The service answers; the app's source ran against a test server |
| Jamendo | Built, **locked** | Off | New and trending albums | No |
| Osho World | Built, **locked** | Off | | No |

**None of them has commercial hits as audio.** They play as YouTube videos on the screen.

## What the terms say
Checked at the source on 31 December 2026; a second reader checked YouTube and Audius.

| Source | Finding | To do for the owner |
|---|---|---|
| Internet Archive | Material with a Creative Commons licence may be used under that licence. No permission or registration for apps is mentioned. But the [terms](https://archive.org/about/terms) also say "scholarship and research purposes only" | Decide on `archive=yes`; a written answer from info@archive.org would remove the doubt |
| Podcast directory | The [terms](https://raw.githubusercontent.com/Podcastindex-org/terms-of-service/HEAD/v2.0/tos_v2.0.html) allow apps to search for single questions, without a key and under their own name. Its charts need a key that must not be inside an app | Decide on `directory=yes`; it receives search words, so the privacy policy and Data Safety change |
| YouTube | Search and lists need a key. 100 searches a day for all users, separate from 10,000 other units. No search suggestions in the API. Undocumented addresses are forbidden | [Create the key](YOUTUBE_INTEGRATION.md) |
| Audius | Its [Open Music License](https://openaudiofoundation.org/open-music-license.pdf) lets music players stream. **The API terms could not be read:** the site refuses automatic readers. Many uploads look like copies of other people's songs | Read [the API terms](https://audius.co/legal/api-terms), then create a key (`SONIVO_AUDIUS_API_KEY`) |
| Jamendo | Free for non-commercial use, 35,000 requests a month. The client id must not be disclosed, which an app can't guarantee | Ask api@jamendo.com whether it may be inside a public app |

Sonivo shows only verified Audius artists, and nothing sold, restricted, marked "All rights reserved" or named as a remix. That is a sieve, not a proof of rights.

## Looked at and not used
| Source | Why |
|---|---|
| Wikimedia Commons | Allowed, with real Indian recordings, but few, old and mostly folk. No new releases |
| open.audio (Funkwhale) | Fresh music, but no terms for apps; 45 of the 50 newest titles state no licence |
| ccMixter | Its audio files refuse other apps |
| Free Music Archive | Forbids links to its files; no API any more |
| SoundCloud | Paid registration; forbids players with several sources |
| Openverse | A search over other sites; 10 anonymous searches a day |
| Other collections of the Archive | Anyone can state any licence there |
| Spotify, YouTube Music, Apple Music | No permitted way for an app like this |

## Known gaps
- Hindi audiobooks at LibriVox: two.
- Radio: from 5 stations in Bhojpuri to over 370 in Hindi with a secure address.
- "Popular podcasts" has no permitted source without a key. Apple's lists serve to promote its own shop.
- The Archive's pictures are sometimes scans, waveforms or missing.
