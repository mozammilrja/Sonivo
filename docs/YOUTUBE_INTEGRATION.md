# YouTube integration

31 December 2026, version 1.3.0. Found with the official **YouTube Data API v3**, played by the official **IFrame Player API**. Nothing else: no scraping, no stream addresses, no downloads, no audio extraction.

**State:** complete, but switched off until the owner has an API key. Without one, debug and staging builds say so on Home; releases leave videos out until `youtube=yes`. The search and the shelves have only run against a test server; the player has played a real video.

## Setting it up (owner, about 15 minutes, free)
1. [console.cloud.google.com](https://console.cloud.google.com): create **one** project for Sonivo. Google allows one project per app.
2. *APIs & Services > Library*: enable **YouTube Data API v3**. By using it you accept [Google's terms for the API](https://developers.google.com/youtube/terms/api-services-terms-of-service).
3. *Credentials > Create credentials > API key.*
4. Restrict the key:
   - *API restrictions*: only YouTube Data API v3.
   - *Application restrictions > Android apps*: add each package with the SHA-1 of its signing certificate.

   | Build | Package | Certificate |
   |---|---|---|
   | Debug | `com.sonivo.audio.debug` | Debug key of this computer: `keytool -list -v -keystore ~/.android/debug.keystore -storepass android \| grep SHA1` |
   | Staging | `com.sonivo.audio.staging` | The same |
   | Release | `com.sonivo.audio` | Your release key. With Play App Signing, the *app signing key* shown in Play Console |
5. Add to `~/.gradle/gradle.properties`, **never** to the project: `SONIVO_YOUTUBE_API_KEY=...`
6. `scripts/youtube-check.sh` checks every channel, all shelves and one search with real answers, and marks what needs a look.
7. `./gradlew :app:assembleDebug`, install, agree to the question on Home.

For a release also set `youtube=yes` in `app/approved-sources.properties`; otherwise the build leaves the key out.

Anyone can read a key out of an APK. The restrictions, not secrecy, protect it. The app sends it in a header with package and certificate, so it never appears in an address or log.

## Quota
| Budget per day, **all users together** | Default | Used by |
|---|---|---|
| Searches (`search.list`) | **100** | A submitted search, a genre, "Search YouTube for more", a search for channels or playlists, every further page |
| Everything else | 10,000 units | Shelves, video, channel and playlist pages: 1 unit per call |

Both start again at midnight Pacific Time.

- A cold Home scrolled to its end costs about 55 units: enough for some 180 such visits a day.
- **100 searches a day are not enough for a public app.** Ask for more with the [quota extension form](https://support.google.com/youtube/contact/yt_api_form). Google then audits the app: privacy policy online, screenshots, access to a build.
- What Sonivo does: shelves never search; typing never searches; shelves load when they come into view; answers are kept 12 hours, searches 24; the same request runs once; a refresh within five minutes asks nothing. When a budget is used up, the app says so and asks no more until midnight.

## Rules and how they are kept
| Rule | In Sonivo |
|---|---|
| Player at least 200 x 200, controls complete, nothing in front | Own page without mini-player, tabs or messages; device test |
| No background playback | Paused when the page or the app is left, destroyed with the page; device test measures silence |
| Advertising, branding and links untouched | No player option hides anything |
| App identity in the `Referer` | Page address `https://<package name>` |
| Agreement to YouTube's terms and a privacy policy | Asked before the first request; can be withdrawn under Audio sources, which deletes the data. The Privacy page deletes it as well |
| At most 30 days of storage | 26; deleted once a day, also when nobody opens the app. Pictures are never written to storage |
| Made for kids | Looked up before the player opens and shown. Sonivo collects nothing about viewers |
| Never mixed with other results | Own shelves, own search section, "Videos from YouTube" |
| Not available for embedding, age-restricted, blocked in the country | Told on the page, with a link to YouTube |

**Safety of the web view:** only this one page is loaded, links open outside, no file access, and no bridge from JavaScript into the app: the app asks the page for five numbers and accepts nothing else.

## Remaining risks for the owner
- YouTube forbids apps that copy its core experience without adding independent value. Audio, podcasts and languages are Sonivo's argument; Google decides in its audit.
- [Branding guidelines](https://developers.google.com/youtube/terms/branding-guidelines) ask for the **YouTube logo** beside its content. Sonivo shows the name as text. The official file has to be downloaded by you after accepting its terms, then added in `YouTubeTitle`.
- Videos and songs stay the property of their owners. The embedded player lets Sonivo show them; it gives no other right.
- "Popular music videos in India" is the music part of YouTube's `mostPopular` chart. It is not the YouTube Music chart, and the app doesn't claim that.
