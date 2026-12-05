package com.teamterra.stockbridge.core.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/** Whether the phone has a validated internet connection. Drives the Offline banner and the outbox flush. */
class NetworkMonitor(context: Context) {
    private val manager = context.getSystemService(ConnectivityManager::class.java)

    val isOnline: Flow<Boolean> =
        callbackFlow {
            val online = mutableSetOf<Network>()
            val callback =
                object : ConnectivityManager.NetworkCallback() {
                    override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                        if (usable(caps)) online += network else online -= network
                        trySend(online.isNotEmpty())
                    }

                    override fun onLost(network: Network) {
                        online -= network
                        trySend(online.isNotEmpty())
                    }
                }
            val request = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
            trySend(currentlyOnline())
            manager.registerNetworkCallback(request, callback)
            awaitClose { manager.unregisterNetworkCallback(callback) }
        }.distinctUntilChanged().conflate()

    private fun currentlyOnline(): Boolean {
        val caps = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return usable(caps)
    }

    // Not NET_CAPABILITY_VALIDATED: a venue hotspot or a laptop LAN with no internet still reaches a local server.
    private fun usable(caps: NetworkCapabilities) = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
