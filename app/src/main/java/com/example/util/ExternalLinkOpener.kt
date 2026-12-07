package com.example.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger

sealed interface LinkPreflightResult {
    data object Reachable : LinkPreflightResult
    data object NoInternet : LinkPreflightResult
    data object NetworkSlowOrBlocked : LinkPreflightResult
    data class PageUnavailable(val httpCode: Int) : LinkPreflightResult
    data object InvalidUrl : LinkPreflightResult
}

object ExternalLinkOpener {

    private val CONNECTIVITY_PROBE_ENDPOINTS: List<Pair<String, Int>> = listOf(
        "https://connectivitycheck.gstatic.com/generate_204" to HttpURLConnection.HTTP_NO_CONTENT,
        "https://clients3.google.com/generate_204" to HttpURLConnection.HTTP_NO_CONTENT,
        "https://1.1.1.1/cdn-cgi/trace" to HttpURLConnection.HTTP_OK,
        "https://www.cloudflare.com/cdn-cgi/trace" to HttpURLConnection.HTTP_OK
    )

    internal fun getActiveNetworkCapabilities(context: Context): NetworkCapabilities? = runCatching {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return null
        val activeNetwork = cm.activeNetwork ?: return null
        cm.getNetworkCapabilities(activeNetwork)
    }.getOrNull()

    fun hasActiveTransport(context: Context): Boolean {
        val activeCaps = getActiveNetworkCapabilities(context) ?: return false
        return hasUsableTransportCapabilities(activeCaps)
    }

    fun hasInternetConnection(context: Context): Boolean {
        val activeCaps = getActiveNetworkCapabilities(context) ?: return false
        return isUsableInternetCapabilities(activeCaps)
    }

    // Kept for backwards compatibility with callers/tests; uses the strict active-network check
    fun hasValidatedInternet(context: Context): Boolean = hasInternetConnection(context)

    internal fun hasUsableTransportCapabilities(capabilities: NetworkCapabilities): Boolean {
        if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
        ) {
            return false
        }
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }

    internal fun isUsableInternetCapabilities(capabilities: NetworkCapabilities): Boolean {
        if (!hasUsableTransportCapabilities(capabilities)) return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /**
     * Performs parallel lightweight HTTPS checks across independent endpoints (including direct IP
     * so carrier DNS latency doesn't block valid 4G/Wi-Fi), returning immediately as soon as the
     * first probe succeeds while still returning false for a SIM with 0 credit or captive portal.
     */
    suspend fun verifyRealInternetAccess(
        context: Context,
        timeoutMs: Int = 4500
    ): Boolean {
        if (!hasActiveTransport(context)) return false
        val firstResult = CompletableDeferred<Boolean>()
        val probeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val remaining = AtomicInteger(CONNECTIVITY_PROBE_ENDPOINTS.size)
        CONNECTIVITY_PROBE_ENDPOINTS.forEach { (probeUrl, expectedCode) ->
            probeScope.launch {
                val ok = runCatching { probeEndpoint(probeUrl, expectedCode, timeoutMs) }.getOrDefault(false)
                if (ok) {
                    firstResult.complete(true)
                } else if (remaining.decrementAndGet() == 0) {
                    firstResult.complete(false)
                }
            }
        }
        val reachable = withTimeoutOrNull(timeoutMs.toLong() + 500L) {
            firstResult.await()
        } ?: false
        probeScope.coroutineContext[Job]?.cancel()
        return reachable && hasActiveTransport(context)
    }

    private fun probeEndpoint(urlString: String, expectedCode: Int, timeoutMs: Int): Boolean {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(urlString)
            connection = (url.openConnection() as? HttpURLConnection) ?: return false
            connection.instanceFollowRedirects = false
            connection.connectTimeout = timeoutMs
            connection.readTimeout = timeoutMs
            connection.requestMethod = "GET"
            connection.useCaches = false
            connection.setRequestProperty("Connection", "close")
            connection.setRequestProperty("User-Agent", "AtelierDesMerveilles-Android/1.4")
            connection.connect()
            connection.responseCode == expectedCode
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    suspend fun checkUrlReachable(
        url: String,
        timeoutMs: Int = 3500
    ): LinkPreflightResult {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) {
            return LinkPreflightResult.InvalidUrl
        }

        val outcome = withTimeoutOrNull(timeoutMs + 1000L) {
            withContext(Dispatchers.IO) {
                probeOnce(trimmed, method = "HEAD", timeoutMs = timeoutMs) ?: return@withContext null
            }
        }
        return outcome ?: LinkPreflightResult.NetworkSlowOrBlocked
    }

    private fun probeOnce(urlString: String, method: String, timeoutMs: Int): LinkPreflightResult? {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(urlString)
            connection = (url.openConnection() as? HttpURLConnection) ?: return LinkPreflightResult.InvalidUrl
            connection.instanceFollowRedirects = true
            connection.connectTimeout = timeoutMs
            connection.readTimeout = timeoutMs
            connection.requestMethod = method
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", "AtelierDesMerveilles-Android/1.4")
            connection.connect()

            val code = connection.responseCode
            if (method == "HEAD" && (code == HttpURLConnection.HTTP_BAD_METHOD || code == HttpURLConnection.HTTP_NOT_IMPLEMENTED)) {
                connection.disconnect()
                connection = null
                return probeOnce(urlString, method = "GET", timeoutMs = timeoutMs)
            }

            if (code in 200..399) {
                LinkPreflightResult.Reachable
            } else {
                LinkPreflightResult.PageUnavailable(code)
            }
        } catch (_: IOException) {
            LinkPreflightResult.NetworkSlowOrBlocked
        } catch (_: SecurityException) {
            LinkPreflightResult.NetworkSlowOrBlocked
        } catch (_: IllegalArgumentException) {
            LinkPreflightResult.InvalidUrl
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    fun openInBrowser(context: Context, url: String): Boolean {
        val raw = url.trim()
        if (raw.isEmpty()) return false
        val normalized = if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
            raw
        } else {
            "https://$raw"
        }
        val uri = runCatching { Uri.parse(normalized) }.getOrNull() ?: return false

        val browsableIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        if (runCatching { context.startActivity(browsableIntent) }.isSuccess) {
            return true
        }

        val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        if (runCatching { context.startActivity(viewIntent) }.isSuccess) {
            return true
        }

        return runCatching {
            val chooser = Intent.createChooser(Intent(Intent.ACTION_VIEW, uri), null).apply {
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}
