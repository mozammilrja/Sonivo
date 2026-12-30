# Security audit

30 December 2026, version 1.0.0, merged release manifest and release APK.

## Fixed in this audit
| Finding | Fix |
|---|---|
| Any installed app could browse history, likes and playlists through the exported playback service | Only Sonivo, system components, Android Auto, the Google app and Wear OS may browse; name and user id must match. Others can still press play (`Callers.kt`, tested) |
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
- One log statement in the app's code, without user data.
- Database, settings and downloads are in private storage; download file names are hashes, so a source cannot choose a path.
- Audio and artwork addresses must be on the configured host.
- Permissions: network, playback, downloads, notifications, audio settings, and boot (WorkManager). No microphone, contacts, location or shared storage.

## Remaining
- A feed token would be readable inside the APK. Use a revocable, low-privilege one, or a server.
- The database is not encrypted beyond Android's own storage encryption. That is proportionate for this data.
- No external penetration test or dependency vulnerability scan was done.
