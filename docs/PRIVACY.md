# Privacy policy

For the Android app Sonivo (com.sonivo.audio), version 1.3.0. 31 December 2026.

## In short

Sonivo has no account, no analytics, no crash reporting and no advertising. The developer receives no data from the app.

## On your device

Likes, playlists, listening history, searches, podcast addresses, saved series, followed artists, the queue, downloads, settings and covers are stored in the app's private storage. Ordinary apps cannot read them. Android Auto, the Google app, Wear OS and apps that came with the phone can browse your likes, playlists, saved series and recent history, so that you can control Sonivo from them. Apps to which you give notification access can see and control what is playing.

If Android's backup is on, all of this except covers and audio files is part of your device backup in your Google account, encrypted where your Android version supports it. That includes podcast addresses, which can contain a personal key if the podcast is private. When you set up a new phone, Android can copy the same data directly to it.

## Connections

The app contacts the audio sources that are switched on, the servers they stream from, and the servers that hold their covers. These can belong to third parties. They see your IP address and what is requested, like any website, and covers load as soon as they are shown, even if you play nothing. Covers of titles in your library can still be loaded after you switch their source off. A private podcast address can contain a personal key; it is sent to that podcast's server. Podcast publishers may count plays.

Which sources exist depends on the version; Settings → Audio sources lists them:

- **Podcasts** you add by address: their publishers and the hosts they use. Podcasts you added are searched on your phone.
- **Podcast directory** (podcastindex.org), only in versions that list it: receives your search words.
- **Internet Archive** (archive.org), only in versions that list it: also receives your search words. It is on from the start in those versions and is contacted when you open the app.
- **Internet radio**, only in versions that list it and after you switch it on: the directory radio-browser.info receives search words and is told which station starts; the stations see that you listen.

Each has its own privacy policy.

## Music videos from YouTube

Only in versions that offer them, and only after you agree in the app. Sonivo then uses **YouTube API Services**, and you are bound by the [YouTube Terms of Service](https://www.youtube.com/t/terms). The [Google Privacy Policy](https://policies.google.com/privacy) applies to what Google receives.

- For shelves, search and video pages, Google receives your IP address, your country setting, the words you search for, and the name and signature of the app. Pictures load from Google's servers.
- Videos play in YouTube's own player. It learns what you watch, shows advertising, and can store cookies and similar data inside the app.
- Sonivo keeps titles, pictures' addresses, channel names and answers to searches on your phone for at most 30 days, to save requests. Of videos you save, it keeps the number until you remove them. It doesn't record which videos you watch, and sends nothing to the developer or anyone else.
- Withdraw your agreement under Settings, Privacy, or under Audio sources. That deletes the stored data and the player's cookies. Your data at Google is managed at [myaccount.google.com](https://myaccount.google.com/); Sonivo has no access to your Google account.

## Permissions

- Internet and network state: feeds, covers and audio
- Notifications and foreground service: playback controls
- Audio settings and wake lock: equalizer and playback with the screen off
- Start after reboot, only in versions with downloads or videos: continuing unfinished downloads and deleting old video data

## Security

Every connection uses HTTPS. Addresses inside your own network are refused. Data on the phone lies in the app's private storage.

## How long data is kept

Your library, history and settings stay on the phone until you delete them or uninstall the app. Covers stay until the cache is cleared or Android needs the space. YouTube data: see above.

## Deleting your data

Settings, Privacy clears history with the queue and your place in it, searches, likes with saved titles and playlists, and YouTube data. Removing a podcast under Audio sources deletes its episodes and covers; episodes you liked, played or put in a playlist stay until you clear those. The catalog and downloads are removed under Storage. Clearing the app's storage in Android's settings, or uninstalling, removes everything on the device. Backups are managed in your Google account.

## Contact

Sonivo is an open-source project by mozammilraja. Questions: [GitHub issues](https://github.com/mozammilrja/Sonivo/issues). Issues are public, so please leave out personal data.
