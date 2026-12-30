# Known issues and limits

1. **No live catalog.** Osho World's terms give no app licence, so no feed is configured. Everything after that point is built and tested with a local feed.
2. **Crossfade** overlaps music tracks with a second player. When that one isn't ready in time (slow line, very short track), it fades out and in instead. Volume levelling and equalizer apply to both, but nobody has judged the sound yet.
3. **Google Cast** ("Living Room Speaker" in the design) is not included; it is not in the specified technology list. It would need the Cast SDK and Google Play services (free; a styled receiver costs a one-time 5 USD registration), and the speaker would fetch the audio itself, which the permission has to cover.
4. **Transcripts** appear only if a provider supplies them. The Osho World feed has none.
5. **The design's 15-second icons** say "10"; the app shows 15 back and 30 forward, as specified.
6. The mini-player keeps its controls in one row. In some exports they wrap to a second line, which contradicts screens 003 to 006, 018 and DS05.
7. Notification and lock-screen appearance is drawn by Android and differs from S12 and S13.
8. In release builds without cleared artwork, category tiles show symbols and covers are neutral.
9. Lint: 35 warnings, no errors. Exported playback service and widget receivers are required by Android.
10. Nine of the ten handover files named in the specification are not in the Stitch export; it has one design document instead.
