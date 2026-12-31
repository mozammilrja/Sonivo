# Rights review, version 1.3.0

31 December 2026. A technical review, not legal advice. Evidence and open requests: [RIGHTS_REGISTER.md](RIGHTS_REGISTER.md).

**No audio source has written permission today**, so none is classed as "Approved".

## Decisions for the owner
1. **The name.** An Android music player called ["Sonivo：Music Player"](https://play.google.com/store/apps/details?id=com.sonicflow.musicpure.pro) is on Google Play with more than 100,000 downloads. It is the same kind of app. See below.
2. **Podcasts.** Confirm in the register that they may be the release's source, or set `podcast=no`.
3. **The logo.** Confirm where it comes from.

## Sources
| Source | Class | Offered in the release | Reason |
|---|---|---|---|
| Podcasts by address | **Permission pending** | Yes | Feeds are published for podcast apps, but no publisher has agreed in writing and the owner hasn't confirmed. After that: "Approved with restrictions", as the owner's decision |
| Internet Archive, audiobooks | **Permission pending** | No | LibriVox calls its recordings public domain in the USA; the Archive as host hasn't confirmed |
| Internet Archive, netlabel music | **Permission pending** | No | Creative Commons, chosen by the uploader; often non-commercial |
| Radio Browser | **Not approved** | No | The directory is free; no station has agreed |
| Jamendo | **Licence pending** | No | Registration and answers missing; every track needs a link to its page |
| Osho World | **Not approved** | No | No permission, and another foundation claims the rights |
| YouTube | **Licence pending** | No | Google's API terms not accepted yet, no key |
| Spotify, YouTube Music, Apple Music | **Not implemented** | No | Their terms don't fit the app as designed |

The code of the blocked sources is inside the release, but can't be switched on: the list is fixed when the app is built.

## Details
| | Podcasts | Archive | Radio | Jamendo | YouTube |
|---|---|---|---|---|---|
| Playback | Publisher's address, direct | archive.org, direct | Station's stream | Address from the API | YouTube's own player |
| Artwork | From the feed, no licence stated | Item picture, rights not stated | Station logo | From the API | From YouTube, never stored on disk |
| Attribution in the app | Source, copyright line, page | Source, licence, page | Station, directory | Album page only | Named, with terms |
| Audio stored on the phone | No | No | No | No | No |
| Download | No | No | No | No | No |
| Redistribution | No | Depends on the licence | No | Depends on the licence | No |
| Commercial use | Not granted | LibriVox yes, NC licences no | Unknown | No | Conditions |

**Downloads:** no real source permits one in the code. The downloader asks the source again and refuses before the first byte (`DataTest`, "streaming only sources are refused"). The build switch for Osho World is now off in every release.

**Corrected in this version:** a feed's "©" line was shown as "Licence". It now says "Copyright".

## Brand and material
| Item | Class |
|---|---|
| Name "Sonivo" | **Not approved.** See below |
| Logo, launcher and store icon | **Permission pending.** Cut from the first design export |
| Newsreader, Hanken Grotesk, Noto Devanagari | **Approved.** SIL OFL 1.1, texts in the app |
| Material Symbols | **Approved.** Apache 2.0 |
| 230 libraries | **Approved.** 228 Apache 2.0, 2 BSD 3-Clause |
| Public Suffix List | **Approved with restrictions.** MPL 2.0, source named |
| Store pictures | **Approved with restrictions.** Demo content made for them; the name and logo are open |
| Portrait and artwork of the first design | **Not approved.** Not in the app, still in the public repository |

## The name
Found with a web search for the bare word; **no trademark register has been searched**. On Android: the player above. Elsewhere: two music players for iPhone, and services for transcription, dictation, AI mastering and room acoustics under sonivo.ai, sonivo.app, sonivoaudio.com and sonivo.io.

What to do before publishing:
1. Search "Sonivo" and similar spellings in [TMview](https://www.tmdn.org/tmview/), [IP India](https://tmrsearch.ipindia.gov.in/), [USPTO](https://tmsearch.uspto.gov/) and [WIPO](https://branddb.wipo.int/), classes 9, 38, 41 and 42.
2. Ask a trademark lawyer, or choose another name. Before the first release a change is cheap; the package name can't be changed afterwards.

## Not checked
The Internet Archive's current terms (the page didn't load as text), terms of single podcast publishers, station and trademark registers, and the origin of the logo.
