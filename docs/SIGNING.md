# Release signing

No production key exists. Only the owner creates it; nobody else needs the password.

1. **Create:** `scripts/create-release-key.sh` in a terminal. It writes `~/sonivo-signing/sonivo-release.jks` (RSA 4096, 30 years, alias `sonivo`) and shows the SHA-256 fingerprint. Use a long, unique password from a password manager.
2. **Back up now:** encrypt a copy, for example `gpg -c ~/sonivo-signing/sonivo-release.jks`, and keep it in two places away from this computer. Keep the password separately.
3. **Build:** `scripts/build-release.sh`. It asks for the password, builds, verifies both signatures and writes `dist/release/`.
4. **Compare** the printed fingerprint with the one from step 1.

- **Updates:** Android accepts an update only with the same key. With Play App Signing, Google keeps the app key and yours is the upload key, which can be reset. Without Play, a lost key ends updates.
- The package `com.sonivo.audio` and a rising `versionCode` must stay.
- Never commit the key or `keystore.properties` (both are ignored), and never send them by chat or mail.
- The whole path was proven with a two-day throwaway key outside the project. Its output is not a release.
