# Home

| # | Section | Source | Calls |
|---|---|---|---|
| 1-4 | Brand, profile, greeting, search | App | |
| 5 | Languages and genres (stay in view) | App | 0 |
| 6 | Quick picks | Audio sources | 0 |
| 7 | Popular music videos in India | YouTube `mostPopular`, music, India | 1 |
| 8-16 | Hindi, Punjabi, English, Tamil, Telugu, Malayalam, Kannada, Bengali, Marathi | Newest uploads of official label channels | 4 to 6 each |
| 17 | International | The same | 4 to 6 |
| 18 | Artists | Official artist channels | 1 |
| 19 | Language and genre cards, "Discover music videos" (popular in the USA) | YouTube | 1; a genre card searches when opened |
| 20 | Latest releases | The newest of what the shelves already hold | 0 |
| 21 | Spoken word, music, podcasts | Audio sources | 0 |
| 22 | Live radio | Audio sources | 0 |
| 23 | Recently played | This device, audio only | 0 |

English comes after Punjabi, as in the specification. Sections 7 to 20 exist only with an API key and after the listener agreed. A section without content has no heading.

## How a shelf behaves
- It loads after 0.25 s in view, so flinging past costs nothing.
- It has its own skeleton, error with retry, and "Show more". A broken shelf leaves the others alone.
- A chosen language cancels requests of shelves that disappear. Going back asks nothing again.
- Pulling the page down refreshes. After a lost connection, failed shelves load again by themselves.
- Turning Hindi or English off under Appearance hides their shelves too.

## Languages
The channels are in `provider/youtube/.../Curated.kt`. Labels publish in several languages, so a video is left out when its uploader states another one. Shorts, live streams, other categories and videos that can't be embedded are left out as well.

**To add a language:** one line each in `LanguageFilter`, `HomeSectionType`, `HomeFilter`, and its channels and search in `Curated.kt`. A test checks that nothing is missing.

The channels were chosen on 31 December 2026 and checked with YouTube's public feeds. A closed channel only makes its shelf shorter.

**Thin shelves to look at with a real key:** Bengali and Marathi (many Shorts), Telugu (two), English (one label and three artists), International (Korean only: Latin and African channels couldn't be confirmed yet, because the feeds didn't answer).
