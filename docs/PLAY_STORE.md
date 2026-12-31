# Google Play: answers and evidence

For 1.1.0 as it is built now, with podcasts as the only source. **Another approved source changes the answers marked ▲.** Nothing has been submitted. Rules checked on 30 December 2026.

## Requirements
| Rule | State |
|---|---|
| [New apps must target API 36](https://developer.android.com/google/play/requirements/target-sdk) | Targets 37 |
| App bundle | Built, unsigned |
| 16 KB memory pages | Checked with `zipalign` |
| [Closed test: 12 testers for 14 days](https://support.google.com/googleplay/android-developer/answer/14151465) | **Open.** Applies to personal accounts created after 13 November 2023 |
| Public privacy policy address | **Open.** `docs/privacy.html` has to be online |

## Data safety
[Google's definition](https://support.google.com/googleplay/android-developer/answer/10787469) of collecting is sending user data off the device.

| Question | Answer | Evidence |
|---|---|---|
| Collects or shares user data? ▲ | **No** | No account, analytics, crash reporting or ads; no such library in the inventory. The app requests feeds, covers and audio and adds no identifier. A private podcast address can contain a personal key, which only goes to that podcast's server, as the listener asked. Searching looks only at the phone |
| Encrypted in transit? | Yes | HTTPS only, plain HTTP is switched off |
| Can data be deleted? | On the device | Clear history, remove podcasts, clear app storage |

- Hosts see an IP address, as with every connection. Sonivo doesn't use it. Google has no separate data type for it.
- ▲ **With YouTube videos** (1.2.0): search words and the watched video go to Google. Declare **App activity → In-app search history** and **App interactions**, for app functionality, shared with YouTube. The player shows advertising: check whether Play wants *Contains ads* answered with yes. Link the privacy policy with its YouTube section. State in the store text that videos need a connection and stop in the background.
- ▲ With the Internet Archive, radio or Jamendo, search words leave the phone. Declare **App activity → In-app search history**, for app functionality.
- Android's own backup stores library and settings encrypted with the listener's Google account.

## Foreground service
[Declaration](https://support.google.com/googleplay/android-developer/answer/13392821) for `mediaPlayback`, the only type in the release:

> Sonivo plays podcasts. The service starts when the listener presses play, and keeps audio, the media notification and lock-screen controls working while the app is in the background. If it were deferred or interrupted, the sound would stop.

Use case: media playback. **Open: a video link** showing play, leaving the app, and the controls in the notification.

## Permissions
| Permission | Why |
|---|---|
| Internet, network state | Feeds and audio; waiting for the network to return |
| Foreground service, media playback | Playing in the background |
| Wake lock | Playing with the screen off |
| Notifications | Player controls; asked for when needed |
| Audio settings | Equalizer, volume levelling |
| Start after reboot | Comes with WorkManager. No approved source allows downloads, so nothing uses it now |

No location, contacts, microphone, storage or advertising id.

## Content rating and audience
- **Audience:** 13 and older; not aimed at children.
- **Questionnaire:** no violence, sexuality, drugs or gambling in the app itself; no purchases, no contact between users, no location. State that it plays podcasts from addresses the listener enters, which the developer doesn't review.
- **Ads:** none. **News app:** no. **Account:** not needed.
- **Android Auto:** the app offers media browsing and gets an extra review. It has not been tried in a car.

## For the reviewers
> No login. The app contains no audio of its own. 1. Open Settings → Audio Sources. 2. Under "Add a podcast", paste the RSS address of a podcast, then tap Add. 3. Tap Open and play an episode. 4. Leave the app: playback continues with controls in the notification.

Enter a feed address there whose publisher agrees. **Risk:** an app that starts empty may be refused for too little content.

## Listing
Texts and pictures are in `fastlane/metadata/android/en-US/`. The pictures show the minified test build with a demo podcast made for them: own covers, texts and tones. **Missing:** a 1024 × 500 feature graphic, once the logo is confirmed; a support e-mail address; the category (suggestion: Music & Audio).
