# Rights register, version 1.3.0

31 December 2026. A technical record, not legal advice. **Free access is not treated as permission.** `app/approved-sources.properties` decides what a release contains; `scripts/verify-release.sh` compares it with the built app.

## Audio sources
| Source | Evidence | Written permission | In a release | To approve it |
|---|---|---|---|---|
| Podcasts by address (RSS, Atom) | The listener enters the address; none is preset. Publishers offer feeds for podcast apps, and audio streams from their server | None, from anyone | **Yes, pending the owner's confirmation** | Owner accepts that each publisher's terms apply. Set `podcast=no` to leave it out |
| Podcast directory (Podcast Index) | [Terms](https://raw.githubusercontent.com/Podcastindex-org/terms-of-service/HEAD/v2.0/tos_v2.0.html): free for any purpose, single questions, own name as User-Agent. Audio comes from the publishers | Not needed by its terms | No | Privacy policy and Data Safety: search words leave the phone |
| Internet Archive, LibriVox audiobooks | LibriVox states that recordings are [public domain in the USA](https://librivox.org/pages/public-domain/) | **Missing**, from the Archive as host | No | Archive confirms streaming by a public app; check countries outside the USA |
| Internet Archive, netlabel music | Creative Commons, stated by the uploader; often NC and ND. The Archive's [terms](https://archive.org/about/terms) refer to that licence, but also say "scholarship and research purposes only" | **Missing** | No | As above. The app has to stay free and without ads |
| Radio Browser stations | The [directory](https://docs.radio-browser.info/) may be used freely. It says nothing about the stations | **Missing**, from the stations | No | Permission per station, or an agreed list |
| Audius | [Open Music License](https://openaudiofoundation.org/open-music-license.pdf) for music players. Uploads aren't checked for rights | **Missing**; API terms unread | No, locked without a key | Owner reads and accepts the API terms, own key |
| Jamendo | [API terms](https://devportal.jamendo.com/api_terms_of_use): free for non-commercial use | **Missing**; not registered | No | Registration, and their answer about public open-source apps |
| Osho World | Its terms require written consent. Osho International Foundation also claims the rights | **Missing, disputed** | No | See [AUDIO_PROVIDER_STATUS.md](AUDIO_PROVIDER_STATUS.md) |
| YouTube videos | Official Data API and embedded player; owners decide per video whether it may be embedded. The video stays at YouTube | Google's API terms, **to be accepted by the owner** | No, until `youtube=yes` | API project and key, privacy policy online, YouTube logo file, larger search quota ([steps](YOUTUBE_INTEGRATION.md)) |
| Spotify, YouTube Music, Apple Music | No permitted way for this kind of app | | Not built | |

## Everything else in a release
| Item | State |
|---|---|
| Name "Sonivo" | **Open.** No trademark search has been done |
| Logo and launcher icon | **Open.** From the design export; the owner has to confirm where they come from |
| Portrait and artwork of the design | Uncleared, therefore not in the release and not in the store pictures |
| Newsreader, Hanken Grotesk, Noto Sans and Noto Serif Devanagari | SIL OFL 1.1; the texts are in the app |
| Material Symbols | Apache 2.0 |
| 230 libraries | 228 Apache 2.0, 2 BSD 3-Clause, from their own metadata. OkHttp contains Mozilla's Public Suffix List (MPL 2.0). All named in the app |
| Test tones | Made for this project; debug builds only |

The public repository still contains the uncleared pictures (`provider/mock`, `docs/screenshots`), by the owner's decision of 30 December 2026.

## Record of approvals
| Date | Source | Who confirmed | Scope: countries, period, streaming or download | Where the document is kept |
|---|---|---|---|---|
| | | | | |

## Text for the Internet Archive (info@archive.org)
> I maintain a free, open-source Android player without ads or accounts. I would like it to search and stream LibriVox audiobooks and Creative Commons netlabel music directly from archive.org, showing title, licence, credit and a link to the item page. Catalogue requests are limited to two a second; covers and audio load separately. Nothing is stored permanently or redistributed. Does the Internet Archive permit this for a publicly distributed app, and which conditions or limits apply?
