package com.example.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.example.BuildConfig

data class OfficialStoreSpec(
    val id: String,
    val displayName: String,
    val packageName: String,
    val webUrl: String,
    val deepLinkSchemes: (String) -> List<String>
)

object StoreDistributionHelper {

    const val FALLBACK_WEB_STORES_URL = "https://atelier-des-merveilles.netlify.app/#stores"

    /**
     * Ordre de priorité des boutiques officielles autorisées (hors Google Play Store).
     */
    val priorityStores: List<OfficialStoreSpec> = listOf(
        OfficialStoreSpec(
            id = "palm_store",
            displayName = "Palm Store",
            packageName = "com.transsnet.store",
            webUrl = "https://www.palmstore.net/",
            deepLinkSchemes = { pkg ->
                listOf(
                    "palmstore://details?id=$pkg",
                    "market://details?id=$pkg"
                )
            }
        ),
        OfficialStoreSpec(
            id = "aha_games",
            displayName = "AHA Games",
            packageName = "net.bat.store",
            webUrl = "https://www.ahagamecenter.com/",
            deepLinkSchemes = { pkg ->
                listOf(
                    "ahagames://details?id=$pkg",
                    "market://details?id=$pkg"
                )
            }
        ),
        OfficialStoreSpec(
            id = "galaxy_store",
            displayName = "Samsung Galaxy Store",
            packageName = "com.sec.android.app.samsungapps",
            webUrl = "https://galaxystore.samsung.com/detail/",
            deepLinkSchemes = { pkg ->
                listOf(
                    "samsungapps://ProductDetail/$pkg",
                    "market://details?id=$pkg"
                )
            }
        ),
        OfficialStoreSpec(
            id = "huawei_appgallery",
            displayName = "Huawei AppGallery",
            packageName = "com.huawei.appmarket",
            webUrl = "https://appgallery.huawei.com/",
            deepLinkSchemes = { pkg ->
                listOf(
                    "appmarket://details?id=$pkg",
                    "market://details?id=$pkg"
                )
            }
        ),
        OfficialStoreSpec(
            id = "xiaomi_getapps",
            displayName = "Xiaomi GetApps",
            packageName = "com.xiaomi.mipicks",
            webUrl = "https://global.app.mi.com/",
            deepLinkSchemes = { pkg ->
                listOf(
                    "mimarket://details?id=$pkg",
                    "market://details?id=$pkg"
                )
            }
        )
    )

    private val approvedStorePackages: Set<String> = priorityStores.map { it.packageName }.toSet()

    fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return runCatching {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            true
        }.getOrDefault(false)
    }

    /**
     * Retourne la boutique prioritaire installée sur l'appareil (en excluant Google Play Store).
     */
    fun findBestInstalledStore(context: Context): OfficialStoreSpec? {
        return priorityStores.firstOrNull { isPackageInstalled(context, it.packageName) }
    }

    fun resolvePriorityStoreLabel(context: Context): String {
        return findBestInstalledStore(context)?.displayName ?: "Palm Store / Boutique Officielle"
    }

    fun getInstallerPackageNameCompat(context: Context): String? {
        return runCatching {
            val pm = context.packageManager
            val pkg = context.packageName
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val info = pm.getInstallSourceInfo(pkg)
                info.installingPackageName ?: info.initiatingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(pkg)
            }
        }.getOrNull()
    }

    fun isInstalledFromApprovedStore(context: Context): Boolean {
        val installer = getInstallerPackageNameCompat(context) ?: return false
        return installer in approvedStorePackages
    }

    /**
     * Active la redirection obligatoire uniquement si REQUIRE_OFFICIAL_STORE_INSTALL=true
     * (à activer dans Secrets une fois le jeu publié sur les boutiques).
     */
    fun shouldBlockForOfficialStore(context: Context): Boolean {
        if (!BuildConfig.REQUIRE_OFFICIAL_STORE_INSTALL) return false
        return !isInstalledFromApprovedStore(context)
    }

    /**
     * Ouvre la boutique prioritaire installée (Palm Store > AHA Games > Galaxy Store > AppGallery > GetApps),
     * ou à défaut le lien web officiel vers ces boutiques (jamais Google Play Store).
     */
    fun openPriorityStore(context: Context): Boolean {
        val appPkg = context.packageName
        val bestStore = findBestInstalledStore(context)
        if (bestStore != null) {
            for (rawUri in bestStore.deepLinkSchemes(appPkg)) {
                val opened = runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUri)).apply {
                        setPackage(bestStore.packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (intent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(intent)
                        true
                    } else {
                        false
                    }
                }.getOrDefault(false)
                if (opened) return true
            }

            val launchOpened = runCatching {
                val launchIntent = context.packageManager.getLaunchIntentForPackage(bestStore.packageName)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (launchIntent != null) {
                    context.startActivity(launchIntent)
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
            if (launchOpened) return true
        }

        // Aucun store alternatif installé localement : redirection vers le portail web officiel des stores
        val webTargets = listOf(
            FALLBACK_WEB_STORES_URL,
            priorityStores.first().webUrl
        )
        for (url in webTargets) {
            if (ExternalLinkOpener.openInBrowser(context, url)) {
                return true
            }
        }
        return false
    }
}
