# Release checklist

## Version 1.3.0
- [x] Redesign, tests on virtual devices, store pictures ([test report](TEST_REPORT_1.3.0.md))
- [x] Test on a real phone, 45 of 51 ([report](DEVICE_TEST_REPORT_1.3.0.md))
- [ ] Rest of the phone test: lock screen, network loss, call, headphones
- [ ] Full emulator suite with the final code
- [ ] Name: trademark check or another name
- [ ] Everything open under 1.1.0 below: key, brand, rights, Google Play

## Version 1.2.0 with YouTube videos
- [ ] Google Cloud project, key and restrictions ([YOUTUBE_INTEGRATION.md](YOUTUBE_INTEGRATION.md))
- [ ] Check Home, all languages, search and three videos with the real key
- [ ] YouTube logo file from the branding page
- [ ] Privacy policy online; Play data safety answers include YouTube
- [ ] Larger search quota granted (Google's audit)
- [ ] `youtube=yes` in `app/approved-sources.properties`
- [ ] Release build, `scripts/verify-release.sh`, test on a phone

Everything below applies too.

# Version 1.1.0

Evidence for the ticked items: [RELEASE_READINESS.md](RELEASE_READINESS.md).

## Done
- [x] Version 1.1.0 (2), package `com.sonivo.audio`, target API 37
- [x] Release APK and AAB build and pass `scripts/verify-release.sh`
- [x] Only podcasts are in the release; no sample content, developer tools or test addresses
- [x] No known vulnerability in the libraries, no secrets in history or artefacts
- [x] Device tests on Android 16 and 10 virtual devices
- [x] Store texts and pictures without third-party content

## Owner
- [ ] Confirm that releases may contain podcasts by address ([RIGHTS_REGISTER.md](RIGHTS_REGISTER.md))
- [ ] Confirm name and logo: where the logo comes from, and a trademark search
- [ ] Create the signing key and back it up ([SIGNING.md](SIGNING.md))
- [ ] Put the privacy policy online
- [ ] Play Console: account, declarations, video, feature graphic, e-mail address, closed test ([PLAY_STORE_SUBMISSION.md](PLAY_STORE_SUBMISSION.md))
- [ ] Install the signed 1.1.0 on a real phone: podcast, screen off, a call, headphones, mobile data

## Only to add more sources
- [ ] Internet Archive: written confirmation
- [ ] Radio stations: permission per station
- [ ] Jamendo: registration and answers
- [ ] Osho World: permission, and legal advice on who holds the rights
