package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.i18n.AtelierStrings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

object CommunityActions {

    private const val SUPPORT_EMAIL = "samuelbayeka59@gmail.com"
    const val DEFAULT_SITE_URL = "https://samuelbayeka59-bit.github.io/atelier-des-merveilles"

    fun resolvedShareUrl(context: Context): String = DEFAULT_SITE_URL

    fun copyShareLink(
        context: Context,
        strings: AtelierStrings,
        onFeedback: (String) -> Unit
    ) {
        val shareUrl = resolvedShareUrl(context)
        val shareBody = "${strings.shareGameText}\n$shareUrl"
        runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText(strings.appTitle, shareBody))
            onFeedback(strings.shareCopiedMsg)
        }.onFailure {
            onFeedback(shareUrl)
        }
    }

    fun shareGame(
        context: Context,
        strings: AtelierStrings,
        onFeedback: (String) -> Unit
    ) {
        val shareUrl = resolvedShareUrl(context)
        val shareBody = "${strings.shareGameText}\n$shareUrl"
        runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText(strings.appTitle, shareBody))
        }
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, strings.appTitle)
                putExtra(Intent.EXTRA_TEXT, shareBody)
            }
            val chooser = Intent.createChooser(intent, strings.shareChooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.onFailure {
            onFeedback(strings.shareCopiedMsg)
        }
    }

    fun openPriorityStoreReview(
        context: Context,
        scope: CoroutineScope,
        strings: AtelierStrings,
        onFeedback: (String) -> Unit
    ) {
        if (StoreDistributionHelper.findBestInstalledStore(context) != null) {
            if (StoreDistributionHelper.openPriorityStore(context)) {
                return
            }
        }

        if (!ExternalLinkOpener.hasValidatedInternet(context)) {
            onFeedback(strings.linkOfflineNoInternetMsg)
            return
        }

        val webUrl = StoreDistributionHelper.FALLBACK_WEB_STORES_URL
        onFeedback(strings.checkingLinkMsg)
        scope.launch {
            when (ExternalLinkOpener.checkUrlReachable(webUrl)) {
                LinkPreflightResult.Reachable -> {
                    if (!ExternalLinkOpener.openInBrowser(context, webUrl)) {
                        onFeedback(strings.storeFallbackMsg)
                    }
                }
                LinkPreflightResult.NoInternet -> onFeedback(strings.linkOfflineNoInternetMsg)
                LinkPreflightResult.NetworkSlowOrBlocked -> onFeedback(strings.linkSlowOrBlockedMsg)
                is LinkPreflightResult.PageUnavailable,
                LinkPreflightResult.InvalidUrl -> onFeedback(strings.storeFallbackMsg)
            }
        }
    }

    fun sendFeedbackEmail(
        context: Context,
        strings: AtelierStrings,
        onFeedback: (String) -> Unit
    ) {
        runCatching {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:$SUPPORT_EMAIL")
                putExtra(Intent.EXTRA_SUBJECT, strings.feedbackEmailSubject)
            }
            val chooser = Intent.createChooser(intent, strings.sendFeedbackEmailBtn).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.onFailure {
            onFeedback(strings.emailFallbackMsg)
        }
    }
}
