# Screen verification matrix, version 1.3.0

31 December 2026. **✓ means: Claude looked at the picture of this page.** Pages that a test only opened are not marked.

Devices: a real phone with Android 17 (final code) and the Android 16 emulator inside T3 Code (before the new tabs and language tiles). Sample content; the pages marked "real" used the real services.

## Sizes and text
| Run | Screen | Pictures | Touch areas and names | Looked at |
|---|---|---|---|---|
| **Real phone, final code** | 462 x 1029 dp | 46 pages, dark and light | No fault | All, dark and light |
| Normal | 411 x 914 dp | 46 pages, dark and light | No fault | All, dark and light |
| Compact | 360 x 640 dp | 46 pages, dark and light | No fault | All in dark, part in light |
| Large | 480 x 1067 dp | 46 pages, dark and light | No fault | All in light |
| Largest text, 200 % | 411 x 914 dp | 46 pages, dark and light | No fault | All in dark |

"No fault": everything that can be tapped is at least 48 dp and has a name. `UiAuditTest` measures it. Landscape: only the player and the video page.

**The new tabs and language tiles** were looked at on the phone, and in pictures drawn on the computer at 320, 360, 480 and 740 dp, with text at 100, 130 and 200 %. The other pages were not looked at again at compact and large size after that change.

## Pages, on the phone and at normal size
| # | Page | Picture | Dark | Light |
|---|---|---|---|---|
| 1 | Home: For you | `home_for_you` | ✓ | ✓ |
| 2 | Home: Music | `home_music` | ✓ | ✓ |
| 3 | Home: Podcasts | `home_podcasts` | ✓ | ✓ |
| 4 | Home: Meditation | `home_meditation` | ✓ | ✓ |
| 5 | Search | `search` | ✓ | ✓ |
| 6 | Search without a result | `search_empty` | ✓ | ✓ |
| 7 | Search results | `search_results` | ✓ | ✓ |
| 8 | Categories | `categories` | ✓ | ✓ |
| 9 | Category | `category` | ✓ | ✓ |
| 10 | Artists | `artists` | ✓ | ✓ |
| 11 | Series | `series` | ✓ | ✓ |
| 12 | Album | `album` | ✓ | ✓ |
| 13 | Title without audio | `unavailable` | ✓ | ✓ |
| 14 | Artist | `artist` | ✓ | ✓ |
| 15 | Similar | `similar` | ✓ | ✓ |
| 16 | Player | `player` | ✓ | ✓ |
| 17 | Sheet: speed | `sheet_speed` | ✓ | ✓ |
| 18 | Sheet: sleep timer | `sheet_timer` | ✓ | ✓ |
| 19 | Sheet: output | `sheet_output` | ✓ | ✓ |
| 20 | Sheet: track options | `sheet_track` | ✓ | ✓ |
| 21 | Queue | `queue` | ✓ | ✓ |
| 22 | Transcript | `transcript` | ✓ | ✓ |
| 23 | Library, list | `library` | ✓ | ✓ |
| 24 | Library, grid | `library_grid` | ✓ | ✓ |
| 25 | Liked | `liked` | ✓ | ✓ |
| 26 | History | `history` | ✓ | ✓ |
| 27 | Dialog: clear history | `dialog` | ✓ | ✓ |
| 28 | Playlist | `playlist` | ✓ | ✓ |
| 29 | Playlist, empty | `playlist_empty` | ✓ | ✓ |
| 30 | New playlist | `playlist_new` | ✓ | ✓ |
| 31 | Add to playlist | `playlist_add` | ✓ | ✓ |
| 32 | Edit playlist | `playlist_edit` | ✓ | ✓ |
| 33 | Downloads | `downloads` | ✓ | ✓ |
| 34 | Active downloads | `downloads_active` | ✓ | ✓ |
| 35 | Saved videos, empty | `saved_videos` | ✓ | ✓ |
| 36 | Settings | `settings` | ✓ | ✓ |
| 37 | Appearance and languages | `appearance` | ✓ | ✓ |
| 38 | Sound | `sound` | ✓ | ✓ |
| 39 | Equaliser | `equaliser` | ✓ | ✓ |
| 40 | Audio sources | `sources` | ✓ | ✓ |
| 41 | Storage | `storage` | ✓ | ✓ |
| 42 | Privacy | `privacy` | ✓ | ✓ |
| 43 | Privacy policy | `policy` | ✓ | ✓ |
| 44 | About | `about` | ✓ | ✓ |
| 45 | Licences | `licences` | ✓ | ✓ |
| 46 | Welcome | `welcome` | ✓ | ✓ |

## Pages with other content
| Page | Content | Dark | Light |
|---|---|---|---|
| YouTube consent | | ✓ | ✓ |
| Home and Videos with YouTube | Prepared answers | ✓ | ✓ |
| Videos in one language | Prepared answers | ✓ | ✓ |
| Search with videos | Prepared answers | ✓ | ✓ |
| Channel | Prepared answers | ✓ | ✓ |
| Video | YouTube's real player | ✓ | ✓ |
| Audio sources with YouTube | | ✓ | ✓ |
| Home and Music | Internet Archive, real | ✓ | ✓ |
| Audiobooks | Internet Archive, real | ✓ | ✓ |
| Radio and radio player | Radio Browser, real | ✓ | ✓ |
| Podcast | A real podcast | ✓ | ✓ |

What changed between the runs is in the [regression report](UI_REGRESSION_REPORT.md).

## Overview
![All pages, dark](design/ui-audit/all-pages-dark.webp)
![All pages, light](design/ui-audit/all-pages-light.webp)
