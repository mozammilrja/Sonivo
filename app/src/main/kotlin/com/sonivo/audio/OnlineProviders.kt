package com.sonivo.audio

import com.sonivo.core.model.AudioProvider
import com.sonivo.core.model.FeedStore
import com.sonivo.core.model.ProviderAccess
import com.sonivo.core.network.ProviderHttp
import com.sonivo.core.network.UrlPolicy
import com.sonivo.provider.online.AudiusProvider
import com.sonivo.provider.online.InternetArchiveProvider
import com.sonivo.provider.online.JamendoProvider
import com.sonivo.provider.online.PodcastDirectory
import com.sonivo.provider.online.PodcastProvider
import com.sonivo.provider.online.RadioBrowserProvider
import com.sonivo.provider.oshoworld.OshoWorldProvider
import okhttp3.OkHttpClient

/**
 * The real sources, in the order they are shown. To add one, implement AudioProvider, list it here and in app/approved-sources.properties.
 * Releases leave out what isn't approved or not configured; [all] keeps it for the debug build's source page.
 */
fun onlineProviders(client: OkHttpClient, policy: UrlPolicy, podcasts: PodcastProvider, feeds: FeedStore, all: Boolean = false): List<AudioProvider> = listOf(
    InternetArchiveProvider(ProviderHttp(client, policy, pauseMs = 500, parallel = 3), policy), podcasts, PodcastDirectory(ProviderHttp(client, policy), policy, podcasts, feeds), RadioBrowserProvider(ProviderHttp(client, policy), policy),
    AudiusProvider(ProviderHttp(client, policy, pauseMs = 150, parallel = 2), policy, BuildConfig.AUDIUS_API_KEY),
    JamendoProvider(ProviderHttp(client, policy), policy, BuildConfig.JAMENDO_CLIENT_ID),
    OshoWorldProvider(client, OshoWorldProvider.Config(BuildConfig.OSHOWORLD_FEED_URL, BuildConfig.OSHOWORLD_MEDIA_URL, downloadsPermitted = BuildConfig.OSHOWORLD_DOWNLOADS, accessToken = BuildConfig.OSHOWORLD_TOKEN)),
).filter { all || (it.access == ProviderAccess.Ready && (BuildConfig.APPROVED_SOURCES == "*" || it.info.id in BuildConfig.APPROVED_SOURCES.split(','))) }
