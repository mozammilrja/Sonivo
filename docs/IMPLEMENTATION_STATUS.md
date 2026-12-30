# Implementation status

**Record of version 1.0.0.** Current state: [RELEASE_READINESS.md](RELEASE_READINESS.md).

30 December 2026. Statuses: Not Started, In Progress, Implemented, Tested, Blocked. Details in TESTING.md and SCREEN_CHECKLIST.md.

| Feature | Status | Test | Notes |
|---|---|---|---|
| Home | Tested | Device, JVM | Loading, offline, first launch offline, sync error |
| Catalog | Tested | Device, JVM | Sample catalog and local feed |
| Live Osho World catalog | Blocked | Local feed only | Needs written permission and a feed address |
| Playback | Tested | Device | |
| Background audio | Tested | Device | Screen off, app closed to the background |
| Search | Tested | Device, JVM | Hindi, English, transliteration |
| Library | Tested | Device, JVM | Likes, history, playlists, saved series, followed artists |
| Downloads | Tested | Device, JVM | Pause, resume, retry, storage and permission failures |
| Offline mode | Tested | Device | |
| Notifications | Tested | Device | Appearance is Android's |
| Lock screen | Tested | Emulator | Pause, play and next while locked; not on the phone |
| Real phone | In Progress | 12 device tests on an earlier build | The release candidate still has to be installed |
| Security audit | Tested | JVM, release checks | SECURITY_AUDIT.md |
| No-source state | Tested | JVM, release build | |
| Widgets | Tested | Device | Android 16 only |
| Android Auto | Implemented | Browser client tested | Not tried in a car or head unit |
| Landscape player | Tested | Device | |
| Sleep timer, speed, queue | Tested | Device | |
| Crossfade | Tested | Device | Overlapping; not judged by ear |
| Equalizer, normalisation | Tested | Active in the audio server | Not judged by ear; unsupported devices say so |
| Audio output choice | Implemented | List only | No second device available |
| Bluetooth and headset keys | Implemented | Media keys simulated | No real headset |
| Appearance and languages | Tested | Device, JVM | |
| Database migration | Tested | JVM | 1 → 2 |
| Release APK and AAB | Implemented | Checked, unsigned | Minified code ran as staging build |
| Release signing | Blocked | Proven with a throwaway key | The owner has to create the key |
| Google Cast | Not Started | | Outside the specified stack |

Milestones 0 to 9 are complete apart from the untested hardware above. Milestone 10 waits for the key and the permission.
