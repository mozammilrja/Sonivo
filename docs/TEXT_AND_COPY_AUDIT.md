# Text and copy audit, version 1.3.0

31 December 2026. All words of the pages, sheets, dialogs, notifications, widgets and Android Auto.

**Result:** 548 texts, 53 names and 13 counted words are now Android resources. Before, they stood in the code. What is still in the code is listed at the end.

## Vocabulary
| Use | Not |
|---|---|
| Liked | Favourites, liked songs |
| Downloads | Offline (as a name) |
| Library | Your Library |
| Saved videos | Saved |
| Categories | Browse all |
| Similar | More like this |
| Transcript | Text |
| Audio sources | Audio Sources, providers |
| Try again, Try all again | Retry, Retry all |
| Show more | More, load more |
| New playlist | Create playlist |

**Style:** British spelling (catalogue, licence as a noun, equaliser, normalise). Sentence case, also for categories. Counts in lower case with correct plurals: "1 track", "3 tracks". Durations: "3 h 3 min".

## Found and fixed
| Severity | Problem | Now |
|---|---|---|
| High | "Popular" above titles that nobody ranks | "Start listening", "To discover", "Tracks to discover", "In Hindi", "In English". "Popular" is left only for YouTube's own chart |
| High | The empty Music page sent people to Videos, also in versions without videos | Names only what the version has |
| Medium | "Encrypted backup" promised on every phone | "Encrypted where your Android version supports it" |
| Medium | One thing with several names: Offline and Downloads, More like this and Similar | One name each |
| Medium | Texts in the code, so they could not be translated | Resources |
| Medium | "Catalogue up to date" also after a failed update or without any source | "Catalogue synced", or "No audio source" |
| Low | A fault of the server was blamed on the listener's network | "The server or the network had a problem. Try again." |
| Low | "Albums and series" above radio stations or audiobooks of a person | "Titles" |
| Low | American and British spelling mixed | British |
| Low | Capitals mixed: "Hindi Discourses", "Audio Sources" | Sentence case |
| Low | Equaliser values without units | With Hz, kHz and dB |

**The meaning of legal and technical statements was not changed.** YouTube's terms, licences and the status of sources say what they said before. No source is described as available that is off or not approved.

## Automatic check
`python3 -I scripts/check-texts.py` fails when a page contains words in the code or a resource breaks the vocabulary. It runs in CI. Result: passed, 34 files. A second review showed gaps in the first version of this check (texts after `else`, counted words, the playback service); they are closed.

## Remaining
| Severity | What | Why |
|---|---|---|
| Medium | Names and error messages of the source layer (`core:model`, `core:network`, `provider:*`, `CatalogRepositoryImpl`) are in the code | These modules know nothing of Android. A translation needs codes in place of sentences first |
| Low | A playlist saved without a name is called "My playlist" from the code | Same layer |
| Low | "Hindi Discourses" can stay until the catalogue is refreshed | It is stored on the phone |
| Low | The order of day and month follows the language of the phone | Intended |
| Low | Sonivo is in English only | No translation was asked for |
