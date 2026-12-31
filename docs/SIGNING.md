# Release signing

No production key exists. Only the owner creates it; nobody else needs the password.

1. **Create:** `scripts/create-release-key.sh` in a terminal. It writes `~/sonivo-signing/sonivo-release.jks` (RSA 4096, 30 years, alias `sonivo`) and shows the SHA-256 fingerprint. Use a long, unique password from a password manager.
2. **Back up now:** encrypt a copy, for example `gpg -c ~/sonivo-signing/sonivo-release.jks`, and keep it in two places away from this computer. Keep the password separately.
3. **Build:** `scripts/build-release.sh`. It asks for the password, builds, verifies both signatures and writes `dist/release/`.
4. **Compare** the printed fingerprint with the one from step 1.

**Names of the variables:** `SONIVO_KEYSTORE_FILE`, `SONIVO_KEYSTORE_PASSWORD`, `SONIVO_KEY_ALIAS`, `SONIVO_KEY_PASSWORD`. The script asks for the password, so none has to be written down.

**Status:** no key yet. After step 1, note here: alias, SHA-256 fingerprint (public), date and place of the two backups. Never the password.

**On a phone with the 1.1.0 preview:** it was signed with a test key, so Android refuses the signed release until the preview is uninstalled. Uninstalling deletes its data.

## Google Play
1. Create the app in Play Console and accept **Play App Signing**. Google then makes and keeps the key that signs what listeners install; the key from step 1 is only your **upload key**.
2. Upload `dist/release/sonivo-<version>.aab`. Play Console → App integrity shows both fingerprints.
3. Lost or leaked upload key: request a reset there. The app key is not affected.
4. **Decide before the first upload** if you also publish APKs elsewhere. With a key made by Google, installs from GitHub and from Play have different signatures and can't update each other. To avoid that, choose to provide your own app signing key in step 1.

## Rules
- **Updates:** Android accepts an update only with the same key. With Play App Signing, Google keeps the app key and yours is the upload key, which can be reset. Without Play, a lost key ends updates.
- The package `com.sonivo.audio` and a rising `versionCode` must stay.
- Never commit the key or `keystore.properties` (both are ignored), and never send them by chat or mail.
- The whole path was proven with a two-day throwaway key outside the project. Its output is not a release.
