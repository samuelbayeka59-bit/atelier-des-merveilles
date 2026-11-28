package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Patterns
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

    fun openPlayStoreReview(
        context: Context,
        scope: kotlinx.coroutines.CoroutineScope,
        strings: AtelierStrings,
        onFeedback: (String) -> Unit
    ) {
        if (!ExternalLinkOpener.hasValidatedInternet(context)) {
            onFeedback(strings.linkOfflineNoInternetMsg)
            return
        }

        val pkg = context.packageName
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val canOpenMarket = runCatching {
            marketIntent.resolveActivity(context.packageManager) != null
        }.getOrDefault(false)
        val openedMarket = if (canOpenMarket) {
            runCatching {
                context.startActivity(marketIntent)
                true
            }.getOrDefault(false)
        } else {
            false
        }

        if (!openedMarket) {
            val webUrl = "https://play.google.com/store/apps/details?id=$pkg"
            onFeedback(strings.checkingLinkMsg)
            scope.launch {
                when (ExternalLinkOpener.checkUrlReachable(webUrl)) {
                    LinkPreflightResult.Reachable -> {
                        if (!ExternalLinkOpener.openInBrowser(context, webUrl)) {
                            onFeedback(strings.playStoreFallbackMsg)
                        }
                    }
                    LinkPreflightResult.NoInternet -> onFeedback(strings.linkOfflineNoInternetMsg)
                    LinkPreflightResult.NetworkSlowOrBlocked -> onFeedback(strings.linkSlowOrBlockedMsg)
                    is LinkPreflightResult.PageUnavailable -> onFeedback(strings.playStoreFallbackMsg)
                    LinkPreflightResult.InvalidUrl -> onFeedback(strings.playStoreFallbackMsg)
                }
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
