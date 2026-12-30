package com.sonivo.audio

import com.sonivo.core.model.AudioProvider
import com.sonivo.core.network.ProviderHttp
import com.sonivo.core.network.UrlPolicy
import com.sonivo.provider.online.InternetArchiveProvider
import com.sonivo.provider.online.JamendoProvider
import com.sonivo.provider.online.PodcastProvider
import com.sonivo.provider.online.RadioBrowserProvider
import com.sonivo.provider.oshoworld.OshoWorldProvider
import okhttp3.OkHttpClient

/** The real sources, in the order they are shown. To add one, implement AudioProvider and list it here. */
fun onlineProviders(client: OkHttpClient, policy: UrlPolicy, podcasts: PodcastProvider): List<AudioProvider> = listOf(
    InternetArchiveProvider(ProviderHttp(client, policy, pauseMs = 500), policy), podcasts, RadioBrowserProvider(ProviderHttp(client, policy), policy),
    JamendoProvider(ProviderHttp(client, policy), policy, BuildConfig.JAMENDO_CLIENT_ID),
    OshoWorldProvider(client, OshoWorldProvider.Config(BuildConfig.OSHOWORLD_FEED_URL, BuildConfig.OSHOWORLD_MEDIA_URL, downloadsPermitted = BuildConfig.OSHOWORLD_DOWNLOADS, accessToken = BuildConfig.OSHOWORLD_TOKEN)),
)
