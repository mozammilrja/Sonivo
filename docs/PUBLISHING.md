# Publishing

## Once
1. **Rights:** permission for the audio, and name, logo and artwork cleared ([checklist](RELEASE_CHECKLIST.md)).
2. **Signing key:** `scripts/create-release-key.sh`, then a backup ([SIGNING](SIGNING.md)).
3. **GitHub secrets** (Settings → Secrets and variables → Actions), entered by the owner only:

   | Secret | Value |
   |---|---|
   | `SONIVO_KEYSTORE_BASE64` | Output of `base64 -w0 ~/sonivo-signing/sonivo-release.jks` |
   | `SONIVO_KEYSTORE_PASSWORD` | Keystore password |
   | `SONIVO_KEY_ALIAS` | `sonivo` |
   | `SONIVO_KEY_PASSWORD` | The same password, for keys made by the script |
   | `SONIVO_OSHOWORLD_FEED_URL` | Only with an authorised feed |

   GitHub then holds a copy of the key. To avoid that, skip the secrets, run `scripts/build-release.sh` yourself and upload the files to a release by hand.
4. **Website:** Settings → Pages → Deploy from a branch → `main`, folder `/docs`. It then serves `docs/index.html` and the privacy policy at `https://mozammilrja.github.io/Sonivo/`.

## Every release
1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Update `CHANGELOG.md` and add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`.
3. `git tag v1.0.0 && git push origin v1.0.0`. GitHub builds, signs and checks the APK and AAB and prepares a **draft** release with `SHA256SUMS`.
4. Install the APK from the draft on a phone, then press Publish.

## Where to publish
| Place | Needs | Notes |
|---|---|---|
| GitHub Releases | Signing key | First choice; the Obtainium app can follow it for updates |
| IzzyOnDroid | A public signed release | Reads texts and pictures from `fastlane/` |
| F-Droid | Source and free assets only | The unconfirmed pictures and logo have to be replaced first |
| Google Play | Developer account (one-time fee), AAB, privacy policy address, data safety form | Checks audio rights; an app without content may be refused |
