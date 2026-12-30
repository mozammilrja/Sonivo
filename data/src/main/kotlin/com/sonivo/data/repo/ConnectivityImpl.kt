package com.sonivo.data.repo

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.sonivo.core.model.Connectivity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow

@Singleton
class ConnectivityImpl @Inject constructor(@ApplicationContext context: Context) : Connectivity {
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    override val online = MutableStateFlow(cm.getNetworkCapabilities(cm.activeNetwork)?.usable() == true)

    init {
        cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { online.value = caps.usable() }
            override fun onLost(network: Network) { online.value = false }
        })
    }

    // "Internet" and not "validated": captive or filtered networks may still reach the audio source.
    private fun NetworkCapabilities.usable() = hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
