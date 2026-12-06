package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.i18n.AtelierStrings
import kotlinx.coroutines.CoroutineScope

object CommunityActions {

    private const val SUPPORT_EMAIL = "samuelbayeka59@gmail.com"
    const val DEFAULT_SITE_URL = "https://atelier-des-merveilles.pages.dev"

    /**
     * Lien de partage vers Palm Store (ou son site si Palm Store n'est pas installé).
     * N'utilise jamais le site officiel des politiques pour le partage du jeu.
     */
    fun resolvedShareUrl(context: Context): String = StoreDistributionHelper.PALM_STORE_URL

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

    /**
     * Ouvre directement la boutique d'origine ou prioritaire (Palm Store / Aha Games / Uptodown)
     * pour noter et commenter, ou le site de la boutique si aucune n'est installée.
     */
    fun openPriorityStoreReview(
        context: Context,
        @Suppress("UNUSED_PARAMETER") scope: CoroutineScope,
        strings: AtelierStrings,
        onFeedback: (String) -> Unit
    ) {
        if (!StoreDistributionHelper.openPriorityStore(context)) {
            onFeedback(strings.storeFallbackMsg)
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
