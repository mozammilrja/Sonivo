# Audio providers: status

| Provider | Technical state | In a release |
|---|---|---|
| Podcasts by address | Works | Yes, pending the owner's confirmation |
| Internet Archive: public domain and Creative Commons | Works | No, written confirmation missing |
| Online radio | Works | No, stations haven't agreed |
| Jamendo: independent music | Built | No, registration missing |
| Osho World | Built | No, see below |
| Commercial streaming partners | Not built; a new adapter for `AudioProvider` | No agreement exists |

Every title shows its source and stated licence; tracks of Jamendo without one are left out. YouTube is **not** an audio provider: [YOUTUBE_INTEGRATION.md](YOUTUBE_INTEGRATION.md). Evidence: [RIGHTS_REGISTER.md](RIGHTS_REGISTER.md).

# Osho World

Only about this source. The others: [PROVIDER_INTEGRATION_STATUS.md](PROVIDER_INTEGRATION_STATUS.md).

**Blocked: no permission, no authorised feed.** Releases don't offer it, and the build leaves out its feed address and token. Technical details: API_INTEGRATION.md.

| Question | Finding, 30 December 2026 |
|---|---|
| Permission process | None published by Osho World. Contact on its site: contact@oshoworld.com, +91 9717490340 |
| Written permission | Required even for linking, according to the terms of the site |
| Who holds the rights | **Disputed.** Osho International Foundation (osho.com, Switzerland) claims the copyright in all Osho works, including audio. A yes from Osho World alone may not be enough. Get legal advice for the countries you publish in |
| Name "Osho" | Osho International Foundation also claims trademarks |
| Feed or API | None public. The app expects the shapes in API_INTEGRATION.md |
| Stream format | MP3; one file checked: 64 kbps, range requests work |
| Metadata | Title, number, duration, cover, language. No transcripts, no music catalog |
| Offline downloads | The site offers them to visitors. Nothing is said about apps, so downloads are off by default |
| Artwork | No licence stated |
| Redistribution | No permission stated |

Sources: [terms](https://oshoworld.com/terms-and-conditions), [Osho World contact](https://oshoworld.com/cancellation-policy), [Osho International Foundation copyrights](https://www.osho.com/copyrights).

## Ask for, in writing
1. Streaming the named series in the Android app Sonivo, in which countries, for how long, free or paid.
2. Storing audio on the device for offline listening.
3. Using titles, descriptions, covers and the name Osho.
4. The wording and link for attribution.
5. A JSON feed (or approval to build one from their data) and a technical contact.
6. A statement that they hold these rights, given the competing claim.
