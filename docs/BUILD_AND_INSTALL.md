# Build and install

Needs JDK 21 and the Android SDK (platform 37.2, build-tools 37). The scripts find both under `~/Android` when `JAVA_HOME` and `ANDROID_HOME` are unset.

| Command | Purpose |
|---|---|
| `scripts/quick-check.sh` | Unit tests and debug APK after a change (`LINT=1` adds lint) |
| `scripts/build-debug.sh`, `scripts/install-debug.sh [serial…]` | Build; install and start on all connected devices at once |
| `scripts/emulator.sh start` | Sonivo's own emulator (`sonivo36`) in a window |
| `scripts/run-ui-tests.sh [Class#method…]` | Device tests, emulator only: they reset the debug app's library |
| `scripts/verify-release.sh` | Release APK and AAB with checks |

**Phone over Wi-Fi:** Developer options → Wireless debugging → on. A paired phone is found with `adb mdns services`; connect with `adb connect <ip:port>`. The port changes whenever wireless debugging restarts.

The emulator and a minified build together need more than 14 GB of memory; the emulator crashed twice that way. Run them one after the other.

`stitch_oshora_audio_streaming_app.zip` (207 MB) is ignored by git because GitHub refuses files over 100 MB.
