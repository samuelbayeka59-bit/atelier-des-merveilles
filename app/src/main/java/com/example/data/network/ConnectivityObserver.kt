package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class ConnectivityObserver(context: Context) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val refreshRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    fun refresh() {
        refreshRequests.tryEmit(Unit)
    }

    fun observeIsOnline(): Flow<Boolean> = callbackFlow {
        val cm = connectivityManager
        if (cm == null) {
            trySend(false)
            awaitClose { }
            return@callbackFlow
        }

        trySend(isCurrentlyOnline())

        val refreshJob = launch {
            refreshRequests.collect {
                trySend(isCurrentlyOnline())
            }
        }

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(true)
            }

            override fun onLost(network: Network) {
                trySend(isCurrentlyOnline())
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val hasInternet = hasUsableInternet(networkCapabilities)
                trySend(hasInternet || isCurrentlyOnline())
            }
        }

        val defaultRegistered = runCatching {
            cm.registerDefaultNetworkCallback(callback)
            true
        }.getOrDefault(false)

        val requestCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(true)
            }

            override fun onLost(network: Network) {
                trySend(isCurrentlyOnline())
            }
        }
        val requestRegistered = runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, requestCallback)
            true
        }.getOrDefault(false)

        awaitClose {
            refreshJob.cancel()
            if (defaultRegistered) {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
            if (requestRegistered) {
                runCatching { cm.unregisterNetworkCallback(requestCallback) }
            }
        }
    }
        .catch { emit(false) }
        .distinctUntilChanged()

    fun isCurrentlyOnline(): Boolean = runCatching {
        val cm = connectivityManager ?: return false
        val activeCaps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        if (activeCaps != null && hasUsableInternet(activeCaps)) {
            return true
        }
        @Suppress("DEPRECATION")
        cm.allNetworks.any { network ->
            val caps = cm.getNetworkCapabilities(network)
            caps != null && hasUsableInternet(caps)
        }
    }.getOrDefault(false)

    private fun hasUsableInternet(capabilities: NetworkCapabilities): Boolean {
        if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED).not()) {
            // If network is suspended, check transport
        }
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
