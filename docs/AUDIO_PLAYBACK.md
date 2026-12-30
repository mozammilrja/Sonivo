# Audio playback

- `PlaybackService` (`MediaLibraryService`, foreground type `mediaPlayback`) owns one ExoPlayer: audio focus, headphone unplug, wake lock, notification, lock screen, Bluetooth keys and Android Auto come from its media session.
- **Addresses:** the queue holds `sonivo://track/<id>`. `AudioSource` resolves it when opened: downloaded file first, otherwise a fresh stream address. Streams are cached (256 MB, least recently used).
- **Errors:** network failures are retried up to four times with growing pauses and wait up to 45 s for a connection, then the error screen offers Retry. Unavailable tracks are skipped.
- **Resume:** queue, position, shuffle and repeat are saved every 10 s and on every change. Unfinished discourses continue where they stopped.
- **Discourses:** 15 s back, 30 s forward, own speed, optional skip silence. Music always plays at 1.0x.
- **Sleep timer:** minutes (fades out over the last 10 s) or end of track.
- **Crossfade** (music only): `Crossfader` lets a second player finish the old track while the main player starts the next. The main player keeps queue, session and notification. Pause, seek, sleep timer and unreadiness fall back safely.
- **Equalizer and normalisation** use the device's own `Equalizer` and `DynamicsProcessing` (Android 9+) and do nothing where missing.
- **Output:** lists connected devices and routes to the chosen one. Google Cast is not included.
