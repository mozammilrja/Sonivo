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

    override val network = MutableStateFlow(cm.activeNetwork?.networkHandle)

    init {
        cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network_: Network, caps: NetworkCapabilities) { online.value = caps.usable(); network.value = if (caps.usable()) network_.networkHandle else null }
            override fun onLost(network_: Network) { online.value = false; network.value = null }
        })
    }

    // "Internet" and not "validated": captive or filtered networks may still reach the audio source.
    private fun NetworkCapabilities.usable() = hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
