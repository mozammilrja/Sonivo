# Known issues and limits

**Design (1.3.0)**
- Covers of the Internet Archive are sometimes scans or text pages. They are shown as they are.
- Titles of videos in Tamil, Telugu and other scripts use the phone's own font instead of the editorial one.
- Names and errors that come from the source layer are not in the text resources yet, so they can't be translated ([text audit](TEXT_AND_COPY_AUDIT.md)).
- On narrow screens, long titles in Liked push out the duration.
- Differences between the designs and the app are listed in [STITCH_DESIGN_MAPPING.md](STITCH_DESIGN_MAPPING.md).

- On a real phone, the lock screen, network loss, calls and widgets of 1.3.0 are still untested.
- Episodes of a removed podcast that you liked or played stay listed, but play only after adding the podcast again.
- After "Clear listening history", what is playing isn't written down again until something else starts.

**YouTube videos**
- Not tested with real answers of the Data API: that needs the owner's key.
- 100 searches a day for all users together. A public release needs a larger quota.
- YouTube's logo is missing; its name is shown as text.
- Videos stop with the screen off or in the background. That is YouTube's rule, not an error.
- Some labels forbid embedding; such videos open only in YouTube.
- Android 10 with an old WebView can't run YouTube's player. Updating "Android System WebView" helps.
- Recently played lists audio only.

**Audio**

1. **Android 11 and 12** play a click when the screen locks. Talks pause for about 2.5 seconds and go on by themselves, as Android recommends for speech. Switching off the sound for screen locking in Android avoids it.
2. **Releases contain podcasts only.** Internet Archive, radio, Jamendo and Osho World wait for permission ([register](RIGHTS_REGISTER.md)), so a new installation starts empty. Other limits of the online sources: PROVIDER_STATUS.md.
3. **Crossfade** overlaps music tracks with a second player. When that one isn't ready in time (slow line, very short track), it fades out and in instead. Volume levelling and equaliser apply to both, but nobody has judged the sound yet.
4. **Google Cast** ("Living Room Speaker" in the design) is not included; it is not in the specified technology list. It would need the Cast SDK and Google Play services (free; a styled receiver costs a one-time 5 USD registration), and the speaker would fetch the audio itself, which the permission has to cover.
5. **Transcripts** appear only if a provider supplies them. The Osho World feed has none.
6. **The design's 15-second icons** say "10"; the app shows 15 back and 30 forward, as specified.
7. The mini-player keeps its controls in one row. In some exports they wrap to a second line, which contradicts screens 003 to 006, 018 and DS05.
8. Notification and lock-screen appearance is drawn by Android and differs from S12 and S13.
9. Category tiles show symbols instead of the uncleared artwork. Widgets show the logo for online titles.
10. Lint: 42 warnings, no errors. Exported playback service and widget receivers are required by Android.
11. Nine of the ten handover files named in the specification are not in the Stitch export; it has one design document instead.
12. **Internet Archive, not in releases:** a shelf that takes longer than 14 s is left out of Home until the next sync, up to a day later, or until "Refresh catalogue". Before approving this source, let an incomplete sync repeat sooner.
