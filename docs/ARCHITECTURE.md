# Architecture

Kotlin, Jetpack Compose, Media3, Room, DataStore, WorkManager, Hilt, Glance. minSdk 26, targetSdk 37.

| Module | Contents |
|---|---|
| `core:model` | Domain models, repository and provider interfaces, pure rules (search keys, fades, completion). No Android. |
| `core:ui` | Design tokens, fonts, icons, shared components and shapes ([DESIGN_SYSTEM.md](DESIGN_SYSTEM.md)), route definitions |
| `data` | Room, DataStore, catalog sync, download engine, stream addresses |
| `core:network` | Address policy, redirects, request limits |
| `provider:online` | Internet Archive, podcasts, radio, Jamendo |
| `provider:oshoworld` | Osho World feed client; not approved for releases |
| `provider:mock` | Sample catalog with synthesised tones. **Debug builds only** |
| `service:playback` | `MediaLibraryService`, audio effects, Android Auto tree, `PlayerController` |
| `service:widget` | Two Glance widgets |
| `provider:youtube` | YouTube Data API: videos, channels, playlists. Not an audio provider |
| `feature:video` | Pages for videos and YouTube's own player |
| `feature:browse / player / library / settings` | Screens and view models. Features never depend on each other |
| `app` | Navigation, build types, provider binding, developer tools (debug) |

The specification suggested about 30 modules; these keep the same boundaries with less build overhead.

- **Flow of data:** provider → `CatalogRepository` → Room → screens. Screens always read Room, so a failed refresh never empties the UI.
- **Playback:** screens use `PlayerController`; it talks to `PlaybackService` through a `MediaController`. No Activity is needed to keep playing.
- **Build types:** `debug` (sample catalog, developer tools), `staging` (minified, all configured sources), `release` (only what `app/approved-sources.properties` allows).

## Two worlds that never mix
| | Audio | Video |
|---|---|---|
| Model | `AudioTrack`, `AudioSeries` | `Video`, `VideoChannel`, `VideoPlaylist` |
| Contract | `AudioProvider`, joined by `ProviderManager` | `VideoSource` |
| Player | Media3 in `PlaybackService`, goes on in the background | YouTube's page in a web view, only while visible |
| Queue, downloads, playlists | Yes | No |

No function accepts both, so the compiler keeps videos out of the audio player. Starting one stops the other.

## What a source tells about itself
`ProviderAccess` says whether a source may be used, and `Need` what is missing: API key, registration, permission or licence. `ProviderHealth` tells the state: off, loading, connected, failed. Every track carries its source, licence, whether it is available and whether it may be downloaded.
