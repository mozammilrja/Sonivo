# Security audit

## Version 1.3.0, 31 December 2026
| Area | Result |
|---|---|
| Permissions | "Start after reboot" removed from releases |
| Addresses | IPv6 forms that carry a private IPv4 address are refused too |
| Covers | At most 10 MB unpacked, no web pages |
| Other apps | With notification access only, they can control playback but no longer choose titles, which would have revealed lists |
| Libraries | 230 checked with OSV: no known vulnerability |
| Gradle | Download pinned by checksum, official wrapper file |
| New stored settings | Chosen languages and whether the welcome page was answered. On the phone only |
| New requests | Search for YouTube channels and playlists, only when asked for and after consent |
| Privacy page | History now includes the queue and the place in it. Deletes history, searches, video data and downloads separately; covered by a device test |
| Secrets | None in the changes; every commit is searched for keys |

## Version 1.2.0, 31 December 2026
| Area | Result |
|---|---|
| Web view | New, for YouTube's player only. One built-in page; links open outside; no file or content access; no mixed content; no location; no JavaScript bridge. The app reads five numbers and refuses anything else |
| Video ids | Must match YouTube's eleven characters before they reach the page |
| API key | From build settings, sent in a header, left out of releases that don't approve YouTube. It can be read from an APK, so it has to be restricted to the app |
| Consent | Nothing is requested before it. Withdrawing deletes stored answers, cookies and page data |
| Data | At most 26 days, pictures never on storage. No record of opened videos. Clearing searches also deletes stored video searches |
| Log | No search words, titles or key |

The statement "no WebView" below applies to 1.0.0 only.

## Version 1.1.0, 30 December 2026
Automated and code review of the release build. No external penetration test.

### Fixed
| Finding | Fix |
|---|---|
| Guava 33.3.1 has a known vulnerability, CVE-2026-102554 (CVSS 8.2) | Raised to 33.7.2. A new OSV scan of the 230 release libraries finds nothing |
| A damaged or hostile podcast feed could keep the phone busy (nested entities behind a comment, slow patterns, endless answers) | Document types are refused before parsing; size, time and pattern limits; tests with hostile feeds |
| Redirects to addresses in the home network were refused only after connecting | Every target is checked before the connection |
| Podcast ids, visible to connected apps, could be reversed to private feed addresses | One-way SHA-256 ids |
| Feed address, token and client id of unapproved sources were compiled into the release | Left out by the build; checked by `verify-release.sh` |
| Apps with notification access could browse history, likes and playlists | They can only see and control what is playing |
| After a failed connection the log could name the server of the audio or cover | Media3 only logs errors, without their causes; tested |
| `verify-release.sh` passed even with sample content in the APK | Rewritten; run against a debug APK it reports seven failures |
| The release asked for the data sync service without needing it | Permission and service removed |

### Checked
| Area | Result |
|---|---|
| Merged manifest | Exported: launcher activity, playback service, media button receiver, two widget receivers. All others are not exported or guarded by a system permission. No cleartext traffic, no debug flag |
| Secrets | None in the 26 commits of the history, the working tree, the APK or the code in the AAB. Searched for keys, tokens, passwords and certificate files |
| Addresses | Audio and covers may come from any public HTTPS host. Plain HTTP, embedded passwords and local addresses are refused, also after redirects and name lookup (`UrlPolicy`) |
| Log | No titles, addresses or search words, also with a real podcast in the release build |
| Other apps | A separate intruder app gets nothing |
| Licences | 228 Apache 2.0, 2 BSD 3-Clause ([register](RIGHTS_REGISTER.md)) |

### Remaining
- A private podcast address with a personal key is stored unencrypted in the app's private database, and is part of the encrypted backup.
- Feeds and covers come from hosts the listener doesn't choose one by one; those see the IP address.

## Version 1.0.0
30 December 2026, merged release manifest and release APK.

## Fixed in this audit
| Finding | Fix |
|---|---|
| Any installed app could browse history, likes and playlists through the exported playback service | Only Sonivo, system components, Android Auto, the Google app and Wear OS may connect; name and user id must match (`Callers.kt`) |
| **Found in the final check:** after that first fix, any app could still read the current track and the queue | Unknown apps are now refused completely. `scripts/intruder-test.sh` proves it with a separate app: it read the current title before the fix and nothing after it, on Android 10 and 16 |
| Redirects from HTTPS to HTTP were followed | Switched off in the HTTP client |
| Cleartext traffic relied on Android's default | `usesCleartextTraffic="false"`; a release build stops if a configured address isn't HTTPS |
| Library data could go into unencrypted cloud backups | Backup only when encrypted; the privacy text in the app now mentions it |
| After restoring a backup, downloads were listed without their files | Such entries are removed at start (tested) |
| Release contained unconfirmed artwork | Moved to the debug-only module |
| Gradle's configuration cache could store signing passwords | Release builds run without it; searched after a test build, nothing found |

## Exported components in the release
| Component | Protection |
|---|---|
| `MainActivity` | Launcher and "play from search"; the search text is limited to 200 characters |
| `PlaybackService` | Has to be exported; see above |
| `MediaButtonReceiver`, two widget receivers | Required by Android; accept only their system actions |
| Library components (WorkManager, Glance, Profile Installer, Media3) | Guarded by system permissions |

## Checked, nothing found
- No WebView, no JavaScript bridge, no analytics or advertising, no account.
- No secrets in the source. Feed address and token come from outside the repository.
- One log statement in the app's code, without user data. A device test plays and searches, then finds no titles or search words in the app's log.
- Git history: no keys, certificates, passwords or tokens. The throwaway signing keys were never in the project.
- Database, settings and downloads are in private storage; download file names are hashes, so a source cannot choose a path.
- Audio and artwork addresses had to be on the configured host (changed in 1.1.0, see above).
- Permissions: network, playback, downloads, notifications, audio settings, and boot (WorkManager). No microphone, contacts, location or shared storage.

## Remaining
- Apps the listener gives notification access can see what is playing. That is Android's own rule for every player.
- Android 8 and 9 pass media buttons on without naming the caller, so such calls are accepted there. Not tested on those versions.
- A feed token would be readable inside the APK. Use a revocable, low-privilege one, or a server.
- The database is not encrypted beyond Android's own storage encryption. That is proportionate for this data.
- No external penetration test was done.
