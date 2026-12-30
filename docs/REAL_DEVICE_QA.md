# Device QA, version 1.0.0

**This is the record of 1.0.0. Version 1.1.0 has not been on a real phone**; its virtual-device results are in [TEST_REPORT_1.1.0.md](TEST_REPORT_1.1.0.md).

30 December 2026. **Phone:** Nothing Phone (2a), Android 17, installed by USB and Wi-Fi ADB, debug build with the sample catalog. **Emulator:** Android 16. The 12 phone tests ran on an earlier build of that day. **The release candidate has not been on the phone:** it was not connected, and T3 device access was switched off. Phone results below are therefore for the earlier build. The emulator column is the 1.0.0 release candidate.

PASS needs evidence from that device. NOT TESTED means exactly that.

| Area | Phone | Emulator | Evidence |
|---|---|---|---|
| First launch, Home, navigation | PASS | PASS | `ScreenTourTest`, install script |
| Search, suggestions | PASS | PASS | `searchLikeAndPlaylist` |
| Search history | PASS | PASS | Tour (shown on the search page) |
| Categories, series, album, artist | PASS | PASS | Tour |
| Library, liked, history | PASS | PASS | Tour |
| Playlist creation and editing | PASS | PASS | `searchLikeAndPlaylist` |
| Downloads | PASS | PASS | `downloadsPlayWithoutTheProvider` |
| Offline mode | NOT TESTED | PASS | Would have cut the phone's Wi-Fi |
| Settings, light and dark theme | PASS | PASS | Tour |
| Switching catalog languages | NOT TESTED | PASS | `catalogLanguagesCanBeSwitched` |
| Play, pause, seek, previous, next, speed | PASS | PASS | `seekSpeedAndTransport` |
| Sleep timer, queue, automatic advance | PASS | PASS | `sleepTimers`, `queueAndAutomaticAdvance` |
| Overlapping crossfade | PASS | PASS | Android reports two streams at once; **not judged by ear** |
| Sound quality | NOT TESTED | BLOCKED | Needs ears; the sample catalog only has tones |
| Other apps can't read listening data | NOT TESTED | PASS | `intruder-test.sh` |
| Background playback | PASS | PASS | Phone: 2.5 minutes |
| Playback with the screen locked | NOT TESTED | PASS | `criticalJourney` |
| Buttons on the lock screen | NOT TESTED | PASS | `lockScreenButtons`: pause, play and next while locked |
| Notification controls | NOT TESTED | PASS | `criticalJourney` |
| Audio focus, incoming call | NOT TESTED | PASS | `device-conditions.sh`, simulated call |
| Bluetooth connect and disconnect | NOT TESTED | BLOCKED | Needs headphones |
| Wired headset connect and disconnect | NOT TESTED | BLOCKED | Needs a headset |
| Headset commands | PASS | PASS | Simulated media commands, no real headset |
| Stream cut and recovery | NOT TESTED | PASS | `network-loss.sh`: resumed at the same position |
| Stream error and retry | PASS | PASS | `brokenStreamShowsErrorAndRecovers` |
| Process death and restore | NOT TESTED | PASS | `device-conditions.sh` |
| Widgets and refresh | NOT TESTED | PASS | `widgetsShowAndControlPlayback` |
| Landscape player, rotation | PASS | PASS | Tour; ten rotations on the emulator |
| Android Auto | PASS (browser client) | PASS (browser client) | BLOCKED for a real car or head unit |
| Audio output selection | NOT TESTED | BLOCKED | Only the speaker was available |
| Equalizer, volume levelling | PASS | PASS | Active in Android's audio server; **not judged by ear** |
| Battery restrictions, Doze | NOT TESTED | PASS | `device-conditions.sh` |
| Notification permission refused | NOT TESTED | PASS | `device-conditions.sh` |
| Text at 200 % | NOT TESTED | PASS | Home only, by eye |

## Install the release candidate on the phone
On the phone: Developer options → Wireless debugging on, same Wi-Fi as the computer. Or connect it by USB with USB debugging.

    cd ~/Music/Sonivo
    export PATH=~/Android/sdk/platform-tools:$PATH
    adb mdns services                 # shows <ip:port> of the paired phone (_adb-tls-connect)
    adb connect <ip:port>             # not needed with USB
    scripts/install-debug.sh          # installs, starts and checks for crashes
    adb shell dumpsys package com.sonivo.audio.debug | grep -E 'versionName|lastUpdateTime'
    scripts/intruder-test.sh <serial> # optional privacy check, plays a test tone for a moment

If the phone was never paired: Wireless debugging → Pair device with pairing code, then `adb pair <ip:port>`.

## Ten minutes with your phone and headphones
1. Play, connect Bluetooth headphones: sound moves over. Switch them off: playback pauses.
2. Same with a wired headset. Use its buttons.
3. Player → output row: choose speaker, then headphones.
4. Settings → Equalizer: switch presets while playing. Settings → Playback: 6 s crossfade with an album.
5. Lock the phone and use the lock-screen buttons. Take a call.
6. Long-press the home screen → Widgets → Sonivo Dev.
