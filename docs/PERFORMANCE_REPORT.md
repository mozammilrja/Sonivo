# Performance report

30 December 2026. Debug build unless noted; debug builds are slower than releases. `scripts/measure.sh <serial>` repeats it.

| Measure | Nothing Phone (2a), Android 17 | Emulator, Android 16 (software graphics) |
|---|---|---|
| Cold start, median of 8 | 530 ms | 695 ms (before: 945 ms) |
| Scrolling Home | 0.7 % slow frames, 90 % within 9 ms | Not meaningful |
| Memory (PSS) | 209 MB, a third of it graphics | 115 MB |
| Search in 5,695 tracks | 15 ms | 12 ms |
| Replacing a catalog of 335 series | 24 ms | 19 ms |
| Loading one series | 3 ms | 1 ms |

The signed release build started in 0.9 to 2.0 s on the emulator directly after installation; it was not measured on the phone.

**Changed**
- Later starts show the splash animation for 0.35 s instead of 0.9 s. The first start keeps it.
- The queue is saved only when it changes, not every 10 s.
- Gradle could hang for good in annotation processing (a deadlock in Dagger's processor). These tasks now run one after another.

**Stability:** background playback for 2.5 minutes on the phone without interruption; Doze, restricted background use and process death on the emulator; ten rotations leave no screen in memory.

**Not measured:** battery use, hours of listening, slow phones, image loading from a real source, recomposition counts.
