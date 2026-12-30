# Audio playback

- `PlaybackService` (`MediaLibraryService`, foreground type `mediaPlayback`) owns one ExoPlayer: audio focus, headphone unplug, wake lock, notification, lock screen, Bluetooth keys and Android Auto come from its media session.
- **Addresses:** the queue holds `sonivo://track/<id>`. `AudioSource` resolves it when opened: downloaded file first, otherwise a fresh stream address. Addresses are reused for ten minutes. Streams are buffered in memory only.
- **Errors:** failed requests are repeated up to six times (1 to 5 s apart) while the player shows "Buffering"; without a network it waits up to 45 s more. When the network returns, hanging requests are given up and the stream continues at the same place. Pause and next work all the time. A refused address is renewed once. Web pages instead of audio and unsafe addresses fail at once; unavailable tracks are skipped. A station whose server hangs up is reconnected up to four times.
- **Resume:** queue, position, shuffle and repeat are saved every 10 s and on every change. Unfinished episodes continue where they stopped, also when reached with next or by themselves.
- **Discourses:** 15 s back, 30 s forward, own speed, optional skip silence. Music always plays at 1.0x.
- **Shuffle:** the current track comes first and every other track follows once; "play next" really comes next.
- **Sleep timer:** minutes (fades out over the last 10 s) or end of track.
- **Crossfade** (music only): `Crossfader` lets a second player finish the old track while the main player starts the next. The main player keeps queue, session and notification. Pause, seek, sleep timer and unreadiness fall back safely.
- **Equalizer and normalisation** use the device's own `Equalizer` and `DynamicsProcessing` (Android 9+) and do nothing where missing.
- **Output:** lists connected devices and routes to the chosen one. Google Cast is not included.
