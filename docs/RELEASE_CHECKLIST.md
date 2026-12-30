# Release checklist

- [x] Version 1.0.0 (1), package `com.sonivo.audio`
- [x] Minified APK and AAB build; `scripts/verify-release.sh` passes
- [x] No sample content, developer tools or cleartext traffic in the release
- [x] Permissions limited to network, playback, downloads and notifications
- [ ] **Written permission for the audio source** (docs/API_INTEGRATION.md) and its feed address. Without it the app shows "No audio source is connected"
- [ ] **Release key.** Create it yourself and keep a backup; losing it ends updates:
      `scripts/create-release-key.sh`, then `scripts/build-release.sh` (SIGNING.md)
- [x] Unconfirmed portrait and artwork kept out of the release
- [x] Security audit (SECURITY_AUDIT.md); signing path proven with a throwaway key
- [ ] Owner confirms logo and name (ASSET_LICENSE_AUDIT.md)
- [ ] Play Console: privacy policy address, data safety, foreground service declarations, Android Auto review
- [x] Release candidate passed all tests on Android 16 and 10 virtual devices
- [ ] Release candidate installed and checked on the Nothing Phone (REAL_DEVICE_QA.md)
- [ ] Legal confirmation of who holds the rights to Osho recordings (AUDIO_PROVIDER_STATUS.md)
- [ ] Test on phones with Android 8 to 17, Bluetooth headphones and a car or the Desktop Head Unit
