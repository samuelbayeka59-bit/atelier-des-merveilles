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
    private const val PREFS_NAME = "atelier_community_prefs"
    private const val KEY_CUSTOM_SHARE_URL = "custom_share_url"

    fun isValidWebUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true) &&
            !trimmed.startsWith("http://", ignoreCase = true)
        ) {
            return false
        }
        return Patterns.WEB_URL.matcher(trimmed).matches()
    }

    fun getCustomShareUrl(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_CUSTOM_SHARE_URL, "")?.trim().orEmpty()
    }

    fun saveCustomShareUrl(context: Context, rawUrl: String): Result<String> {
        val cleaned = rawUrl.trim().trimEnd('/')
        if (cleaned.isEmpty()) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_CUSTOM_SHARE_URL)
                .apply()
            return Result.success("")
        }
        val normalized = if (!cleaned.startsWith("http://", ignoreCase = true) &&
            !cleaned.startsWith("https://", ignoreCase = true)
        ) {
            "https://$cleaned"
        } else {
            cleaned
        }
        if (!isValidWebUrl(normalized)) {
            return Result.failure(IllegalArgumentException("Invalid URL"))
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM_SHARE_URL, normalized)
            .apply()
        return Result.success(normalized)
    }

    fun resolvedShareUrl(context: Context): String {
        val custom = getCustomShareUrl(context)
        if (custom.isNotEmpty() && isValidWebUrl(custom)) {
            return custom
        }
        return "https://play.google.com/store/apps/details?id=${context.packageName}"
    }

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
