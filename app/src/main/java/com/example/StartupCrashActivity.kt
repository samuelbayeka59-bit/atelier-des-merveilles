package com.example

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * Lightweight zero-dependency Activity running in :crash process.
 * Displays exact startup crash diagnostics with one-tap copy and Safe Mode relaunch.
 */
class StartupCrashActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val reportText = intent.getStringExtra(EXTRA_REPORT)?.takeIf { it.isNotBlank() }
            ?: runCatching {
                File(filesDir, AtelierApplication.CRASH_FILE).takeIf { it.exists() }?.readText()
            }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: "Erreur inconnue au démarrage."

        val dp = { v: Int ->
            TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                v.toFloat(),
                resources.displayMetrics
            ).toInt()
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0E1525"))
            setPadding(dp(18), dp(36), dp(18), dp(24))
        }

        val titleView = TextView(this).apply {
            text = "Diagnostic — Atelier des Merveilles"
            setTextColor(Color.parseColor("#F2CB63"))
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD)
        }
        root.addView(titleView)

        val subtitleView = TextView(this).apply {
            text = "Le jeu a rencontré un blocage au démarrage. Appuyez sur « Copier l'erreur » et envoyez le message dans AI Studio, ou essayez le Mode sans échec."
            setTextColor(Color.parseColor("#E0E8F5"))
            textSize = 14f
            setPadding(0, dp(8), 0, dp(14))
        }
        root.addView(subtitleView)

        val copyBtn = makeStyledButton(
            label = "Copier l'erreur",
            bgHex = "#F2CB63",
            fgHex = "#132238",
            dp = dp
        ) {
            runCatching {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("AtelierCrashReport", reportText))
                Toast.makeText(this, "Erreur copiée ! Collez-la dans AI Studio.", Toast.LENGTH_LONG).show()
            }
        }
        root.addView(copyBtn)

        val safeModeBtn = makeStyledButton(
            label = "Lancer en Mode sans échec (sans pub)",
            bgHex = "#1E8E62",
            fgHex = "#FFFFFF",
            dp = dp
        ) {
            AtelierApplication.setSafeModeEnabled(this, true)
            relaunchMain()
        }
        root.addView(safeModeBtn)

        val retryBtn = makeStyledButton(
            label = "Réessayer normal",
            bgHex = "#212F49",
            fgHex = "#F5F0E6",
            dp = dp
        ) {
            AtelierApplication.setSafeModeEnabled(this, false)
            relaunchMain()
        }
        root.addView(retryBtn)

        val scroll = ScrollView(this).apply {
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = dp(12)
            }
            layoutParams = lp
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#172236"))
                cornerRadius = dp(12).toFloat()
            }
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }

        val logView = TextView(this).apply {
            text = reportText
            setTextColor(Color.parseColor("#F5F0E6"))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        scroll.addView(logView)
        root.addView(scroll)

        setContentView(root)
    }

    private fun makeStyledButton(
        label: String,
        bgHex: String,
        fgHex: String,
        dp: (Int) -> Int,
        onClick: () -> Unit
    ): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 15f
            setTextColor(Color.parseColor(fgHex))
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = dp(12).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(48)
            ).apply {
                bottomMargin = dp(8)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun relaunchMain() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        startActivity(intent)
        finish()
    }

    companion object {
        const val EXTRA_REPORT = "extra_crash_report"
    }
}
