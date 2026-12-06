package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.util.ExternalLinkOpener
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

class ConnectivityObserver(context: Context) {
    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val refreshRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    @Volatile
    private var lastConfirmedRealInternet: Boolean = false

    @Volatile
    private var lastVerifiedAtMs: Long = 0L

    fun refresh() {
        refreshRequests.tryEmit(Unit)
    }

    fun isLastConfirmedOnline(): Boolean = isCurrentlyOnline() && lastConfirmedRealInternet

    suspend fun verifyCurrentlyOnline(forceRefresh: Boolean = true): Boolean {
        if (!isCurrentlyOnline()) {
            lastConfirmedRealInternet = false
            lastVerifiedAtMs = System.currentTimeMillis()
            refreshRequests.tryEmit(Unit)
            return false
        }
        val ageMs = System.currentTimeMillis() - lastVerifiedAtMs
        if (!forceRefresh && ageMs in 0L..1499L) {
            return lastConfirmedRealInternet && isCurrentlyOnline()
        }
        val verified = ExternalLinkOpener.verifyRealInternetAccess(appContext) && isCurrentlyOnline()
        lastConfirmedRealInternet = verified
        lastVerifiedAtMs = System.currentTimeMillis()
        refreshRequests.tryEmit(Unit)
        return verified
    }

    fun observeIsOnline(): Flow<Boolean> = callbackFlow {
        val cm = connectivityManager
        if (cm == null) {
            lastConfirmedRealInternet = false
            trySend(false)
            awaitClose { }
            return@callbackFlow
        }

        trySend(false)

        val recheckChannel = Channel<Unit>(Channel.CONFLATED)
        recheckChannel.trySend(Unit)

        val refreshJob = launch {
            refreshRequests.collect {
                recheckChannel.trySend(Unit)
            }
        }

        val probeJob = launch {
            recheckChannel.receiveAsFlow().collectLatest {
                if (!isCurrentlyOnline()) {
                    lastConfirmedRealInternet = false
                    lastVerifiedAtMs = System.currentTimeMillis()
                    trySend(false)
                    return@collectLatest
                }
                val ageMs = System.currentTimeMillis() - lastVerifiedAtMs
                val result = if (ageMs in 0L..1200L) {
                    lastConfirmedRealInternet && isCurrentlyOnline()
                } else {
                    val reachable = ExternalLinkOpener.verifyRealInternetAccess(appContext)
                    val verified = reachable && isCurrentlyOnline()
                    lastConfirmedRealInternet = verified
                    lastVerifiedAtMs = System.currentTimeMillis()
                    verified
                }
                trySend(result)
            }
        }

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                lastVerifiedAtMs = 0L
                recheckChannel.trySend(Unit)
            }

            override fun onLost(network: Network) {
                lastVerifiedAtMs = 0L
                if (!isCurrentlyOnline()) {
                    lastConfirmedRealInternet = false
                    trySend(false)
                }
                recheckChannel.trySend(Unit)
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                lastVerifiedAtMs = 0L
                if (!ExternalLinkOpener.isUsableInternetCapabilities(networkCapabilities) && !isCurrentlyOnline()) {
                    lastConfirmedRealInternet = false
                    trySend(false)
                }
                recheckChannel.trySend(Unit)
            }

            override fun onBlockedStatusChanged(network: Network, blocked: Boolean) {
                lastVerifiedAtMs = 0L
                if (blocked && !isCurrentlyOnline()) {
                    lastConfirmedRealInternet = false
                    trySend(false)
                }
                recheckChannel.trySend(Unit)
            }
        }

        val defaultRegistered = runCatching {
            cm.registerDefaultNetworkCallback(callback)
            true
        }.getOrDefault(false)

        val requestCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                lastVerifiedAtMs = 0L
                recheckChannel.trySend(Unit)
            }

            override fun onLost(network: Network) {
                lastVerifiedAtMs = 0L
                if (!isCurrentlyOnline()) {
                    lastConfirmedRealInternet = false
                    trySend(false)
                }
                recheckChannel.trySend(Unit)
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
            probeJob.cancel()
            recheckChannel.close()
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

    fun isCurrentlyOnline(): Boolean = ExternalLinkOpener.hasInternetConnection(appContext)
}
