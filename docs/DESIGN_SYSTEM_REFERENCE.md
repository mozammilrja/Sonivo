# Design system reference

The values and components of version 1.3.0 as they are in the code. The ideas behind them: [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md). A page uses these names, not numbers of its own.

## Type (`Type` in `Theme.kt`)
Newsreader for titles and numerals, Hanken Grotesk for everything else, Noto Serif and Noto Sans for Devanagari.

| Name | Size/line, sp | Use |
|---|---|---|
| `cover` | 40/42 | Cover story, player |
| `headline` | 30/34 | Page title |
| `section` | 23/28 | Title of a section, sheet or dialog |
| `titleLg` | 18/23 | Main words in a head |
| `tile` | 17/21 | Words on a coloured tile |
| `time` | 17/20 | Times in the player |
| `titleMd` | 16/21 | Buttons, titles of settings |
| `body` | 15/21 | Rows, text |
| `label` | 13/17 | Second lines, chips, actions |
| `small` | 11/14 | Length on a picture, tab names |
| `numeral` | 34/36 | Place in a chart, counts |
| `figure` | 88/88 | A figure in place of a cover |
| `glyph` | 8/10 | The number inside the 15 and 30 second icons |

## Space (`Space`), dp
`line` 2 · `xs` 4 · `s6` 6 · `sm` 8 · `s12` 12 · `gap` 14 · `md` 16 · `page` 20 · `lg` 24 · `xl` 32 · `touch` 48

- Margin of every page: `page`. Above a new section: `xl`. Under a page title: `md`. Between a picture and its words: `gap`.

## Sizes (`Sizing`), dp
| What | Values |
|---|---|
| Icons | 16, 20, 24, 28 (closing a page, playing in a row), 32 (skipping) |
| Covers in rows | 44 mini player, 48 track, 56 title |
| Cards | 152 square, 116 book, 120 person, 224 video, 232 station |
| Head of a page | 200, book 150 |
| Tabs and filters | 40, 34; both 48 to touch |
| Fields and buttons | 48 button, 52 field, 60 row, 68 setting, play 56, in the player 64 |

## Shapes (`Editorial.kt`)
| Name | Corners | Use |
|---|---|---|
| `ControlShape` | 4 dp | Chosen rows |
| `CircleShape` | Round | Fields, buttons, tabs, filters |
| `PanelShape` | 8 dp | Notices, dialogs, consent |
| `SheetShape` | 20 dp on top | Sheets |
| `AlbumShape` / `VideoShape` | 2 dp / 4 dp | Covers of music, videos |
| `PodcastShape` | 20 % | Podcasts, series |
| `BookShape` / `ArchShape` | Spine left / arch on top | Audiobooks, people |
| `PlayerCoverShape` | 20 dp | A rounded cover in the player |

## Colour (`Sonivo.colors`)
Values are in [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md#colour). In code: `background`, `deepBg`, `surface`, `elevated` (raised), `selected`, `primary` (accent), `onPrimary`, `highlight`, `textPrimary`, `textSecondary`, `textMuted`, `divider` (line), `error`. Fields behind a head: `Tone`. The dark shade under words on a picture: `Shade`.

Lowest contrast, calculated from the values on background, deep, surface and raised:

| Words | Dark | Light | Needed |
|---|---|---|---|
| Main | 13.7 | 13.9 | 4.5 |
| Second line | 7.5 | 5.9 | 4.5 |
| Muted | 4.8 | 4.5 | 4.5 |
| Accent | 8.8 | 8.2 | 4.5 |
| Error | 6.8 | 5.1 | 4.5 |
| On an accent button | 10.3 | 10.4 | 4.5 |
| On a tone, second line | 5.8 | 5.7 | 4.5 |
| Highlight (bars, large numerals) | 8.8 | 3.2 | 3 |

## Components (`core:ui`)
| For | Use |
|---|---|
| Text, icon, icon button | `SText`, `SIcon`, `IconBtn` (always 48 dp to touch) |
| Button | `Pill` in three styles, `PlayFab`, `TextAction`, `TopAction` |
| Choice | `Masthead` (main tabs), `Chip` in `ChipRow` (filters), `ChoiceChip`, `LanguageGrid`, `SSwitch` |
| Field | `FieldBox` |
| Title | `TopBar`, `SectionTitle`, `YouTubeTitle` (names the source), `DetailHead` |
| Question | `Confirm`, `Dialog` |
| Row | `TrackRow`, `LibraryRow`, `VideoRow`, `ChartRow` |
| Card | `SeriesCard`, `StationCard`, `PersonCard`, `VideoCard`, `TopicTile`, `CoverStory` |
| Cover | `Artwork`, `SeriesCover`, `SeriesThumb`, `PersonThumb`, `VideoPicture`, `Stack` |
| Gesture | `rememberSwipe` with `swipeSideways`, `pullToClose`, `pullUp` |
| Progress | `SeekBars`, `Dial`, `PlayingBars`, `ProgressLine` |
| State | `MessageState`, `Notice`, `ShelfProblem`, `PendingPage`, `HomeSkeleton`, `ListSkeleton` |
| Rights | `SourceCredit`, `YouTubeConsent`, `YouTubeTerms` |

## Large text
Above 140 % (`largeText()`): one column instead of two, two lines instead of one in rows, three extras per line in the player.

## Texts
Every word on a screen is in `core/ui/src/main/res/values`: `strings.xml` for sentences, `labels.xml` for names and counts. In a composable: `stringResource`. In a callback: `LocalResources.current`. Vocabulary: [TEXT_AND_COPY_AUDIT.md](TEXT_AND_COPY_AUDIT.md). `scripts/check-texts.py` fails on words in the code and runs in CI.

## Exceptions
Widgets are drawn by Glance, which has its own text and shapes; they use Sonivo's colours and texts, not `Type`.
