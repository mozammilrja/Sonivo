# Release readiness, version 1.1.0

**Works with real online audio. Not released, and not ready for the Play Store yet.**

| Acceptance criterion | State |
|---|---|
| 1 to 4: real source, catalog, search, streams | Met: Internet Archive, podcasts, radio |
| 5, 6, 7: background, no local files, no hosting | Met |
| 8: attribution and licences | Met in the app; confirmations below are open |
| 9: failures don't crash | Met |
| 10: existing screens | Kept. New: Audio Sources page, filters in search, licence box, live line in the player. Some Home titles are now general ("Popular in Hindi") |
| 11: no mock content in production | Met, checked by `scripts/verify-release.sh` |
| 12: requirements documented | Met |

## Open
| Kind | What |
|---|---|
| Permission | Written confirmation from the Internet Archive; Jamendo registration; Osho World |
| Owner | Signing key, name and logo, privacy policy address, Play Console |
| Testing | Phone, headphones, calls, mobile data, HLS |
| Development | Podcast directory, more Hindi content, covers in widgets for online titles, translations of the interface |
| Unverified assumptions | A free app without ads is "non-commercial"; labels state their licences correctly; public domain in the USA suits your countries |

## Costs
No servers, accounts or paid services: 0. Possible: Google Play developer account (one-time fee), legal advice. The sources are free today, without a guarantee.
