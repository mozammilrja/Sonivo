# Hybrid Sonivo: audit and plan

31 December 2026, for version 1.2.0. Adds music videos from YouTube to the existing audio app.

## Audit
| Area | Found | Consequence |
|---|---|---|
| Git | `universal-streaming` at eed4ce3, clean | Work goes on in this branch, no push |
| Screens | 40 primary screens and 18 states working, tests on Android 10 and 16 | Kept. New pages are added, Home and search are extended |
| Audio | Provider registry and manager, five adapters, Media3 service, queue, Room schema 3 | Kept unchanged. Videos never pass through it |
| Tests | 105 unit tests, 38 device tests | Must still pass |
| YouTube key | None on this computer | Real YouTube answers can only be tested once the owner has a key |

## What Google's rules decide
Read on 31 December 2026: [developer policies](https://developers.google.com/youtube/terms/developer-policies), [required functionality](https://developers.google.com/youtube/terms/required-minimum-functionality), [quota](https://developers.google.com/youtube/v3/determine_quota_cost).

| Rule | Design |
|---|---|
| **100 searches a day for the whole project**, 10,000 units for all other calls | Home never searches. Language shelves read the uploads of official label channels. A search runs only when the listener submits one or opens a genre |
| API data at most 30 days old | One time stamp per stored row; older rows are deleted at start. Saved videos keep only their id |
| Users agree to a privacy policy first, with links to the YouTube terms | Nothing is requested before the listener agrees |
| Player visible, at least 200 x 200, nothing in front of it, no background sound | Own full screen page without mini-player or messages; paused when the app leaves the screen |
| The app names itself to the player | Page address `https://<package name>` |
| Results of several sources must stay apart | Own shelves and an own search section named YouTube |
| Look up "made for kids" | Read with every video; Sonivo tracks nobody |
| No key in open source code | Build setting only |

## Structure
| Part | Place |
|---|---|
| `Video`, `VideoSource`, `VideoRepository`, `HomeRepository`, `HomeSection`, `HomeSectionType`, `LanguageFilter` | `core:model` |
| `YouTubeApi`, `YouTubeHomeDataSource` (channels, curated queries) | `provider:youtube`, plain Kotlin |
| Cache, saved videos, schema 4 | `data` |
| Player, video, channel, list and saved pages | `feature:video` |
| Home and search sections | `feature:browse` |

`Video` shares no type with `AudioTrack`, so the compiler keeps videos out of ExoPlayer, the queue, downloads and playlists.

## Milestones
1. Audit and plan. 2. API client. 3. Home. 4. Search. 5. Video pages and player. 6. and 7. Audio providers and player: exist, regression tests. 8. Library: saved videos. 9. Tests and debug APK. 10. Documents.
