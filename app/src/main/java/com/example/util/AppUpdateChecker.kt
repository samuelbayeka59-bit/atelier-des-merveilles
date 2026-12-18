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
    val downloadUrl: String,
    val isDirectGitHubApk: Boolean = false
)

object AppUpdateChecker {
    private const val VERSION_MANIFEST_URL =
        "https://atelier-des-merveilles.pages.dev/version.json"

    private data class ManifestInfo(
        val versionCode: Int,
        val versionName: String,
        val releaseNotes: String,
        val githubRepo: String,
        val githubDownloadUrl: String,
        val storeUrl: String,
        val fallbackUrl: String
    )

    private data class GitHubReleaseInfo(
        val versionCode: Int,
        val versionName: String,
        val notes: String,
        val apkDownloadUrl: String
    )

    suspend fun checkForUpdate(
        context: Context,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): AvailableAppUpdate? {
        return withTimeoutOrNull(6000L) {
            withContext(Dispatchers.IO) {
                val manifest = fetchManifest()
                val configuredRepo = manifest?.githubRepo
                    ?.takeIf { it.contains('/') }
                    ?: BuildConfig.GITHUB_REPO.trim().takeIf { it.contains('/') }
                    ?: extractGitHubRepoFromUrl(manifest?.githubDownloadUrl)
                    ?: extractGitHubRepoFromUrl(manifest?.storeUrl)

                val githubRelease = if (!configuredRepo.isNullOrBlank()) {
                    fetchGitHubRelease(configuredRepo)
                } else {
                    null
                }

                val bestVersionCode = maxOf(
                    manifest?.versionCode ?: 0,
                    githubRelease?.versionCode ?: 0
                )
                if (bestVersionCode <= currentVersionCode) {
                    return@withContext null
                }

                val directGitHubUrl = listOfNotNull(
                    githubRelease?.apkDownloadUrl?.takeIf { it.startsWith("http") },
                    manifest?.githubDownloadUrl?.takeIf { it.startsWith("http") },
                    configuredRepo?.takeIf { it.isNotBlank() }?.let {
                        "https://github.com/$it/releases/download/latest-apk/AtelierDesMerveilles-release.apk"
                    }
                ).firstOrNull()

                val targetUrl = directGitHubUrl
                    ?: manifest?.storeUrl?.takeIf { it.startsWith("http") }
                    ?: manifest?.fallbackUrl?.takeIf { it.startsWith("http") }
                    ?: StoreDistributionHelper.FALLBACK_WEB_STORES_URL

                val resolvedName = when {
                    githubRelease != null && githubRelease.versionCode >= (manifest?.versionCode ?: 0) &&
                        githubRelease.versionName.isNotBlank() -> githubRelease.versionName
                    !manifest?.versionName.isNullOrBlank() -> manifest!!.versionName
                    else -> bestVersionCode.toString()
                }
                val resolvedNotes = manifest?.releaseNotes?.takeIf { it.isNotBlank() }
                    ?: githubRelease?.notes?.takeIf { it.isNotBlank() }
                    ?: ""

                AvailableAppUpdate(
                    latestVersionCode = bestVersionCode,
                    latestVersionName = resolvedName,
                    releaseNotes = resolvedNotes,
                    downloadUrl = targetUrl,
                    isDirectGitHubApk = directGitHubUrl != null
                )
            }
        }
    }

    private fun fetchManifest(): ManifestInfo? {
        val body = httpGet("$VERSION_MANIFEST_URL?t=${System.currentTimeMillis() / 60_000L}") ?: return null
        return runCatching {
            val json = JSONObject(body)
            ManifestInfo(
                versionCode = json.optInt("latestVersionCode", 0),
                versionName = json.optString("latestVersionName", "").trim(),
                releaseNotes = json.optString("releaseNotes", "").trim(),
                githubRepo = json.optString("githubRepo", "").trim(),
                githubDownloadUrl = json.optString("githubDownloadUrl", "").trim(),
                storeUrl = json.optString("storeUrl", "").trim(),
                fallbackUrl = json.optString("fallbackUrl", StoreDistributionHelper.FALLBACK_WEB_STORES_URL).trim()
            )
        }.getOrNull()
    }

    private fun fetchGitHubRelease(repo: String): GitHubReleaseInfo? {
        val cleanRepo = repo.removePrefix("https://github.com/").removePrefix("http://github.com/").trim('/')
        val endpoints = listOf(
            "https://api.github.com/repos/$cleanRepo/releases/tags/latest-apk",
            "https://api.github.com/repos/$cleanRepo/releases/latest"
        )
        for (endpoint in endpoints) {
            val body = httpGet(endpoint, acceptHeader = "application/vnd.github+json") ?: continue
            val parsed = runCatching {
                val json = JSONObject(body)
                val assets = json.optJSONArray("assets")
                var releaseApkUrl = ""
                var fallbackApkUrl = ""
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "")
                        val url = asset.optString("browser_download_url", "").trim()
                        if (name.endsWith(".apk", ignoreCase = true) && url.startsWith("http")) {
                            if (name.contains("release", ignoreCase = true)) {
                                releaseApkUrl = url
                                break
                            } else if (fallbackApkUrl.isEmpty()) {
                                fallbackApkUrl = url
                            }
                        }
                    }
                }
                val apkUrl = releaseApkUrl.ifBlank { fallbackApkUrl }
                if (apkUrl.isBlank()) return@runCatching null

                val title = json.optString("name", "").trim()
                val notesBody = json.optString("body", "").trim()
                val tagName = json.optString("tag_name", "").trim()
                val combined = "$title\n$notesBody\n$tagName"
                val codeMatch = Regex("versionCode\\s*:\\s*(\\d+)", RegexOption.IGNORE_CASE).find(combined)
                val nameMatch = Regex("versionName\\s*:\\s*([0-9]+(?:\\.[0-9]+)+)", RegexOption.IGNORE_CASE).find(combined)
                    ?: Regex("v([0-9]+(?:\\.[0-9]+)+)", RegexOption.IGNORE_CASE).find(title)

                GitHubReleaseInfo(
                    versionCode = codeMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0,
                    versionName = nameMatch?.groupValues?.getOrNull(1).orEmpty(),
                    notes = notesBody.replace(Regex("versionCode\\s*:\\s*\\d+\\s*", RegexOption.IGNORE_CASE), "")
                        .replace(Regex("versionName\\s*:\\s*[0-9.]+\\s*[—\\-]*\\s*", RegexOption.IGNORE_CASE), "")
                        .trim(),
                    apkDownloadUrl = apkUrl
                )
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun extractGitHubRepoFromUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val match = Regex("https?://github\\.com/([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+)", RegexOption.IGNORE_CASE)
            .find(url)
        return match?.groupValues?.getOrNull(1)
    }

    private fun httpGet(urlString: String, acceptHeader: String? = null): String? {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(urlString)
            conn = (url.openConnection() as? HttpURLConnection) ?: return null
            conn.connectTimeout = 3500
            conn.readTimeout = 3500
            conn.useCaches = false
            conn.requestMethod = "GET"
            conn.setRequestProperty("User-Agent", "AtelierDesMerveilles-Android/${BuildConfig.VERSION_NAME}")
            if (!acceptHeader.isNullOrBlank()) {
                conn.setRequestProperty("Accept", acceptHeader)
            }
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}
