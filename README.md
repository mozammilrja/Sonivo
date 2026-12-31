<div align="center">

<img src="fastlane/metadata/android/en-US/images/icon.png" alt="Sonivo logo" width="128" height="128">

# Sonivo

**Sound Without Limits**

A free, open-source Android player for podcasts, audio and music videos

[![CI](https://github.com/mozammilrja/Sonivo/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/mozammilrja/Sonivo/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-1ED760)](LICENSE)
![Android 8+](https://img.shields.io/badge/Android-8%2B-1ED760?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)

[Screenshots](#screenshots) · [Features](#features) · [Download](#download) · [Build](#build-it-yourself) · [FAQ](#faq) · [Contribute](#contribute)

</div>

> [!NOTE]
> Sonivo hosts no audio. It streams **podcasts** you add, straight from their publishers. Audiobooks and music from the **Internet Archive** and **live radio** also work, but only in builds you make yourself: releases leave them out until [their permission is confirmed](docs/RIGHTS_REGISTER.md). **Music videos** come from YouTube through its official API and player, in builds with [your own API key](docs/YOUTUBE_INTEGRATION.md). Nothing is released yet.

## Screenshots

<div align="center">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" alt="Home" width="32%">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" alt="Player" width="32%">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" alt="Podcasts on Home" width="32%">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" alt="A podcast" width="32%">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" alt="Library" width="32%">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" alt="Home in the light theme" width="32%">
<p>With demo podcasts made for these pictures</p>
</div>

## Features

- **Plays on** in the background, with notification, lock screen and headset controls
- **Search that understands you:** Hindi, English or "geeta" for गीता
- **Made for long talks:** speed, 15 s back and 30 s forward, sleep timer, continues where you stopped
- **Made for music:** overlapping crossfade, queue, shuffle, repeat, equalizer
- **Your library:** likes, history, playlists, saved albums, books, podcasts and videos
- **Home like a magazine:** a cover story every day, sections for music, videos, podcasts, audiobooks and radio
- **Recommendations** counted on your phone, from your own history
- **Music videos** in eleven languages, in YouTube's own player, with search, artists and genres (needs an API key)
- **Several sources at once:** one search, one player; each title shows its source and licence
- **Two widgets**, landscape player, dark and light theme, Android Auto browsing
- **Private:** no account, no analytics, no ads by Sonivo; YouTube shows its own in videos and is only contacted after you agree

## Download

There is no public release yet. When there is one, it appears under [Releases](https://github.com/mozammilrja/Sonivo/releases) as a signed APK with checksums. Please don't trust Sonivo APKs from other places.

Until then you can [build it yourself](#build-it-yourself).

## Build it yourself

You need JDK 21 and the Android SDK with platform 37.2.

```bash
git clone https://github.com/mozammilrja/Sonivo.git
cd Sonivo
./gradlew :app:assembleDebug
scripts/install-debug.sh        # installs on the connected phone or emulator
```

<details>
<summary>Project structure and tests</summary>

| Module | Contents |
|---|---|
| `app` | Navigation, build types, choice of audio source |
| `core:model`, `core:ui` | Rules and models; design system |
| `data` | Database, settings, catalog sync, downloads |
| `core:network` | Address checks and requests |
| `provider:*` | Audio sources behind one interface; `mock` is for debug builds only |
| `service:*` | Playback service and widgets |
| `feature:*` | Screens |

Kotlin, Jetpack Compose, Media3, Room, DataStore, WorkManager, Hilt, Glance.

| Command | Purpose |
|---|---|
| `scripts/quick-check.sh` | Unit tests and debug build |
| `scripts/run-ui-tests.sh` | Device tests, emulator only |
| `scripts/intruder-test.sh` | Checks that other apps can't read what you play |

</details>

## FAQ

<details><summary><b>Where does the audio come from?</b></summary>

Directly from the sources you switch on under Settings → Audio sources. [Sources](docs/PROVIDER_STATUS.md) · [Licences](docs/PROVIDER_LICENCE_MATRIX.md) · [Rights](docs/RIGHTS_REGISTER.md)
</details>

<details><summary><b>Can I add my own audio source?</b></summary>

Yes, if you may use it. A source is one Kotlin class: see [the architecture](docs/UNIVERSAL_STREAMING_ARCHITECTURE.md).
</details>

<details><summary><b>What data does Sonivo collect?</b></summary>

None. Your library stays on your device, or in your own encrypted Android backup. [Privacy policy](docs/privacy.html)
</details>

<details><summary><b>What hasn't been tested yet?</b></summary>

On a real phone: the lock screen, network loss, calls, mobile data and cars. Also Android 8, 9 and 13. [Test report](docs/TEST_REPORT_1.3.0.md)
</details>

## Contribute

Bug reports, ideas and pull requests are welcome: [how to contribute](CONTRIBUTING.md). Please report security problems [privately](SECURITY.md).

**Documentation:** [Architecture](docs/ARCHITECTURE.md) · [Playback](docs/AUDIO_PLAYBACK.md) · [Database](docs/DATABASE.md) · [Testing](docs/TESTING.md) · [Design system](docs/DESIGN_SYSTEM.md) · [Interface audit](docs/UI_CONSISTENCY_AUDIT.md) · [Security](docs/SECURITY_AUDIT.md) · [Publishing](docs/PUBLISHING.md) · [Known issues](docs/KNOWN_ISSUES.md) · [Changelog](CHANGELOG.md)

## Licence

[MIT](LICENSE): use it, change it, share it. The artwork, the Sonivo name and logo, and any audio are **not** included: [NOTICE](NOTICE.md).
