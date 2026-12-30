# Sonivo

**Sound Without Limits.** A free, open-source Android player for spoken discourses, music and meditation, in Hindi and English.

> **Status: 1.0.0 release candidate, not a public release.** No audio source is connected: release builds say so and play nothing. Debug builds use a sample catalog with synthesised test tones. Sonivo is not affiliated with or endorsed by any Osho organisation.

## Features
- **Playback:** background, lock screen, notification and headset controls, queue, speed, sleep timer, overlapping crossfade, equalizer, resume after a restart
- **Finding audio:** categories, series, artists, and search that understands Hindi, English and transliteration ("geeta" finds गीता)
- **Library:** likes, history, playlists, saved series; stored on the device, without an account, analytics or advertising
- **Offline:** resumable downloads, where the audio source permits them
- **Android:** two widgets, landscape player, light and dark theme, media browsing for Android Auto

## Built with
Kotlin, Jetpack Compose, Media3, Room, DataStore, WorkManager, Hilt, Glance. Android 8 (API 26) or later.

## Build and run
Needs JDK 21 and the Android SDK, platform 37.2.

```bash
./gradlew :app:assembleDebug       # build
scripts/install-debug.sh           # install and start on a connected device
scripts/quick-check.sh             # unit tests and debug build
scripts/run-ui-tests.sh            # device tests, emulator only
```

More in [BUILD_AND_INSTALL](docs/BUILD_AND_INSTALL.md).

## Structure
| Module | Contents |
|---|---|
| `app` | Navigation, build types, choice of audio source |
| `core:model`, `core:ui` | Domain models and rules; design system |
| `data` | Database, settings, catalog sync, downloads |
| `provider:*` | Audio sources behind one interface; `mock` is for debug builds only |
| `service:*` | Playback service and widgets |
| `feature:*` | Screens |

## Tested
52 unit tests, 18 device tests on Android 16 and 17 on Android 10 (emulators), and a privacy test from a separate app. An earlier build passed 12 tests on a Nothing Phone (2a). Real headphones, cars and sound quality are not tested yet: [REAL_DEVICE_QA](docs/REAL_DEVICE_QA.md).

## Before a public release
1. Written permission and an authorised feed for the audio, and legal clarity on who holds the rights: [AUDIO_PROVIDER_STATUS](docs/AUDIO_PROVIDER_STATUS.md)
2. Name, logo and artwork cleared for commercial use: [ASSET_LICENSE_AUDIT](docs/ASSET_LICENSE_AUDIT.md)
3. A permanent signing key: [SIGNING](docs/SIGNING.md)

## Documentation
[Architecture](docs/ARCHITECTURE.md) · [Status](docs/IMPLEMENTATION_STATUS.md) · [Playback](docs/AUDIO_PLAYBACK.md) · [Database](docs/DATABASE.md) · [Audio sources](docs/API_INTEGRATION.md) · [Testing](docs/TESTING.md) · [Security](docs/SECURITY_AUDIT.md) · [Performance](docs/PERFORMANCE_REPORT.md) · [Known issues](docs/KNOWN_ISSUES.md) · [Handover](docs/FINAL_HANDOVER.md)

## Contributing
Bug reports, ideas and pull requests are welcome: [CONTRIBUTING](CONTRIBUTING.md).

## Licence
Sonivo is free and open source under the [MIT License](LICENSE): use it, change it and share it. The artwork, the Sonivo name and logo, and any audio are **not** included: see [NOTICE](NOTICE.md).
