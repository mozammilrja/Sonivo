<div align="center">

<img src="fastlane/metadata/android/en-US/images/icon.png" alt="Sonivo logo" width="128" height="128">

# Sonivo

**Sound Without Limits**

A free, open-source Android player for discourses, music and meditation, in Hindi and English

[![CI](https://github.com/mozammilrja/Sonivo/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/mozammilrja/Sonivo/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-1ED760)](LICENSE)
![Android 8+](https://img.shields.io/badge/Android-8%2B-1ED760?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)

[Screenshots](#screenshots) · [Features](#features) · [Download](#download) · [Build](#build-it-yourself) · [FAQ](#faq) · [Contribute](#contribute)

</div>

> [!IMPORTANT]
> **Sonivo has no audio source yet.** The 1.0.0 release candidate is complete as an app, but plays no real recordings until a rights holder agrees. Debug builds contain a sample catalog with test tones. Sonivo is not affiliated with or endorsed by any Osho organisation.

## Screenshots

<div align="center">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" alt="Home" width="30%">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" alt="Player" width="30%">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" alt="Series" width="30%">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" alt="Music player" width="30%">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" alt="Library" width="30%">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" alt="Home in the light theme" width="30%">

<sub>Debug build with the sample catalog</sub>
</div>

## Features

- **Plays on** in the background, with notification, lock screen and headset controls
- **Search that understands you:** Hindi, English or "geeta" for गीता
- **Made for long talks:** speed, 15 s back and 30 s forward, sleep timer, continues where you stopped
- **Made for music:** overlapping crossfade, queue, shuffle, repeat, equalizer
- **Your library:** likes, history, playlists, saved series
- **Offline listening** with resumable downloads, where the source permits it
- **Two widgets**, landscape player, dark and light theme, Android Auto browsing
- **Private:** no account, no analytics, no ads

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

<details><summary><b>Why does the app say "No audio source is connected."?</b></summary>

Because it is true. Recordings belong to their rights holders, and none has given permission so far. [Details](docs/AUDIO_PROVIDER_STATUS.md)
</details>

<details><summary><b>Can I add my own audio source?</b></summary>

Yes, if you may use it. A source is one Kotlin class: see [audio sources](docs/API_INTEGRATION.md).
</details>

<details><summary><b>What data does Sonivo collect?</b></summary>

None. Your library stays on your device, or in your own encrypted Android backup. [Privacy policy](docs/privacy.html)
</details>

<details><summary><b>What hasn't been tested yet?</b></summary>

The release candidate on a real phone, real headphones, cars, and Android 8 and 9. [Test report](docs/REAL_DEVICE_QA.md)
</details>

## Contribute

Bug reports, ideas and pull requests are welcome: [how to contribute](CONTRIBUTING.md). Please report security problems [privately](SECURITY.md).

**Documentation:** [Architecture](docs/ARCHITECTURE.md) · [Playback](docs/AUDIO_PLAYBACK.md) · [Database](docs/DATABASE.md) · [Testing](docs/TESTING.md) · [Security](docs/SECURITY_AUDIT.md) · [Publishing](docs/PUBLISHING.md) · [Known issues](docs/KNOWN_ISSUES.md) · [Changelog](CHANGELOG.md)

## Licence

[MIT](LICENSE): use it, change it, share it. The artwork, the Sonivo name and logo, and any audio are **not** included: [NOTICE](NOTICE.md).
