# Screen checklist

**The record of the first design (1.0.0).** The screens of 1.3.0 are in [STITCH_DESIGN_MAPPING.md](STITCH_DESIGN_MAPPING.md).

Every screen of the Stitch export and where it is implemented. "Emulator capture" means it was opened on Android 16 by `ScreenTourTest`, `JourneyTest` or `SystemTest` and compared with the design by eye.

| Design | Implementation | Status | Verified by |
|---|---|---|---|
| 001 sonivo splash screen | `SplashScreen` | Tested | Seen on emulator; not captured |
| 002 home all audio | `HomeScreen` | Tested | Emulator capture |
| 003 home hindi | `HomeScreen` | Tested | Emulator capture |
| 004 home english | `HomeScreen` | Tested | Emulator capture |
| 005 home music | `HomeScreen` | Tested | Emulator capture |
| 006 home meditation | `HomeScreen` | Tested | Emulator capture |
| 007 search landing | `SearchLandingScreen` | Tested | Emulator capture |
| 008 search suggestions | `SearchScreen (Suggestions)` | Tested | Emulator capture |
| 009 search results | `SearchScreen (Results)` | Tested | Emulator capture |
| 010 browse all categories | `BrowseAllScreen` | Tested | Emulator capture |
| 011 category detail | `CategoryScreen` | Tested | Emulator capture |
| 012 hindi series detail | `SeriesScreen` | Tested | Emulator capture |
| 013 english series detail | `SeriesScreen` | Tested | Emulator capture |
| 014 music album detail | `SeriesScreen` | Tested | Emulator capture |
| 015 artist profile | `ArtistScreen` | Tested | Emulator capture |
| 016 now playing music | `NowPlayingScreen` | Tested | Emulator capture |
| 017 now playing discourse | `NowPlayingScreen` | Tested | Emulator capture |
| 018 mini player state | `MiniPlayer` | Tested | Emulator capture (all browsing screens) |
| 019 playback queue | `QueueScreen` | Tested | Emulator capture |
| 020 related audio | `RelatedScreen` | Tested | Emulator capture |
| 021 transcript view | `TranscriptScreen` | Tested | Emulator capture |
| 022 playback speed | `SpeedSheet` | Tested | Emulator capture (manual) |
| 023 sleep timer | `TimerSheet` | Tested | Emulator capture (manual) |
| 024 audio output | `OutputSheet` | Tested | Emulator capture |
| 025 track options | `TrackOptionsSheet` | Tested | Emulator capture |
| 026 your library | `LibraryScreen` | Tested | Emulator capture |
| 027 liked audio | `LikedScreen` | Tested | Emulator capture |
| 028 listening history | `HistoryScreen` | Tested | Emulator capture |
| 029 playlist detail | `PlaylistScreen` | Tested | Emulator capture |
| 030 create playlist | `CreatePlaylistScreen` | Tested | Emulator capture |
| 031 add to playlist | `AddToPlaylistScreen` | Tested | Emulator capture |
| 032 edit and reorder playlist | `EditPlaylistScreen` | Tested | Emulator capture |
| 033 downloads library | `DownloadsScreen` | Tested | Emulator capture |
| 034 active downloads | `ActiveDownloadsScreen` | Tested | Emulator capture |
| 035 settings | `SettingsScreen` | Tested | Emulator capture |
| 036 appearance and language | `AppearanceScreen` | Tested | Emulator capture |
| 037 playback preferences | `PlaybackSettingsScreen` | Tested | Emulator capture |
| 038 equalizer | `EqualizerScreen` | Tested | Emulator capture |
| 039 storage and catalog refresh | `StorageScreen` | Tested | Emulator capture |
| 040 about sonivo | `AboutScreen` | Tested | Emulator capture |
| S01 loading skeleton | `HomeSkeleton` | Tested | Emulator capture (staging, manual) |
| S02 empty library | `LibraryScreen` | Tested | Emulator capture |
| S03 no search results | `SearchScreen (Empty)` | Tested | Emulator capture |
| S04 offline mode | `HomeScreen (OfflineList)` | Tested | Emulator capture |
| S05 audio buffering | `NowPlayingScreen` | Tested | Emulator capture |
| S06 playback error | `NowPlayingScreen` | Tested | Emulator capture |
| S07 audio unavailable | `SeriesScreen` | Tested | Emulator capture |
| S08 download completed | `DownloadsScreen`, message in `SonivoNavigation` | Tested | Emulator capture |
| S09 download failed | `ActiveDownloadsScreen` | Tested | JVM UI test |
| S10 playlist created | `PlaylistScreen` | Tested | Emulator capture |
| S11 catalog refresh | `StorageScreen (SyncCard)` | Tested | JVM UI test |
| S12 android media notification | `PlaybackService` | Tested | Emulator capture |
| S13 lock screen player | `PlaybackService` | Tested | Playback continues while locked (device test); appearance not captured |
| S14 compact music widget | `CompactWidget` | Tested | Device test with capture |
| S15 large music widget | `LargeWidget` | Tested | Device test with capture |
| S16 landscape player | `NowPlayingScreen (landscape)` | Tested | Emulator capture |
| S17 android auto media browser | `BrowseTree` | Tested | Device test of browsing, search and playback; not in a car or head unit |
| S18 first launch without internet | `HomeScreen (FirstLaunchOffline)` | Tested | JVM UI test |

## Added in 1.2.0
| Screen | Code | State | Evidence |
|---|---|---|---|
| Video with YouTube's player | `VideoScreen` | Tested | Phone, real player |
| Channel, playlist, language and genre lists | `ChannelScreen`, `VideoPlaylistScreen`, `VideosScreen` | Tested | Phone, prepared answers |
| Saved videos | `SavedVideosScreen` | Tested | Phone |

Home was extended with greeting, search field, filters and video shelves. The design has no pattern for these; they use its components.

Light variants L002, L007, L012, L016, L026 and L035 were captured as well. The search landing, category grid and all other screens follow the same tokens.
