# Stitch designs and code

Stitch project **Sonivo 1.3.0 — Immersive Editorial Audio**, id `17410182211385666066`, design system `assets/9237195099099781128`. 44 screens, numbered in the order of use, 10 per row. Earlier versions exist in the project but are not on the canvas. The design of 1.0.0 is the separate project "Oshora Audio Streaming App" and was not touched.

![Overview](design/1.3.0/stitch-overview.webp)

Names and pictures in the designs are invented. The app only shows what its sources deliver.

| # | Screen | Stitch id | Code | Module | Difference in the app |
|---|---|---|---|---|---|
| 01 | Splash | `54119bd32ce8413aad0a21de0aeb3e02` | `SplashScreen` | `feature:browse` |  |
| 02 | Welcome | `22908a15bbea4831bde18a3af125f50c` | `WelcomeScreen` | `feature:browse` | Languages are tiles with a letter of each script, the same as under Appearance |
| 03 | YouTube consent | `a90cf7ce275a496883c3b1043fdf805f` | `YouTubeConsent, YouTubeTerms` | `core:ui` |  |
| 04 | Home | `384babc59ff64b9c81b6c1164e9ea00e` | `HomeContent, forYou` | `feature:browse` | Sections are filled tabs, filters are outlined, on all pages |
| 05 | Music | `b815d042b135488281df4da30e576cac` | `music` | `feature:browse` | Languages are chips, no list |
| 06 | Videos | `9db96728f76c4373948eee7638cb24cc` | `videos, ChartLead, ChartRow` | `feature:browse` |  |
| 07 | Language | `7438e93fe5ce4d3cb9d77af8d8033fea` | `VideosScreen, languageVideos` | `feature:video` |  |
| 08 | Podcasts | `1c3d81c9ab1344618cf5d990eed57774` | `podcasts` | `feature:browse` | The address is entered under Audio sources, not on the page |
| 09 | Audiobooks | `f26da0f7095c4935bfd0b9d34123218c` | `books` | `feature:browse` |  |
| 10 | Radio | `19e6fc1c9220456da5fe72eebdab9ba6` | `radio, Dial` | `feature:browse` | All stations in one list |
| 11 | Search | `81155de491c445f089ebae9da812e4a7` | `SearchLandingScreen` | `feature:browse` | Languages appear with YouTube videos only. The page of all categories is called Categories. Before typing: recent searches, categories, new releases |
| 12 | Search results | `73e058d9e93341b7a3853d9941ba9492` | `Results` | `feature:browse` |  |
| 13 | Artists | `05ce36f2322f480599fd4047c795081d` | `ArtistsScreen` | `feature:browse` |  |
| 14 | Artist | `e35bdd94d35b4a4cae7538c098c8d700` | `ArtistScreen` | `feature:browse` | The licence stands with each album, not with the person |
| 15 | Album | `46f33365977a42f6b51095ec6e78d2c4` | `SeriesScreen, DetailHead` | `feature:browse` |  |
| 16 | Playlist | `1da8af85590c402980b1ece9abb273b7` | `PlaylistScreen, Stack` | `feature:library` |  |
| 17 | Player | `ae7b27a25cae487d88b32a79fd1cff63` | `NowPlayingScreen, SeekBars` | `feature:player` | While loading, a ring turns on the play button; the cover stays free. On small screens the cover shrinks. The page of similar tracks is called Similar |
| 18 | Queue | `20b2fd50edac45fca51823d01c849a78` | `QueueScreen` | `feature:player` | With boxes to select several tracks. Sheets for speed, sleep timer and output end with Done |
| 19 | Episode player | `6a5e7800acc34ccdbe9252928ef799df` | `NowPlayingScreen` | `feature:player` |  |
| 20 | Radio player | `135e31bf30a4451eb784fd4f73fa1763` | `NowPlayingScreen, Dial` | `feature:player` |  |
| 21 | Podcast | `b793cdbe200c48e3941d46ffed3949b3` | `SeriesScreen` | `feature:browse` | No progress line per episode |
| 22 | Audiobook | `4adc15d03baf4e5fab1fde8b080977d9` | `SeriesScreen` | `feature:browse` | No "Continue with chapter" button: play continues where you stopped. Finished chapters have no check mark |
| 23 | Video | `4005fbfc19694350b5701f56a0e8f524` | `VideoScreen, YouTubePlayer` | `feature:video` |  |
| 24 | Channel | `fa2e966735aa44338b0ef3c216b43cce` | `ChannelScreen` | `feature:video` |  |
| 25 | YouTube playlist | `ec06380b878941b3888814ee9929d4a0` | `VideoPlaylistScreen` | `feature:video` |  |
| 26 | Saved videos | `15ac0a2d9b2c41ccab108b1ee8c33a87` | `SavedVideosScreen` | `feature:video` |  |
| 27 | Library | `610f0743b8134cdd84865d5790721962` | `LibraryScreen` | `feature:library` | Called Library; the saved audio is called Downloads |
| 28 | Liked | `c0171961c4ca4ca88f8e923bc114c6e6` | `LikedScreen` | `feature:library` |  |
| 29 | History | `cd06e61b8c4d40dcaddbcf6c7efc8a5f` | `HistoryScreen` | `feature:library` |  |
| 30 | Downloads | `762f111e55914c1ba451bb55a22f1745` | `DownloadsScreen, ActiveDownloadsScreen` | `feature:library` | Running and finished ones are two pages, as before |
| 31 | Settings | `0eef9ef81a12408c9c26bc2e635e8c72` | `SettingsScreen` | `feature:settings` | Hairlines between all rows, also on the pages below |
| 32 | Appearance | `fe2f97bd2be646eda1dcbfcc32fbc4b6` | `AppearanceScreen` | `feature:settings` | Languages are tiles instead of switches; no radio marks under the previews |
| 33 | Sound | `a2a4f9395aed403eb18141e8ca00b41c` | `PlaybackSettingsScreen` | `feature:settings` | Values of the equaliser have units |
| 34 | Privacy | `ebfc33932c3849a686a471977c7f6538` | `PrivacyScreen` | `feature:settings` |  |
| 35 | Sources | `ba738b2248934656ae4352010ac0732c` | `SourcesScreen` | `feature:settings` | Called Audio sources |
| 36 | About | `a528d2a2ef8e49d78be8c27474397330` | `AboutScreen` | `feature:settings` |  |
| 37 | Offline | `0dbdf46a9acf42298954bc26bc29a062` | `offline, FirstLaunchOffline` | `feature:browse` |  |
| 38 | Error and empty | `09c2c3d837a049679d657d3a3e6ec99d` | `MessageState, PlayerArtwork` | `core:ui` | No hourglass and no message over the cover while loading |
| 39 | Loading | `f5380c373da14ba0b58ea038b49e2dea` | `HomeSkeleton, ListSkeleton` | `core:ui` |  |
| 40 | Light home | `9655d9f306974e4286f805dcc54ba17a` | `LightColors` | `core:ui` | Stitch did not load its pictures in the preview |
| 41 | Light player | `8c8e1fd3bd494c098df5268269e50316` | `LightColors` | `core:ui` |  |
| 42 | Light library | `220ef64641c84a94b3319400ebb19c40` | `LightColors` | `core:ui` |  |
| 43 | Light album | `0763812d574541d29e80ca28de5ae53e` | `LightColors` | `core:ui` |  |
| 44 | Light settings | `8968922437c8400886fb5226b58dfb0c` | `LightColors` | `core:ui` |  |

The designs were not drawn again after the [interface audit](UI_CONSISTENCY_AUDIT.md). Where they differ from the app, this table counts.

## Behaviour of every page
| | |
|---|---|
| Layout and components | [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md) |
| Navigation | Three tabs, each with its own history. The player rises over the page, back lowers it. Tapping the tab you are in returns to its start |
| Large text | Above 140 %: one column, two lines per row |
| Loading | Blocks in the shape of what is coming; YouTube shelves load one by one |
| Error | What went wrong and one action, in the place where the content would be. Other content stays |
| Empty | What is missing and how to fill it. Home sections without content don't appear at all |
| Dark and light | The same layout, two palettes, chosen under Appearance or by Android |

## In the design, but not built
- Notifications page (32 in the brief): Sonivo sends none besides playback and downloads.
- Album year, listener numbers and biographies: the sources don't provide them.
