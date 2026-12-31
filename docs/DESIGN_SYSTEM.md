# Sonivo: Immersive Editorial Audio

The design language of version 1.3.0. Every value and component by name: [DESIGN_SYSTEM_REFERENCE.md](DESIGN_SYSTEM_REFERENCE.md). Code: `core:ui` (`Theme.kt`, `Basics.kt`, `Components.kt`, `Editorial.kt`). Screens and Stitch ids: [STITCH_DESIGN_MAPPING.md](STITCH_DESIGN_MAPPING.md). The design of 1.0.0 stays in `docs/design` as a record.

## Idea
Sonivo reads like a music magazine you can hear. The logo is an S engraved in vertical bars; that engraving is the one ornament of the app. It marks progress, live radio and loading, and appears nowhere else.

## Colour
Plum ink and marigold. One accent. No gradients except the short shade under text on a picture.

| Token | Dark (primary theme) | Light | Use |
|---|---|---|---|
| background | `#150F1A` | `#F7F4F8` | Page |
| deep | `#0E0912` | `#EEE8F1` | Navigation, player ground |
| surface | `#1F1726` | `#FFFFFF` | Rows that need a field, mini player |
| raised | `#2A2033` | `#E9E1EE` | Sheets, inputs, chosen rows |
| selected | `#3B2F46` | `#DCD0E3` | Off switches, pressed |
| line | `#33283D` | `#DDD3E3` | Hairlines, 1 dp |
| accent | `#FFB52E` | `#5B2A72` | The one main action, what is playing |
| on accent | `#20120A` | `#FFFFFF` | |
| highlight | `#FFB52E` | `#B86B00` | Bars, numerals. Not for small text in light |
| text | `#F6EFF5` | `#1E1425` | |
| text secondary | `#BDB0C2` | `#5D4F66` | |
| text muted | `#968AA0` | `#6F6178` | Never below 12 sp |
| error | `#FF8A7A` | `#B3261E` | |

Light is its own theme: paper, plum as accent, marigold only in graphics.

**Tones** are flat fields behind a header, chosen by content: Hindi rust `#48231A`, English indigo `#232A55`, music teal `#153D3A`, radio and meditation lake `#1B394B`, liked plum `#472560`. In light: `#F1DDD2`, `#DEE1F2`, `#D3E8E4`, `#D6E5EE`, `#E9DAF2`.

## Type
| Role | Face | Size/line | Use |
|---|---|---|---|
| cover | Newsreader SemiBold | 40/42 | One title per page at most: cover story, player |
| headline | Newsreader SemiBold | 30/34 | Page titles |
| section | Newsreader SemiBold | 23/28 | Shelf titles, masthead sections |
| title | Hanken Grotesk SemiBold | 18/23, 16/21 | Items in detail headers, settings, buttons |
| tile | Newsreader SemiBold | 17/21 | Words on a coloured tile |
| body | Hanken Grotesk | 15/21 | Rows, text |
| label | Hanken Grotesk Medium | 13/17 | Second lines, chips |
| small | Hanken Grotesk Medium | 11/14 | Durations, counts |
| numeral | Newsreader Medium | 34/36 | Positions in a chart, times in the player |

Hindi headlines use Noto Serif Devanagari, Hindi text Noto Sans Devanagari, with 1.4 times the line height. Sentence case everywhere. No capitals as decoration.

## Space and shape
2, 4, 6, 8, 12, 14, 16, 24, 32, 48 dp. Page margin 20 dp. Touch targets at least 48 dp.

Shape tells what something is:

| Content | Shape |
|---|---|
| Song | Row, 48 dp square cover, 2 dp corners |
| Album | Square, 2 dp corners |
| Playlist | Square with two edges of a stack above it |
| Artist | Portrait with a round arch on top, 3:4 |
| Channel | Circle |
| Music video | 16:9, 4 dp corners, length at the bottom right |
| Podcast | Square, corners of 20 % |
| Audiobook | Book, 2:3, square spine left, 6 dp right |
| Radio station | Wide tile with the bars of a tuning dial |

## Navigation
- **Tabs:** Home, Search, Library. Words with a bar above the chosen one; the icon stays.
- **Masthead:** Home is divided into sections, shown as filled tabs, 40 dp high: For you, Music, Videos, Podcasts, Audiobooks, Radio, Meditation. The chosen one has the accent, the others the raised colour. It stays in view while scrolling.
- **Filters** are second to it: outlined, 34 dp high, filled when chosen. Used for languages on Home, and in Search, Library, Downloads and the equaliser.

## Order on the page
- **One left edge.** Titles, rows, buttons and text all start at 20 dp. Nothing is centred except the controls of the player and the loading mark.
- **Numbers have their own column:** 40 dp in a chart, 34 sp in a track list, growing with the text, so every title starts at the same place, with one digit or three.
- **At most two lines and one action** per row. Everything else is behind the three dots.
- **One picture, one title, one button** at the head of a page. A new section needs 32 dp of space above it.
- **No stock colours.** Only the tokens above; new colours need a new token.

## Components
- **Cover story:** a picture across the full width, title over its lower edge, one line on why it is there. Always something that exists in the catalogue.
- **Chart:** numbered list with large numerals. Only for content that really is ranked.
- **Shelf:** section title, "All" on the right, cards moving sideways. The source is named under the title when it is YouTube.
- **Main button:** accent, 52 dp, fully round. One per page. Others are outlined.
- **Play button:** accent circle, 64 dp in the player, 56 dp on pages.
- **Seek line:** a row of bars 2 dp wide with 4 dp steps; played bars in the highlight colour and taller. Drag or tap anywhere.
- **Mini player:** a flat strip on the navigation, its progress as a hairline on top.
- **Language tiles:** a letter of the script, the name, a mark for the choice. Three in a row on a phone, one with very large text. The last tile fills its line.
- **Loading:** one ring on the play button. Nothing covers the picture.
- **Fields:** fully round, 52 dp, a thin edge that takes the accent while typing. Search fields start with the magnifier in the accent.
- **Chosen rows:** 4 dp corners. Notices and dialogs: 8 dp.
- **Sheets:** raised colour, 20 dp top corners, title in the headline face.
- **Switch:** accent when on; the state is also in its position.
- **Notices:** hairline above and below, plain words, one action. No icon circles.

## Audio player
Cover up to 88 % of the width on the flat tone of its content, title in the cover size, two lines at most. Below: seek line with times in numerals, five controls with play in the middle, then a quiet row for speed, sleep timer, output, queue. Live radio shows a dial in place of the seek line.

## Video player
YouTube's own player, untouched: nothing over it, at least 200 x 200 dp, full width. Everything else sits below on the page colour. No mini player on this page.

## Pictures
Full colour, never tinted, cropped to the shape of their kind. Without a picture: the tone of the content with the initial in the headline face. Never a stand-in photo.

## Motion
**Everything a finger moves stays under the finger** and settles with a spring: sections, covers, the mini player. Let go early, it returns; where nothing follows, it resists. A flick needs only a short way. The player is pulled down and shows the page behind it; Android's back gesture moves pages to the side in the same way. Every gesture has a button that does the same.

Other pages come in from the side in 260 ms, tabs fade, the player rises in 260 ms. Bars of what is playing move slowly. With animations switched off in Android, everything appears at once and the bars stand still.

## Words
Vocabulary: [TEXT_AND_COPY_AUDIT.md](TEXT_AND_COPY_AUDIT.md). Plain verbs, sentence case. A button says what happens. An error says what went wrong and what to do. An empty page says how to fill it.
