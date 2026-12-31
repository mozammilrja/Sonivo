# Interface audit, version 1.3.0

31 December 2026. Every page, sheet, dialog and state, compared with one design system.

**Result:** all faults of high and medium severity are fixed, except one about translation. Which page was looked at, and how: [verification matrix](SCREEN_VERIFICATION_MATRIX.md). Tests: [regression report](UI_REGRESSION_REPORT.md). Words: [text audit](TEXT_AND_COPY_AUDIT.md). Values: [design system reference](DESIGN_SYSTEM_REFERENCE.md).

![Before and after](design/ui-audit/before-after.webp)

**Severity.** High: something can't be used or says something untrue. Medium: hard to use, or clearly different from other pages. Low: only visible when compared closely.

## Found and fixed
| # | Severity | Problem | Pages | Now |
|---|---|---|---|---|
| 1 | High | Areas to touch smaller than 48 dp | Search, notices, queue | At least 48 dp, measured on every page |
| 2 | High | The play button had no name for TalkBack while loading | Player, queue, mini player | "Buffering" |
| 3 | High | TalkBack didn't say whether a track is selected | Queue | On or off |
| 4 | High | Titles claimed a ranking that doesn't exist | Home, artist | [Text audit](TEXT_AND_COPY_AUDIT.md) |
| 5 | Medium | Controls pushed off small screens by the cover | Player | The cover shrinks first |
| 6 | Medium | Text cut off with very large letters | Settings, languages, player, rows | One column, two lines per row, three extras per line |
| 7 | Medium | Two or three signs for loading at once | Player, queue | One ring on the play button |
| 8 | Medium | The button for failed downloads left no room for the title | Active downloads | Stands under the words |
| 9 | Medium | Notices floated at a fixed height, far above the edge or over the mini player | All | Directly above what is at the bottom |
| 10 | Medium | Left edges of 16, 20 and 24 dp mixed; "All" out of line on YouTube shelves | Home, detail pages, sheets | 20 dp everywhere |
| 11 | Medium | Six kinds of dialog, two ways to choose languages | Library, playlists, privacy, welcome, appearance | One of each |
| 12 | Medium | Dark status bar icons on a dark page | Transcript in the light theme | Light icons |
| 13 | Medium | Setting rows with and without lines, different heights | All settings | Hairlines and one height |
| 14 | Low | Different space above sections and below page titles | All | 32 and 16 dp |
| 15 | Low | Corners, icon sizes and see-through colours chosen per page | All | Names in the design system |
| 16 | Low | Transcript controls ended above the navigation bar | Transcript | Reach the edge |
| 17 | Low | The same search was listed twice in different spelling | Search | Once |
| 18 | Low | "On" had two colours | Audio sources | One |

| 19 | Medium | The choice of languages looked switched off and left half the page empty | Welcome, appearance | Tiles with a letter of each script |
| 20 | Medium | The tabs on top were bare words, hard to tell from titles, and cut off at the edge | Home and all pages with filters | Filled tabs and outlined filters |

Numbers 19 and 20 came from the owner. Numbers 2, 3, 8 and some texts were found by a separate review of the changes. It also found faults the redesign itself had caused; they are fixed and listed in the [regression report](UI_REGRESSION_REPORT.md).

## Accessibility
| Check | Result |
|---|---|
| Touch areas and names | No fault, 46 pages, measured |
| Contrast | At least 4.5 for text, 3.2 for graphics, calculated |
| Text at 200 % | No fault that hides a control |
| Animations switched off in Android | Respected |
| TalkBack by hand | **Not tested** |

## Unchanged on purpose
Package, brand, sources and their permissions. YouTube videos stay apart from the audio player and stop when you leave them. No dependency was added.

## Remaining
| Severity | What |
|---|---|
| Medium | Names and errors of the source layer can't be translated yet |
| Low | Long titles in Liked push out the duration on narrow screens |
| Low | Widgets use Android's own font |
| Low | Landscape was looked at only for the player and the video page |
| Low | The designs in Stitch were not drawn again; the [mapping](STITCH_DESIGN_MAPPING.md) lists the differences |
