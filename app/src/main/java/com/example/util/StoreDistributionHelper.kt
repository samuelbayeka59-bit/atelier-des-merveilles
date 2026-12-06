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

    const val PALM_STORE_URL = "https://www.palmstore.net/"
    const val AHA_GAMES_URL = "https://www.ahagames.com/"
    const val UPTODOWN_URL = "https://en.uptodown.com/"
    const val FALLBACK_WEB_STORES_URL = PALM_STORE_URL

    /**
     * Boutiques officielles autorisées par priorité : Palm Store > Aha Games > Uptodown.
     * Google Play Store (com.android.vending) est strictement exclu pour le moment.
     */
    val priorityStores: List<OfficialStoreSpec> = listOf(
        OfficialStoreSpec(
            id = "palm_store",
            displayName = "Palm Store",
            packageName = "com.transsnet.palmstore",
            webUrl = PALM_STORE_URL,
            deepLinkSchemes = { pkg ->
                listOf(
                    "palmstore://details?id=$pkg",
                    "market://details?id=$pkg"
                )
            }
        ),
        OfficialStoreSpec(
            id = "aha_games",
            displayName = "Aha Games",
            packageName = "com.transsnet.ahagames",
            webUrl = AHA_GAMES_URL,
            deepLinkSchemes = { pkg ->
                listOf(
                    "ahagame://details?id=$pkg",
                    "market://details?id=$pkg"
                )
            }
        ),
        OfficialStoreSpec(
            id = "uptodown",
            displayName = "Uptodown",
            packageName = "com.uptodown",
            webUrl = UPTODOWN_URL,
            deepLinkSchemes = { pkg ->
                listOf(
                    "uptodown://app/$pkg",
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
     * Retourne la boutique prioritaire installée sur l'appareil (Palm Store > Aha Games > Uptodown),
     * en privilégiant d'abord le store d'installation d'origine s'il est dans la liste.
     */
    fun findBestInstalledStore(context: Context): OfficialStoreSpec? {
        val installer = getInstallerPackageNameCompat(context)
        if (installer != null) {
            priorityStores.firstOrNull { it.packageName == installer && isPackageInstalled(context, it.packageName) }
                ?.let { return it }
        }
        return priorityStores.firstOrNull { isPackageInstalled(context, it.packageName) }
    }

    fun resolvePriorityStoreLabel(context: Context): String {
        return findBestInstalledStore(context)?.displayName ?: "Palm Store"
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
     * (désactivé par défaut avant publication finale).
     */
    fun shouldBlockForOfficialStore(context: Context): Boolean {
        if (!BuildConfig.REQUIRE_OFFICIAL_STORE_INSTALL) return false
        return !isInstalledFromApprovedStore(context)
    }

    /**
     * Ouvre la boutique officielle d'origine ou prioritaire (Palm Store > Aha Games > Uptodown),
     * ou à défaut le site web Palm Store (jamais la page de politiques, jamais Google Play Store).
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

        val webTargets = listOfNotNull(
            bestStore?.webUrl,
            PALM_STORE_URL,
            AHA_GAMES_URL,
            UPTODOWN_URL
        ).distinct()
        for (url in webTargets) {
            if (ExternalLinkOpener.openInBrowser(context, url)) {
                return true
            }
        }
        return false
    }
}
