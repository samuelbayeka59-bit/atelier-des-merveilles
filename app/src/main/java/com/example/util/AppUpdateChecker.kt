package com.example.util

import android.content.Context
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AvailableAppUpdate(
    val latestVersionCode: Int,
    val latestVersionName: String,
    val releaseNotes: String,
    val downloadUrl: String
)

object AppUpdateChecker {
    private const val VERSION_MANIFEST_URL =
        "https://samuelbayeka59-bit.github.io/atelier-des-merveilles/version.json"

    suspend fun checkForUpdate(
        context: Context,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): AvailableAppUpdate? {
        if (!ExternalLinkOpener.hasInternetConnection(context)) return null
        return withTimeoutOrNull(4500L) {
            withContext(Dispatchers.IO) {
                var conn: HttpURLConnection? = null
                try {
                    val url = URL("$VERSION_MANIFEST_URL?t=${System.currentTimeMillis() / 60_000L}")
                    conn = (url.openConnection() as? HttpURLConnection) ?: return@withContext null
                    conn.connectTimeout = 3500
                    conn.readTimeout = 3500
                    conn.useCaches = false
                    conn.requestMethod = "GET"
                    if (conn.responseCode !in 200..299) return@withContext null
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    val remoteCode = json.optInt("latestVersionCode", 0)
                    val remoteName = json.optString("latestVersionName", "").trim()
                    val notes = json.optString("releaseNotes", "").trim()
                    val storeUrl = json.optString("storeUrl", "").trim()
                    val fallbackUrl = json.optString("fallbackUrl", StoreDistributionHelper.FALLBACK_WEB_STORES_URL).trim()
                    val targetUrl = storeUrl.ifBlank { fallbackUrl }
                    if (remoteCode > currentVersionCode && targetUrl.startsWith("http")) {
                        AvailableAppUpdate(
                            latestVersionCode = remoteCode,
                            latestVersionName = remoteName.ifBlank { remoteCode.toString() },
                            releaseNotes = notes,
                            downloadUrl = targetUrl
                        )
                    } else {
                        null
                    }
                } catch (_: Exception) {
                    null
                } finally {
                    runCatching { conn?.disconnect() }
                }
            }
        }
    }
}
