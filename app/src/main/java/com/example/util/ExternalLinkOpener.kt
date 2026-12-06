package com.example.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

sealed interface LinkPreflightResult {
    data object Reachable : LinkPreflightResult
    data object NoInternet : LinkPreflightResult
    data object NetworkSlowOrBlocked : LinkPreflightResult
    data class PageUnavailable(val httpCode: Int) : LinkPreflightResult
    data object InvalidUrl : LinkPreflightResult
}

object ExternalLinkOpener {

    private val CONNECTIVITY_PROBE_URLS = listOf(
        "https://connectivitycheck.gstatic.com/generate_204",
        "https://clients3.google.com/generate_204"
    )

    fun hasInternetConnection(context: Context): Boolean = runCatching {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val activeCaps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        isUsableInternetCapabilities(activeCaps)
    }.getOrDefault(false)

    // Kept for backwards compatibility with callers/tests; uses the strict active-network check
    fun hasValidatedInternet(context: Context): Boolean = hasInternetConnection(context)

    internal fun isUsableInternetCapabilities(capabilities: NetworkCapabilities): Boolean {
        if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return false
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

    /**
     * Performs a real lightweight HTTP 204 check so a SIM with 0 mobile data credit
     * or a Wi-Fi router without Internet (including carrier top-up captive redirects)
     * never falsely reports as online.
     */
    suspend fun verifyRealInternetAccess(
        context: Context,
        timeoutMs: Int = 2500
    ): Boolean {
        if (!hasInternetConnection(context)) return false
        val reachable = withTimeoutOrNull(timeoutMs + 800L) {
            withContext(Dispatchers.IO) {
                CONNECTIVITY_PROBE_URLS.any { probeUrl ->
                    probeNoContentEndpoint(probeUrl, timeoutMs)
                }
            }
        } ?: false
        return reachable && hasInternetConnection(context)
    }

    private fun probeNoContentEndpoint(urlString: String, timeoutMs: Int): Boolean {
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
            connection.responseCode == HttpURLConnection.HTTP_NO_CONTENT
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
