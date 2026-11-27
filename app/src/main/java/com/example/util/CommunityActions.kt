package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Patterns
import com.example.i18n.AtelierStrings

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
            context.startActivity(Intent.createChooser(intent, strings.shareChooserTitle))
        }.onFailure {
            onFeedback(strings.shareCopiedMsg)
        }
    }

    fun openPlayStoreReview(
        context: Context,
        strings: AtelierStrings,
        onFeedback: (String) -> Unit
    ) {
        val pkg = context.packageName
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))

        val openedMarket = runCatching {
            context.startActivity(marketIntent)
            true
        }.getOrDefault(false)

        if (!openedMarket) {
            runCatching {
                context.startActivity(webIntent)
            }.onFailure {
                onFeedback(strings.playStoreFallbackMsg)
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
            context.startActivity(Intent.createChooser(intent, strings.sendFeedbackEmailBtn))
        }.onFailure {
            onFeedback(strings.emailFallbackMsg)
        }
    }
}
