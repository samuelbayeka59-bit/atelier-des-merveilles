package com.example.util

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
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

    fun hasValidatedInternet(context: Context): Boolean = runCatching {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(false)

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
            connection.setRequestProperty("User-Agent", "AtelierDesMerveilles-Android/1.0")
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
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
